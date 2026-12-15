package com.orelse.evmobility;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orelse.evmobility.integration.cms.client.CmsClient;
import com.orelse.evmobility.integration.cms.dto.CmsCommandResult;
import com.orelse.evmobility.integration.outbox.repository.IntegrationOutboxRepository;
import com.orelse.evmobility.modules.auth.entity.*;
import com.orelse.evmobility.modules.auth.repository.*;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.entity.TariffReference;
import com.orelse.evmobility.modules.chargers.entity.enums.*;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.chargers.repository.ConnectorRepository;
import com.orelse.evmobility.modules.chargers.repository.TariffReferenceRepository;
import com.orelse.evmobility.modules.charging.service.SessionLifecycleService;
import com.orelse.evmobility.modules.drivers.repository.DriverAuthTokenRepository;
import com.orelse.evmobility.modules.finance.entity.FinanceSync;
import com.orelse.evmobility.modules.finance.entity.enums.BillingStatus;
import com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository;
import com.orelse.evmobility.modules.finance.service.FinanceOutboxRelay;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.modules.sessions.entity.enums.SessionStatus;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import com.orelse.evmobility.modules.sessions.repository.SessionStatusHistoryRepository;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.entity.Station;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.modules.sites.repository.StationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phases 5-7: CMS webhook security, CMS-confirmed charging lifecycle, Finance ownership of amounts,
 * B2C driver isolation and discovery, operator dashboard scoping. Runs against the SIMULATED/MOCK adapters.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ChargingPlatformTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private PermissionRepository permissionRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserSiteAccessRepository userSiteAccessRepository;
    @Autowired private SiteRepository siteRepository;
    @Autowired private StationRepository stationRepository;
    @Autowired private ChargerRepository chargerRepository;
    @Autowired private ConnectorRepository connectorRepository;
    @Autowired private TariffReferenceRepository tariffRepository;
    @Autowired private ChargingSessionRepository sessionRepository;
    @Autowired private SessionStatusHistoryRepository historyRepository;
    @Autowired private FinanceSyncRepository financeSyncRepository;
    @Autowired private IntegrationOutboxRepository outboxRepository;
    @Autowired private DriverAuthTokenRepository driverTokenRepository;
    @Autowired private SessionLifecycleService lifecycle;
    @Autowired private FinanceOutboxRelay relay;
    @SpyBean private CmsClient cmsClient;

    private final Map<String, User> users = new HashMap<>();
    private final Map<String, String> tokens = new HashMap<>();
    private Organization org1, org2;
    private Site site1, site1b, site2, privateSite;
    private Connector conn1, conn1b, conn2, connNoTariff, connPrivate;

    @BeforeEach
    void setup() {
        wipe();
        org1 = organizationRepository.save(Organization.builder().orgCode("C-ORG-1").name("Org 1").build());
        org2 = organizationRepository.save(Organization.builder().orgCode("C-ORG-2").name("Org 2").build());
        Map<String, Permission> perms = new HashMap<>();
        for (String p : Phase2VerificationTests.ALL_PERMISSIONS) {
            perms.put(p, permissionRepository.save(Permission.builder().name(p).module("X").description(p).build()));
        }
        Map<String, Role> roles = new HashMap<>();
        Phase2VerificationTests.MATRIX.forEach((name, list) -> roles.put(name, roleRepository.save(Role.builder().name(name)
                .description(name).permissions(new LinkedHashSet<>(list.stream().map(perms::get).toList())).build())));
        user("SUPER", org1, roles.get("SUPER_ADMIN"));
        user("OA1", org1, roles.get("ORGANIZATION_ADMIN"));
        user("OA2", org2, roles.get("ORGANIZATION_ADMIN"));
        user("OP1", org1, roles.get("EV_OPERATOR"));
        user("FV1", org1, roles.get("FINANCE_VIEWER"));
        user("DRV_A", null, roles.get("DRIVER"));
        user("DRV_B", null, roles.get("DRIVER"));

        TariffReference tariff = tariffRepository.save(TariffReference.builder().tariffCode("C-DC-18").name("DC 18")
                .currency("INR").energyRatePerKwh(new BigDecimal("18.00")).isActive(true).build());
        site1 = site("C-S1", "Andheri Hub", org1, "19.1197", "72.8468", true);
        site1b = site("C-S1B", "Powai Hub", org1, "19.1176", "72.9060", true);
        site2 = site("C-S2", "Pune Hub", org2, "18.5204", "73.8567", true);
        privateSite = site("C-SP", "Depot (private)", org1, "19.1200", "72.8470", false);
        conn1 = connector(site1, "C-CP1", ConnectorType.CCS2, tariff);
        connNoTariff = connector(site1, "C-CP1N", ConnectorType.TYPE_2, null);
        conn1b = connector(site1b, "C-CP1B", ConnectorType.CCS2, tariff);
        conn2 = connector(site2, "C-CP2", ConnectorType.CCS2, tariff);
        connPrivate = connector(privateSite, "C-CPP", ConnectorType.CCS2, tariff);
        userSiteAccessRepository.save(UserSiteAccess.builder().user(users.get("OP1")).site(site1).build());
    }

    @AfterEach
    void reset() {
        Mockito.reset(cmsClient);
    }

    // ------------------------------------------------------------------ webhook security

    @Test
    void cmsWebhooksRequireValidFreshSignatureAndAreProcessedOnce() throws Exception {
        String json = "{\"cmsChargerId\":\"C-CP1\",\"connectorIndex\":1,\"status\":\"FAULTED\",\"timestamp\":\"" + Instant.now() + "\"}";
        mockMvc.perform(post("/api/v1/integration/cms/status-notification").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isForbidden());
        long ts = Instant.now().getEpochSecond();
        mockMvc.perform(post("/api/v1/integration/cms/status-notification").contentType(MediaType.APPLICATION_JSON).content(json)
                        .header("X-Webhook-Timestamp", String.valueOf(ts)).header("X-Webhook-Signature", "sha256=deadbeef"))
                .andExpect(status().isForbidden());
        long old = Instant.now().minusSeconds(3600).getEpochSecond();
        mockMvc.perform(post("/api/v1/integration/cms/status-notification").contentType(MediaType.APPLICATION_JSON).content(json)
                        .header("X-Webhook-Timestamp", String.valueOf(old))
                        .header("X-Webhook-Signature", "sha256=" + com.orelse.evmobility.integration.common.service.WebhookVerifier.sign(CmsTestSupport.CMS_SECRET, old + "." + json)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/integration/cms/status-notification").contentType(MediaType.APPLICATION_JSON).content(json)
                        .header("X-Webhook-Timestamp", String.valueOf(ts))
                        .header("X-Webhook-Signature", "sha256=" + com.orelse.evmobility.integration.common.service.WebhookVerifier.sign("wrong-secret", ts + "." + json)))
                .andExpect(status().isForbidden());
        assertThat(connectorRepository.findById(conn1.getId()).orElseThrow().getCurrentStatus()).isEqualTo(ConnectorStatus.AVAILABLE);

        CmsTestSupport.signed(mockMvc, "/api/v1/integration/cms/status-notification", CmsTestSupport.CMS_SECRET, json, "EV-1")
                .andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Event processed"));
        CmsTestSupport.signed(mockMvc, "/api/v1/integration/cms/status-notification", CmsTestSupport.CMS_SECRET, json, "EV-1")
                .andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Duplicate event ignored"));
        assertThat(connectorRepository.findById(conn1.getId()).orElseThrow().getCurrentStatus()).isEqualTo(ConnectorStatus.FAULTED);

        // An older status event never overwrites a newer one (out-of-order delivery).
        CmsTestSupport.status(mockMvc, "C-CP1", 1, "AVAILABLE", Instant.now().minusSeconds(60));
        assertThat(connectorRepository.findById(conn1.getId()).orElseThrow().getCurrentStatus()).isEqualTo(ConnectorStatus.FAULTED);

        // Unknown charger: accepted for review (202), nothing guessed.
        CmsTestSupport.signed(mockMvc, "/api/v1/integration/cms/status-notification", CmsTestSupport.CMS_SECRET,
                "{\"cmsChargerId\":\"NOPE\",\"connectorIndex\":1,\"status\":\"AVAILABLE\"}", null).andExpect(status().isAccepted());
    }

    @Test
    void manualConnectorStatusOverrideIsRefusedAndMaintenanceBlockDoesNotTouchCmsStatus() throws Exception {
        mockMvc.perform(patch("/api/v1/connectors/" + conn1.getId() + "/status").param("status", "FAULTED")
                .header("Authorization", bearer("OA1"))).andExpect(status().isConflict());
        CmsTestSupport.status(mockMvc, conn1, "AVAILABLE");
        mockMvc.perform(post("/api/v1/connectors/" + conn1.getId() + "/ops-block").header("Authorization", bearer("OA1"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Cable inspection\"}")).andExpect(status().isOk());
        Connector c = connectorRepository.findById(conn1.getId()).orElseThrow();
        assertThat(c.getCurrentStatus()).isEqualTo(ConnectorStatus.AVAILABLE);
        assertThat(c.getOpsBlocked()).isTrue();
        mockMvc.perform(post("/api/v1/sessions/start").header("Authorization", bearer("OA1")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"connectorId\":\"" + conn1.getId() + "\"}")).andExpect(status().isConflict());
        // Org 2 cannot block org 1's connector.
        mockMvc.perform(post("/api/v1/connectors/" + conn1.getId() + "/ops-block").header("Authorization", bearer("OA2"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}")).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ availability and lifecycle

    @Test
    void startIsBlockedUntilCmsConfirmsFreshAvailability() throws Exception {
        String body = "{\"connectorId\":\"" + conn1.getId() + "\"}";
        // No CMS contact yet: UNKNOWN.
        mockMvc.perform(post("/api/v1/sessions/start").header("Authorization", bearer("OA1")).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("unavailable")));
        // Status older than the freshness window: STALE, still blocked.
        CmsTestSupport.status(mockMvc, "C-CP1", 1, "AVAILABLE", Instant.now().minus(Duration.ofMinutes(10)));
        mockMvc.perform(post("/api/v1/sessions/start").header("Authorization", bearer("OA1")).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("out of date")));
        CmsTestSupport.status(mockMvc, conn1, "AVAILABLE");
        mockMvc.perform(post("/api/v1/sessions/start").header("Authorization", bearer("OA1")).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("START_PENDING"));
    }

    @Test
    void fullLifecycleIsDrivenByCmsEventsAndHandsUsageToFinanceOnce() throws Exception {
        CmsTestSupport.status(mockMvc, conn1, "AVAILABLE");
        String res = mockMvc.perform(post("/api/v1/sessions/start").header("Authorization", bearer("OA1"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"connectorId\":\"" + conn1.getId() + "\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("START_PENDING"))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(objectMapper.readTree(res).get("data").get("id").asText());
        String tx = CmsTestSupport.txId(res);
        ChargingSession s = sessionRepository.findById(id).orElseThrow();
        // Opaque id tag sent to the CMS; never the internal user id.
        assertThat(s.getCmsIdTag()).startsWith("OR").hasSize(20).doesNotContain(users.get("OA1").getId().toString());
        Mockito.verify(cmsClient).remoteStartTransaction(eq("C-CP1"), eq(1), eq(s.getCmsIdTag()));
        assertThat(connectorRepository.findById(conn1.getId()).orElseThrow().getCurrentStatus()).isEqualTo(ConnectorStatus.AVAILABLE);
        assertThat(s.getTariffRatePerKwh()).isEqualByComparingTo("18.00");

        CmsTestSupport.start(mockMvc, conn1, tx, "500.000");
        CmsTestSupport.start(mockMvc, conn1, tx, "500.000"); // duplicate start event: no-op
        assertThat(sessionRepository.findById(id).orElseThrow().getStatus()).isEqualTo(SessionStatus.IN_PROGRESS);

        Instant t0 = Instant.now();
        CmsTestSupport.meter(mockMvc, conn1, tx, "505.000", "30.0", t0);
        CmsTestSupport.meter(mockMvc, conn1, tx, "503.000", "28.0", t0.minusSeconds(30)); // out of order: stored, ignored for live values
        s = sessionRepository.findById(id).orElseThrow();
        assertThat(s.getTotalEnergyKwh()).isEqualByComparingTo("5.000");
        assertThat(s.getLivePowerKw()).isEqualByComparingTo("30.0");
        assertThat(s.getEstimatedAmount()).isEqualByComparingTo("90.00");

        mockMvc.perform(post("/api/v1/sessions/" + id + "/stop").header("Authorization", bearer("OA1"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("STOP_PENDING"));
        assertThat(financeSyncRepository.findBySessionId(id)).isEmpty();

        CmsTestSupport.stop(mockMvc, conn1, tx, "510.000");
        CmsTestSupport.stop(mockMvc, conn1, tx, "510.000"); // duplicate stop: no second usage record
        s = sessionRepository.findById(id).orElseThrow();
        assertThat(s.getStatus()).isEqualTo(SessionStatus.COMPLETED);
        assertThat(s.getTotalEnergyKwh()).isEqualByComparingTo("10.000");
        FinanceSync f = financeSyncRepository.findBySessionId(id).orElseThrow();
        assertThat(f.getSyncStatus()).isEqualTo(BillingStatus.PENDING);
        assertThat(f.getTotalAmountBilled()).isEqualByComparingTo("180.00");
        assertThat(f.getFinalAmount()).isNull();
        assertThat(f.getCollectedAmount()).isNull();
        assertThat(outboxRepository.findByAggregateTypeAndAggregateId("CHARGING_SESSION", id.toString())).hasSize(1);
        assertThat(historyRepository.findBySessionIdOrderByAtAsc(id)).extracting("toStatus")
                .containsExactly("REQUESTED", "START_PENDING", "IN_PROGRESS", "STOP_PENDING", "COMPLETED");

        // Finance relay (MOCK adapter) acknowledges; a Finance webhook reports payment.
        assertThat(relay.dispatchDue(x -> true)).isEqualTo(1);
        f = financeSyncRepository.findBySessionId(id).orElseThrow();
        assertThat(f.getSyncStatus()).isEqualTo(BillingStatus.ACKNOWLEDGED);
        assertThat(f.getCollectedAmount()).isNull();
        String key = f.getIdempotencyKey();
        Instant later = Instant.now();
        CmsTestSupport.signed(mockMvc, "/api/v1/integration/finance/status-update", CmsTestSupport.FINANCE_SECRET,
                "{\"idempotencyKey\":\"" + key + "\",\"invoiceStatus\":\"ISSUED\",\"paymentStatus\":\"PAID\",\"finalAmount\":212.40,\"amountPaid\":212.40,\"occurredAt\":\"" + later + "\"}", null)
                .andExpect(status().isOk());
        CmsTestSupport.signed(mockMvc, "/api/v1/integration/finance/status-update", CmsTestSupport.FINANCE_SECRET,
                "{\"idempotencyKey\":\"" + key + "\",\"paymentStatus\":\"PENDING\",\"occurredAt\":\"" + later.minusSeconds(60) + "\"}", null)
                .andExpect(status().isOk());
        f = financeSyncRepository.findBySessionId(id).orElseThrow();
        assertThat(f.getPaymentStatus()).isEqualTo("PAID");
        assertThat(f.getFinalAmount()).isEqualByComparingTo("212.40");
        assertThat(f.getCollectedAmount()).isEqualByComparingTo("212.40");
        // Unsigned Finance callback is refused.
        mockMvc.perform(post("/api/v1/integration/finance/status-update").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idempotencyKey\":\"" + key + "\",\"paymentStatus\":\"REFUNDED\"}")).andExpect(status().isForbidden());
        // Refunds belong to Finance.
        mockMvc.perform(post("/api/v1/finance/" + f.getId() + "/refund").header("Authorization", bearer("OA1"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"refundAmount\":10,\"reason\":\"test\"}")).andExpect(status().isConflict());
    }

    @Test
    void rejectedTimedOutAndLateStartsAndStopTimeoutsAreHandledWithoutAssumingSuccess() throws Exception {
        CmsTestSupport.status(mockMvc, conn1, "AVAILABLE");
        Mockito.doReturn(CmsCommandResult.failure("REJECTED", "Connector occupied")).when(cmsClient)
                .remoteStartTransaction(anyString(), anyInt(), anyString());
        mockMvc.perform(post("/api/v1/sessions/start").header("Authorization", bearer("OA1")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"connectorId\":\"" + conn1.getId() + "\"}")).andExpect(jsonPath("$.data.status").value("FAILED"));

        Mockito.doThrow(new RuntimeException("timeout")).when(cmsClient).remoteStartTransaction(anyString(), anyInt(), anyString());
        String res = mockMvc.perform(post("/api/v1/sessions/start").header("Authorization", bearer("OA1")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"connectorId\":\"" + conn1.getId() + "\"}")).andExpect(jsonPath("$.data.status").value("REQUESTED"))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(objectMapper.readTree(res).get("data").get("id").asText());
        assertThat(lifecycle.expireStalledStarts(Duration.ZERO)).isEqualTo(1);
        assertThat(sessionRepository.findById(id).orElseThrow().getFailureReason()).isEqualTo("START_TIMEOUT");
        // A late CMS start event revives the timed-out session.
        CmsTestSupport.start(mockMvc, conn1, "LATE-TX-1", "10.000");
        ChargingSession revived = sessionRepository.findById(id).orElseThrow();
        assertThat(revived.getStatus()).isEqualTo(SessionStatus.IN_PROGRESS);
        assertThat(revived.getCmsSessionReference()).isEqualTo("LATE-TX-1");

        Mockito.reset(cmsClient);
        mockMvc.perform(post("/api/v1/sessions/" + id + "/stop").header("Authorization", bearer("OA1"))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(jsonPath("$.data.status").value("STOP_PENDING"));
        assertThat(lifecycle.escalateStalledStops(Duration.ZERO)).isEqualTo(1);
        assertThat(sessionRepository.findById(id).orElseThrow().getStatus()).isEqualTo(SessionStatus.NEEDS_RECONCILIATION);
        assertThat(financeSyncRepository.findBySessionId(id)).isEmpty();
        // Reconciliation: note required; EV operator lacks the permission; org admin resolves.
        mockMvc.perform(post("/api/v1/operations/sessions/" + id + "/reconcile").header("Authorization", bearer("OA1"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"outcome\":\"COMPLETED\",\"stopMeterKwh\":22.5}")).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/operations/sessions/" + id + "/reconcile").header("Authorization", bearer("OP1"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"outcome\":\"COMPLETED\",\"stopMeterKwh\":22.5,\"note\":\"x\"}")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/operations/sessions/" + id + "/reconcile").header("Authorization", bearer("OA2"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"outcome\":\"COMPLETED\",\"stopMeterKwh\":22.5,\"note\":\"x\"}")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/operations/sessions/" + id + "/reconcile").header("Authorization", bearer("OA1"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"outcome\":\"COMPLETED\",\"stopMeterKwh\":22.5,\"note\":\"CMS transaction log checked\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("COMPLETED"));
        assertThat(financeSyncRepository.findBySessionId(id).orElseThrow().getSubmittedEnergyKwh()).isEqualByComparingTo("12.5");
    }

    @Test
    void chargerInitiatedStopCompletesAndNoTariffMeansNoInventedAmount() throws Exception {
        CmsTestSupport.status(mockMvc, connNoTariff, "AVAILABLE");
        String res = mockMvc.perform(post("/api/v1/sessions/start").header("Authorization", bearer("OA1")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"connectorId\":\"" + connNoTariff.getId() + "\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(objectMapper.readTree(res).get("data").get("id").asText());
        String tx = CmsTestSupport.txId(res);
        CmsTestSupport.start(mockMvc, connNoTariff, tx, "0.000");
        CmsTestSupport.meter(mockMvc, connNoTariff, tx, "4.000", "7.0", Instant.now());
        assertThat(sessionRepository.findById(id).orElseThrow().getEstimatedAmount()).isNull(); // no ₹20 fallback
        CmsTestSupport.stop(mockMvc, connNoTariff, tx, "6.000"); // charger ended it; no stop request
        ChargingSession s = sessionRepository.findById(id).orElseThrow();
        assertThat(s.getStatus()).isEqualTo(SessionStatus.COMPLETED);
        assertThat(s.getTotalEnergyKwh()).isEqualByComparingTo("6.000");
        FinanceSync f = financeSyncRepository.findBySessionId(id).orElseThrow();
        assertThat(f.getTotalAmountBilled()).isNull();
        assertThat(f.getSubmittedEnergyKwh()).isEqualByComparingTo("6.000");
    }

    // ------------------------------------------------------------------ B2C driver

    @Test
    void driverRegistersManagesOwnVehiclesAndCannotReachOtherDriversData() throws Exception {
        mockMvc.perform(post("/api/v1/public/drivers/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"new.driver@orelse.test\",\"password\":\"Charge2026x\",\"fullName\":\"New Driver\"}"))
                .andExpect(status().isCreated());
        User created = userRepository.findByEmail("new.driver@orelse.test").orElseThrow();
        assertThat(created.getRoles()).extracting(Role::getName).containsExactly("DRIVER");
        assertThat(created.getOrganization()).isNull();
        mockMvc.perform(post("/api/v1/public/drivers/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"weak@orelse.test\",\"password\":\"short\",\"fullName\":\"W\"}")).andExpect(status().isBadRequest());

        String vA = vehicle("DRV_A", "MH01AB1234", "CCS2");
        String vB = vehicle("DRV_B", "MH02CD5678", "CCS2");
        mockMvc.perform(get("/api/v1/driver/vehicles").header("Authorization", bearer("DRV_A")))
                .andExpect(jsonPath("$.data.length()").value(1)).andExpect(jsonPath("$.data[0].licensePlate").value("MH01AB1234"));
        mockMvc.perform(put("/api/v1/driver/vehicles/" + vB).header("Authorization", bearer("DRV_A")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"licensePlate\":\"MH02CD5678\",\"make\":\"X\",\"model\":\"Y\",\"batteryCapacityKwh\":40,\"connectorTypes\":[\"CCS2\"]}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/driver/vehicles/" + vB).header("Authorization", bearer("DRV_A"))).andExpect(status().isNotFound());
        // Driver vehicles do not appear in operator vehicle lists, and operators cannot open them.
        mockMvc.perform(get("/api/v1/vehicles/" + vA).header("Authorization", bearer("OA1"))).andExpect(status().isForbidden());

        // Driver B's session is invisible to driver A.
        CmsTestSupport.status(mockMvc, conn1b, "AVAILABLE");
        String res = mockMvc.perform(post("/api/v1/driver/sessions").header("Authorization", bearer("DRV_B")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"connectorId\":\"" + conn1b.getId() + "\",\"vehicleId\":\"" + vB + "\"}"))
                .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        String sid = objectMapper.readTree(res).get("data").get("id").asText();
        mockMvc.perform(get("/api/v1/driver/sessions/" + sid).header("Authorization", bearer("DRV_A"))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/driver/sessions/" + sid + "/stop").header("Authorization", bearer("DRV_A"))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/sessions/" + sid).header("Authorization", bearer("DRV_A"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/driver/sessions").header("Authorization", bearer("DRV_A"))).andExpect(jsonPath("$.data.totalElements").value(0));
        // Drivers have no operator APIs.
        mockMvc.perform(get("/api/v1/operations/live").header("Authorization", bearer("DRV_A"))).andExpect(status().isForbidden());
    }

    @Test
    void driverChargingChecksCompatibilityPublicationTariffAndOneOpenSession() throws Exception {
        String vehicle = vehicle("DRV_A", "KA01EV0001", "CCS2");
        CmsTestSupport.status(mockMvc, conn1, "AVAILABLE");
        CmsTestSupport.status(mockMvc, connNoTariff, "AVAILABLE");
        CmsTestSupport.status(mockMvc, connPrivate, "AVAILABLE");
        // Type 2 connector vs CCS2-only vehicle.
        driverStart(connNoTariff, vehicle).andExpect(status().isBadRequest());
        // Private site is not visible to drivers.
        driverStart(connPrivate, vehicle).andExpect(status().isNotFound());
        // Someone else's vehicle.
        String other = vehicle("DRV_B", "KA01EV0002", "CCS2");
        driverStart(conn1, other).andExpect(status().isNotFound());

        String key = UUID.randomUUID().toString();
        String r1 = mockMvc.perform(post("/api/v1/driver/sessions").header("Authorization", bearer("DRV_A")).header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"connectorId\":\"" + conn1.getId() + "\",\"vehicleId\":\"" + vehicle + "\"}"))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.data.status").value("START_PENDING"))
                .andReturn().getResponse().getContentAsString();
        String r2 = mockMvc.perform(post("/api/v1/driver/sessions").header("Authorization", bearer("DRV_A")).header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"connectorId\":\"" + conn1.getId() + "\",\"vehicleId\":\"" + vehicle + "\"}"))
                .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(r2).get("data").get("id")).isEqualTo(objectMapper.readTree(r1).get("data").get("id"));
        assertThat(sessionRepository.count()).isEqualTo(1);
        Mockito.verify(cmsClient, Mockito.times(1)).remoteStartTransaction(anyString(), anyInt(), anyString());
        // Second session without a key while one is open.
        CmsTestSupport.status(mockMvc, conn1b, "AVAILABLE");
        driverStart(conn1b, vehicle).andExpect(status().isConflict());
        assertThat(driverTokenRepository.findAll()).allMatch(t -> !t.getCmsIdTag().contains(users.get("DRV_A").getId().toString()));
    }

    @Test
    void publicDiscoveryReturnsOnlyPublishedSitesWithHonestAvailabilityAndDistance() throws Exception {
        // Before any CMS contact every connector is UNKNOWN; "available only" therefore returns nothing.
        mockMvc.perform(get("/api/v1/public/stations").param("lat", "19.1190").param("lng", "72.8460").param("radiusKm", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].name").value("Andheri Hub"))
                .andExpect(jsonPath("$.data.items[0].distanceKind").value("STRAIGHT_LINE"))
                .andExpect(jsonPath("$.data.items[0].availableConnectors").value(0))
                .andExpect(jsonPath("$.data.items[?(@.name == 'Depot (private)')]").isEmpty())
                .andExpect(jsonPath("$.data.items[?(@.name == 'Pune Hub')]").isEmpty())
                .andExpect(jsonPath("$.data.cmsMode").value("SIMULATED"));
        mockMvc.perform(get("/api/v1/public/stations").param("lat", "19.1190").param("lng", "72.8460").param("availableOnly", "true"))
                .andExpect(jsonPath("$.data.total").value(0));
        CmsTestSupport.status(mockMvc, conn1, "AVAILABLE");
        mockMvc.perform(get("/api/v1/public/stations").param("lat", "19.1190").param("lng", "72.8460").param("availableOnly", "true")
                        .param("connectorTypes", "CCS2"))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].availableConnectors").value(1))
                .andExpect(jsonPath("$.data.items[0].priceFromPerKwh").value(18.0));
        mockMvc.perform(get("/api/v1/public/stations").param("q", "pune")).andExpect(jsonPath("$.data.items[0].name").value("Pune Hub"));
        mockMvc.perform(get("/api/v1/public/stations/" + privateSite.getId())).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/public/stations/" + site1.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.directionsUrl").value(org.hamcrest.Matchers.startsWith("https://www.google.com/maps/dir/?api=1&destination=19.1197")));
        mockMvc.perform(get("/api/v1/public/stations")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/public/stations").param("lat", "200").param("lng", "0")).andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ operator dashboard

    @Test
    void operatorDashboardIsScopedAndKeepsAmountOwnersApart() throws Exception {
        CmsTestSupport.status(mockMvc, conn1, "AVAILABLE");
        CmsTestSupport.status(mockMvc, conn1b, "AVAILABLE");
        CmsTestSupport.status(mockMvc, conn2, "FAULTED");
        String r1 = mockMvc.perform(post("/api/v1/sessions/start").header("Authorization", bearer("OA1")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"connectorId\":\"" + conn1b.getId() + "\"}")).andReturn().getResponse().getContentAsString();
        CmsTestSupport.start(mockMvc, conn1b, CmsTestSupport.txId(r1), "0.000");
        CmsTestSupport.meter(mockMvc, conn1b, CmsTestSupport.txId(r1), "2.000", "11.0", Instant.now());

        JsonNode oa1 = live("OA1");
        assertThat(oa1.get("totals").get("activeSessions").asInt()).isEqualTo(1);
        assertThat(oa1.get("totals").get("estimatedActiveAmount").decimalValue()).isEqualByComparingTo("36.00");
        assertThat(oa1.get("totals").get("collectedToday").decimalValue()).isEqualByComparingTo("0");
        assertThat(oa1.get("connectorStates").get("OCCUPIED").asInt()).isEqualTo(1);
        assertThat(oa1.get("connectorStates").get("FAULTED").asInt()).isZero(); // org 2's fault is not visible
        assertThat(oa1.get("cms").get("mode").asText()).isEqualTo("SIMULATED");
        assertThat(oa1.get("finance").get("mode").asText()).isEqualTo("MOCK");

        JsonNode op1 = live("OP1"); // assigned to site1 only; the session is on site1b
        assertThat(op1.get("totals").get("activeSessions").asInt()).isZero();
        assertThat(op1.get("totalChargers").asInt()).isEqualTo(2);

        JsonNode oa2 = live("OA2");
        assertThat(oa2.get("totals").get("activeSessions").asInt()).isZero();
        assertThat(oa2.get("connectorStates").get("FAULTED").asInt()).isEqualTo(1);

        mockMvc.perform(get("/api/v1/operations/live").header("Authorization", bearer("FV1"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/finance/overview").header("Authorization", bearer("FV1"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mode").value("MOCK"));
        mockMvc.perform(post("/api/v1/sessions/start").header("Authorization", bearer("FV1")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"connectorId\":\"" + conn1.getId() + "\"}")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/operations/energy-summary").header("Authorization", bearer("OA1"))).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ helpers

    private org.springframework.test.web.servlet.ResultActions driverStart(Connector c, String vehicleId) throws Exception {
        return mockMvc.perform(post("/api/v1/driver/sessions").header("Authorization", bearer("DRV_A")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"connectorId\":\"" + c.getId() + "\",\"vehicleId\":\"" + vehicleId + "\"}"));
    }

    private JsonNode live(String actor) throws Exception {
        String body = mockMvc.perform(get("/api/v1/operations/live").header("Authorization", bearer(actor)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("data");
    }

    private String vehicle(String actor, String plate, String connector) throws Exception {
        String body = mockMvc.perform(post("/api/v1/driver/vehicles").header("Authorization", bearer(actor)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"licensePlate\":\"" + plate + "\",\"make\":\"Tata\",\"model\":\"Nexon EV\",\"batteryCapacityKwh\":40.5,\"connectorTypes\":[\"" + connector + "\"]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("data").get("id").asText();
    }

    private String bearer(String actor) throws Exception {
        if (!tokens.containsKey(actor)) {
            String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + users.get(actor).getEmail() + "\",\"password\":\"password123\"}"))
                    .andReturn().getResponse().getContentAsString();
            tokens.put(actor, objectMapper.readTree(body).get("data").get("accessToken").asText());
        }
        return "Bearer " + tokens.get(actor);
    }

    private void user(String key, Organization org, Role role) {
        users.put(key, userRepository.save(User.builder().email("c-" + key.toLowerCase() + "@orelse.test")
                .passwordHash(passwordEncoder.encode("password123")).fullName(key + " Person").organization(org).role(role)
                .roles(new LinkedHashSet<>(List.of(role))).enabled(true).status("ACTIVE")
                .userType("DRIVER".equals(role.getName()) ? "DRIVER" : "STAFF").build()));
    }

    private Site site(String code, String name, Organization org, String lat, String lng, boolean isPublic) {
        return siteRepository.save(Site.builder().siteCode(code).name(name).address("Main Road").city(name.contains("Pune") ? "Pune" : "Mumbai")
                .state("MH").postalCode("400001").latitude(new BigDecimal(lat)).longitude(new BigDecimal(lng))
                .totalGridCapacityKw(new BigDecimal("200")).status(SiteStatus.ACTIVE).organization(org).isPublic(isPublic).build());
    }

    private Connector connector(Site site, String cmsId, ConnectorType type, TariffReference tariff) {
        Station station = stationRepository.save(Station.builder().site(site).stationCode(cmsId + "-STN").name(site.getName() + " Bay").build());
        Charger charger = Charger.builder().station(station).cmsChargerId(cmsId).maxPowerOutputKw(new BigDecimal("60"))
                .powerType(PowerType.DC).connectivityStatus(ChargerStatus.ONLINE).lastHeartbeatAt(Instant.now()).build();
        Connector c = Connector.builder().charger(charger).connectorIndex(1).type(type).maxPowerKw(new BigDecimal("60"))
                .currentStatus(ConnectorStatus.AVAILABLE).tariffReference(tariff).build();
        charger.getConnectors().add(c);
        return chargerRepository.save(charger).getConnectors().get(0);
    }

    private void wipe() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
        for (String t : jdbc.queryForList("SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = 'PUBLIC'", String.class)) {
            jdbc.execute("TRUNCATE TABLE \"" + t + "\"");
        }
        jdbc.execute("SET REFERENTIAL_INTEGRITY TRUE");
    }
}
