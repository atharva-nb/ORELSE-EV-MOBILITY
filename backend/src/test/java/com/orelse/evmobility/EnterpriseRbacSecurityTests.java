package com.orelse.evmobility;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orelse.evmobility.integration.outbox.repository.IntegrationOutboxRepository;
import com.orelse.evmobility.modules.audit.entity.AuditLog;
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
import com.orelse.evmobility.modules.finance.entity.FinanceSync;
import com.orelse.evmobility.modules.finance.entity.enums.BillingStatus;
import com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository;
import com.orelse.evmobility.modules.fleets.entity.Fleet;
import com.orelse.evmobility.modules.fleets.entity.FleetVehicle;
import com.orelse.evmobility.modules.fleets.entity.enums.BillingModel;
import com.orelse.evmobility.modules.fleets.entity.enums.FleetStatus;
import com.orelse.evmobility.modules.fleets.repository.FleetDriverRepository;
import com.orelse.evmobility.modules.fleets.repository.FleetRepository;
import com.orelse.evmobility.modules.fleets.repository.FleetVehicleRepository;
import com.orelse.evmobility.modules.meterreadings.repository.MeterReadingRepository;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.modules.sessions.entity.enums.AuthMethod;
import com.orelse.evmobility.modules.sessions.entity.enums.SessionStatus;
import com.orelse.evmobility.modules.sessions.entity.enums.StopReason;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.entity.Station;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.modules.sites.repository.StationRepository;
import com.orelse.evmobility.modules.vehicles.entity.Vehicle;
import com.orelse.evmobility.modules.vehicles.entity.enums.VehicleStatus;
import com.orelse.evmobility.modules.vehicles.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EnterpriseRbacSecurityTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;

    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private PermissionRepository permissionRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserSiteAccessRepository userSiteAccessRepository;
    @Autowired private UserFleetAccessRepository userFleetAccessRepository;
    @Autowired private SiteRepository siteRepository;
    @Autowired private StationRepository stationRepository;
    @Autowired private ChargerRepository chargerRepository;
    @Autowired private ConnectorRepository connectorRepository;
    @Autowired private FleetRepository fleetRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private FleetVehicleRepository fleetVehicleRepository;
    @Autowired private FleetDriverRepository fleetDriverRepository;
    @Autowired private ChargingSessionRepository sessionRepository;
    @Autowired private MeterReadingRepository meterReadingRepository;
    @Autowired private FinanceSyncRepository financeSyncRepository;
    @Autowired private IntegrationOutboxRepository outboxRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private Organization org1;
    private Organization org2;
    private Role roleSuperAdmin;
    private Role roleOrgAdmin;
    private Role roleSiteMgr;
    private Role roleEvOperator;
    private Role roleFleetMgr;
    private Role roleFinanceViewer;
    private Role roleAuditor;

    private User superAdmin;
    private User orgAdmin1;
    private User siteMgr1;
    private User operator1;
    private User fleetMgr1;
    private User financeViewer1;
    private User auditor1;
    private User disabledUser;

    private Site site1A;
    private Site site1B;
    private Site site2A;
    private Connector conn1A;
    private Fleet fleet1;
    private Fleet fleet2;
    private Vehicle veh1;
    private Vehicle veh2;
    private FinanceSync finSync1A;
    private FinanceSync finSync2A;

    @BeforeEach
    void setupRbacFixtures() {
        auditLogRepository.deleteAll();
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
        roleRepository.deleteAll();
        permissionRepository.deleteAll();
        organizationRepository.deleteAll();

        org1 = organizationRepository.save(Organization.builder().orgCode("ORG-ALPHA").name("ORELSE Alpha HQ").build());
        org2 = organizationRepository.save(Organization.builder().orgCode("ORG-BETA").name("Beta Partner Org").build());

        Map<String, Permission> perms = seedPermissions();

        roleSuperAdmin = createRole("SUPER_ADMIN", perms.values());
        List<Permission> orgAdminPerms = perms.values().stream()
                .filter(p -> !"ROLE_MANAGE".equals(p.getName())).toList();
        roleOrgAdmin = createRole("ORGANIZATION_ADMIN", orgAdminPerms);
        roleSiteMgr = createRole("SITE_MANAGER", pick(perms,
                "DASHBOARD_VIEW", "SITE_VIEW", "SITE_UPDATE",
                "CHARGER_VIEW", "CHARGER_CREATE", "CHARGER_UPDATE", "CHARGER_STATUS_UPDATE", "TARIFF_VIEW",
                "SESSION_VIEW", "SESSION_START", "SESSION_STOP", "SESSION_UNLOCK",
                "ENERGY_VIEW", "METER_READING_INGEST", "REPORT_VIEW", "REPORT_EXPORT"));
        roleEvOperator = createRole("EV_OPERATOR", pick(perms,
                "DASHBOARD_VIEW", "SITE_VIEW", "CHARGER_VIEW", "CHARGER_STATUS_UPDATE", "TARIFF_VIEW",
                "SESSION_VIEW", "SESSION_START", "SESSION_STOP", "SESSION_UNLOCK",
                "ENERGY_VIEW", "METER_READING_INGEST", "REPORT_VIEW"));
        roleFleetMgr = createRole("FLEET_MANAGER", pick(perms,
                "DASHBOARD_VIEW", "SITE_VIEW", "CHARGER_VIEW", "TARIFF_VIEW",
                "SESSION_VIEW", "SESSION_START", "SESSION_STOP",
                "VEHICLE_VIEW", "VEHICLE_CREATE", "VEHICLE_UPDATE",
                "FLEET_VIEW", "FLEET_UPDATE", "FLEET_ASSIGN",
                "ENERGY_VIEW", "REPORT_VIEW", "REPORT_EXPORT"));
        roleFinanceViewer = createRole("FINANCE_VIEWER", pick(perms,
                "DASHBOARD_VIEW", "FINANCE_VIEW", "REPORT_VIEW", "REPORT_EXPORT"));
        roleAuditor = createRole("AUDITOR", pick(perms,
                "DASHBOARD_VIEW", "SITE_VIEW", "CHARGER_VIEW", "TARIFF_VIEW",
                "SESSION_VIEW", "VEHICLE_VIEW", "FLEET_VIEW", "ENERGY_VIEW",
                "FINANCE_VIEW", "REPORT_VIEW", "REPORT_EXPORT",
                "USER_VIEW", "ROLE_VIEW", "AUDIT_LOG_VIEW"));

        superAdmin = createUser("superadmin@orelse.com", "Super Admin", roleSuperAdmin, org1, true);
        orgAdmin1 = createUser("orgadmin1@orelse.com", "Org Admin 1", roleOrgAdmin, org1, true);
        siteMgr1 = createUser("sitemgr1@orelse.com", "Site Manager 1", roleSiteMgr, org1, true);
        operator1 = createUser("operator1@orelse.com", "EV Operator 1", roleEvOperator, org1, true);
        fleetMgr1 = createUser("fleetmgr1@orelse.com", "Fleet Manager 1", roleFleetMgr, org1, true);
        financeViewer1 = createUser("finance1@orelse.com", "Finance Viewer 1", roleFinanceViewer, org1, true);
        auditor1 = createUser("auditor1@orelse.com", "Auditor 1", roleAuditor, org1, true);
        disabledUser = createUser("disabled@orelse.com", "Disabled User", roleEvOperator, org1, false);

        site1A = createSite("SITE-A1", "Alpha Hub One", org1);
        site1B = createSite("SITE-A2", "Alpha Hub Two", org1);
        site2A = createSite("SITE-B1", "Beta Hub One", org2);

        userSiteAccessRepository.save(UserSiteAccess.builder().user(siteMgr1).site(site1A).build());
        // Phase 2: EV_OPERATOR is strictly site-scoped (no org-wide fallback), so the operator
        // fixture needs an explicit site assignment to keep operating site1A.
        userSiteAccessRepository.save(UserSiteAccess.builder().user(operator1).site(site1A).build());

        conn1A = createChargerWithConnector(site1A, "CP-A1");
        createChargerWithConnector(site1B, "CP-A2");
        Connector conn2A = createChargerWithConnector(site2A, "CP-B1");

        fleet1 = createFleet("FLT-A1", "Alpha Logistics One", fleetMgr1, org1);
        fleet2 = createFleet("FLT-A2", "Alpha Logistics Two", orgAdmin1, org1);
        Fleet fleetOrg2 = createFleet("FLT-B1", "Beta Logistics", orgAdmin1, org2);

        userFleetAccessRepository.save(UserFleetAccess.builder().user(fleetMgr1).fleet(fleet1).build());

        veh1 = createVehicle("KA01EV0001", "VIN0000000001", fleet1);
        veh2 = createVehicle("KA01EV0002", "VIN0000000002", fleet2);
        createVehicle("MH01EV0003", "VIN0000000003", fleetOrg2);

        finSync1A = createCompletedSessionWithFinance("SES-A1", conn1A, veh1, fleet1, "INV-A1", new BigDecimal("500.00"));
        createCompletedSessionWithFinance("SES-A2", conn1A, veh2, fleet2, "INV-A2", new BigDecimal("300.00"));
        finSync2A = createCompletedSessionWithFinance("SES-B1", conn2A, null, fleetOrg2, "INV-B1", new BigDecimal("800.00"));
    }

    @Test
    void superAdminCanAccessAuthorizedSystemFunctions() throws Exception {
        String token = login("superadmin@orelse.com", "password123").get("accessToken").asText();

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles[0]").value("SUPER_ADMIN"))
                .andExpect(jsonPath("$.data.permissions").isArray());

        mockMvc.perform(get("/api/v1/organizations").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(get("/api/v1/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(8));

        mockMvc.perform(get("/api/v1/roles").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(7));

        mockMvc.perform(get("/api/v1/finance/" + finSync2A.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/audit-logs").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isArray());
    }

    @Test
    void siteManagerCannotAccessOrModifyUnassignedSites() throws Exception {
        String token = login("sitemgr1@orelse.com", "password123").get("accessToken").asText();

        // Only assigned site1A is returned
        mockMvc.perform(get("/api/v1/sites").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(site1A.getId().toString()));

        // Assigned site access succeeds
        mockMvc.perform(get("/api/v1/sites/" + site1A.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Unassigned site access is rejected (403 Forbidden)
        mockMvc.perform(get("/api/v1/sites/" + site1B.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/sites/" + site1B.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hijacked Name\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/chargers/site/" + site1B.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/energy/site/" + site1B.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        String chargerPayload = String.format(
                "{\"siteId\":\"%s\",\"cmsChargerId\":\"CP-FORGED-99\",\"maxPowerOutputKw\":120,\"powerType\":\"DC\"}",
                site1B.getId());
        mockMvc.perform(post("/api/v1/chargers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(chargerPayload))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/reports/energy")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"siteId\":\"" + site1B.getId() + "\"}"))
                .andExpect(status().isForbidden());

        // No User Management permission
        mockMvc.perform(get("/api/v1/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void fleetManagerCannotAccessOtherFleetsOrVehicles() throws Exception {
        String token = login("fleetmgr1@orelse.com", "password123").get("accessToken").asText();

        // Only assigned fleet1 and veh1 returned
        mockMvc.perform(get("/api/v1/fleets").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(fleet1.getId().toString()));

        mockMvc.perform(get("/api/v1/vehicles").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(veh1.getId().toString()));

        // Direct ID calls to other fleet & vehicles fail with 403 Forbidden
        mockMvc.perform(get("/api/v1/fleets/" + fleet2.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/vehicles/" + veh2.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/vehicles/" + veh2.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"make\":\"Hacked\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/vehicles/fleet/" + fleet2.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/vehicles?fleetId=" + fleet2.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        String vehiclePayload = String.format(
                "{\"fleetId\":\"%s\",\"licensePlate\":\"KA99EV9999\",\"vin\":\"VIN9999999\",\"make\":\"Tata\",\"model\":\"Ace\",\"batteryCapacityKwh\":25.0,\"supportedConnectors\":\"CCS2\"}",
                fleet2.getId());
        mockMvc.perform(post("/api/v1/vehicles")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(vehiclePayload))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/reports/fleets")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fleetId\":\"" + fleet2.getId() + "\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void financeViewerCanViewOwnOrgFinanceButCannotModify() throws Exception {
        String token = login("finance1@orelse.com", "password123").get("accessToken").asText();

        // Can read org1 billing records (2 records, excludes org2)
        mockMvc.perform(get("/api/v1/finance").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        mockMvc.perform(post("/api/v1/reports/financial")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        // Cannot inspect org2 billing record
        mockMvc.perform(get("/api/v1/finance/" + finSync2A.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        // Cannot trigger refund or dispatch outbox
        mockMvc.perform(post("/api/v1/finance/" + finSync1A.getId() + "/refund")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refundAmount\":100.00,\"reason\":\"Test\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/integration/outbox/dispatch")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        // Cannot create sites or modify operations
        mockMvc.perform(post("/api/v1/sites")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"siteCode\":\"X\",\"name\":\"X\",\"address\":\"X\",\"city\":\"X\",\"state\":\"X\",\"postalCode\":\"1\",\"latitude\":10.0,\"longitude\":77.0,\"totalGridCapacityKw\":100}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void auditorCanViewAuditLogsButCannotModifyOperationalRecords() throws Exception {
        String token = login("auditor1@orelse.com", "password123").get("accessToken").asText();

        mockMvc.perform(get("/api/v1/audit-logs").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/sites").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Every operational/IAM mutation is rejected with 403
        mockMvc.perform(put("/api/v1/sites/" + site1A.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Updated\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/sessions/start")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"connectorId\":\"" + conn1A.getId() + "\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"x@orelse.com\",\"password\":\"password123\",\"fullName\":\"X\",\"roles\":[\"AUDITOR\"]}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/roles/" + roleAuditor.getId() + "/permissions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"permissionNames\":[\"SITE_DELETE\"]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void disabledUsersCannotAuthenticateOrUseExistingTokens() throws Exception {
        // 1. Disabled user cannot login
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"disabled@orelse.com\",\"password\":\"password123\"}"))
                .andExpect(status().isForbidden());

        // 2. Active operator logs in, gets token, then gets deactivated
        JsonNode opTokens = login("operator1@orelse.com", "password123");
        String opAccess = opTokens.get("accessToken").asText();
        String opRefresh = opTokens.get("refreshToken").asText();

        mockMvc.perform(get("/api/v1/dashboard/summary").header("Authorization", "Bearer " + opAccess))
                .andExpect(status().isOk());

        String adminToken = login("superadmin@orelse.com", "password123").get("accessToken").asText();
        mockMvc.perform(patch("/api/v1/users/" + operator1.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));

        // 3. Previously issued access token is immediately rejected
        mockMvc.perform(get("/api/v1/dashboard/summary").header("Authorization", "Bearer " + opAccess))
                .andExpect(status().isUnauthorized());

        // 4. Refresh token is also rejected
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + opRefresh + "\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void organizationAdminCannotBypassOrgScopeOrEscalatePrivileges() throws Exception {
        String token = login("orgadmin1@orelse.com", "password123").get("accessToken").asText();

        // Cross-org query rejected with 403
        mockMvc.perform(get("/api/v1/users?organizationId=" + org2.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        // Cross-org site access rejected
        mockMvc.perform(get("/api/v1/sites/" + site2A.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        // Cannot forge foreign organizationId on site create
        String sitePayload = String.format(
                "{\"siteCode\":\"SITE-FORGE\",\"name\":\"Forged\",\"address\":\"Addr\",\"city\":\"City\",\"state\":\"ST\",\"postalCode\":\"123\",\"latitude\":12.0,\"longitude\":77.0,\"totalGridCapacityKw\":500,\"organizationId\":\"%s\"}",
                org2.getId());
        mockMvc.perform(post("/api/v1/sites")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sitePayload))
                .andExpect(status().isForbidden());

        // Cannot escalate to SUPER_ADMIN
        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"escalate@orelse.com\",\"password\":\"password123\",\"fullName\":\"Esc\",\"roles\":[\"SUPER_ADMIN\"]}"))
                .andExpect(status().isForbidden());

        // Cannot update roles matrix without ROLE_MANAGE
        mockMvc.perform(put("/api/v1/roles/" + roleEvOperator.getId() + "/permissions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"permissionNames\":[\"DASHBOARD_VIEW\"]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthorizedStatusCodesAuditLogsAndOperatorRegressionWorkCleanly() throws Exception {
        // Missing token -> 401
        mockMvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/sites")).andExpect(status().isUnauthorized());

        // Invalid token -> 401
        mockMvc.perform(get("/api/v1/users").header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());

        // Authorized operator starts & stops charging session
        String opToken = login("operator1@orelse.com", "password123").get("accessToken").asText();
        CmsTestSupport.status(mockMvc, conn1A, "AVAILABLE"); // live status comes only from the CMS
        MvcResult startRes = mockMvc.perform(post("/api/v1/sessions/start")
                        .header("Authorization", "Bearer " + opToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"connectorId\":\"" + conn1A.getId() + "\",\"vehicleId\":\"" + veh1.getId() + "\",\"fleetId\":\"" + fleet1.getId() + "\"}"))
                .andExpect(status().isCreated())
                // V3: a command acceptance is not charging; IN_PROGRESS needs the CMS start event
                .andExpect(jsonPath("$.data.status").value("START_PENDING"))
                .andReturn();
        CmsTestSupport.confirmStart(mockMvc, conn1A, startRes.getResponse().getContentAsString());

        String sessionId = objectMapper.readTree(startRes.getResponse().getContentAsString())
                .get("data").get("id").asText();

        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/stop")
                        .header("Authorization", "Bearer " + opToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("STOP_PENDING"));
        CmsTestSupport.stop(mockMvc, conn1A, CmsTestSupport.txId(startRes.getResponse().getContentAsString()), "125.000");
        org.assertj.core.api.Assertions.assertThat(sessionRepository.findById(java.util.UUID.fromString(sessionId)).orElseThrow().getStatus().name())
                .isEqualTo("COMPLETED");

        // Denied call by operator triggers audit log
        mockMvc.perform(get("/api/v1/users").header("Authorization", "Bearer " + opToken))
                .andExpect(status().isForbidden());

        List<AuditLog> logs = auditLogRepository.findAll();
        assertThat(logs).anyMatch(l -> "LOGIN_SUCCESS".equals(l.getAction()));
        assertThat(logs).anyMatch(l -> "SESSION_START_REQUESTED".equals(l.getAction()));
        assertThat(logs).anyMatch(l -> "SESSION_STOP_CONFIRMED".equals(l.getAction()));
        assertThat(logs).anyMatch(l -> "AUTHORIZATION_DENIED".equals(l.getAction()));
        assertThat(logs).noneMatch(l -> l.getDetails() != null && l.getDetails().contains("password123"));
    }

    private JsonNode login(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\":\"%s\",\"password\":\"%s\"}", email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }

    private Map<String, Permission> seedPermissions() {
        String[][] specs = {
                {"DASHBOARD_VIEW", "DASHBOARD"},
                {"SITE_VIEW", "SITES"}, {"SITE_CREATE", "SITES"}, {"SITE_UPDATE", "SITES"}, {"SITE_DELETE", "SITES"},
                {"CHARGER_VIEW", "CHARGERS"}, {"CHARGER_CREATE", "CHARGERS"}, {"CHARGER_UPDATE", "CHARGERS"},
                {"CHARGER_STATUS_UPDATE", "CHARGERS"}, {"TARIFF_VIEW", "CHARGERS"}, {"TARIFF_MANAGE", "CHARGERS"},
                {"SESSION_VIEW", "SESSIONS"}, {"SESSION_START", "SESSIONS"}, {"SESSION_STOP", "SESSIONS"}, {"SESSION_UNLOCK", "SESSIONS"},
                {"VEHICLE_VIEW", "VEHICLES"}, {"VEHICLE_CREATE", "VEHICLES"}, {"VEHICLE_UPDATE", "VEHICLES"},
                {"FLEET_VIEW", "FLEETS"}, {"FLEET_CREATE", "FLEETS"}, {"FLEET_UPDATE", "FLEETS"}, {"FLEET_ASSIGN", "FLEETS"},
                {"ENERGY_VIEW", "ENERGY_REPORTS"}, {"METER_READING_INGEST", "ENERGY_REPORTS"}, {"REPORT_VIEW", "ENERGY_REPORTS"}, {"REPORT_EXPORT", "ENERGY_REPORTS"},
                {"FINANCE_VIEW", "FINANCE"}, {"FINANCE_SYNC_TRIGGER", "FINANCE"}, {"FINANCE_REFUND", "FINANCE"},
                {"USER_VIEW", "USERS"}, {"USER_CREATE", "USERS"}, {"USER_UPDATE", "USERS"}, {"USER_STATUS_UPDATE", "USERS"}, {"USER_ACCESS_ASSIGN", "USERS"},
                {"ROLE_VIEW", "ROLES"}, {"ROLE_MANAGE", "ROLES"},
                {"AUDIT_LOG_VIEW", "AUDIT_LOGS"}
        };
        Map<String, Permission> map = new LinkedHashMap<>();
        for (String[] s : specs) {
            Permission p = permissionRepository.save(Permission.builder().name(s[0]).module(s[1]).description(s[0]).build());
            map.put(s[0], p);
        }
        return map;
    }

    private Collection<Permission> pick(Map<String, Permission> map, String... names) {
        List<Permission> list = new ArrayList<>();
        for (String name : names) {
            list.add(map.get(name));
        }
        return list;
    }

    private Role createRole(String name, Collection<Permission> perms) {
        return roleRepository.save(Role.builder()
                .name(name)
                .description(name)
                .permissions(new LinkedHashSet<>(perms))
                .build());
    }

    private User createUser(String email, String fullName, Role role, Organization org, boolean enabled) {
        return userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode("password123"))
                .fullName(fullName)
                .organization(org)
                .role(role)
                .roles(new LinkedHashSet<>(List.of(role)))
                .enabled(enabled)
                .status(enabled ? "ACTIVE" : "INACTIVE")
                .build());
    }

    private Site createSite(String code, String name, Organization org) {
        return siteRepository.save(Site.builder()
                .siteCode(code)
                .name(name)
                .address("Tech Park")
                .city("Bengaluru")
                .state("Karnataka")
                .postalCode("560100")
                .latitude(new BigDecimal("12.9716"))
                .longitude(new BigDecimal("77.5946"))
                .totalGridCapacityKw(new BigDecimal("500.00"))
                .status(SiteStatus.ACTIVE)
                .organization(org)
                .build());
    }

    private Connector createChargerWithConnector(Site site, String cmsId) {
        Station station = stationRepository.save(Station.builder()
                .site(site)
                .stationCode(site.getSiteCode() + "-STN")
                .name(site.getName() + " Station")
                .build());
        Charger charger = Charger.builder()
                .station(station)
                .cmsChargerId(cmsId)
                .maxPowerOutputKw(new BigDecimal("120.00"))
                .powerType(PowerType.DC)
                .connectivityStatus(ChargerStatus.ONLINE)
                .build();
        Connector connector = Connector.builder()
                .charger(charger)
                .connectorIndex(1)
                .type(ConnectorType.CCS2)
                .maxPowerKw(new BigDecimal("60.00"))
                .currentStatus(ConnectorStatus.AVAILABLE)
                .build();
        charger.getConnectors().add(connector);
        Charger saved = chargerRepository.save(charger);
        return saved.getConnectors().get(0);
    }

    private Fleet createFleet(String code, String company, User manager, Organization org) {
        return fleetRepository.save(Fleet.builder()
                .fleetCode(code)
                .companyName(company)
                .billingModel(BillingModel.POSTPAID_MONTHLY)
                .creditLimit(new BigDecimal("100000.00"))
                .currentBalance(BigDecimal.ZERO)
                .managerUser(manager)
                .organization(org)
                .status(FleetStatus.ACTIVE)
                .build());
    }

    private Vehicle createVehicle(String plate, String vin, Fleet fleet) {
        Vehicle v = vehicleRepository.save(Vehicle.builder()
                .licensePlate(plate)
                .vin(vin)
                .make("Tata Motors")
                .model("Ace EV")
                .batteryCapacityKwh(new BigDecimal("30.00"))
                .supportedConnectors("CCS2")
                .status(VehicleStatus.ACTIVE)
                .build());
        fleetVehicleRepository.save(FleetVehicle.builder()
                .fleet(fleet)
                .vehicle(v)
                .isActive(true)
                .build());
        return v;
    }

    private FinanceSync createCompletedSessionWithFinance(String code, Connector connector, Vehicle vehicle, Fleet fleet, String invRef, BigDecimal amount) {
        ChargingSession s = sessionRepository.save(ChargingSession.builder()
                .sessionCode(code)
                .charger(connector.getCharger())
                .connector(connector)
                .cmsSessionReference("CMS-" + code)
                .user(operator1)
                .vehicle(vehicle)
                .fleet(fleet)
                .authMethod(AuthMethod.RFID)
                .status(SessionStatus.COMPLETED)
                .startTime(Instant.now().minusSeconds(3600))
                .stopTime(Instant.now().minusSeconds(600))
                .totalEnergyKwh(new BigDecimal("25.000"))
                .peakPowerKw(new BigDecimal("50.00"))
                .stopReason(StopReason.VEHICLE_FULL)
                .build());
        return financeSyncRepository.save(FinanceSync.builder()
                .session(s)
                .financeInvoiceRef(invRef)
                .financeTransactionRef("TXN-" + invRef)
                .syncStatus(BillingStatus.SYNCED)
                .totalAmountBilled(amount)
                .currency("INR")
                .idempotencyKey("IDEMP-" + code)
                .build());
    }
}
