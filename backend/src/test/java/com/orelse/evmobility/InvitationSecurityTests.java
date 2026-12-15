package com.orelse.evmobility;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orelse.evmobility.modules.audit.entity.AuditLog;
import com.orelse.evmobility.modules.audit.repository.AuditLogRepository;
import com.orelse.evmobility.modules.auth.entity.*;
import com.orelse.evmobility.modules.auth.repository.*;
import com.orelse.evmobility.modules.auth.service.InvitationService;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Invitation-based activation (Phase 3 closure, Task B): who may invite whom, token secrecy,
 * single use, expiry, revocation, re-issue, password ownership and audit.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class InvitationSecurityTests {

    private static final String NEW_PASSWORD = "Chosen-by-invitee-42";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private PermissionRepository permissionRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private RoleAssignmentRuleRepository ruleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserSiteAccessRepository userSiteAccessRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private UserInvitationRepository invitationRepository;
    @Autowired private SiteRepository siteRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private InvitationService invitationService;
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

    private Organization org1, org2;
    private Site site1, site2;
    private final Map<String, User> users = new HashMap<>();
    private final Map<String, String> tokens = new HashMap<>();

    @BeforeEach
    void setup() {
        clean();
        org1 = organizationRepository.save(Organization.builder().orgCode("I-ORG-1").name("Invite Org 1").build());
        org2 = organizationRepository.save(Organization.builder().orgCode("I-ORG-2").name("Invite Org 2").build());
        Map<String, Permission> perms = new HashMap<>();
        for (String p : Phase2VerificationTests.ALL_PERMISSIONS) {
            perms.put(p, permissionRepository.save(Permission.builder().name(p).module("X").description(p).build()));
        }
        Map<String, Role> roles = new HashMap<>();
        Phase2VerificationTests.MATRIX.forEach((name, list) -> roles.put(name, roleRepository.save(Role.builder().name(name)
                .description(name).permissions(new LinkedHashSet<>(list.stream().map(perms::get).toList())).build())));
        // V13 delegation, as seeded by the migration.
        Permission delegated = permissionRepository.save(Permission.builder().name("ROLE_ASSIGN_DELEGATED").module("USERS").description("d").build());
        for (String grantor : List.of("SUPER_ADMIN", "ORGANIZATION_ADMIN")) {
            Role g = roles.get(grantor);
            g.getPermissions().add(delegated);
            roles.put(grantor, roleRepository.save(g));
        }
        for (String assignable : List.of("SITE_MANAGER", "EV_OPERATOR", "FLEET_MANAGER", "FINANCE_VIEWER", "AUDITOR")) {
            ruleRepository.save(RoleAssignmentRule.builder().grantorRole(roles.get("ORGANIZATION_ADMIN")).assignableRole(roles.get(assignable)).build());
        }
        site1 = site("I-S1", org1);
        site2 = site("I-S2", org2);
        user("SUPER", roles.get("SUPER_ADMIN"), org1);
        user("OA1", roles.get("ORGANIZATION_ADMIN"), org1);
        user("OA2", roles.get("ORGANIZATION_ADMIN"), org2);
        user("CPO1", roles.get("CPO_ADMIN"), org1);
        user("AUD1", roles.get("AUDITOR"), org1);
        user("FV1", roles.get("FINANCE_VIEWER"), org1);
        user("SM1", roles.get("SITE_MANAGER"), org1);
        user("EVO1", roles.get("EV_OPERATOR"), org1);
    }

    @AfterEach
    void tearDown() {
        clean();
    }

    // ---------------------------------------------------------------- creation and token storage

    @Test
    void organizationAdminInvitesAPermittedRoleAndOnlyTheTokenHashIsStored(CapturedOutput output) throws Exception {
        MockHttpServletResponse res = invite("OA1", "i-new@orelse.test", "SITE_MANAGER", null, site1.getId());
        assertThat(res.getStatus()).isEqualTo(201);
        JsonNode data = objectMapper.readTree(res.getContentAsString()).get("data");
        String token = data.get("activationToken").asText();
        assertThat(token).hasSizeGreaterThanOrEqualTo(43); // 256 bits, base64url

        User invited = userRepository.findByEmail("i-new@orelse.test").orElseThrow();
        assertThat(invited.getStatus()).isEqualTo("INVITED");
        assertThat(invited.isAccountEnabled()).isFalse();
        assertThat(invited.getOrganization().getId()).isEqualTo(org1.getId());
        assertThat(userSiteAccessRepository.findAll()).anyMatch(a -> a.getUser().getId().equals(invited.getId()) && a.getSite().getId().equals(site1.getId()));

        UserInvitation stored = invitationRepository.findById(UUID.fromString(data.get("id").asText())).orElseThrow();
        assertThat(stored.getTokenHash()).matches("^[0-9a-f]{64}$").isNotEqualTo(token).doesNotContain(token);
        assertThat(stored.getStatus()).isEqualTo("PENDING");
        assertThat(stored.getExpiresAt()).isAfter(Instant.now().plusSeconds(71 * 3600)).isBefore(Instant.now().plusSeconds(73 * 3600));

        // The token is never repeated: not in the list, not in audit records, not in the application log.
        String list = call("GET", "/api/v1/users/invitations", null, token("OA1")).getContentAsString();
        assertThat(list).contains("i-new@orelse.test").doesNotContain(token);
        assertThat(auditLogRepository.findAll()).extracting(AuditLog::getAction).contains("INVITATION_CREATED");
        assertThat(auditLogRepository.findAll()).allSatisfy(a -> assertThat(String.valueOf(a.getDetails())).doesNotContain(token));
        assertThat(output.getAll()).doesNotContain(token);

        // Before activation the account cannot sign in with any password.
        assertThat(login("i-new@orelse.test", "password123")).isNotEqualTo(200);
    }

    @Test
    void organizationAdminCannotInviteOutsideItsAuthority() throws Exception {
        for (String role : List.of("SUPER_ADMIN", "DISCOM_OFFICER", "HOST", "DRIVER", "CPO_ADMIN")) {
            assertThat(invite("OA1", "i-" + role.toLowerCase() + "@orelse.test", role, null, null).getStatus()).as(role).isEqualTo(403);
        }
        // Another organization, or a site in another organization.
        assertThat(invite("OA1", "i-x1@orelse.test", "SITE_MANAGER", org2.getId(), null).getStatus()).isEqualTo(403);
        assertThat(invite("OA1", "i-x2@orelse.test", "SITE_MANAGER", null, site2.getId()).getStatus()).isEqualTo(403);
        // Read-only and operational roles cannot invite at all.
        for (String actor : List.of("AUD1", "FV1", "SM1", "EVO1")) {
            assertThat(invite(actor, "i-" + actor.toLowerCase() + "@orelse.test", "EV_OPERATOR", null, null).getStatus()).as(actor).isEqualTo(403);
        }
        assertThat(userRepository.findAll()).noneMatch(u -> u.getEmail().startsWith("i-") && !u.getEmail().endsWith("-admin@orelse.test"));
        assertThat(invitationRepository.findAll()).isEmpty();
    }

    @Test
    void superAdminRetainsBroaderAuthority() throws Exception {
        assertThat(invite("SUPER", "i-officer@orelse.test", "DISCOM_OFFICER", org2.getId(), null).getStatus()).isEqualTo(201);
        assertThat(invite("SUPER", "i-sa@orelse.test", "SUPER_ADMIN", org1.getId(), null).getStatus()).isEqualTo(201);
        // Duplicate email is rejected.
        assertThat(invite("SUPER", "i-sa@orelse.test", "AUDITOR", org1.getId(), null).getStatus()).isEqualTo(409);
    }

    // ---------------------------------------------------------------- acceptance

    @Test
    void inviteeChoosesThePasswordAndTheTokenWorksOnce() throws Exception {
        String token = tokenOf(invite("OA1", "i-acc@orelse.test", "AUDITOR", null, null));

        JsonNode inspected = objectMapper.readTree(publicCall("/api/v1/auth/invitations/inspect", "{\"token\":\"" + token + "\"}").getContentAsString()).get("data");
        assertThat(inspected.get("email").asText()).isEqualTo("i-acc@orelse.test");
        assertThat(inspected.get("organizationName").asText()).isEqualTo("Invite Org 1");
        assertThat(inspected.get("activationToken").isNull()).isTrue();

        // Weak passwords are refused and do not consume the token.
        for (String weak : List.of("short1", "onlyletterslong", "1234567890123", "i-acc-12345678")) {
            assertThat(accept(token, weak).getStatus()).as(weak).isEqualTo(400);
        }
        assertThat(accept(token, NEW_PASSWORD).getStatus()).isEqualTo(200);
        User user = userRepository.findByEmail("i-acc@orelse.test").orElseThrow();
        assertThat(user.getStatus()).isEqualTo("ACTIVE");
        assertThat(user.isAccountEnabled()).isTrue();
        assertThat(passwordEncoder.matches(NEW_PASSWORD, user.getPasswordHash())).isTrue();
        assertThat(login("i-acc@orelse.test", NEW_PASSWORD)).isEqualTo(200);

        // Reuse is rejected with the same generic message, and audited.
        MockHttpServletResponse reuse = accept(token, "Another-password-99");
        assertThat(reuse.getStatus()).isEqualTo(400);
        assertThat(reuse.getContentAsString()).contains("invalid, has expired or has already been used");
        assertThat(publicCall("/api/v1/auth/invitations/inspect", "{\"token\":\"" + token + "\"}").getStatus()).isEqualTo(400);
        assertThat(passwordEncoder.matches(NEW_PASSWORD, userRepository.findByEmail("i-acc@orelse.test").orElseThrow().getPasswordHash())).isTrue();
        assertThat(auditLogRepository.findAll()).extracting(AuditLog::getAction).contains("INVITATION_ACCEPTED", "INVITATION_REUSE_REJECTED");
    }

    @Test
    void unknownTokensAreRejectedWithoutDetail() throws Exception {
        assertThat(accept("not-a-real-token", NEW_PASSWORD).getStatus()).isEqualTo(400);
        assertThat(publicCall("/api/v1/auth/invitations/inspect", "{\"token\":\"\"}").getStatus()).isEqualTo(400);
        assertThat(publicCall("/api/v1/auth/invitations/inspect", "{\"token\":\"x\"}").getContentAsString())
                .contains("invalid, has expired or has already been used");
    }

    @Test
    void expiredInvitationsCannotBeUsedAndExpiryIsAudited() throws Exception {
        String token = tokenOf(invite("OA1", "i-exp@orelse.test", "EV_OPERATOR", null, null));
        String token2 = tokenOf(invite("OA1", "i-exp2@orelse.test", "EV_OPERATOR", null, null));
        for (UserInvitation i : invitationRepository.findAll()) {
            i.setExpiresAt(Instant.now().minusSeconds(60));
            invitationRepository.save(i);
        }
        assertThat(accept(token, NEW_PASSWORD).getStatus()).isEqualTo(400);
        assertThat(userRepository.findByEmail("i-exp@orelse.test").orElseThrow().isAccountEnabled()).isFalse();
        invitationService.expireOverdue(); // the scheduled sweep
        assertThat(invitationRepository.findAll()).allMatch(i -> i.getStatus().equals("EXPIRED"));
        assertThat(accept(token2, NEW_PASSWORD).getStatus()).isEqualTo(400);
        assertThat(auditLogRepository.findAll().stream().filter(a -> a.getAction().equals("INVITATION_EXPIRED")).count()).isEqualTo(2);
    }

    // ---------------------------------------------------------------- revoke / re-issue

    @Test
    void revocationAndReissueAreScopedAndInvalidateOldLinks() throws Exception {
        MockHttpServletResponse created = invite("OA1", "i-rev@orelse.test", "FLEET_MANAGER", null, null);
        String oldToken = tokenOf(created);
        String id = objectMapper.readTree(created.getContentAsString()).get("data").get("id").asText();

        // Another organization's admin and read-only roles cannot touch it (or even see it listed).
        assertThat(call("POST", "/api/v1/users/invitations/" + id + "/revoke", null, token("OA2")).getStatus()).isEqualTo(403);
        assertThat(call("POST", "/api/v1/users/invitations/" + id + "/resend", null, token("OA2")).getStatus()).isEqualTo(403);
        assertThat(call("POST", "/api/v1/users/invitations/" + id + "/revoke", null, token("AUD1")).getStatus()).isEqualTo(403);
        assertThat(call("GET", "/api/v1/users/invitations", null, token("OA2")).getContentAsString()).doesNotContain("i-rev@orelse.test");

        // Re-issue: the old link dies, the new one works.
        MockHttpServletResponse resent = call("POST", "/api/v1/users/invitations/" + id + "/resend", null, token("OA1"));
        assertThat(resent.getStatus()).isEqualTo(200);
        String newToken = tokenOf(resent);
        assertThat(newToken).isNotEqualTo(oldToken);
        assertThat(accept(oldToken, NEW_PASSWORD).getStatus()).isEqualTo(400);

        String newId = objectMapper.readTree(resent.getContentAsString()).get("data").get("id").asText();
        assertThat(call("POST", "/api/v1/users/invitations/" + newId + "/revoke", null, token("OA1")).getStatus()).isEqualTo(200);
        assertThat(call("POST", "/api/v1/users/invitations/" + newId + "/revoke", null, token("OA1")).getStatus()).isEqualTo(409);
        assertThat(accept(newToken, NEW_PASSWORD).getStatus()).isEqualTo(400);
        assertThat(userRepository.findByEmail("i-rev@orelse.test").orElseThrow().isAccountEnabled()).isFalse();
        assertThat(auditLogRepository.findAll()).extracting(AuditLog::getAction).contains("INVITATION_RESENT", "INVITATION_REVOKED");
    }

    @Test
    void deactivatingAnInvitedAccountKillsTheLinkAndItCannotBeEnabledDirectly() throws Exception {
        String token = tokenOf(invite("OA1", "i-deact@orelse.test", "EV_OPERATOR", null, null));
        UUID userId = userRepository.findByEmail("i-deact@orelse.test").orElseThrow().getId();
        // Enabling an account that was never activated is refused: it must go through the invitee.
        assertThat(call("PATCH", "/api/v1/users/" + userId + "/status", "{\"enabled\":true}", token("OA1")).getStatus()).isEqualTo(400);
        assertThat(call("PATCH", "/api/v1/users/" + userId + "/status", "{\"enabled\":false}", token("OA1")).getStatus()).isEqualTo(200);
        assertThat(accept(token, NEW_PASSWORD).getStatus()).isEqualTo(400);
        assertThat(userRepository.findById(userId).orElseThrow().isAccountEnabled()).isFalse();
    }

    // ---------------------------------------------------------------- password ownership

    @Test
    void onlySuperAdminCanSetAnotherUsersPassword() throws Exception {
        String oa = token("OA1");
        String body = "{\"email\":\"i-direct@orelse.test\",\"password\":\"Password1234\",\"fullName\":\"D\",\"roles\":[\"AUDITOR\"]}";
        assertThat(call("POST", "/api/v1/users", body, oa).getStatus()).isEqualTo(403);
        assertThat(call("POST", "/api/v1/auth/register", "{\"email\":\"i-reg@orelse.test\",\"password\":\"Password1234\",\"fullName\":\"R\",\"role\":\"AUDITOR\"}", oa).getStatus()).isEqualTo(403);
        assertThat(call("PUT", "/api/v1/users/" + users.get("EVO1").getId(), "{\"password\":\"Hijacked-123456\"}", oa).getStatus()).isEqualTo(403);
        assertThat(login(users.get("EVO1").getEmail(), "password123")).isEqualTo(200);
        assertThat(userRepository.findByEmail("i-direct@orelse.test")).isEmpty();

        // A user may still change their own password; SUPER_ADMIN keeps the break-glass path.
        assertThat(call("PUT", "/api/v1/users/" + users.get("OA1").getId(), "{\"password\":\"Own-new-pass-77\"}", oa).getStatus()).isEqualTo(200);
        assertThat(call("POST", "/api/v1/users", body, token("SUPER")).getStatus()).isEqualTo(201);
    }

    @Test
    void invitationEndpointsRequireAuthenticationExceptTheTwoPublicOnes() throws Exception {
        assertThat(mockMvc.perform(post("/api/v1/users/invitations").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getStatus()).isIn(401, 403);
        assertThat(mockMvc.perform(request(HttpMethod.GET, "/api/v1/users/invitations")).andReturn().getResponse().getStatus()).isIn(401, 403);
        assertThat(publicCall("/api/v1/auth/invitations/inspect", "{\"token\":\"abc\"}").getStatus()).isEqualTo(400);
    }

    // ---------------------------------------------------------------- helpers

    private MockHttpServletResponse invite(String actor, String email, String role, UUID orgId, UUID siteId) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"fullName\":\"Invitee\",\"roles\":[\"" + role + "\"]"
                + (orgId != null ? ",\"organizationId\":\"" + orgId + "\"" : "")
                + (siteId != null ? ",\"assignedSiteIds\":[\"" + siteId + "\"]" : "") + "}";
        return call("POST", "/api/v1/users/invitations", body, token(actor));
    }

    private String tokenOf(MockHttpServletResponse res) throws Exception {
        assertThat(res.getStatus()).as(res.getContentAsString()).isIn(200, 201);
        return objectMapper.readTree(res.getContentAsString()).get("data").get("activationToken").asText();
    }

    private MockHttpServletResponse accept(String token, String password) throws Exception {
        return publicCall("/api/v1/auth/invitations/accept",
                objectMapper.writeValueAsString(Map.of("token", token, "password", password)));
    }

    private MockHttpServletResponse publicCall(String url, String body) throws Exception {
        return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse();
    }

    private int login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password)))).andReturn().getResponse().getStatus();
    }

    private MockHttpServletResponse call(String method, String url, String body, String token) throws Exception {
        MockHttpServletRequestBuilder req = request(HttpMethod.valueOf(method), url).header("Authorization", "Bearer " + token);
        if (body != null) {
            req = req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(req).andReturn().getResponse();
    }

    private String token(String actor) throws Exception {
        if (!tokens.containsKey(actor)) {
            String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + users.get(actor).getEmail() + "\",\"password\":\"password123\"}"))
                    .andReturn().getResponse().getContentAsString();
            tokens.put(actor, objectMapper.readTree(body).get("data").get("accessToken").asText());
        }
        return tokens.get(actor);
    }

    private void user(String key, Role role, Organization org) {
        users.put(key, userRepository.save(User.builder().email("i-" + key.toLowerCase() + "-admin@orelse.test")
                .passwordHash(passwordEncoder.encode("password123")).fullName(key).organization(org).role(role)
                .roles(new LinkedHashSet<>(List.of(role))).enabled(true).status("ACTIVE").build()));
    }

    private Site site(String code, Organization org) {
        return siteRepository.save(Site.builder().siteCode(code).name(code).address("A").city("Pune").state("MH").postalCode("411001")
                .latitude(new BigDecimal("18.5")).longitude(new BigDecimal("73.8")).totalGridCapacityKw(new BigDecimal("200"))
                .status(SiteStatus.ACTIVE).organization(org).build());
    }

    /** Same order as Phase2VerificationTests: other test classes share this H2 context. */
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
