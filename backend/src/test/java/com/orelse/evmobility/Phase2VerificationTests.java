package com.orelse.evmobility;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.orelse.evmobility.integration.outbox.entity.IntegrationOutbox;
import com.orelse.evmobility.integration.outbox.repository.IntegrationOutboxRepository;
import com.orelse.evmobility.modules.audit.repository.AuditLogRepository;
import com.orelse.evmobility.modules.auth.entity.*;
import com.orelse.evmobility.modules.auth.repository.*;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.entity.enums.ChargerStatus;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorType;
import com.orelse.evmobility.modules.chargers.entity.enums.PowerType;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.chargers.repository.ConnectorRepository;
import com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository;
import com.orelse.evmobility.modules.fleets.repository.FleetDriverRepository;
import com.orelse.evmobility.modules.fleets.repository.FleetRepository;
import com.orelse.evmobility.modules.fleets.repository.FleetVehicleRepository;
import com.orelse.evmobility.modules.meterreadings.entity.MeterReading;
import com.orelse.evmobility.modules.meterreadings.repository.MeterReadingRepository;
import com.orelse.evmobility.modules.notifications.entity.Notification;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationCategory;
import com.orelse.evmobility.modules.notifications.repository.NotificationRepository;
import com.orelse.evmobility.modules.notifications.repository.NotificationUserStateRepository;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.modules.sessions.entity.enums.AuthMethod;
import com.orelse.evmobility.modules.sessions.entity.enums.SessionStatus;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.entity.Station;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.modules.sites.repository.StationRepository;
import com.orelse.evmobility.modules.vehicles.repository.VehicleRepository;
import com.orelse.evmobility.modules.finance.entity.FinanceSync;
import com.orelse.evmobility.modules.fleets.entity.Fleet;
import com.orelse.evmobility.modules.fleets.entity.FleetVehicle;
import com.orelse.evmobility.modules.fleets.entity.enums.BillingModel;
import com.orelse.evmobility.modules.fleets.entity.enums.FleetStatus;
import com.orelse.evmobility.modules.vehicles.entity.Vehicle;
import com.orelse.evmobility.modules.vehicles.entity.enums.VehicleStatus;
import com.orelse.evmobility.modules.finance.entity.enums.BillingStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
 * Phase 2 verification: endpoint-level resource isolation for all 11 roles, using the exact
 * permission sets stored in PostgreSQL after V12. Every by-id and list endpoint is probed with
 * resources of another organization, an unassigned site/fleet, or another driver.
 * A read "leaks" when it returns 2xx with a foreign marker in the body; a write leaks on any 2xx.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase2VerificationTests {

    // Generated from the dev PostgreSQL role_permissions after V12 (docs/ROLE_PERMISSIONS.md).
    static final java.util.List<String> ALL_PERMISSIONS = java.util.List.of("AUDIT_LOG_VIEW", "CHARGER_CREATE", "CHARGER_STATUS_UPDATE", "CHARGER_UPDATE", "CHARGER_VIEW", "TARIFF_MANAGE", "TARIFF_VIEW", "DASHBOARD_VIEW", "DISCOM_MANAGE", "DISCOM_REQUEST_CREATE", "DISCOM_REQUEST_DECIDE", "DISCOM_TARIFF_MANAGE", "DISCOM_VIEW", "DOCUMENT_UPLOAD_OWN", "DOCUMENT_VERIFY", "DOCUMENT_VIEW", "DRIVER_PROFILE_MANAGE_OWN", "DRIVER_SESSION_VIEW_OWN", "DRIVER_VEHICLE_MANAGE_OWN", "ENERGY_VIEW", "METER_READING_INGEST", "REPORT_EXPORT", "REPORT_VIEW", "ELEC_CONNECTION_MANAGE", "ELEC_CONNECTION_VIEW", "UTILITY_METER_MANAGE", "UTILITY_METER_VIEW", "FINANCE_REFUND", "FINANCE_SYNC_TRIGGER", "FINANCE_VIEW", "FLEET_ASSIGN", "FLEET_CREATE", "FLEET_UPDATE", "FLEET_VIEW", "HOST_APPLICATION_SUBMIT", "HOST_PROFILE_MANAGE_OWN", "PROPERTY_MANAGE_OWN", "CMS_REGISTRATION_MANAGE", "HOST_APPLICATION_REVIEW", "HOST_APPLICATION_VIEW", "HOST_MILESTONE_MANAGE", "SITE_ACTIVATE", "NOTIFICATION_PREFERENCE_MANAGE", "NOTIFICATION_VIEW", "DRIVER_PII_VIEW", "LIVE_OPS_VIEW", "SESSION_RECONCILE", "ORGANIZATION_MANAGE", "ORGANIZATION_VIEW", "ROLE_MANAGE", "ROLE_VIEW", "SESSION_START", "SESSION_STOP", "SESSION_UNLOCK", "SESSION_VIEW", "SETTINGS_MANAGE", "SITE_CREATE", "SITE_DELETE", "SITE_UPDATE", "SITE_VIEW", "USER_ACCESS_ASSIGN", "USER_CREATE", "USER_STATUS_UPDATE", "USER_UPDATE", "USER_VIEW", "VEHICLE_CREATE", "VEHICLE_UPDATE", "VEHICLE_VIEW");
    static final java.util.Map<String, java.util.List<String>> MATRIX = java.util.Map.ofEntries(
        java.util.Map.entry("SUPER_ADMIN", java.util.List.of("AUDIT_LOG_VIEW", "CHARGER_CREATE", "CHARGER_STATUS_UPDATE", "CHARGER_UPDATE", "CHARGER_VIEW", "TARIFF_MANAGE", "TARIFF_VIEW", "DASHBOARD_VIEW", "DISCOM_MANAGE", "DISCOM_REQUEST_CREATE", "DISCOM_REQUEST_DECIDE", "DISCOM_TARIFF_MANAGE", "DISCOM_VIEW", "DOCUMENT_UPLOAD_OWN", "DOCUMENT_VERIFY", "DOCUMENT_VIEW", "DRIVER_PROFILE_MANAGE_OWN", "DRIVER_SESSION_VIEW_OWN", "DRIVER_VEHICLE_MANAGE_OWN", "ENERGY_VIEW", "METER_READING_INGEST", "REPORT_EXPORT", "REPORT_VIEW", "ELEC_CONNECTION_MANAGE", "ELEC_CONNECTION_VIEW", "UTILITY_METER_MANAGE", "UTILITY_METER_VIEW", "FINANCE_REFUND", "FINANCE_SYNC_TRIGGER", "FINANCE_VIEW", "FLEET_ASSIGN", "FLEET_CREATE", "FLEET_UPDATE", "FLEET_VIEW", "HOST_APPLICATION_SUBMIT", "HOST_PROFILE_MANAGE_OWN", "PROPERTY_MANAGE_OWN", "CMS_REGISTRATION_MANAGE", "HOST_APPLICATION_REVIEW", "HOST_APPLICATION_VIEW", "HOST_MILESTONE_MANAGE", "SITE_ACTIVATE", "NOTIFICATION_PREFERENCE_MANAGE", "NOTIFICATION_VIEW", "DRIVER_PII_VIEW", "LIVE_OPS_VIEW", "SESSION_RECONCILE", "ORGANIZATION_MANAGE", "ORGANIZATION_VIEW", "ROLE_MANAGE", "ROLE_VIEW", "SESSION_START", "SESSION_STOP", "SESSION_UNLOCK", "SESSION_VIEW", "SETTINGS_MANAGE", "SITE_CREATE", "SITE_DELETE", "SITE_UPDATE", "SITE_VIEW", "USER_ACCESS_ASSIGN", "USER_CREATE", "USER_STATUS_UPDATE", "USER_UPDATE", "USER_VIEW", "VEHICLE_CREATE", "VEHICLE_UPDATE", "VEHICLE_VIEW")),
        java.util.Map.entry("ORGANIZATION_ADMIN", java.util.List.of("AUDIT_LOG_VIEW", "CHARGER_CREATE", "CHARGER_STATUS_UPDATE", "CHARGER_UPDATE", "CHARGER_VIEW", "TARIFF_MANAGE", "TARIFF_VIEW", "DASHBOARD_VIEW", "DISCOM_REQUEST_CREATE", "DISCOM_VIEW", "DOCUMENT_VIEW", "ENERGY_VIEW", "METER_READING_INGEST", "REPORT_EXPORT", "REPORT_VIEW", "ELEC_CONNECTION_MANAGE", "ELEC_CONNECTION_VIEW", "UTILITY_METER_MANAGE", "UTILITY_METER_VIEW", "FINANCE_REFUND", "FINANCE_SYNC_TRIGGER", "FINANCE_VIEW", "FLEET_ASSIGN", "FLEET_CREATE", "FLEET_UPDATE", "FLEET_VIEW", "NOTIFICATION_PREFERENCE_MANAGE", "NOTIFICATION_VIEW", "DRIVER_PII_VIEW", "LIVE_OPS_VIEW", "SESSION_RECONCILE", "ORGANIZATION_VIEW", "ROLE_VIEW", "SESSION_START", "SESSION_STOP", "SESSION_UNLOCK", "SESSION_VIEW", "SETTINGS_MANAGE", "SITE_CREATE", "SITE_DELETE", "SITE_UPDATE", "SITE_VIEW", "USER_ACCESS_ASSIGN", "USER_CREATE", "USER_STATUS_UPDATE", "USER_UPDATE", "USER_VIEW", "VEHICLE_CREATE", "VEHICLE_UPDATE", "VEHICLE_VIEW")),
        java.util.Map.entry("CPO_ADMIN", java.util.List.of("AUDIT_LOG_VIEW", "CHARGER_CREATE", "CHARGER_STATUS_UPDATE", "CHARGER_UPDATE", "CHARGER_VIEW", "TARIFF_MANAGE", "TARIFF_VIEW", "DASHBOARD_VIEW", "DISCOM_REQUEST_CREATE", "DISCOM_VIEW", "DOCUMENT_VERIFY", "DOCUMENT_VIEW", "ENERGY_VIEW", "METER_READING_INGEST", "REPORT_EXPORT", "REPORT_VIEW", "ELEC_CONNECTION_MANAGE", "ELEC_CONNECTION_VIEW", "UTILITY_METER_MANAGE", "UTILITY_METER_VIEW", "FINANCE_VIEW", "FLEET_VIEW", "CMS_REGISTRATION_MANAGE", "HOST_APPLICATION_REVIEW", "HOST_APPLICATION_VIEW", "HOST_MILESTONE_MANAGE", "SITE_ACTIVATE", "NOTIFICATION_PREFERENCE_MANAGE", "NOTIFICATION_VIEW", "DRIVER_PII_VIEW", "LIVE_OPS_VIEW", "SESSION_RECONCILE", "ORGANIZATION_VIEW", "ROLE_VIEW", "SESSION_START", "SESSION_STOP", "SESSION_UNLOCK", "SESSION_VIEW", "SITE_CREATE", "SITE_DELETE", "SITE_UPDATE", "SITE_VIEW", "USER_ACCESS_ASSIGN", "USER_CREATE", "USER_STATUS_UPDATE", "USER_UPDATE", "USER_VIEW", "VEHICLE_VIEW")),
        java.util.Map.entry("SITE_MANAGER", java.util.List.of("CHARGER_CREATE", "CHARGER_STATUS_UPDATE", "CHARGER_UPDATE", "CHARGER_VIEW", "TARIFF_VIEW", "DASHBOARD_VIEW", "DISCOM_REQUEST_CREATE", "DOCUMENT_VIEW", "ENERGY_VIEW", "METER_READING_INGEST", "REPORT_EXPORT", "REPORT_VIEW", "ELEC_CONNECTION_VIEW", "UTILITY_METER_VIEW", "HOST_MILESTONE_MANAGE", "NOTIFICATION_VIEW", "LIVE_OPS_VIEW", "SESSION_RECONCILE", "SESSION_START", "SESSION_STOP", "SESSION_UNLOCK", "SESSION_VIEW", "SITE_UPDATE", "SITE_VIEW")),
        java.util.Map.entry("EV_OPERATOR", java.util.List.of("CHARGER_STATUS_UPDATE", "CHARGER_VIEW", "TARIFF_VIEW", "DASHBOARD_VIEW", "ENERGY_VIEW", "METER_READING_INGEST", "REPORT_VIEW", "ELEC_CONNECTION_VIEW", "NOTIFICATION_VIEW", "LIVE_OPS_VIEW", "SESSION_START", "SESSION_STOP", "SESSION_UNLOCK", "SESSION_VIEW", "SITE_VIEW")),
        java.util.Map.entry("FLEET_MANAGER", java.util.List.of("CHARGER_VIEW", "TARIFF_VIEW", "DASHBOARD_VIEW", "ENERGY_VIEW", "REPORT_EXPORT", "REPORT_VIEW", "FLEET_ASSIGN", "FLEET_UPDATE", "FLEET_VIEW", "NOTIFICATION_VIEW", "LIVE_OPS_VIEW", "SESSION_START", "SESSION_STOP", "SESSION_VIEW", "SITE_VIEW", "VEHICLE_CREATE", "VEHICLE_UPDATE", "VEHICLE_VIEW")),
        java.util.Map.entry("FINANCE_VIEWER", java.util.List.of("DASHBOARD_VIEW", "REPORT_EXPORT", "REPORT_VIEW", "FINANCE_VIEW", "NOTIFICATION_VIEW")),
        java.util.Map.entry("AUDITOR", java.util.List.of("AUDIT_LOG_VIEW", "CHARGER_VIEW", "TARIFF_VIEW", "DASHBOARD_VIEW", "DISCOM_VIEW", "DOCUMENT_VIEW", "ENERGY_VIEW", "REPORT_EXPORT", "REPORT_VIEW", "ELEC_CONNECTION_VIEW", "UTILITY_METER_VIEW", "FINANCE_VIEW", "FLEET_VIEW", "HOST_APPLICATION_VIEW", "NOTIFICATION_VIEW", "DRIVER_PII_VIEW", "LIVE_OPS_VIEW", "ORGANIZATION_VIEW", "ROLE_VIEW", "SESSION_VIEW", "SITE_VIEW", "USER_VIEW", "VEHICLE_VIEW")),
        java.util.Map.entry("HOST", java.util.List.of("DOCUMENT_UPLOAD_OWN", "HOST_APPLICATION_SUBMIT", "HOST_PROFILE_MANAGE_OWN", "PROPERTY_MANAGE_OWN", "HOST_APPLICATION_VIEW", "NOTIFICATION_VIEW")),
        java.util.Map.entry("DISCOM_OFFICER", java.util.List.of("DISCOM_REQUEST_DECIDE", "DISCOM_TARIFF_MANAGE", "DISCOM_VIEW", "DOCUMENT_VIEW", "ELEC_CONNECTION_VIEW", "UTILITY_METER_MANAGE", "UTILITY_METER_VIEW", "HOST_APPLICATION_VIEW", "NOTIFICATION_VIEW")),
        java.util.Map.entry("DRIVER", java.util.List.of("DRIVER_PROFILE_MANAGE_OWN", "DRIVER_SESSION_VIEW_OWN", "DRIVER_VEHICLE_MANAGE_OWN", "NOTIFICATION_VIEW", "SESSION_START", "SESSION_STOP", "SESSION_VIEW"))
    );

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private PermissionRepository permissionRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private com.orelse.evmobility.modules.auth.repository.RoleAssignmentRuleRepository roleAssignmentRuleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserSiteAccessRepository userSiteAccessRepository;
    @Autowired private UserFleetAccessRepository userFleetAccessRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private SiteRepository siteRepository;
    @Autowired private StationRepository stationRepository;
    @Autowired private ChargerRepository chargerRepository;
    @Autowired private ConnectorRepository connectorRepository;
    @Autowired private FleetRepository fleetRepository;
    @Autowired private FleetVehicleRepository fleetVehicleRepository;
    @Autowired private FleetDriverRepository fleetDriverRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private ChargingSessionRepository sessionRepository;
    @Autowired private MeterReadingRepository meterReadingRepository;
    @Autowired private FinanceSyncRepository financeSyncRepository;
    @Autowired private IntegrationOutboxRepository outboxRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private NotificationUserStateRepository notificationUserStateRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private Organization org1, org2;
    private Site site1A, site1B, site2A;
    private Connector conn1A, conn1B, conn2A;
    private Fleet fleet1, fleet1B, fleet2;
    private Vehicle veh1, veh1B, veh2;
    private ChargingSession ses1A, ses1B, ses2A;
    private FinanceSync fin1B, fin2A;
    private Notification note2A;
    private final Map<String, User> users = new LinkedHashMap<>();
    private Map<String, Permission> allPermissions;
    private Map<String, Role> allRoles;
    private final Map<String, String> tokens = new HashMap<>();

    @BeforeEach
    void setup() {
        clean();
        org1 = organizationRepository.save(Organization.builder().orgCode("V-ORG-1").name("Org 1").build());
        org2 = organizationRepository.save(Organization.builder().orgCode("V-ORG-2").name("Org 2").build());

        Map<String, Permission> perms = new HashMap<>();
        for (String p : ALL_PERMISSIONS) {
            perms.put(p, permissionRepository.save(Permission.builder().name(p).module("X").description(p).build()));
        }
        Map<String, Role> roles = new HashMap<>();
        MATRIX.forEach((name, list) -> roles.put(name, roleRepository.save(Role.builder().name(name).description(name)
                .permissions(new LinkedHashSet<>(list.stream().map(perms::get).toList())).build())));

        // V13: delegation permission and rules, exactly as the migration seeds them.
        Permission delegated = permissionRepository.save(Permission.builder().name("ROLE_ASSIGN_DELEGATED").module("USERS").description("d").build());
        for (String grantor : List.of("SUPER_ADMIN", "ORGANIZATION_ADMIN")) {
            Role g = roles.get(grantor);
            g.getPermissions().add(delegated);
            roles.put(grantor, roleRepository.save(g));
        }
        for (String assignable : List.of("SITE_MANAGER", "EV_OPERATOR", "FLEET_MANAGER", "FINANCE_VIEWER", "AUDITOR")) {
            roleAssignmentRuleRepository.save(RoleAssignmentRule.builder()
                    .grantorRole(roles.get("ORGANIZATION_ADMIN")).assignableRole(roles.get(assignable)).build());
        }
        allPermissions = perms;
        allRoles = roles;

        for (String r : MATRIX.keySet()) {
            boolean orgless = r.equals("DRIVER") || r.equals("HOST") || r.equals("DISCOM_OFFICER");
            users.put(r, user("v-" + r.toLowerCase() + "@orelse.test", roles.get(r), orgless ? null : org1));
        }
        users.put("DRIVER_B", user("v-driver-b@orelse.test", roles.get("DRIVER"), null));
        users.put("HOST_IN_ORG", user("v-host-org@orelse.test", roles.get("HOST"), org1));
        users.put("DISCOM_IN_ORG", user("v-discom-org@orelse.test", roles.get("DISCOM_OFFICER"), org1));

        site1A = site("V-S1A", org1);
        site1B = site("V-S1B", org1);
        site2A = site("V-S2A", org2);
        for (String r : List.of("SITE_MANAGER", "EV_OPERATOR")) {
            userSiteAccessRepository.save(UserSiteAccess.builder().user(users.get(r)).site(site1A).build());
        }
        conn1A = connector(site1A, "V-CP-1A");
        conn1B = connector(site1B, "V-CP-1B");
        conn2A = connector(site2A, "V-CP-2A");
        fleet1 = fleet("V-F1", users.get("FLEET_MANAGER"), org1);
        fleet1B = fleet("V-F1B", users.get("ORGANIZATION_ADMIN"), org1);
        fleet2 = fleet("V-F2", users.get("ORGANIZATION_ADMIN"), org2);
        userFleetAccessRepository.save(UserFleetAccess.builder().user(users.get("FLEET_MANAGER")).fleet(fleet1).build());
        veh1 = vehicle("V-KA-1", fleet1);
        veh1B = vehicle("V-KA-1B", fleet1B);
        veh2 = vehicle("V-MH-2", fleet2);

        ses1A = session("V-SES-1A", conn1A, users.get("DRIVER"), veh1, fleet1, SessionStatus.IN_PROGRESS);
        ses1B = session("V-SES-1B", conn1B, users.get("DRIVER_B"), veh1B, fleet1B, SessionStatus.IN_PROGRESS);
        ses2A = session("V-SES-2A", conn2A, users.get("DRIVER_B"), veh2, fleet2, SessionStatus.COMPLETED);
        reading(ses1B, conn1B);
        reading(ses2A, conn2A);
        fin1B = finance(ses1B, "V-INV-1B");
        fin2A = finance(ses2A, "V-INV-2A");
        outboxRepository.save(IntegrationOutbox.builder().aggregateType("SESSION").aggregateId(ses2A.getId().toString())
                .eventType("SESSION_COMPLETED").payload("{\"sessionCode\":\"V-SES-2A\"}").build());
        note2A = notificationRepository.save(Notification.builder().organizationId(org2.getId()).siteId(site2A.getId())
                .category(NotificationCategory.CHARGER_FAULT).requiredPermission("NOTIFICATION_VIEW").title("V-NOTE-2A").message("org2").build());
        notificationRepository.save(Notification.builder().organizationId(org1.getId()).siteId(site1B.getId())
                .category(NotificationCategory.CHARGER_FAULT).requiredPermission("NOTIFICATION_VIEW").title("V-NOTE-1B").message("site1B").build());
    }

    @AfterEach
    void tearDown() {
        clean();
    }

    @Test
    void organizationWideRolesCannotReadAnotherOrganizationsResources() throws Exception {
        // All list probes run before any by-id probe: a denied by-id probe writes an audit row in the
        // caller's own organization naming the probed id, which is legitimate own-org audit content.
        List<String> roles = List.of("ORGANIZATION_ADMIN", "CPO_ADMIN", "AUDITOR", "FINANCE_VIEWER");
        List<String> leaks = new ArrayList<>();
        for (String role : roles) {
            leaks.addAll(probeReads(role, allListEndpoints(), org2Markers()));
        }
        for (String role : roles) {
            leaks.addAll(probeReads(role, foreignOrgReads(), org2Markers()));
        }
        assertThat(leaks).as("cross-organization reads that returned data").isEmpty();
    }

    @Test
    void siteScopedRolesCannotReadUnassignedSiteResources() throws Exception {
        List<String[]> byId = new ArrayList<>(foreignOrgReads());
        byId.addAll(unassignedSiteReads());
        List<String> markers = new ArrayList<>(org2Markers());
        markers.addAll(site1BMarkers());
        List<String> roles = List.of("SITE_MANAGER", "EV_OPERATOR");
        List<String> leaks = new ArrayList<>();
        for (String role : roles) {
            leaks.addAll(probeReads(role, allListEndpoints(), markers));
        }
        for (String role : roles) {
            leaks.addAll(probeReads(role, byId, markers));
        }
        assertThat(leaks).as("unassigned-site reads that returned data").isEmpty();
    }

    @Test
    void fleetManagerCannotReadUnassignedFleetResources() throws Exception {
        List<String[]> reads = new ArrayList<>(foreignOrgReads());
        reads.addAll(List.of(
                u("/api/v1/fleets/" + fleet1B.getId()), u("/api/v1/fleets/code/V-F1B"),
                u("/api/v1/fleets/" + fleet1B.getId() + "/vehicles"), u("/api/v1/fleets/" + fleet1B.getId() + "/drivers"),
                u("/api/v1/fleets/" + fleet1B.getId() + "/utilization"),
                u("/api/v1/vehicles/" + veh1B.getId()), u("/api/v1/vehicles/plate/V-KA-1B"),
                u("/api/v1/vehicles/fleet/" + fleet1B.getId()), u("/api/v1/sessions/" + ses1B.getId())));
        reads.addAll(allListEndpoints());
        List<String> markers = List.of(fleet1B.getId().toString(), fleet2.getId().toString(), veh1B.getId().toString(),
                veh2.getId().toString(), ses1B.getId().toString(), ses2A.getId().toString(), "V-F1B", "V-KA-1B", "V-SES-1B");
        assertThat(probeReads("FLEET_MANAGER", reads, markers)).as("unassigned-fleet reads that returned data").isEmpty();
    }

    @Test
    void driverCannotReachAnotherDriversRecordsOrB2bData() throws Exception {
        List<String[]> reads = new ArrayList<>(List.of(
                u("/api/v1/sessions/" + ses1B.getId()), u("/api/v1/sessions/" + ses1B.getId() + "/energy"),
                u("/api/v1/sessions/" + ses1B.getId() + "/live"), u("/api/v1/sessions/" + ses2A.getId()),
                u("/api/v1/meter-readings/session/" + ses1B.getId()), u("/api/v1/finance/session/" + ses1B.getId()),
                u("/api/v1/notifications")));
        reads.addAll(allListEndpoints());
        List<String> markers = List.of(ses1B.getId().toString(), ses2A.getId().toString(), "V-SES-1B", "V-SES-2A",
                "V-NOTE-2A", "V-NOTE-1B", "V-INV-1B", "V-INV-2A", site1B.getId().toString(), site2A.getId().toString());
        assertThat(probeReads("DRIVER", reads, markers)).as("driver reads that returned other data").isEmpty();

        assertThat(probeWrites("DRIVER", List.of(
                w("POST", "/api/v1/sessions/" + ses1B.getId() + "/stop", "{}"),
                w("POST", "/api/v1/sessions/" + ses1B.getId() + "/unlock", "{}"))))
                .as("driver writes on another driver's session").isEmpty();
    }

    /** Positive control: the probe does detect data when access is legitimately granted. */
    @Test
    void probeDetectsDataForSuperAdminPositiveControl() throws Exception {
        List<String> hits = probeReads("SUPER_ADMIN", foreignOrgReads(), org2Markers());
        assertThat(hits).as("super admin must see org2 data; otherwise the probe is blind").hasSizeGreaterThanOrEqualTo(20);
    }

    // ------------------------------------------------------------------ tokens

    @Test
    void accessTokenIsRejectedAtTheRefreshEndpoint() throws Exception {
        assertThat(refreshStatus(token("ORGANIZATION_ADMIN"))).isEqualTo(400);
    }

    @Test
    void legacyRefreshTokenIsSingleUseAndRawTokensAreNeverStored() throws Exception {
        String legacy = legacyRefreshToken(users.get("ORGANIZATION_ADMIN"));
        String body = mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + legacy + "\"}")).andReturn().getResponse().getContentAsString();
        String rotated = objectMapper.readTree(body).get("data").get("refreshToken").asText();

        assertThat(refreshStatus(legacy)).as("legacy token reused").isEqualTo(400);
        assertThat(refreshStatus(rotated)).as("reuse revokes the family").isEqualTo(400);

        assertThat(refreshTokenRepository.findAll()).isNotEmpty().allSatisfy(t -> {
            assertThat(t.getTokenId()).hasSizeLessThanOrEqualTo(64).doesNotContain(".");
            assertThat(legacy).doesNotContain(t.getTokenId());
            assertThat(rotated).doesNotContain(t.getTokenId().startsWith("legacy-") ? t.getTokenId() : "\u0000");
        });
        assertThat(auditLogRepository.findAll()).allSatisfy(a ->
                assertThat(String.valueOf(a.getDetails()) + a.getResourceId()).doesNotContain(legacy).doesNotContain(rotated));
    }

    @Test
    void logoutRevokesALegacyRefreshToken() throws Exception {
        String legacy = legacyRefreshToken(users.get("ORGANIZATION_ADMIN"));
        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + token("ORGANIZATION_ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"" + legacy + "\"}"));
        assertThat(refreshStatus(legacy)).isEqualTo(400);
    }

    // ------------------------------------------------------------------ grants and audit

    // ---- V13 least-privilege delegation (replaces the rejected VER-03 permission grant) ----

    private static final List<String> ALL_ROLE_NAMES = List.of("SUPER_ADMIN", "ORGANIZATION_ADMIN", "CPO_ADMIN",
            "SITE_MANAGER", "EV_OPERATOR", "FLEET_MANAGER", "FINANCE_VIEWER", "AUDITOR", "HOST", "DISCOM_OFFICER", "DRIVER");

    private Map<String, Integer> grantOutcomes(String actorRole, UUID target) throws Exception {
        String token = token(actorRole);
        Map<String, Integer> result = new LinkedHashMap<>();
        for (String role : ALL_ROLE_NAMES) {
            result.put(role, call("PUT", "/api/v1/users/" + target + "/access", "{\"roles\":[\"" + role + "\"]}", token).getStatus());
        }
        return result;
    }

    @Test
    void organizationAdminAllowedAndDeniedGrantsInOwnOrganization() throws Exception {
        assertThat(grantOutcomes("ORGANIZATION_ADMIN", users.get("EV_OPERATOR").getId())).containsExactlyInAnyOrderEntriesOf(Map.ofEntries(
                Map.entry("SITE_MANAGER", 200), Map.entry("AUDITOR", 200),            // via delegation rule
                Map.entry("EV_OPERATOR", 200), Map.entry("FLEET_MANAGER", 200), Map.entry("FINANCE_VIEWER", 200),
                Map.entry("ORGANIZATION_ADMIN", 200),                                   // subset rule (unchanged)
                Map.entry("SUPER_ADMIN", 403), Map.entry("CPO_ADMIN", 403), Map.entry("HOST", 403),
                Map.entry("DISCOM_OFFICER", 403), Map.entry("DRIVER", 403)));
    }

    @Test
    void delegationDoesNotGiveTheAdministratorTheRolesPermissions() throws Exception {
        String oa = token("ORGANIZATION_ADMIN");
        call("PUT", "/api/v1/users/" + users.get("EV_OPERATOR").getId() + "/access", "{\"roles\":[\"SITE_MANAGER\"]}", oa);
        call("PUT", "/api/v1/users/" + users.get("FLEET_MANAGER").getId() + "/access", "{\"roles\":[\"AUDITOR\"]}", oa);
        String me = call("GET", "/api/v1/auth/me", "", oa).getContentAsString();
        assertThat(me).doesNotContain("HOST_MILESTONE_MANAGE").doesNotContain("HOST_APPLICATION_VIEW");
        assertThat(userRepository.findById(users.get("EV_OPERATOR").getId()).orElseThrow().getRoles())
                .extracting(Role::getName).containsExactly("SITE_MANAGER");
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "USER_ACCESS_ASSIGNED".equals(a.getAction())
                && String.valueOf(a.getDetails()).contains("SITE_MANAGER"));
    }

    @Test
    void crossOrganizationDelegatedGrantsAreDenied() throws Exception {
        User foreign = user("v-foreign-op@orelse.test", allRoles.get("EV_OPERATOR"), org2);
        assertThat(grantOutcomes("ORGANIZATION_ADMIN", foreign.getId())).allSatisfy((role, status) -> assertThat(status).isEqualTo(403));
        assertThat(userRepository.findById(foreign.getId()).orElseThrow().getRoles()).extracting(Role::getName).containsExactly("EV_OPERATOR");
    }

    @Test
    void selfEscalationIsDenied() throws Exception {
        String oa = token("ORGANIZATION_ADMIN");
        for (String role : List.of("SUPER_ADMIN", "CPO_ADMIN", "SITE_MANAGER", "AUDITOR")) {
            assertThat(call("PUT", "/api/v1/users/" + users.get("ORGANIZATION_ADMIN").getId() + "/access",
                    "{\"roles\":[\"ORGANIZATION_ADMIN\",\"" + role + "\"]}", oa).getStatus()).as(role).isEqualTo(403);
        }
    }

    @Test
    void grantedRolesCannotAssignRoles() throws Exception {
        UUID target = users.get("EV_OPERATOR").getId();
        for (String actor : List.of("SITE_MANAGER", "AUDITOR", "FINANCE_VIEWER", "EV_OPERATOR", "DISCOM_OFFICER", "HOST", "DRIVER")) {
            int status = call("PUT", "/api/v1/users/" + target + "/access", "{\"roles\":[\"AUDITOR\"]}", token(actor)).getStatus();
            assertThat(status).as(actor).isEqualTo(403);
        }
    }

    @Test
    void delegationFailsClosedForNonDelegablePermissions() throws Exception {
        // A rule exists, but the role carries an approval/activation permission the admin lacks.
        Role risky = roleRepository.save(Role.builder().name("V_SITE_ACTIVATOR").description("test")
                .permissions(new LinkedHashSet<>(List.of(allPermissions.get("SITE_VIEW"), allPermissions.get("SITE_ACTIVATE")))).build());
        roleAssignmentRuleRepository.save(RoleAssignmentRule.builder().grantorRole(allRoles.get("ORGANIZATION_ADMIN")).assignableRole(risky).build());
        // No rule: same delegable permission set as SITE_MANAGER but not listed for ORGANIZATION_ADMIN.
        Role unlisted = roleRepository.save(Role.builder().name("V_UNLISTED").description("test")
                .permissions(new LinkedHashSet<>(List.of(allPermissions.get("HOST_MILESTONE_MANAGE")))).build());
        String oa = token("ORGANIZATION_ADMIN");
        UUID target = users.get("EV_OPERATOR").getId();
        assertThat(call("PUT", "/api/v1/users/" + target + "/access", "{\"roles\":[\"V_SITE_ACTIVATOR\"]}", oa).getStatus()).isEqualTo(403);
        assertThat(call("PUT", "/api/v1/users/" + target + "/access", "{\"roles\":[\"V_UNLISTED\"]}", oa).getStatus()).isEqualTo(403);
        assertThat(call("POST", "/api/v1/users", "{\"fullName\":\"x\",\"email\":\"v-new@orelse.test\",\"password\":\"Password123!\","
                + "\"roles\":[\"V_SITE_ACTIVATOR\"]}", oa).getStatus()).isIn(400, 403);
        assertThat(userRepository.findByEmail("v-new@orelse.test")).isEmpty();
    }

    @Test
    void cpoAdminWithoutDelegationPermissionKeepsTheSubsetRule() throws Exception {
        // CPO_ADMIN has no ROLE_ASSIGN_DELEGATED and no rules: unchanged behaviour.
        Map<String, Integer> result = grantOutcomes("CPO_ADMIN", users.get("EV_OPERATOR").getId());
        assertThat(result).containsEntry("SUPER_ADMIN", 403).containsEntry("DISCOM_OFFICER", 403).containsEntry("HOST", 403)
                .containsEntry("DRIVER", 403).containsEntry("EV_OPERATOR", 200).containsEntry("SITE_MANAGER", 200);
    }

    @Test
    void assignableRolesEndpointMatchesThePolicy() throws Exception {
        String body = call("GET", "/api/v1/roles/assignable", "", token("ORGANIZATION_ADMIN")).getContentAsString();
        List<String> names = new ArrayList<>();
        objectMapper.readTree(body).get("data").forEach(n -> names.add(n.asText()));
        assertThat(names).containsExactlyInAnyOrder("AUDITOR", "EV_OPERATOR", "FINANCE_VIEWER", "FLEET_MANAGER", "ORGANIZATION_ADMIN", "SITE_MANAGER");
        assertThat(call("GET", "/api/v1/roles/assignable", "", token("AUDITOR")).getStatus()).isEqualTo(403);
    }

    @Test
    void accessStatusAndOrganizationChangesAreAudited() throws Exception {
        String oa = token("ORGANIZATION_ADMIN");
        UUID target = users.get("EV_OPERATOR").getId();
        call("PUT", "/api/v1/users/" + target + "/access",
                "{\"roles\":[\"FLEET_MANAGER\"],\"assignedSiteIds\":[\"" + site1B.getId() + "\"]}", oa);
        call("PATCH", "/api/v1/users/" + target + "/status", "{\"enabled\":false}", oa);
        call("PUT", "/api/v1/users/" + target + "/access", "{\"organizationId\":\"" + org2.getId() + "\"}", oa);
        call("POST", "/api/v1/auth/login", "{\"email\":\"nobody@orelse.test\",\"password\":\"wrong\"}", oa);

        List<String> actions = auditLogRepository.findAll().stream().map(a -> a.getAction() + ":" + a.getOutcome()).toList();
        assertThat(actions).contains("USER_ACCESS_ASSIGNED:SUCCESS", "USER_STATUS_CHANGED:SUCCESS", "LOGIN_FAILURE:FAILURE");
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "USER_ACCESS_ASSIGNED".equals(a.getAction())
                && String.valueOf(a.getDetails()).contains("EV_OPERATOR") && String.valueOf(a.getDetails()).contains("FLEET_MANAGER")
                && String.valueOf(a.getDetails()).contains(site1B.getId().toString()));
        assertThat(users.get("EV_OPERATOR").getOrganization().getId())
                .as("cross-org reassignment by ORGANIZATION_ADMIN is refused").isEqualTo(org1.getId());
        assertThat(userRepository.findById(target).orElseThrow().getOrganization().getId()).isEqualTo(org1.getId());
    }

    @Test
    void hostAndDiscomOfficerReachNoOperationalData() throws Exception {
        List<String[]> reads = new ArrayList<>(allListEndpoints());
        reads.addAll(foreignOrgReads());
        reads.addAll(unassignedSiteReads());
        reads.add(u("/api/v1/notifications"));
        reads.add(u("/api/v1/sessions/" + ses1A.getId()));
        List<String> markers = new ArrayList<>(org2Markers());
        markers.addAll(site1BMarkers());
        markers.addAll(List.of(ses1A.getId().toString(), site1A.getId().toString(), "V-S1A", "V-SES-1A"));
        List<String> leaks = new ArrayList<>();
        for (String role : List.of("HOST", "DISCOM_OFFICER", "HOST_IN_ORG", "DISCOM_IN_ORG")) {
            leaks.addAll(probeReads(role, reads, markers));
        }
        assertThat(leaks).as("host/DISCOM reads that returned operational data").isEmpty();
    }

    @Test
    void financeViewerAndAuditorCannotWriteAnything() throws Exception {
        List<String> leaks = new ArrayList<>();
        List<String> not403 = new ArrayList<>();
        for (String role : List.of("FINANCE_VIEWER", "AUDITOR")) {
            String token = token(role);
            for (String[] w : allWriteEndpoints()) {
                int status = call(w[0], w[1], w[2], token).getStatus();
                if (status < 300) {
                    leaks.add(role + " " + w[0] + " " + w[1] + " -> " + status);
                } else if (status != 403 && status != 400) {
                    not403.add(role + " " + w[0] + " " + w[1] + " -> " + status);
                }
            }
        }
        assertThat(leaks).as("writes accepted from read-only roles").isEmpty();
        assertThat(not403).as("writes rejected with a code other than 403").isEmpty();
    }

    @Test
    void organizationAdminCannotModifyAnotherOrganizationsResources() throws Exception {
        List<String> leaks = probeWrites("ORGANIZATION_ADMIN", List.of(
                w("PUT", "/api/v1/sites/" + site2A.getId(), "{\"name\":\"hijack\",\"siteCode\":\"V-S2A\",\"address\":\"a\",\"city\":\"c\",\"state\":\"s\",\"postalCode\":\"1\",\"latitude\":1,\"longitude\":1,\"totalGridCapacityKw\":1}"),
                w("DELETE", "/api/v1/sites/" + site2A.getId(), ""),
                w("PUT", "/api/v1/chargers/" + conn2A.getCharger().getId(), "{\"maxPowerOutputKw\":10}"),
                w("PATCH", "/api/v1/connectors/" + conn2A.getId() + "/status?status=FAULTED", ""),
                w("POST", "/api/v1/sessions/" + ses2A.getId() + "/stop", "{}"),
                w("POST", "/api/v1/sessions/" + ses2A.getId() + "/unlock", "{}"),
                w("POST", "/api/v1/finance/" + fin2A.getId() + "/refund", "{\"refundAmount\":1,\"reason\":\"x\"}"),
                w("PUT", "/api/v1/fleets/" + fleet2.getId(), "{\"companyName\":\"hijack\",\"fleetCode\":\"V-F2\",\"billingModel\":\"POSTPAID_MONTHLY\"}"),
                w("DELETE", "/api/v1/fleets/" + fleet2.getId() + "/vehicles/" + veh2.getId(), ""),
                w("PUT", "/api/v1/vehicles/" + veh2.getId(), "{\"make\":\"hijack\",\"model\":\"x\",\"licensePlate\":\"V-MH-2\",\"vin\":\"VINV-MH-2\",\"batteryCapacityKwh\":30}"),
                w("PATCH", "/api/v1/notifications/" + note2A.getId() + "/read", "")));
        assertThat(leaks).as("cross-organization writes accepted").isEmpty();
    }

    // ------------------------------------------------------------------ probe catalogue

    private static String[] u(String url) {
        return new String[]{url};
    }

    private static String[] w(String method, String url, String body) {
        return new String[]{method, url, body};
    }

    private List<String[]> foreignOrgReads() {
        UUID ch2 = conn2A.getCharger().getId();
        return List.of(
                u("/api/v1/sites/" + site2A.getId()), u("/api/v1/sites/code/V-S2A"),
                u("/api/v1/chargers/" + ch2), u("/api/v1/chargers/" + ch2 + "/status"),
                u("/api/v1/chargers/cms/V-CP-2A"), u("/api/v1/chargers/site/" + site2A.getId()),
                u("/api/v1/connectors/" + conn2A.getId()), u("/api/v1/connectors/charger/" + ch2),
                u("/api/v1/sessions/" + ses2A.getId()), u("/api/v1/sessions/" + ses2A.getId() + "/energy"),
                u("/api/v1/sessions/" + ses2A.getId() + "/live"),
                u("/api/v1/meter-readings/session/" + ses2A.getId()), u("/api/v1/meter-readings/session/" + ses2A.getId() + "/paged"),
                u("/api/v1/meter-readings/session/" + ses2A.getId() + "/latest"),
                u("/api/v1/energy/site/" + site2A.getId()),
                u("/api/v1/finance/" + fin2A.getId()), u("/api/v1/finance/session/" + ses2A.getId()),
                u("/api/v1/fleets/" + fleet2.getId()), u("/api/v1/fleets/code/V-F2"),
                u("/api/v1/fleets/" + fleet2.getId() + "/vehicles"), u("/api/v1/fleets/" + fleet2.getId() + "/utilization"),
                u("/api/v1/fleets/" + fleet2.getId() + "/drivers"),
                u("/api/v1/vehicles/" + veh2.getId()), u("/api/v1/vehicles/plate/V-MH-2"),
                u("/api/v1/vehicles/fleet/" + fleet2.getId()),
                u("/api/v1/users/" + users.get("DRIVER_B").getId()));
    }

    private List<String[]> unassignedSiteReads() {
        UUID ch1B = conn1B.getCharger().getId();
        return List.of(
                u("/api/v1/sites/" + site1B.getId()), u("/api/v1/sites/code/V-S1B"),
                u("/api/v1/chargers/" + ch1B), u("/api/v1/chargers/cms/V-CP-1B"),
                u("/api/v1/chargers/site/" + site1B.getId()), u("/api/v1/connectors/" + conn1B.getId()),
                u("/api/v1/connectors/charger/" + ch1B),
                u("/api/v1/sessions/" + ses1B.getId()), u("/api/v1/sessions/" + ses1B.getId() + "/live"),
                u("/api/v1/sessions/" + ses1B.getId() + "/energy"),
                u("/api/v1/meter-readings/session/" + ses1B.getId()), u("/api/v1/energy/site/" + site1B.getId()),
                u("/api/v1/finance/" + fin1B.getId()), u("/api/v1/finance/session/" + ses1B.getId()));
    }

    private List<String[]> allListEndpoints() {
        return List.of(
                u("/api/v1/sites"), u("/api/v1/chargers"), u("/api/v1/sessions"), u("/api/v1/sessions/active"),
                u("/api/v1/sessions/energy-summary"), u("/api/v1/fleets"), u("/api/v1/vehicles"), u("/api/v1/tariffs"),
                u("/api/v1/finance"), u("/api/v1/integration/outbox"), u("/api/v1/audit-logs"), u("/api/v1/users"),
                u("/api/v1/organizations"), u("/api/v1/notifications"),
                u("/api/v1/dashboard/summary"), u("/api/v1/dashboard/recent-activity"), u("/api/v1/dashboard/kpis"),
                u("/api/v1/energy/usage"), u("/api/v1/energy/meter-readings"), u("/api/v1/energy/overview"),
                u("/api/v1/energy/reports"));
    }

    private List<String[]> allWriteEndpoints() {
        String any = UUID.randomUUID().toString();
        return List.of(
                w("POST", "/api/v1/sites", "{}"), w("PUT", "/api/v1/sites/" + site1A.getId(), "{}"),
                w("DELETE", "/api/v1/sites/" + site1A.getId(), ""),
                w("POST", "/api/v1/chargers", "{}"), w("PUT", "/api/v1/chargers/" + conn1A.getCharger().getId(), "{}"),
                w("POST", "/api/v1/connectors", "{}"),
                w("PATCH", "/api/v1/connectors/" + conn1A.getId() + "/status?status=FAULTED", ""),
                w("POST", "/api/v1/tariffs", "{}"),
                w("POST", "/api/v1/sessions/start", "{}"), w("POST", "/api/v1/sessions/" + ses1A.getId() + "/stop", "{}"),
                w("POST", "/api/v1/sessions/" + ses1A.getId() + "/unlock", "{}"),
                w("POST", "/api/v1/meter-readings", "{}"),
                w("POST", "/api/v1/finance/" + fin1B.getId() + "/refund", "{\"refundAmount\":1,\"reason\":\"x\"}"),
                w("POST", "/api/v1/integration/outbox/dispatch", ""),
                w("POST", "/api/v1/fleets", "{}"), w("PUT", "/api/v1/fleets/" + fleet1.getId(), "{}"),
                w("POST", "/api/v1/fleets/" + fleet1.getId() + "/vehicles", "{}"),
                w("DELETE", "/api/v1/fleets/" + fleet1.getId() + "/vehicles/" + veh1.getId(), ""),
                w("POST", "/api/v1/fleets/" + fleet1.getId() + "/drivers", "{}"),
                w("POST", "/api/v1/vehicles", "{}"), w("PUT", "/api/v1/vehicles/" + veh1.getId(), "{}"),
                w("POST", "/api/v1/users", "{}"), w("PUT", "/api/v1/users/" + any, "{}"),
                w("PATCH", "/api/v1/users/" + any + "/status", "{\"enabled\":false}"),
                w("PUT", "/api/v1/users/" + any + "/access", "{}"),
                w("POST", "/api/v1/auth/register", "{}"),
                w("PUT", "/api/v1/roles/" + any + "/permissions", "{}"),
                w("POST", "/api/v1/organizations", "{}"),
                w("PUT", "/api/v1/notifications/preferences", "{}"));
    }

    private List<String> org2Markers() {
        return List.of(site2A.getId().toString(), conn2A.getId().toString(), conn2A.getCharger().getId().toString(),
                ses2A.getId().toString(), fleet2.getId().toString(), veh2.getId().toString(), "V-S2A", "V-CP-2A",
                "V-SES-2A", "V-INV-2A", "V-F2\"", "V-MH-2", "V-NOTE-2A");
    }

    private List<String> site1BMarkers() {
        return List.of(site1B.getId().toString(), conn1B.getId().toString(), conn1B.getCharger().getId().toString(),
                ses1B.getId().toString(), "V-S1B", "V-CP-1B", "V-SES-1B", "V-INV-1B", "V-NOTE-1B");
    }

    // ------------------------------------------------------------------ probing helpers

    private List<String> probeReads(String role, List<String[]> urls, List<String> markers) throws Exception {
        String token = token(role);
        List<String> leaks = new ArrayList<>();
        for (String[] url : urls) {
            MockHttpServletResponse res = call("GET", url[0], "", token);
            if (res.getStatus() >= 200 && res.getStatus() < 300) {
                String body = res.getContentAsString();
                for (String m : markers) {
                    if (body.contains(m)) {
                        leaks.add(role + " GET " + url[0] + " -> " + res.getStatus() + " contains " + m);
                        break;
                    }
                }
            }
        }
        return leaks;
    }

    private List<String> probeWrites(String role, List<String[]> writes) throws Exception {
        String token = token(role);
        List<String> leaks = new ArrayList<>();
        for (String[] wr : writes) {
            int status = call(wr[0], wr[1], wr[2], token).getStatus();
            if (status < 300) {
                leaks.add(role + " " + wr[0] + " " + wr[1] + " -> " + status);
            }
        }
        return leaks;
    }

    private MockHttpServletResponse call(String method, String url, String body, String token) throws Exception {
        MockHttpServletRequestBuilder req = request(HttpMethod.valueOf(method), url).header("Authorization", "Bearer " + token);
        if (body != null && !body.isEmpty()) {
            req = req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(req).andReturn().getResponse();
    }

    private int refreshStatus(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}")).andReturn().getResponse().getStatus();
    }

    /** A refresh token in the pre-Phase-2 format: no typ, no jti, 7-day lifetime. */
    private String legacyRefreshToken(User user) {
        return io.jsonwebtoken.Jwts.builder().subject(user.getId().toString())
                .issuedAt(new Date()).expiration(Date.from(Instant.now().plusSeconds(7 * 24 * 3600)))
                .signWith(io.jsonwebtoken.security.Keys.hmacShaKeyFor(io.jsonwebtoken.io.Decoders.BASE64.decode(jwtSecret)))
                .compact();
    }

    @org.springframework.beans.factory.annotation.Value("${app.jwt.secret}")
    private String jwtSecret;

    private String token(String role) throws Exception {
        if (tokens.containsKey(role)) {
            return tokens.get(role);
        }
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + users.get(role).getEmail() + "\",\"password\":\"password123\"}"))
                .andReturn().getResponse().getContentAsString();
        String t = objectMapper.readTree(body).get("data").get("accessToken").asText();
        tokens.put(role, t);
        return t;
    }

    // ------------------------------------------------------------------ fixtures

    private User user(String email, Role role, Organization org) {
        return userRepository.save(User.builder().email(email).passwordHash(passwordEncoder.encode("password123"))
                .fullName(email).organization(org).role(role).roles(new LinkedHashSet<>(List.of(role)))
                .enabled(true).status("ACTIVE").build());
    }

    private Site site(String code, Organization org) {
        return siteRepository.save(Site.builder().siteCode(code).name(code).address("A").city("Pune").state("MH")
                .postalCode("411001").latitude(new BigDecimal("18.5")).longitude(new BigDecimal("73.8"))
                .totalGridCapacityKw(new BigDecimal("200")).status(SiteStatus.ACTIVE).organization(org).build());
    }

    private Connector connector(Site site, String cmsId) {
        Station st = stationRepository.save(Station.builder().site(site).stationCode(site.getSiteCode() + "-ST").name(site.getName()).build());
        Charger ch = Charger.builder().station(st).cmsChargerId(cmsId).maxPowerOutputKw(new BigDecimal("60"))
                .powerType(PowerType.DC).connectivityStatus(ChargerStatus.ONLINE).build();
        Connector c = Connector.builder().charger(ch).connectorIndex(1).type(ConnectorType.CCS2)
                .maxPowerKw(new BigDecimal("60")).currentStatus(ConnectorStatus.AVAILABLE).build();
        ch.getConnectors().add(c);
        return chargerRepository.save(ch).getConnectors().get(0);
    }

    private Fleet fleet(String code, User manager, Organization org) {
        return fleetRepository.save(Fleet.builder().fleetCode(code).companyName(code).billingModel(BillingModel.POSTPAID_MONTHLY)
                .creditLimit(new BigDecimal("1000")).currentBalance(BigDecimal.ZERO).managerUser(manager)
                .organization(org).status(FleetStatus.ACTIVE).build());
    }

    private Vehicle vehicle(String plate, Fleet fleet) {
        Vehicle v = vehicleRepository.save(Vehicle.builder().licensePlate(plate).vin("VIN" + plate).make("Tata").model("Ace")
                .batteryCapacityKwh(new BigDecimal("30")).supportedConnectors("CCS2").status(VehicleStatus.ACTIVE).build());
        fleetVehicleRepository.save(FleetVehicle.builder().fleet(fleet).vehicle(v).isActive(true).build());
        return v;
    }

    private ChargingSession session(String code, Connector c, User driver, Vehicle v, Fleet f, SessionStatus status) {
        return sessionRepository.save(ChargingSession.builder().sessionCode(code).charger(c.getCharger()).connector(c)
                .cmsSessionReference("CMS-" + code).user(driver).vehicle(v).fleet(f).authMethod(AuthMethod.RFID)
                .status(status).startTime(Instant.now().minusSeconds(1800))
                .stopTime(status == SessionStatus.COMPLETED ? Instant.now().minusSeconds(60) : null)
                .totalEnergyKwh(new BigDecimal("5.000")).build());
    }

    private void reading(ChargingSession s, Connector c) {
        meterReadingRepository.save(MeterReading.builder().session(s).charger(c.getCharger()).connector(c)
                .recordedAt(Instant.now()).energyMeterKwh(new BigDecimal("100")).activePowerKw(new BigDecimal("20")).build());
    }

    private FinanceSync finance(ChargingSession s, String inv) {
        return financeSyncRepository.save(FinanceSync.builder().session(s).financeInvoiceRef(inv).financeTransactionRef("T" + inv)
                .syncStatus(BillingStatus.SYNCED).totalAmountBilled(new BigDecimal("100")).currency("INR")
                .idempotencyKey("I" + inv).build());
    }

    private void clean() {
        auditLogRepository.deleteAll();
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
        roleAssignmentRuleRepository.deleteAll();
        roleRepository.deleteAll();
        permissionRepository.deleteAll();
        organizationRepository.deleteAll();
    }
}
