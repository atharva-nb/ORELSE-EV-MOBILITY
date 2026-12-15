package com.orelse.evmobility;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.orelse.evmobility.modules.finance.dto.request.InvoicePaymentCallbackRequest;
import com.orelse.evmobility.modules.finance.entity.FinanceSync;
import com.orelse.evmobility.modules.finance.entity.enums.BillingStatus;
import com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository;
import com.orelse.evmobility.modules.finance.service.FinanceService;
import com.orelse.evmobility.modules.fleets.entity.Fleet;
import com.orelse.evmobility.modules.fleets.entity.FleetVehicle;
import com.orelse.evmobility.modules.fleets.entity.enums.BillingModel;
import com.orelse.evmobility.modules.fleets.entity.enums.FleetStatus;
import com.orelse.evmobility.modules.fleets.repository.FleetDriverRepository;
import com.orelse.evmobility.modules.fleets.repository.FleetRepository;
import com.orelse.evmobility.modules.fleets.repository.FleetVehicleRepository;
import com.orelse.evmobility.modules.meterreadings.repository.MeterReadingRepository;
import com.orelse.evmobility.modules.notifications.entity.Notification;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationCategory;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationSeverity;
import com.orelse.evmobility.modules.notifications.repository.NotificationPreferenceRepository;
import com.orelse.evmobility.modules.notifications.repository.NotificationRepository;
import com.orelse.evmobility.modules.notifications.repository.NotificationUserStateRepository;
import com.orelse.evmobility.modules.notifications.service.NotificationService;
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
import org.junit.jupiter.api.AfterEach;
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
class NotificationCenterTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private NotificationService notificationService;
    @Autowired private FinanceService financeService;

    @Autowired private NotificationUserStateRepository notificationUserStateRepository;
    @Autowired private NotificationPreferenceRepository notificationPreferenceRepository;
    @Autowired private NotificationRepository notificationRepository;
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
    private Site site1A;
    private Site site1B;
    private Site site2A;
    private Charger charger1A;
    private Charger charger1B;
    private Connector conn1A;
    private Connector conn1B;
    private Connector conn2A;
    private Fleet fleet1;
    private Fleet fleet2;
    private Vehicle veh1;
    private Vehicle veh2;

    @BeforeEach
    void setupFixtures() {
        cleanupAll();

        org1 = organizationRepository.save(Organization.builder().orgCode("N-ORG-1").name("Notification Org 1").build());
        org2 = organizationRepository.save(Organization.builder().orgCode("N-ORG-2").name("Notification Org 2").build());

        Map<String, Permission> perms = seedPermissions();

        Role roleSuperAdmin = createRole("SUPER_ADMIN", perms.values());
        Role roleOrgAdmin = createRole("ORGANIZATION_ADMIN", pick(perms,
                "DASHBOARD_VIEW", "SITE_VIEW", "CHARGER_VIEW", "CHARGER_UPDATE", "CHARGER_STATUS_UPDATE",
                "SESSION_VIEW", "SESSION_START", "SESSION_STOP", "FINANCE_VIEW",
                "NOTIFICATION_VIEW", "NOTIFICATION_PREFERENCE_MANAGE"));
        Role roleSiteMgr = createRole("SITE_MANAGER", pick(perms,
                "DASHBOARD_VIEW", "SITE_VIEW", "CHARGER_VIEW", "CHARGER_UPDATE", "CHARGER_STATUS_UPDATE",
                "SESSION_VIEW", "SESSION_START", "SESSION_STOP", "NOTIFICATION_VIEW"));
        Role roleFleetMgr = createRole("FLEET_MANAGER", pick(perms,
                "DASHBOARD_VIEW", "VEHICLE_VIEW", "FLEET_VIEW", "SESSION_VIEW", "SESSION_START", "SESSION_STOP",
                "NOTIFICATION_VIEW"));
        Role roleFinanceViewer = createRole("FINANCE_VIEWER", pick(perms,
                "DASHBOARD_VIEW", "FINANCE_VIEW", "NOTIFICATION_VIEW"));
        Role roleNoNotif = createRole("LIMITED_VIEWER", pick(perms, "DASHBOARD_VIEW"));

        createUser("n-super@orelse.com", "Super Admin", roleSuperAdmin, org1);
        createUser("n-orgadmin1@orelse.com", "Org Admin 1", roleOrgAdmin, org1);
        createUser("n-orgadmin2@orelse.com", "Org Admin 2", roleOrgAdmin, org2);
        User siteMgr1 = createUser("n-sitemgr1@orelse.com", "Site Mgr 1", roleSiteMgr, org1);
        User fleetMgr1 = createUser("n-fleetmgr1@orelse.com", "Fleet Mgr 1", roleFleetMgr, org1);
        createUser("n-finance1@orelse.com", "Finance Viewer 1", roleFinanceViewer, org1);
        createUser("n-limited@orelse.com", "Limited Viewer", roleNoNotif, org1);

        site1A = createSite("NSITE-1A", "Alpha Site A", org1);
        site1B = createSite("NSITE-1B", "Alpha Site B", org1);
        site2A = createSite("NSITE-2A", "Beta Site A", org2);

        userSiteAccessRepository.save(UserSiteAccess.builder().user(siteMgr1).site(site1A).build());

        conn1A = createChargerWithConnector(site1A, "NCP-1A");
        charger1A = conn1A.getCharger();
        conn1B = createChargerWithConnector(site1B, "NCP-1B");
        charger1B = conn1B.getCharger();
        conn2A = createChargerWithConnector(site2A, "NCP-2A");

        fleet1 = createFleet("NFLT-1", "Fleet Alpha", fleetMgr1, org1);
        fleet2 = createFleet("NFLT-2", "Fleet Beta", fleetMgr1, org1);
        userFleetAccessRepository.save(UserFleetAccess.builder().user(fleetMgr1).fleet(fleet1).build());

        veh1 = createVehicle("KA09EV1001", "NVIN1000000001", fleet1);
        veh2 = createVehicle("KA09EV1002", "NVIN1000000002", fleet2);
    }

    @AfterEach
    void cleanupAfter() {
        cleanupAll();
    }

    @Test
    void chargerFaultOfflineSessionCompletionAndFinanceFailureEmitNotifications() throws Exception {
        String adminToken = loginToken("n-orgadmin1@orelse.com");

        // 1. Trigger CHARGER_OFFLINE via PUT /chargers/{id}
        mockMvc.perform(put("/api/v1/chargers/" + charger1A.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"connectivityStatus\":\"OFFLINE\"}"))
                .andExpect(status().isOk());

        // 2. Trigger CHARGER_FAULT via PATCH /connectors/{id}/status?status=FAULTED
        CmsTestSupport.status(mockMvc, conn1A, "FAULTED");

        // Reset connector back to AVAILABLE and start/stop a session -> SESSION_COMPLETED
        CmsTestSupport.status(mockMvc, conn1A, "AVAILABLE");

        MvcResult startRes = mockMvc.perform(post("/api/v1/sessions/start")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"connectorId\":\"%s\",\"vehicleId\":\"%s\",\"fleetId\":\"%s\"}",
                                conn1A.getId(), veh1.getId(), fleet1.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        String sessionId = objectMapper.readTree(startRes.getResponse().getContentAsString())
                .get("data").get("id").asText();
        CmsTestSupport.confirmStart(mockMvc, conn1A, startRes.getResponse().getContentAsString());

        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/stop")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"USER_STOP\"}"))
                .andExpect(status().isOk());
        CmsTestSupport.stop(mockMvc, conn1A, CmsTestSupport.txId(startRes.getResponse().getContentAsString()), "112.500");

        // 3. Trigger INTEGRATION_FAILURE via Finance payment callback FAILED
        ChargingSession stoppedSession = sessionRepository.findById(UUID.fromString(sessionId)).orElseThrow();
        FinanceSync sync = financeSyncRepository.findBySessionId(stoppedSession.getId()).orElseThrow();
        sync.setFinanceInvoiceRef("INV-FAIL-001");
        financeSyncRepository.save(sync);

        financeService.processPaymentCallback(InvoicePaymentCallbackRequest.builder()
                .southboundInvoiceId("INV-FAIL-001")
                .paymentReferenceId("PAY-ERR-001")
                .status("FAILED")
                .build());

        // Verify all 4 categories exist in org admin's notification feed + unread count = 4
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(4));

        MvcResult listRes = mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(4))
                .andReturn();

        JsonNode content = objectMapper.readTree(listRes.getResponse().getContentAsString()).get("data").get("content");
        Set<String> categories = new HashSet<>();
        for (JsonNode item : content) {
            categories.add(item.get("category").asText());
        }
        assertThat(categories).containsExactlyInAnyOrder(
                "CHARGER_OFFLINE",
                "CHARGER_FAULT",
                "SESSION_COMPLETED",
                "INTEGRATION_FAILURE"
        );
    }

    @Test
    void notificationsRespectPermissionsSiteAssignmentsFleetAssignmentsAndOrgBoundaries() throws Exception {
        String superToken = loginToken("n-super@orelse.com");
        String org1AdminToken = loginToken("n-orgadmin1@orelse.com");
        String org2AdminToken = loginToken("n-orgadmin2@orelse.com");
        String siteMgr1Token = loginToken("n-sitemgr1@orelse.com");
        String fleetMgr1Token = loginToken("n-fleetmgr1@orelse.com");
        String financeToken = loginToken("n-finance1@orelse.com");
        String limitedToken = loginToken("n-limited@orelse.com");

        // Trigger notifications in Site 1A (assigned to siteMgr1), Site 1B (unassigned), and Site 2A (org2)
        CmsTestSupport.status(mockMvc, conn1A, "FAULTED");

        CmsTestSupport.status(mockMvc, conn1B, "FAULTED");

        CmsTestSupport.status(mockMvc, conn2A, "FAULTED");

        // Reset connectors to start/stop fleet1 and fleet2 sessions
        CmsTestSupport.status(mockMvc, conn1A, "AVAILABLE");

        // Fleet 1 session
        MvcResult s1 = mockMvc.perform(post("/api/v1/sessions/start")
                        .header("Authorization", "Bearer " + org1AdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"connectorId\":\"%s\",\"vehicleId\":\"%s\",\"fleetId\":\"%s\"}",
                                conn1A.getId(), veh1.getId(), fleet1.getId())))
                .andExpect(status().isCreated()).andReturn();
        String s1Id = objectMapper.readTree(s1.getResponse().getContentAsString()).get("data").get("id").asText();
        CmsTestSupport.confirmStart(mockMvc, conn1A, s1.getResponse().getContentAsString());
        mockMvc.perform(post("/api/v1/sessions/" + s1Id + "/stop")
                        .header("Authorization", "Bearer " + org1AdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        CmsTestSupport.stop(mockMvc, conn1A, CmsTestSupport.txId(s1.getResponse().getContentAsString()), "110.000");

        // Fleet 2 session
        MvcResult s2 = mockMvc.perform(post("/api/v1/sessions/start")
                        .header("Authorization", "Bearer " + org1AdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"connectorId\":\"%s\",\"vehicleId\":\"%s\",\"fleetId\":\"%s\"}",
                                conn1A.getId(), veh2.getId(), fleet2.getId())))
                .andExpect(status().isCreated()).andReturn();
        String s2Id = objectMapper.readTree(s2.getResponse().getContentAsString()).get("data").get("id").asText();
        CmsTestSupport.confirmStart(mockMvc, conn1A, s2.getResponse().getContentAsString());
        mockMvc.perform(post("/api/v1/sessions/" + s2Id + "/stop")
                        .header("Authorization", "Bearer " + org1AdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        CmsTestSupport.stop(mockMvc, conn1A, CmsTestSupport.txId(s2.getResponse().getContentAsString()), "110.000");

        // Emit one finance failure in org1
        notificationService.notifyIntegrationFailure(
                org1.getId(), null, null, null,
                "FINANCE_VIEW", "FINANCE_SYNC", "FIN-999",
                "Finance Reject Alert", "Rejected invoice batch"
        );

        // Site Manager 1 sees ONLY site1A notifications (1 charger fault + 2 sessions on site1A = 3), NEVER site1B/org2/finance
        MvcResult siteMgrFeed = mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + siteMgr1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andReturn();
        JsonNode siteMgrItems = objectMapper.readTree(siteMgrFeed.getResponse().getContentAsString()).get("data").get("content");
        for (JsonNode n : siteMgrItems) {
            assertThat(n.get("siteId").asText()).isEqualTo(site1A.getId().toString());
        }

        // Direct mark-read on site1B notification or org2 notification returns 403 for Site Manager 1
        UUID site1BNotifId = notificationRepository.findAll().stream()
                .filter(n -> site1B.getId().equals(n.getSiteId()))
                .findFirst().orElseThrow().getId();
        mockMvc.perform(patch("/api/v1/notifications/" + site1BNotifId + "/read")
                        .header("Authorization", "Bearer " + siteMgr1Token))
                .andExpect(status().isForbidden());

        // Fleet Manager 1 sees ONLY fleet1 session completion (1), NEVER fleet2 or site-only charger faults
        mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + fleetMgr1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].fleetId").value(fleet1.getId().toString()));

        UUID fleet2NotifId = notificationRepository.findAll().stream()
                .filter(n -> fleet2.getId().equals(n.getFleetId()))
                .findFirst().orElseThrow().getId();
        mockMvc.perform(patch("/api/v1/notifications/" + fleet2NotifId + "/read")
                        .header("Authorization", "Bearer " + fleetMgr1Token))
                .andExpect(status().isForbidden());

        // Finance Viewer 1 (no CHARGER_VIEW / SESSION_VIEW) sees ONLY FINANCE_VIEW integration failure (1)
        mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + financeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].category").value("INTEGRATION_FAILURE"));

        // Org2 Admin sees ONLY org2 alert (1) and cannot read org1 alert (403)
        mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + org2AdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].organizationId").value(org2.getId().toString()));

        mockMvc.perform(patch("/api/v1/notifications/" + fleet2NotifId + "/read")
                        .header("Authorization", "Bearer " + org2AdminToken))
                .andExpect(status().isForbidden());

        // User without NOTIFICATION_VIEW receives 403 on all notification endpoints & SSE
        mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + limitedToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/notifications/stream")
                        .header("Authorization", "Bearer " + limitedToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void readUnreadToggleMarkAllReadAndSseWorkPerUser() throws Exception {
        String org1AdminToken = loginToken("n-orgadmin1@orelse.com");
        String siteMgr1Token = loginToken("n-sitemgr1@orelse.com");

        // Emit 2 notifications on site1A
        mockMvc.perform(put("/api/v1/chargers/" + charger1A.getId())
                        .header("Authorization", "Bearer " + org1AdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"connectivityStatus\":\"OFFLINE\"}"))
                .andExpect(status().isOk());
        CmsTestSupport.status(mockMvc, conn1A, "FAULTED");

        MvcResult res = mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + org1AdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andReturn();

        String firstId = objectMapper.readTree(res.getResponse().getContentAsString())
                .get("data").get("content").get(0).get("id").asText();

        // Mark first read for orgAdmin1
        mockMvc.perform(patch("/api/v1/notifications/" + firstId + "/read")
                        .header("Authorization", "Bearer " + org1AdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true))
                .andExpect(jsonPath("$.data.readAt").isNotEmpty());

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + org1AdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1));

        // Site Manager 1 still has unreadCount = 2 independently
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + siteMgr1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(2));

        // Toggle back unread for orgAdmin1
        mockMvc.perform(patch("/api/v1/notifications/" + firstId + "/unread")
                        .header("Authorization", "Bearer " + org1AdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(false));

        // Mark all read for orgAdmin1
        mockMvc.perform(post("/api/v1/notifications/mark-all-read")
                        .header("Authorization", "Bearer " + org1AdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.markedCount").value(2));

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + org1AdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(0));

        // SSE stream subscription allowed for authorized user
        mockMvc.perform(get("/api/v1/notifications/stream")
                        .header("Authorization", "Bearer " + org1AdminToken))
                .andExpect(status().isOk());
    }

    @Test
    void adminPreferencesSuppressDisabledCategoriesAndDetectHeartbeatTimeout() throws Exception {
        String org1AdminToken = loginToken("n-orgadmin1@orelse.com");
        String siteMgr1Token = loginToken("n-sitemgr1@orelse.com");

        // Non-admin cannot modify notification preferences
        mockMvc.perform(put("/api/v1/notifications/preferences")
                        .header("Authorization", "Bearer " + siteMgr1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"CHARGER_FAULT\",\"enabled\":false,\"minSeverity\":\"CRITICAL\",\"offlineThresholdSeconds\":120}"))
                .andExpect(status().isForbidden());

        // Org1 Admin cannot update Org2 preferences (cross-org forbidden)
        mockMvc.perform(put("/api/v1/notifications/preferences")
                        .header("Authorization", "Bearer " + org1AdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"organizationId\":\"%s\",\"category\":\"CHARGER_FAULT\",\"enabled\":false,\"minSeverity\":\"CRITICAL\",\"offlineThresholdSeconds\":120}", org2.getId())))
                .andExpect(status().isForbidden());

        // Disable CHARGER_FAULT and configure offline threshold = 60s on Org1
        mockMvc.perform(put("/api/v1/notifications/preferences")
                        .header("Authorization", "Bearer " + org1AdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"CHARGER_FAULT\",\"enabled\":false,\"minSeverity\":\"CRITICAL\",\"offlineThresholdSeconds\":180}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));

        mockMvc.perform(put("/api/v1/notifications/preferences")
                        .header("Authorization", "Bearer " + org1AdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"CHARGER_OFFLINE\",\"enabled\":true,\"minSeverity\":\"WARNING\",\"offlineThresholdSeconds\":60}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.offlineThresholdSeconds").value(60));

        // Triggering CHARGER_FAULT now must NOT create a notification
        CmsTestSupport.status(mockMvc, conn1A, "FAULTED");

        mockMvc.perform(get("/api/v1/notifications")
                        .param("category", "CHARGER_FAULT")
                        .header("Authorization", "Bearer " + org1AdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));

        // Simulate timed-out heartbeat beyond 60s -> scanOfflineChargers transitions charger OFFLINE & notifies once
        charger1B.setConnectivityStatus(ChargerStatus.ONLINE);
        charger1B.setLastHeartbeatAt(Instant.now().minusSeconds(120));
        chargerRepository.save(charger1B);

        notificationService.scanOfflineChargers();
        notificationService.scanOfflineChargers();

        Charger refreshed = chargerRepository.findById(charger1B.getId()).orElseThrow();
        assertThat(refreshed.getConnectivityStatus()).isEqualTo(ChargerStatus.OFFLINE);

        mockMvc.perform(get("/api/v1/notifications")
                        .param("category", "CHARGER_OFFLINE")
                        .header("Authorization", "Bearer " + org1AdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        // Preference change must be audited
        assertThat(auditLogRepository.findAll())
                .anyMatch(a -> "NOTIFICATION_PREFERENCE_UPDATED".equals(a.getAction()));
    }

    private void cleanupAll() {
        notificationUserStateRepository.deleteAll();
        notificationPreferenceRepository.deleteAll();
        notificationRepository.deleteAll();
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
    }

    private String loginToken(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\":\"%s\",\"password\":\"password123\"}", email)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();
    }

    private Map<String, Permission> seedPermissions() {
        String[][] specs = {
                {"DASHBOARD_VIEW", "DASHBOARD"},
                {"SITE_VIEW", "SITES"}, {"SITE_UPDATE", "SITES"},
                {"CHARGER_VIEW", "CHARGERS"}, {"CHARGER_UPDATE", "CHARGERS"}, {"CHARGER_STATUS_UPDATE", "CHARGERS"},
                {"SESSION_VIEW", "SESSIONS"}, {"SESSION_START", "SESSIONS"}, {"SESSION_STOP", "SESSIONS"},
                {"VEHICLE_VIEW", "VEHICLES"}, {"FLEET_VIEW", "FLEETS"},
                {"FINANCE_VIEW", "FINANCE"},
                {"NOTIFICATION_VIEW", "NOTIFICATIONS"}, {"NOTIFICATION_PREFERENCE_MANAGE", "NOTIFICATIONS"}
        };
        Map<String, Permission> map = new LinkedHashMap<>();
        for (String[] s : specs) {
            map.put(s[0], permissionRepository.save(Permission.builder().name(s[0]).module(s[1]).description(s[0]).build()));
        }
        return map;
    }

    private Collection<Permission> pick(Map<String, Permission> map, String... names) {
        List<Permission> list = new ArrayList<>();
        for (String name : names) list.add(map.get(name));
        return list;
    }

    private Role createRole(String name, Collection<Permission> perms) {
        return roleRepository.save(Role.builder()
                .name(name).description(name).permissions(new LinkedHashSet<>(perms)).build());
    }

    private User createUser(String email, String fullName, Role role, Organization org) {
        return userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode("password123"))
                .fullName(fullName)
                .organization(org)
                .role(role)
                .roles(new LinkedHashSet<>(List.of(role)))
                .enabled(true)
                .status("ACTIVE")
                .build());
    }

    private Site createSite(String code, String name, Organization org) {
        return siteRepository.save(Site.builder()
                .siteCode(code).name(name).address("Tech Park").city("Bengaluru").state("Karnataka")
                .postalCode("560100").latitude(new BigDecimal("12.9716")).longitude(new BigDecimal("77.5946"))
                .totalGridCapacityKw(new BigDecimal("500.00")).status(SiteStatus.ACTIVE).organization(org).build());
    }

    private Connector createChargerWithConnector(Site site, String cmsId) {
        Station station = stationRepository.save(Station.builder()
                .site(site).stationCode(site.getSiteCode() + "-STN").name(site.getName() + " Station").build());
        Charger charger = Charger.builder()
                .station(station).cmsChargerId(cmsId).maxPowerOutputKw(new BigDecimal("120.00"))
                .powerType(PowerType.DC).connectivityStatus(ChargerStatus.ONLINE).build();
        Connector connector = Connector.builder()
                .charger(charger).connectorIndex(1).type(ConnectorType.CCS2)
                .maxPowerKw(new BigDecimal("60.00")).currentStatus(ConnectorStatus.AVAILABLE).build();
        charger.getConnectors().add(connector);
        return chargerRepository.save(charger).getConnectors().get(0);
    }

    private Fleet createFleet(String code, String company, User manager, Organization org) {
        return fleetRepository.save(Fleet.builder()
                .fleetCode(code).companyName(company).billingModel(BillingModel.POSTPAID_MONTHLY)
                .creditLimit(new BigDecimal("100000.00")).currentBalance(BigDecimal.ZERO)
                .managerUser(manager).organization(org).status(FleetStatus.ACTIVE).build());
    }

    private Vehicle createVehicle(String plate, String vin, Fleet fleet) {
        Vehicle v = vehicleRepository.save(Vehicle.builder()
                .licensePlate(plate).vin(vin).make("Tata Motors").model("Ace EV")
                .batteryCapacityKwh(new BigDecimal("30.00")).supportedConnectors("CCS2")
                .status(VehicleStatus.ACTIVE).build());
        fleetVehicleRepository.save(FleetVehicle.builder().fleet(fleet).vehicle(v).isActive(true).build());
        return v;
    }
}
