package com.orelse.evmobility;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orelse.evmobility.modules.audit.repository.AuditLogRepository;
import com.orelse.evmobility.modules.auth.entity.*;
import com.orelse.evmobility.modules.auth.repository.*;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.sites.entity.Station;
import com.orelse.evmobility.modules.chargers.entity.enums.ChargerStatus;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorType;
import com.orelse.evmobility.modules.chargers.entity.enums.PowerType;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.chargers.repository.ConnectorRepository;
import com.orelse.evmobility.modules.sites.repository.StationRepository;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.modules.sessions.entity.enums.AuthMethod;
import com.orelse.evmobility.modules.sessions.entity.enums.SessionStatus;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.JwtTokenProvider;
import com.orelse.evmobility.security.UserPrincipal;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 2: tokens, privilege escalation, scope isolation (IDOR) and audit.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase2SecurityTests {

    private static final String PW = "password123";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AccessControlService accessControlService;
    @Autowired private JwtTokenProvider jwtTokenProvider;

    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private PermissionRepository permissionRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserSiteAccessRepository userSiteAccessRepository;
    @Autowired private UserFleetAccessRepository userFleetAccessRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private SiteRepository siteRepository;
    @Autowired private StationRepository stationRepository;
    @Autowired private ChargerRepository chargerRepository;
    @Autowired private ConnectorRepository connectorRepository;
    @Autowired private ChargingSessionRepository sessionRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private org.springframework.context.ApplicationContext context;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    private Organization org1;
    private Organization org2;
    private Role roleOrgAdmin;
    private Role roleCpoAdmin;
    private Role roleEvOperator;
    private Role roleDriver;
    private User orgAdmin1;
    private User orgAdmin2;
    private User cpoAdmin1;
    private User operatorUnassigned;
    private User operatorAssigned;
    private User driverA;
    private User driverB;
    private Site site1A;
    private Site site1B;
    private ChargingSession sessionOfDriverA;
    private ChargingSession sessionOfDriverB;

    @BeforeEach
    void setup() {
        cleanAll();

        org1 = organizationRepository.save(Organization.builder().orgCode("P2-ORG-1").name("Org One").build());
        org2 = organizationRepository.save(Organization.builder().orgCode("P2-ORG-2").name("Org Two").build());

        Map<String, Permission> p = new LinkedHashMap<>();
        for (String name : List.of("DASHBOARD_VIEW", "SITE_VIEW", "CHARGER_VIEW", "SESSION_VIEW", "SESSION_START",
                "SESSION_STOP", "USER_VIEW", "USER_CREATE", "USER_UPDATE", "USER_STATUS_UPDATE", "USER_ACCESS_ASSIGN",
                "ROLE_VIEW", "ROLE_MANAGE", "AUDIT_LOG_VIEW", "SETTINGS_MANAGE", "ORGANIZATION_VIEW", "ORGANIZATION_MANAGE",
                "LIVE_OPS_VIEW", "DRIVER_SESSION_VIEW_OWN")) {
            p.put(name, permissionRepository.save(Permission.builder().name(name).module("TEST").description(name).build()));
        }
        Role superAdmin = role("SUPER_ADMIN", p.values());
        roleOrgAdmin = role("ORGANIZATION_ADMIN", p.values().stream()
                .filter(x -> !x.getName().equals("ROLE_MANAGE") && !x.getName().equals("ORGANIZATION_MANAGE")).toList());
        roleCpoAdmin = role("CPO_ADMIN", pick(p, "DASHBOARD_VIEW", "SITE_VIEW", "CHARGER_VIEW", "SESSION_VIEW",
                "SESSION_START", "SESSION_STOP", "USER_VIEW", "USER_CREATE", "USER_UPDATE", "USER_STATUS_UPDATE",
                "USER_ACCESS_ASSIGN", "ROLE_VIEW", "LIVE_OPS_VIEW", "ORGANIZATION_VIEW"));
        roleEvOperator = role("EV_OPERATOR", pick(p, "DASHBOARD_VIEW", "SITE_VIEW", "CHARGER_VIEW", "SESSION_VIEW",
                "SESSION_START", "SESSION_STOP", "LIVE_OPS_VIEW"));
        roleDriver = role("DRIVER", pick(p, "SESSION_VIEW", "SESSION_START", "SESSION_STOP", "DRIVER_SESSION_VIEW_OWN"));

        user("p2-super@orelse.test", superAdmin, org1);
        orgAdmin1 = user("p2-orgadmin1@orelse.test", roleOrgAdmin, org1);
        orgAdmin2 = user("p2-orgadmin2@orelse.test", roleOrgAdmin, org2);
        cpoAdmin1 = user("p2-cpo1@orelse.test", roleCpoAdmin, org1);
        operatorUnassigned = user("p2-op-none@orelse.test", roleEvOperator, org1);
        operatorAssigned = user("p2-op-a@orelse.test", roleEvOperator, org1);
        driverA = user("p2-driver-a@orelse.test", roleDriver, null); // B2C driver: no organization
        driverB = user("p2-driver-b@orelse.test", roleDriver, null);

        site1A = site("P2-S1A", org1);
        site1B = site("P2-S1B", org1);
        userSiteAccessRepository.save(UserSiteAccess.builder().user(operatorAssigned).site(site1A).build());

        Connector connector = connector(site1A, "P2-CP-1");
        sessionOfDriverA = session("P2-SES-A", connector, driverA);
        sessionOfDriverB = session("P2-SES-B", connector, driverB);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        cleanAll();
    }

    // ---------------------------------------------------------------- tokens

    @Test
    void existingLoginWorksAndPasswordsAreStoredAsBcryptHashes() throws Exception {
        JsonNode tokens = login("p2-orgadmin1@orelse.test");
        assertThat(tokens.get("accessToken").asText()).isNotBlank();
        assertThat(tokens.get("refreshToken").asText()).isNotBlank();

        User stored = userRepository.findByEmail("p2-orgadmin1@orelse.test").orElseThrow();
        assertThat(stored.getPasswordHash()).startsWith("$2").doesNotContain(PW);
        assertThat(passwordEncoder.matches(PW, stored.getPasswordHash())).isTrue();

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"p2-orgadmin1@orelse.test\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized());
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "LOGIN_FAILURE".equals(a.getAction()));
    }

    @Test
    void refreshTokenIsRejectedAsBearerAccessToken() throws Exception {
        JsonNode tokens = login("p2-orgadmin1@orelse.test");
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + tokens.get("refreshToken").asText()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + tokens.get("accessToken").asText()))
                .andExpect(status().isOk());
    }

    @Test
    void invalidTamperedAndExpiredTokensAreRejected() throws Exception {
        String access = login("p2-orgadmin1@orelse.test").get("accessToken").asText();
        String tampered = access.substring(0, access.length() - 4) + (access.endsWith("AAAA") ? "BBBB" : "AAAA");

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized());

        String expired = Jwts.builder()
                .subject(orgAdmin1.getId().toString())
                .claim("typ", "access")
                .issuedAt(Date.from(Instant.now().minusSeconds(7200)))
                .expiration(Date.from(Instant.now().minusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret)))
                .compact();
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());

        String signedWithOtherKey = Jwts.builder()
                .subject(orgAdmin1.getId().toString())
                .claim("typ", "access")
                .issuedAt(new Date())
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor(new byte[48]))
                .compact();
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + signedWithOtherKey))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void accessTokensIssuedBeforePhase2RemainValid() throws Exception {
        // Legacy token: no "typ" claim, normal access lifetime.
        String legacy = Jwts.builder()
                .subject(orgAdmin1.getId().toString())
                .issuedAt(new Date())
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret)))
                .compact();
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + legacy))
                .andExpect(status().isOk());
    }

    @Test
    void refreshRotatesAndReuseOfARotatedTokenRevokesTheFamily() throws Exception {
        String refresh1 = login("p2-orgadmin1@orelse.test").get("refreshToken").asText();

        JsonNode rotated = refresh(refresh1, 200);
        String refresh2 = rotated.get("refreshToken").asText();
        assertThat(refresh2).isNotEqualTo(refresh1);

        refresh(refresh1, 400);   // reuse of a rotated token
        refresh(refresh2, 400);   // ...revokes every refresh token of that user
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "TOKEN_REFRESH_REJECTED".equals(a.getAction()));
    }

    @Test
    void logoutRevokesTheRefreshToken() throws Exception {
        JsonNode tokens = login("p2-orgadmin1@orelse.test");
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + tokens.get("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + tokens.get("refreshToken").asText() + "\"}"))
                .andExpect(status().isOk());
        refresh(tokens.get("refreshToken").asText(), 400);
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "LOGOUT".equals(a.getAction()));
    }

    @Test
    void auditRecordsNeverContainPasswordsOrTokens() throws Exception {
        JsonNode tokens = login("p2-orgadmin1@orelse.test");
        refresh(tokens.get("refreshToken").asText(), 200);
        assertThat(auditLogRepository.findAll()).allSatisfy(a -> {
            String text = String.valueOf(a.getDetails()) + a.getResourceId() + a.getRequestPath();
            assertThat(text).doesNotContain(PW).doesNotContain(tokens.get("accessToken").asText())
                    .doesNotContain(tokens.get("refreshToken").asText());
        });
    }

    // ---------------------------------------------------- privilege escalation

    @Test
    void administratorsCannotChangeTheirOwnRolesOrStatus() throws Exception {
        String token = access("p2-orgadmin1@orelse.test");
        mockMvc.perform(put("/api/v1/users/" + orgAdmin1.getId() + "/access").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"roles\":[\"SUPER_ADMIN\"]}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/users/" + orgAdmin1.getId() + "/status").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isForbidden());
        assertThat(roleNames(orgAdmin1.getId())).containsExactly("ORGANIZATION_ADMIN");
    }

    @Test
    void onlySuperAdminCanGrantSuperAdmin() throws Exception {
        mockMvc.perform(put("/api/v1/users/" + operatorAssigned.getId() + "/access")
                        .header("Authorization", "Bearer " + access("p2-orgadmin1@orelse.test"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"roles\":[\"SUPER_ADMIN\"]}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/users/" + operatorAssigned.getId() + "/access")
                        .header("Authorization", "Bearer " + access("p2-super@orelse.test"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"roles\":[\"SUPER_ADMIN\"]}"))
                .andExpect(status().isOk());
    }

    @Test
    void cpoAdminCannotGrantOrManageHigherRolesButCanManageOperators() throws Exception {
        String token = access("p2-cpo1@orelse.test");

        // ORGANIZATION_ADMIN holds permissions a CPO_ADMIN does not have.
        mockMvc.perform(put("/api/v1/users/" + operatorAssigned.getId() + "/access").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"roles\":[\"ORGANIZATION_ADMIN\"]}"))
                .andExpect(status().isForbidden());
        // Cannot deactivate an account whose role it could not grant.
        mockMvc.perform(patch("/api/v1/users/" + orgAdmin1.getId() + "/status").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isForbidden());

        // Can grant EV_OPERATOR and assign sites inside its organization.
        mockMvc.perform(put("/api/v1/users/" + operatorUnassigned.getId() + "/access").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"EV_OPERATOR\"],\"assignedSiteIds\":[\"" + site1B.getId() + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignedSiteIds[0]").value(site1B.getId().toString()));
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "USER_ACCESS_ASSIGNED".equals(a.getAction()));
    }

    @Test
    void registrationNeverCreatesRolesOnTheFly() throws Exception {
        long rolesBefore = roleRepository.count();
        // HOST exists in the enum but not in this test database.
        mockMvc.perform(post("/api/v1/auth/register").header("Authorization", "Bearer " + access("p2-super@orelse.test"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"p2-new@orelse.test\",\"password\":\"password123\",\"fullName\":\"New\",\"role\":\"HOST\"}"))
                .andExpect(status().isBadRequest());
        assertThat(roleRepository.count()).isEqualTo(rolesBefore);
    }

    @Test
    void deactivationBlocksLoginRevokesSessionsAndReactivationRestoresAccess() throws Exception {
        JsonNode opTokens = login("p2-op-a@orelse.test");
        String admin = access("p2-orgadmin1@orelse.test");

        mockMvc.perform(patch("/api/v1/users/" + operatorAssigned.getId() + "/status").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + opTokens.get("accessToken").asText()))
                .andExpect(status().isUnauthorized());
        assertThat(refreshTokenRepository.findAll()).filteredOn(t -> t.getUserId().equals(operatorAssigned.getId()))
                .allMatch(t -> t.getRevokedAt() != null);

        mockMvc.perform(patch("/api/v1/users/" + operatorAssigned.getId() + "/status").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}"))
                .andExpect(status().isOk());
        assertThat(login("p2-op-a@orelse.test").get("accessToken").asText()).isNotBlank();
    }

    // ------------------------------------------------------- scope isolation

    @Test
    void organizationAdminCannotReadAnotherOrganizationsUserById() throws Exception {
        mockMvc.perform(get("/api/v1/users/" + orgAdmin2.getId()).header("Authorization", "Bearer " + access("p2-orgadmin1@orelse.test")))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/users/" + orgAdmin2.getId() + "/access").header("Authorization", "Bearer " + access("p2-orgadmin1@orelse.test"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"roles\":[\"EV_OPERATOR\"]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void evOperatorSeesOnlyAssignedSitesAndNothingWithoutAssignments() throws Exception {
        mockMvc.perform(get("/api/v1/sites").header("Authorization", "Bearer " + access("p2-op-none@orelse.test")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
        mockMvc.perform(get("/api/v1/sites/" + site1A.getId()).header("Authorization", "Bearer " + access("p2-op-none@orelse.test")))
                .andExpect(status().isForbidden());

        String assigned = access("p2-op-a@orelse.test");
        mockMvc.perform(get("/api/v1/sites").header("Authorization", "Bearer " + assigned))
                .andExpect(jsonPath("$.data.totalElements").value(1));
        mockMvc.perform(get("/api/v1/sites/" + site1B.getId()).header("Authorization", "Bearer " + assigned))
                .andExpect(status().isForbidden());
    }

    @Test
    void driverCanReadOnlyOwnSessionsEvenWithoutAnOrganization() throws Exception {
        String tokenA = access("p2-driver-a@orelse.test");

        mockMvc.perform(get("/api/v1/sessions/" + sessionOfDriverA.getId()).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
        // IDOR: changing the id in the URL to another driver's session is refused.
        mockMvc.perform(get("/api/v1/sessions/" + sessionOfDriverB.getId()).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/sessions").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(sessionOfDriverA.getId().toString()));

        // Drivers no longer hold B2B permissions.
        mockMvc.perform(get("/api/v1/sites").header("Authorization", "Bearer " + tokenA)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/users").header("Authorization", "Bearer " + tokenA)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/audit-logs").header("Authorization", "Bearer " + tokenA)).andExpect(status().isForbidden());
    }

    @Test
    void hostOwnershipIsEnforcedInTheServiceLayer() {
        UUID hostA = UUID.randomUUID();
        UUID hostB = UUID.randomUUID();
        authenticateAs(principal(hostA, "HOST"));
        assertThatCode(() -> accessControlService.assertOwnedByCurrentUser(hostA, "PROPERTY", "p-1")).doesNotThrowAnyException();
        assertThatThrownBy(() -> accessControlService.assertOwnedByCurrentUser(hostB, "PROPERTY", "p-2"))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> accessControlService.assertOwnedByCurrentUser(null, "PROPERTY", "p-3"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void discomRegionAccessFailsClosedUntilRegionsAreAssigned() {
        authenticateAs(principal(UUID.randomUUID(), "DISCOM_OFFICER"));
        assertThatThrownBy(() -> accessControlService.assertDiscomRegionAccess(UUID.randomUUID(), "DISCOM_REQUEST", "r-1"))
                .isInstanceOf(AccessDeniedException.class);

        authenticateAs(principal(UUID.randomUUID(), "HOST"));
        assertThatThrownBy(() -> accessControlService.assertDiscomRegionAccess(UUID.randomUUID(), "DISCOM_REQUEST", "r-2"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void accountWithoutRolesGetsNoAuthorities() {
        User noRoles = User.builder().email("x@orelse.test").passwordHash("x").fullName("X").enabled(true).status("ACTIVE").build();
        noRoles.setId(UUID.randomUUID());
        UserPrincipal principal = UserPrincipal.create(noRoles, Set.of(), Set.of());
        assertThat(principal.getRoleNames()).isEmpty();
        assertThat(principal.getAuthorities()).isEmpty();
    }

    // --------------------------------------------------------------- helpers

    private UserPrincipal principal(UUID id, String role) {
        User u = User.builder().email(id + "@orelse.test").passwordHash("x").fullName("T").enabled(true).status("ACTIVE")
                .roles(new LinkedHashSet<>(List.of(Role.builder().name(role).permissions(new LinkedHashSet<>()).build())))
                .build();
        u.setId(id);
        return UserPrincipal.create(u, Set.of(), Set.of());
    }

    private void authenticateAs(UserPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private List<String> roleNames(UUID userId) {
        return userRepository.findById(userId).orElseThrow().getRoles().stream().map(Role::getName).toList();
    }

    private JsonNode login(String email) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PW + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("data");
    }

    private String access(String email) throws Exception {
        return login(email).get("accessToken").asText();
    }

    private JsonNode refresh(String refreshToken, int expectedStatus) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(body);
        return node.get("data");
    }

    private Role role(String name, Collection<Permission> perms) {
        return roleRepository.save(Role.builder().name(name).description(name).permissions(new LinkedHashSet<>(perms)).build());
    }

    private Collection<Permission> pick(Map<String, Permission> map, String... names) {
        return Arrays.stream(names).map(map::get).toList();
    }

    private User user(String email, Role role, Organization org) {
        return userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(PW))
                .fullName(email)
                .organization(org)
                .role(role)
                .roles(new LinkedHashSet<>(List.of(role)))
                .enabled(true)
                .status("ACTIVE")
                .build());
    }

    private Site site(String code, Organization org) {
        return siteRepository.save(Site.builder().siteCode(code).name(code).address("Addr").city("Pune").state("MH")
                .postalCode("411001").latitude(new BigDecimal("18.52")).longitude(new BigDecimal("73.85"))
                .totalGridCapacityKw(new BigDecimal("200")).status(SiteStatus.ACTIVE).organization(org).build());
    }

    private Connector connector(Site site, String cmsId) {
        Station station = stationRepository.save(Station.builder().site(site).stationCode(site.getSiteCode() + "-STN")
                .name(site.getName()).build());
        Charger charger = Charger.builder().station(station).cmsChargerId(cmsId).maxPowerOutputKw(new BigDecimal("60"))
                .powerType(PowerType.DC).connectivityStatus(ChargerStatus.ONLINE).build();
        Connector connector = Connector.builder().charger(charger).connectorIndex(1).type(ConnectorType.CCS2)
                .maxPowerKw(new BigDecimal("60")).currentStatus(ConnectorStatus.AVAILABLE).build();
        charger.getConnectors().add(connector);
        return chargerRepository.save(charger).getConnectors().get(0);
    }

    private ChargingSession session(String code, Connector connector, User driver) {
        return sessionRepository.save(ChargingSession.builder().sessionCode(code).charger(connector.getCharger())
                .connector(connector).cmsSessionReference("CMS-" + code).user(driver).authMethod(AuthMethod.RFID)
                .status(SessionStatus.COMPLETED).startTime(Instant.now().minusSeconds(3600))
                .stopTime(Instant.now().minusSeconds(600)).totalEnergyKwh(new BigDecimal("10.000")).build());
    }

    private void cleanAll() {
        auditLogRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        // Other test classes share the H2 database; clear dependent rows generically.
        for (String repo : List.of("notificationUserStateRepository", "notificationRepository", "integrationOutboxRepository", "financeSyncRepository", "meterReadingRepository")) {
            if (context.containsBean(repo)) {
                ((org.springframework.data.repository.CrudRepository<?, ?>) context.getBean(repo)).deleteAll();
            }
        }
        sessionRepository.deleteAll();
        for (String repo : List.of("fleetDriverRepository", "fleetVehicleRepository")) {
            if (context.containsBean(repo)) {
                ((org.springframework.data.repository.CrudRepository<?, ?>) context.getBean(repo)).deleteAll();
            }
        }
        userFleetAccessRepository.deleteAll();
        userSiteAccessRepository.deleteAll();
        for (String repo : List.of("fleetRepository", "vehicleRepository")) {
            if (context.containsBean(repo)) {
                ((org.springframework.data.repository.CrudRepository<?, ?>) context.getBean(repo)).deleteAll();
            }
        }
        connectorRepository.deleteAll();
        chargerRepository.deleteAll();
        stationRepository.deleteAll();
        siteRepository.deleteAll();
        userRepository.deleteAll();
        roleRepository.deleteAll();
        permissionRepository.deleteAll();
        organizationRepository.deleteAll();
    }
}
