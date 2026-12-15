package com.orelse.evmobility;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.orelse.evmobility.config.guard.ProfileSafetyGuardAccess;
import com.orelse.evmobility.modules.audit.entity.AuditLog;
import com.orelse.evmobility.modules.audit.repository.AuditLogRepository;
import com.orelse.evmobility.modules.auth.entity.*;
import com.orelse.evmobility.modules.auth.repository.*;
import com.orelse.evmobility.security.ratelimit.RateLimiter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Invitation / authentication security gate (Phase 4 prerequisite): rate limits, per-account lockout,
 * concurrent single use, referrer policy, no token echo in errors, and the profile safety guard.
 * Runs with deliberately low limits in its own application context.
 */
@SpringBootTest(properties = {
        "app.rate-limit.login-per-ip.max=6",
        "app.rate-limit.login-failures-per-account.max=3",
        "app.rate-limit.invitation-public-per-ip.max=5",
        "app.rate-limit.invitation-create-per-user.max=2"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityGateTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private PermissionRepository permissionRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private UserInvitationRepository invitationRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private RateLimiter rateLimiter;
    @Autowired private RoleAssignmentRuleRepository ruleRepository;
    @Autowired private UserSiteAccessRepository userSiteAccessRepository;
    @Autowired private com.orelse.evmobility.modules.sites.repository.SiteRepository siteRepository;
    @Autowired private com.orelse.evmobility.modules.notifications.repository.NotificationUserStateRepository notificationUserStateRepository;
    @Autowired private com.orelse.evmobility.modules.notifications.repository.NotificationRepository notificationRepository;
    @Autowired private com.orelse.evmobility.integration.outbox.repository.IntegrationOutboxRepository outboxRepository;
    @Autowired private com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository financeSyncRepository;
    @Autowired private com.orelse.evmobility.modules.meterreadings.repository.MeterReadingRepository meterReadingRepository;
    @Autowired private com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository sessionRepository;
    @Autowired private com.orelse.evmobility.modules.fleets.repository.FleetDriverRepository fleetDriverRepository;
    @Autowired private com.orelse.evmobility.modules.fleets.repository.FleetVehicleRepository fleetVehicleRepository;
    @Autowired private UserFleetAccessRepository userFleetAccessRepository;
    @Autowired private com.orelse.evmobility.modules.fleets.repository.FleetRepository fleetRepository;
    @Autowired private com.orelse.evmobility.modules.vehicles.repository.VehicleRepository vehicleRepository;
    @Autowired private com.orelse.evmobility.modules.chargers.repository.ConnectorRepository connectorRepository;
    @Autowired private com.orelse.evmobility.modules.chargers.repository.ChargerRepository chargerRepository;
    @Autowired private com.orelse.evmobility.modules.sites.repository.StationRepository stationRepository;


    private Organization org;
    private Role adminRole, auditorRole;

    @BeforeEach
    void setup() {
        clean();
        rateLimiter.evictAllForTests();
        org = organizationRepository.save(Organization.builder().orgCode("G-ORG").name("Gate Org").build());
        Map<String, Permission> perms = new HashMap<>();
        for (String p : List.of("USER_VIEW", "USER_CREATE", "AUDIT_LOG_VIEW")) {
            perms.put(p, permissionRepository.save(Permission.builder().name(p).module("X").description(p).build()));
        }
        adminRole = roleRepository.save(Role.builder().name("SUPER_ADMIN").description("sa")
                .permissions(new LinkedHashSet<>(perms.values())).build());
        auditorRole = roleRepository.save(Role.builder().name("AUDITOR").description("a")
                .permissions(new LinkedHashSet<>(List.of(perms.get("AUDIT_LOG_VIEW")))).build());
        user("g-admin@orelse.test", adminRole, "ACTIVE", true);
        user("g-victim@orelse.test", auditorRole, "ACTIVE", true);
        user("g-other@orelse.test", auditorRole, "ACTIVE", true);
    }

    @AfterEach
    void tearDown() {
        clean();
        rateLimiter.evictAllForTests();
    }

    @Test
    void loginIsRateLimitedPerClientAddress() throws Exception {
        List<Integer> statuses = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            statuses.add(login("g-nobody" + i + "@orelse.test", "wrong", "10.0.0.7").getStatus());
        }
        assertThat(statuses.subList(0, 6)).doesNotContain(429);
        MockHttpServletResponse limited = login("g-other@orelse.test", "password123", "10.0.0.7");
        assertThat(limited.getStatus()).isEqualTo(429);
        assertThat(limited.getHeader("Retry-After")).isNotBlank();
        // A different client address is unaffected by the per-IP window (only by the account window, see below).
        assertThat(login("g-admin@orelse.test", "password123", "10.0.0.8").getStatus()).isEqualTo(200);
    }

    @Test
    void repeatedFailuresLockTheAccountWithoutCheckingThePassword() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(login("g-victim@orelse.test", "bad" + i, "10.1.0." + i).getStatus()).isEqualTo(401);
        }
        // Even the correct password is refused while locked, from any address.
        MockHttpServletResponse locked = login("g-victim@orelse.test", "password123", "10.1.0.99");
        assertThat(locked.getStatus()).isEqualTo(429);
        assertThat(locked.getContentAsString()).doesNotContain("password123");
        assertThat(auditLogRepository.findAll()).extracting(AuditLog::getAction).contains("LOGIN_RATE_LIMITED");
        // Other accounts are not affected.
        assertThat(login("g-other@orelse.test", "password123", "10.1.0.99").getStatus()).isEqualTo(200);
    }

    @Test
    void successfulLoginClearsTheFailureCount() throws Exception {
        assertThat(login("g-other@orelse.test", "bad1", "10.2.0.1").getStatus()).isEqualTo(401);
        assertThat(login("g-other@orelse.test", "bad2", "10.2.0.2").getStatus()).isEqualTo(401);
        assertThat(login("g-other@orelse.test", "password123", "10.2.0.3").getStatus()).isEqualTo(200);
        assertThat(login("g-other@orelse.test", "bad3", "10.2.0.4").getStatus()).isEqualTo(401);
        assertThat(login("g-other@orelse.test", "password123", "10.2.0.5").getStatus()).isEqualTo(200);
    }

    @Test
    void publicInvitationEndpointsAreRateLimitedPerAddress() throws Exception {
        List<Integer> statuses = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            statuses.add(mockMvc.perform(post("/api/v1/auth/invitations/inspect").with(r -> { r.setRemoteAddr("10.3.0.1"); return r; })
                    .contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"guess-" + i + "\"}")).andReturn().getResponse().getStatus());
        }
        assertThat(statuses.subList(0, 5)).containsOnly(400);
        assertThat(statuses.subList(5, 7)).containsOnly(429);
        // accept shares the same per-address budget
        assertThat(mockMvc.perform(post("/api/v1/auth/invitations/accept").with(r -> { r.setRemoteAddr("10.3.0.1"); return r; })
                .contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"x\",\"password\":\"Abcdefgh123\"}"))
                .andReturn().getResponse().getStatus()).isEqualTo(429);
    }

    @Test
    void invitationCreationIsRateLimitedPerAdministrator() throws Exception {
        String token = accessToken("g-admin@orelse.test");
        List<Integer> statuses = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            statuses.add(mockMvc.perform(post("/api/v1/users/invitations").header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"g-inv" + i + "@orelse.test\",\"fullName\":\"I\",\"roles\":[\"AUDITOR\"],\"organizationId\":\"" + org.getId() + "\"}"))
                    .andReturn().getResponse().getStatus());
        }
        assertThat(statuses).containsExactly(201, 201, 429);
        assertThat(userRepository.findByEmail("g-inv2@orelse.test")).isEmpty();
    }

    @Test
    void concurrentActivationSucceedsExactlyOnce() throws Exception {
        User invited = user("g-invited@orelse.test", auditorRole, "INVITED", false);
        String token = "concurrency-test-token-" + UUID.randomUUID();
        invitationRepository.save(UserInvitation.builder().userId(invited.getId()).email(invited.getEmail())
                .organizationId(org.getId()).roleNames("AUDITOR").tokenHash(sha256(token)).status("PENDING")
                .expiresAt(Instant.now().plusSeconds(3600)).build());

        ExecutorService pool = Executors.newFixedThreadPool(6);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            final int n = i;
            results.add(pool.submit(() -> {
                start.await();
                return mockMvc.perform(post("/api/v1/auth/invitations/accept").with(r -> { r.setRemoteAddr("10.4.0." + n); return r; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("token", token, "password", "Concurrent-pass-" + n))))
                        .andReturn().getResponse().getStatus();
            }));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> f : results) {
            statuses.add(f.get(30, TimeUnit.SECONDS));
        }
        pool.shutdown();
        assertThat(statuses.stream().filter(s -> s == 200).count()).as(statuses.toString()).isEqualTo(1);
        assertThat(statuses).allMatch(s -> s == 200 || s == 400 || s == 409);
        assertThat(invitationRepository.findAll()).singleElement().satisfies(i -> assertThat(i.getStatus()).isEqualTo("ACCEPTED"));
    }

    @Test
    void responsesSendNoReferrerAndErrorsDoNotEchoTokens() throws Exception {
        MockHttpServletResponse res = mockMvc.perform(post("/api/v1/auth/invitations/inspect").with(r -> { r.setRemoteAddr("10.5.0.1"); return r; })
                .contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"SECRET-TOKEN-VALUE-123\"")).andReturn().getResponse();
        assertThat(res.getStatus()).isEqualTo(400);
        assertThat(res.getContentAsString()).doesNotContain("SECRET-TOKEN-VALUE-123");
        assertThat(res.getHeader("Referrer-Policy")).isEqualTo("no-referrer");
        assertThat(mockMvc.perform(get("/api/v1/users")).andReturn().getResponse().getHeader("Referrer-Policy")).isEqualTo("no-referrer");
        // Wrong password field values are never echoed either.
        MockHttpServletResponse bad = mockMvc.perform(post("/api/v1/auth/invitations/accept").with(r -> { r.setRemoteAddr("10.5.0.2"); return r; })
                .contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"SECRET-TOKEN-VALUE-123\",\"password\":\"x\"}")).andReturn().getResponse();
        assertThat(bad.getContentAsString()).doesNotContain("SECRET-TOKEN-VALUE-123");
    }

    @Test
    void productionCannotSilentlyUseDevelopmentConfiguration() {
        assertThatThrownBy(() -> ProfileSafetyGuardAccess.check(new MockEnvironment()))
                .hasMessageContaining("No Spring profile is active");
        MockEnvironment devRemote = new MockEnvironment().withProperty("spring.datasource.url", "jdbc:postgresql://db.prod.internal:5432/orelse");
        devRemote.setActiveProfiles("dev");
        assertThatThrownBy(() -> ProfileSafetyGuardAccess.check(devRemote)).hasMessageContaining("only use a local database");
        MockEnvironment both = new MockEnvironment();
        both.setActiveProfiles("dev", "prod");
        assertThatThrownBy(() -> ProfileSafetyGuardAccess.check(both)).hasMessageContaining("must not be active together");

        MockEnvironment devLocal = new MockEnvironment().withProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/orelse_ev_mobility");
        devLocal.setActiveProfiles("dev");
        ProfileSafetyGuardAccess.check(devLocal);
        MockEnvironment prod = new MockEnvironment().withProperty("spring.datasource.url", "jdbc:postgresql://db.prod.internal:5432/orelse");
        prod.setActiveProfiles("prod");
        ProfileSafetyGuardAccess.check(prod);
    }

    // ---------------------------------------------------------------- helpers

    private MockHttpServletResponse login(String email, String password, String ip) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login").with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password)))).andReturn().getResponse();
    }

    private String accessToken(String email) throws Exception {
        String body = login(email, "password123", "10.9.9.9").getContentAsString();
        return objectMapper.readTree(body).get("data").get("accessToken").asText();
    }

    private User user(String email, Role role, String status, boolean enabled) {
        return userRepository.save(User.builder().email(email).passwordHash(passwordEncoder.encode("password123"))
                .fullName(email).organization(org).role(role).roles(new LinkedHashSet<>(List.of(role)))
                .enabled(enabled).status(status).build());
    }

    private static String sha256(String token) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
    }

    private void clean() {
        auditLogRepository.deleteAll();
        invitationRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        notificationUserStateRepository.deleteAll();
        notificationRepository.deleteAll();
        outboxRepository.deleteAll();
        financeSyncRepository.deleteAll();
        meterReadingRepository.deleteAll();
        sessionRepository.deleteAll();
        fleetDriverRepository.deleteAll();
        fleetVehicleRepository.deleteAll();
        userFleetAccessRepository.deleteAll();
        userSiteAccessRepository.deleteAll();
        fleetRepository.deleteAll();
        vehicleRepository.deleteAll();
        connectorRepository.deleteAll();
        chargerRepository.deleteAll();
        stationRepository.deleteAll();
        siteRepository.deleteAll();
        userRepository.deleteAll();
        ruleRepository.deleteAll();
        roleRepository.deleteAll();
        permissionRepository.deleteAll();
        organizationRepository.deleteAll();
    }
}
