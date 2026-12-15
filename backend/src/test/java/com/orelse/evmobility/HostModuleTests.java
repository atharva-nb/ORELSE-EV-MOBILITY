package com.orelse.evmobility;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orelse.evmobility.modules.audit.repository.AuditLogRepository;
import com.orelse.evmobility.modules.auth.entity.*;
import com.orelse.evmobility.modules.auth.repository.*;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.entity.TariffReference;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorType;
import com.orelse.evmobility.modules.chargers.entity.enums.PowerType;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.chargers.repository.ConnectorRepository;
import com.orelse.evmobility.modules.chargers.repository.TariffReferenceRepository;
import com.orelse.evmobility.modules.discom.entity.*;
import com.orelse.evmobility.modules.discom.repository.*;
import com.orelse.evmobility.modules.documents.repository.DocumentRepository;
import com.orelse.evmobility.modules.host.repository.*;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.entity.Station;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.modules.sites.repository.StationRepository;
import com.orelse.evmobility.modules.workflow.repository.WorkflowHistoryRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Phase 4 Host module: lifecycle with independent ORELSE/DISCOM tracks, activation guard, one site per property,
 * private documents (validation, ownership, download), and isolation across hosts, organizations and DISCOM regions.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HostModuleTests {

    private static final byte[] PDF = "%PDF-1.4\n1 0 obj << /Type /Catalog >> endobj\n%%EOF".getBytes(StandardCharsets.ISO_8859_1);
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private PermissionRepository permissionRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserSiteAccessRepository userSiteAccessRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private SiteRepository siteRepository;
    @Autowired private StationRepository stationRepository;
    @Autowired private ChargerRepository chargerRepository;
    @Autowired private ConnectorRepository connectorRepository;
    @Autowired private TariffReferenceRepository tariffRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private DiscomRepository discomRepository;
    @Autowired private DiscomRegionRepository regionRepository;
    @Autowired private DiscomRegionPincodeRepository pincodeRepository;
    @Autowired private DiscomOfficerRepository officerRepository;
    @Autowired private DiscomOfficerRegionRepository officerRegionRepository;
    @Autowired private DiscomConfigCodeRepository codeRepository;
    @Autowired private ElectricityConnectionRepository connectionRepository;
    @Autowired private DiscomRequestRepository requestRepository;
    @Autowired private WorkflowHistoryRepository historyRepository;
    @Autowired private DocumentRepository documentRepository;
    @Autowired private HostProfileRepository profileRepository;
    @Autowired private HostPropertyRepository propertyRepository;
    @Autowired private HostApplicationRepository applicationRepository;
    @Autowired private HostApprovalStepRepository stepRepository;
    @Autowired private HostMilestoneRepository milestoneRepository;
    @Autowired private CmsRegistrationRepository cmsRepository;
    @Autowired private com.orelse.evmobility.modules.auth.repository.UserInvitationRepository invitationRepository;
    @Autowired private com.orelse.evmobility.modules.notifications.repository.NotificationUserStateRepository notificationUserStateRepository;
    @Autowired private com.orelse.evmobility.modules.notifications.repository.NotificationRepository notificationRepository;
    @Autowired private com.orelse.evmobility.integration.outbox.repository.IntegrationOutboxRepository outboxRepository;
    @Autowired private com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository financeSyncRepository;
    @Autowired private com.orelse.evmobility.modules.meterreadings.repository.MeterReadingRepository meterReadingRepository;
    @Autowired private com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository sessionRepository;
    @Autowired private com.orelse.evmobility.modules.fleets.repository.FleetDriverRepository fleetDriverRepository;
    @Autowired private com.orelse.evmobility.modules.fleets.repository.FleetVehicleRepository fleetVehicleRepository;
    @Autowired private com.orelse.evmobility.modules.fleets.repository.FleetRepository fleetRepository;
    @Autowired private com.orelse.evmobility.modules.auth.repository.UserFleetAccessRepository userFleetAccessRepository;
    @Autowired private com.orelse.evmobility.modules.auth.repository.RoleAssignmentRuleRepository ruleRepository;
    @Autowired private com.orelse.evmobility.modules.vehicles.repository.VehicleRepository vehicleRepository;
    @Autowired private HostDocumentRequirementRepository requirementRepository;

    private Organization org1, org2;
    private Discom d1;
    private DiscomRegion c1, c2;
    private Site otherSite;
    private final Map<String, User> users = new HashMap<>();
    private final Map<String, String> tokens = new HashMap<>();

    @BeforeEach
    void setup() {
        clean();
        org1 = organizationRepository.save(Organization.builder().orgCode("H-ORG-1").name("Org 1").build());
        org2 = organizationRepository.save(Organization.builder().orgCode("H-ORG-2").name("Org 2").build());
        Map<String, Permission> perms = new HashMap<>();
        for (String p : Phase2VerificationTests.ALL_PERMISSIONS) {
            perms.put(p, permissionRepository.save(Permission.builder().name(p).module("X").description(p).build()));
        }
        Map<String, Role> roles = new HashMap<>();
        Phase2VerificationTests.MATRIX.forEach((name, list) -> roles.put(name, roleRepository.save(Role.builder().name(name)
                .description(name).permissions(new LinkedHashSet<>(list.stream().map(perms::get).toList())).build())));
        user("SUPER", org1, roles.get("SUPER_ADMIN"));
        user("OA1", org1, roles.get("ORGANIZATION_ADMIN"));
        user("CPO1", org1, roles.get("CPO_ADMIN"));
        user("CPO1B", org1, roles.get("CPO_ADMIN"));
        user("CPO2", org2, roles.get("CPO_ADMIN"));
        user("SM1", org1, roles.get("SITE_MANAGER"));
        user("AUD1", org1, roles.get("AUDITOR"));
        user("FV1", org1, roles.get("FINANCE_VIEWER"));
        user("HOST_A", org1, roles.get("HOST"));
        user("HOST_B", org1, roles.get("HOST"));
        user("HOST_CPO", org1, roles.get("HOST"), roles.get("CPO_ADMIN"));
        user("OFF_C1", null, roles.get("DISCOM_OFFICER"));
        user("OFF_C2", null, roles.get("DISCOM_OFFICER"));
        d1 = discomRepository.save(Discom.builder().code("H-MH").name("MH DISCOM").stateCode("MH").build());
        DiscomRegion z1 = region(null, "ZONE", "HZ1");
        c1 = region(z1, "CIRCLE", "HC1");
        c2 = region(z1, "CIRCLE", "HC2");
        pincodeRepository.save(DiscomRegionPincode.builder().regionId(c1.getId()).pincode("411001").build());
        codeRepository.save(DiscomConfigCode.builder().discomId(d1.getId()).codeType("REQUEST_TYPE").code("NEW_CONN").label("New").build());
        officer("OFF_C1", c1);
        officer("OFF_C2", c2);
        otherSite = siteRepository.save(Site.builder().siteCode("H-S1").name("S1").address("A").city("Pune").state("MH")
                .postalCode("411001").latitude(new BigDecimal("18.5")).longitude(new BigDecimal("73.8"))
                .totalGridCapacityKw(new BigDecimal("100")).status(SiteStatus.ACTIVE).organization(org1).build());
        userSiteAccessRepository.save(UserSiteAccess.builder().user(users.get("SM1")).site(otherSite).build());
        // V16 seed rows (the H2 schema is created by Hibernate, so seed them here).
        for (String t : List.of("OWNERSHIP_PROOF", "ELECTRICITY_BILL", "PROPERTY_PHOTO")) {
            requirementRepository.save(com.orelse.evmobility.modules.host.entity.HostDocumentRequirement.builder()
                    .propertyType("*").documentTypeCode(t).mandatory(true).description(t).build());
        }
    }

    @AfterEach
    void tearDown() {
        clean();
    }

    // ---------------------------------------------------------------- tests

    @Test
    void fullLifecycleKeepsTracksIndependentAndActivatesOnlyThroughTheGuard() throws Exception {
        String propertyId = hostWithProperty("HOST_A", "411001");
        assertThat(text(get("/api/v1/host-properties/" + propertyId, "HOST_A"), "discomRegionName")).as("routed by PIN").isEqualTo("HC1");
        String appId = createApplication(propertyId, "HOST_A");

        assertThat(act(appId, "submit", "", "HOST_A").getStatus()).as("mandatory documents missing").isEqualTo(400);
        Map<String, String> docs = uploadMandatoryDocs(propertyId, "HOST_A");
        assertThat(status(act(appId, "submit", "", "HOST_A"))).isEqualTo("SUBMITTED");

        assertThat(act(appId, "start-review", "", "HOST_A").getStatus()).as("host cannot review").isEqualTo(403);
        assertThat(act(appId, "start-review", "", "AUD1").getStatus()).as("auditor read-only").isEqualTo(403);
        assertThat(act(appId, "start-review", "", "CPO2").getStatus()).as("other org").isEqualTo(404);
        assertThat(status(act(appId, "start-review", "", "CPO1"))).isEqualTo("UNDER_REVIEW");

        String approve = "{\"decision\":\"APPROVE\"}";
        assertThat(act(appId, "orelse-decision", approve, "CPO1").getStatus()).as("documents unverified").isEqualTo(409);
        for (String id : docs.values()) {
            assertThat(call("POST", "/api/v1/documents/" + id + "/verify", "", "HOST_A").getStatus()).isEqualTo(403);
            assertThat(call("POST", "/api/v1/documents/" + id + "/verify", "", "CPO1").getStatus()).isEqualTo(200);
        }
        long sitesBefore = siteRepository.count();
        JsonNode afterOrelse = data(act(appId, "orelse-decision", approve, "CPO1"));
        assertThat(afterOrelse.get("status").asText()).as("ORELSE approval alone does not approve").isEqualTo("UNDER_REVIEW");
        assertThat(afterOrelse.at("/orelseStep/status").asText()).isEqualTo("APPROVED");
        assertThat(afterOrelse.at("/discomStep/status").asText()).isEqualTo("NOT_STARTED");

        // DISCOM track: an ordinary DISCOM request decided by the region's officer.
        String requestId = data(call("POST", "/api/v1/discom-requests", "{\"discomId\":\"" + d1.getId() + "\",\"regionId\":\"" + c1.getId()
                + "\",\"requestTypeCode\":\"NEW_CONN\",\"title\":\"EV connection\"}", "CPO1")).get("id").asText();
        assertThat(act(appId, "discom/link", "{\"discomRequestId\":\"" + requestId + "\"}", "CPO1").getStatus()).isEqualTo(200);
        discomAction(requestId, "SUBMIT", "CPO1");
        JsonNode officerView = data(get("/api/v1/host-applications/" + appId, "OFF_C1"));
        assertThat(officerView.get("viewer").asText()).isEqualTo("DISCOM");
        assertThat(officerView.get("host").isNull()).as("no host contact details for officers").isTrue();
        assertThat(officerView.get("orelseStep").isNull()).isTrue();
        assertThat(get("/api/v1/host-applications/" + appId, "OFF_C2").getStatus()).as("other region").isEqualTo(404);
        discomAction(requestId, "ACKNOWLEDGE", "OFF_C1");
        discomAction(requestId, "START_REVIEW", "OFF_C1");
        discomAction(requestId, "APPROVE", "OFF_C1");
        JsonNode approved = data(get("/api/v1/host-applications/" + appId, "CPO1"));
        assertThat(approved.get("status").asText()).isEqualTo("APPROVED_FOR_INSTALLATION");
        assertThat(approved.at("/discomStep/status").asText()).isEqualTo("APPROVED");
        assertThat(siteRepository.count()).as("approval never creates a site").isEqualTo(sitesBefore);

        assertThat(act(appId, "activate", "", "CPO1").getStatus()).isEqualTo(409);
        assertThat(act(appId, "start-installation", "", "CPO1").getStatus()).as("inspection/agreement open").isEqualTo(409);
        milestone(appId, "SITE_INSPECTION", "DONE", null, "CPO1", 200);
        milestone(appId, "COMMERCIAL_AGREEMENT", "WAIVED", null, "CPO1", 400);
        milestone(appId, "COMMERCIAL_AGREEMENT", "WAIVED", "Pilot agreement on file", "CPO1", 200);
        milestone(appId, "INSTALLATION", "DONE", null, "CPO1", 409);
        assertThat(status(act(appId, "start-installation", "", "CPO1"))).isEqualTo("INSTALLATION_IN_PROGRESS");

        assertThat(act(appId, "commissioning-site", "", "HOST_A").getStatus()).isEqualTo(403);
        act(appId, "commissioning-site", "", "CPO1");
        assertThat(act(appId, "commissioning-site", "", "CPO1").getStatus()).as("one site per property").isEqualTo(409);
        Site site = siteRepository.findById(UUID.fromString(text(get("/api/v1/host-properties/" + propertyId, "CPO1"), "siteId"))).orElseThrow();
        assertThat(site.getStatus()).isEqualTo(SiteStatus.COMMISSIONING);

        Station st = stationRepository.save(Station.builder().site(site).stationCode("H-ST1").name("ST1").build());
        Charger ch = chargerRepository.save(Charger.builder().station(st).cmsChargerId("H-CMS-1").maxPowerOutputKw(new BigDecimal("30"))
                .powerType(PowerType.DC).build());
        Connector con = connectorRepository.save(Connector.builder().charger(ch).connectorIndex(1).type(ConnectorType.CCS2)
                .maxPowerKw(new BigDecimal("30")).build());
        assertThat(call("POST", "/api/v1/sessions/start", "{\"connectorId\":\"" + con.getId() + "\"}", "CPO1").getStatus())
                .as("no charging on a commissioning site").isIn(400, 404);

        String foreignCharger = chargerRepository.save(Charger.builder().station(stationRepository.save(Station.builder().site(otherSite)
                .stationCode("H-ST9").name("ST9").build())).cmsChargerId("H-CMS-9").maxPowerOutputKw(BigDecimal.TEN).powerType(PowerType.AC).build()).getId().toString();
        assertThat(act(appId, "cms-registrations", "{\"chargerId\":\"" + foreignCharger + "\"}", "CPO1").getStatus()).isEqualTo(400);
        JsonNode withCms = data(act(appId, "cms-registrations", "{\"chargerId\":\"" + ch.getId() + "\"}", "CPO1"));
        String regId = withCms.at("/cmsRegistrations/0/id").asText();
        assertThat(act(appId, "ready-for-activation", "", "CPO1").getStatus()).as("installation not done").isEqualTo(409);
        milestone(appId, "INSTALLATION", "DONE", null, "CPO1", 200);
        assertThat(act(appId, "ready-for-activation", "", "CPO1").getStatus()).as("no CMS heartbeat").isEqualTo(409);
        assertThat(call("PUT", "/api/v1/host-applications/" + appId + "/cms-registrations/" + regId, "{\"status\":\"HEARTBEAT_VERIFIED\",\"notes\":\"x\"}", "CPO1").getStatus())
                .as("must pass through REGISTERED_IN_CMS").isEqualTo(409);
        call("PUT", "/api/v1/host-applications/" + appId + "/cms-registrations/" + regId, "{\"status\":\"REGISTERED_IN_CMS\"}", "CPO1");
        call("PUT", "/api/v1/host-applications/" + appId + "/cms-registrations/" + regId, "{\"status\":\"HEARTBEAT_VERIFIED\",\"notes\":\"Seen in CMS console\"}", "CPO1");
        assertThat(status(act(appId, "ready-for-activation", "", "CPO1"))).isEqualTo("READY_FOR_ACTIVATION");

        JsonNode check = data(get("/api/v1/host-applications/" + appId + "/activation-check", "CPO1"));
        assertThat(check.get("ready").asBoolean()).isFalse();
        assertThat(get("/api/v1/host-applications/" + appId + "/activation-check", "HOST_A").getStatus()).isEqualTo(403);
        milestone(appId, "DOCUMENT_VERIFICATION", "DONE", null, "CPO1", 200);
        milestone(appId, "COMMISSIONING_TEST", "DONE", null, "CPO1", 200);
        assertThat(act(appId, "activate", "", "CPO1").getStatus()).as("connector without tariff").isEqualTo(409);
        assertThat(siteRepository.findById(site.getId()).orElseThrow().getStatus()).isEqualTo(SiteStatus.COMMISSIONING);

        con.setTariffReference(tariffRepository.save(TariffReference.builder().tariffCode("H-T1").name("T1").energyRatePerKwh(new BigDecimal("18")).build()));
        connectorRepository.save(con);
        assertThat(act(appId, "activate", "", "SM1").getStatus()).as("site manager cannot activate").isIn(403, 404);
        assertThat(status(act(appId, "activate", "", "CPO1"))).isEqualTo("ACTIVE");
        assertThat(siteRepository.findById(site.getId()).orElseThrow().getStatus()).isEqualTo(SiteStatus.ACTIVE);
        assertThat(text(get("/api/v1/host-properties/" + propertyId, "HOST_A"), "status")).isEqualTo("LIVE");
        assertThat(act(appId, "activate", "", "CPO1").getStatus()).isEqualTo(409);
        assertThat(data(get("/api/v1/host-applications/" + appId + "/history", "HOST_A")).size()).isGreaterThan(10);
        assertThat(auditLogRepository.findAll()).extracting(a -> a.getAction()).contains("HOST_SITE_ACTIVATED", "HOST_ACTIVATION_BLOCKED",
                "HOST_ORELSE_APPROVED", "DOCUMENT_VERIFIED");
    }

    @Test
    void discomRejectionClosesTheApplicationAndResubmissionStartsFresh() throws Exception {
        String propertyId = hostWithProperty("HOST_A", "411001");
        String appId = createApplication(propertyId, "HOST_A");
        uploadMandatoryDocs(propertyId, "HOST_A");
        act(appId, "submit", "", "HOST_A");
        act(appId, "start-review", "", "CPO1");
        String requestId = data(call("POST", "/api/v1/discom-requests", "{\"discomId\":\"" + d1.getId() + "\",\"regionId\":\"" + c1.getId()
                + "\",\"requestTypeCode\":\"NEW_CONN\",\"title\":\"EV\"}", "CPO1")).get("id").asText();
        act(appId, "discom/link", "{\"discomRequestId\":\"" + requestId + "\"}", "CPO1");
        discomAction(requestId, "SUBMIT", "CPO1");
        discomAction(requestId, "ACKNOWLEDGE", "OFF_C1");
        discomAction(requestId, "START_REVIEW", "OFF_C1");
        mockMvc.perform(post("/api/v1/discom-requests/" + requestId + "/actions").header("Authorization", "Bearer " + token("OFF_C1"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"REJECT\",\"comment\":\"Transformer capacity exhausted\"}"));
        JsonNode rejected = data(get("/api/v1/host-applications/" + appId, "HOST_A"));
        assertThat(rejected.get("status").asText()).isEqualTo("REJECTED");
        assertThat(rejected.at("/orelseStep/status").asText()).as("ORELSE track untouched").isEqualTo("IN_REVIEW");

        assertThat(call("POST", "/api/v1/host/properties/" + propertyId + "/applications", "{\"previousApplicationId\":\"" + appId + "\"}", "HOST_B").getStatus())
                .isIn(403, 404);
        JsonNode second = data(call("POST", "/api/v1/host/properties/" + propertyId + "/applications", "{\"previousApplicationId\":\"" + appId + "\"}", "HOST_A"));
        assertThat(second.get("previousApplicationId").asText()).isEqualTo(appId);
        assertThat(call("POST", "/api/v1/host/properties/" + propertyId + "/applications", "{}", "HOST_A").getStatus())
                .as("one open application per property").isEqualTo(409);
        JsonNode submitted = data(act(second.get("id").asText(), "submit", "", "HOST_A"));
        assertThat(submitted.at("/orelseStep/status").asText()).isEqualTo("PENDING");
        assertThat(submitted.at("/discomStep/status").asText()).as("approvals never carry over").isEqualTo("NOT_STARTED");
        assertThat(act(second.get("id").asText(), "discom/not-required",
                "{\"reason\":\"existing load\",\"evidenceDocumentId\":\"" + UUID.randomUUID() + "\"}", "CPO1").getStatus())
                .as("not-required needs a linked connection").isIn(409);
    }

    @Test
    void hostsOrganizationsAndRegionsAreIsolated() throws Exception {
        String propA = hostWithProperty("HOST_A", "411001");
        String appA = createApplication(propA, "HOST_A");
        String docA = upload("HOST_PROPERTY", propA, "OWNERSHIP_PROOF", "deed.pdf", PDF, "HOST_A").get("id").asText();

        for (String url : List.of("/api/v1/host-properties/" + propA, "/api/v1/host-applications/" + appA,
                "/api/v1/documents/" + docA, "/api/v1/documents/" + docA + "/content",
                "/api/v1/documents?ownerType=HOST_PROPERTY&ownerId=" + propA)) {
            for (String actor : List.of("HOST_B", "CPO2", "OFF_C2", "SM1")) {
                // 404 when the caller could see host records in general; 403 when the role has no host/document read at all.
                assertThat(get(url, actor).getStatus()).as(actor + " " + url).isIn(403, 404);
                assertThat(get(url, actor).getContentAsString()).as("nothing leaks").doesNotContain("FC Road").doesNotContain("HOST_A Pvt");
            }
        }
        assertThat(get("/api/v1/host-applications/" + appA, "OA1").getStatus()).as("org admin has no host permission").isEqualTo(403);
        assertThat(get("/api/v1/host-applications", "FV1").getStatus()).isEqualTo(403);
        assertThat(call("PUT", "/api/v1/host/properties/" + propA, propertyJson("411001"), "HOST_B").getStatus()).isIn(403, 404);
        assertThat(act(appA, "submit", "", "HOST_B").getStatus()).isIn(403, 404);
        assertThat(upload("HOST_PROPERTY", propA, "OTHER", "x.pdf", PDF, "HOST_B", 404)).isNull();
        assertThat(call("POST", "/api/v1/documents/" + docA + "/verify", "", "CPO2").getStatus()).isEqualTo(404);
        assertThat(data(get("/api/v1/host-applications", "CPO2")).size()).isZero();
        assertThat(data(get("/api/v1/host-applications", "HOST_B")).size()).isZero();
        assertThat(data(get("/api/v1/host-applications", "CPO1")).size()).isEqualTo(1);
        assertThat(data(get("/api/v1/host-applications", "AUD1")).size()).isEqualTo(1);
        assertThat(data(get("/api/v1/host-applications", "OFF_C1")).size()).as("routed to officer's region").isEqualTo(1);
        assertThat(data(get("/api/v1/host-applications", "OFF_C2")).size()).isZero();
        assertThat(get("/api/v1/host-applications/" + appA + "/history", "OFF_C1").getStatus()).isEqualTo(403);
        assertThat(get("/api/v1/host-profiles", "HOST_A").getStatus()).isEqualTo(403);
        assertThat(get("/api/v1/host-profiles", "CPO2").getStatus()).isEqualTo(200);
        assertThat(data(get("/api/v1/host-profiles", "CPO2")).size()).isZero();
        // Staff of the property's organization cannot edit host-owned data; hosts cannot touch staff-only routes.
        assertThat(call("PUT", "/api/v1/host/properties/" + propA, propertyJson("411001"), "CPO1").getStatus()).isEqualTo(403);
        assertThat(call("PUT", "/api/v1/host-properties/" + propA + "/electricity", "{\"discomId\":\"" + d1.getId() + "\"}", "HOST_A").getStatus()).isEqualTo(403);
        assertThat(call("PUT", "/api/v1/host-properties/" + propA + "/electricity", "{\"discomId\":\"" + d1.getId() + "\"}", "CPO2").getStatus()).isEqualTo(404);
    }

    @Test
    void applicantCanNeverDecideTheirOwnApplication() throws Exception {
        String prop = hostWithProperty("HOST_CPO", "411001");
        String app = createApplication(prop, "HOST_CPO");
        Map<String, String> docs = uploadMandatoryDocs(prop, "HOST_CPO");
        act(app, "submit", "", "HOST_CPO");
        assertThat(act(app, "start-review", "", "HOST_CPO").getStatus()).isEqualTo(403);
        assertThat(call("POST", "/api/v1/documents/" + docs.get("OWNERSHIP_PROOF") + "/verify", "", "HOST_CPO").getStatus()).isEqualTo(403);
        assertThat(status(act(app, "start-review", "", "CPO1"))).isEqualTo("UNDER_REVIEW");
    }

    @Test
    void documentsAreValidatedByContentAndHaveVersionHistory() throws Exception {
        String prop = hostWithProperty("HOST_A", "411001");
        assertThat(upload("HOST_PROPERTY", prop, "OWNERSHIP_PROOF", "deed.pdf", "MZ\u0090 not a pdf".getBytes(StandardCharsets.ISO_8859_1), "HOST_A", 400)).isNull();
        assertThat(upload("HOST_PROPERTY", prop, "OWNERSHIP_PROOF", "deed.pdf", PNG, "HOST_A", 400)).as("extension mismatch").isNull();
        assertThat(upload("HOST_PROPERTY", prop, "PROPERTY_PHOTO", "photo.pdf", PDF, "HOST_A", 400)).as("photos must be images").isNull();
        byte[] scripted = "%PDF-1.4\n<< /OpenAction << /S /JavaScript /JS (app.alert(1)) >> >>".getBytes(StandardCharsets.ISO_8859_1);
        assertThat(upload("HOST_PROPERTY", prop, "OWNERSHIP_PROOF", "deed.pdf", scripted, "HOST_A", 400)).isNull();
        assertThat(upload("HOST_PROPERTY", prop, "UNKNOWN_TYPE", "deed.pdf", PDF, "HOST_A", 400)).isNull();

        JsonNode v1 = upload("HOST_PROPERTY", prop, "OWNERSHIP_PROOF", "../../etc/deed.pdf", PDF, "HOST_A");
        assertThat(v1.toString()).doesNotContain("storage").doesNotContain("private-storage");
        assertThat(v1.get("originalFilename").asText()).isEqualTo("deed.pdf");
        assertThat(v1.get("scanStatus").asText()).isEqualTo("NOT_SCANNED");
        String id1 = v1.get("id").asText();

        MockHttpServletResponse dl = get("/api/v1/documents/" + id1 + "/content", "HOST_A");
        assertThat(dl.getStatus()).isEqualTo(200);
        assertThat(dl.getContentAsByteArray()).isEqualTo(PDF);
        assertThat(dl.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(dl.getHeader("Content-Disposition")).startsWith("attachment");
        assertThat(dl.getHeader("Cache-Control")).contains("no-store");
        assertThat(get("/api/v1/documents/" + id1 + "/content", "CPO1").getStatus()).isEqualTo(200);
        assertThat(get("/api/v1/documents/" + id1 + "/content", "OFF_C1").getStatus()).as("officer of the routed region").isEqualTo(200);

        assertThat(call("POST", "/api/v1/documents/" + id1 + "/reject", "{\"reason\":\"\"}", "CPO1").getStatus()).isEqualTo(400);
        assertThat(call("POST", "/api/v1/documents/" + id1 + "/reject", "{\"reason\":\"Illegible\"}", "CPO1").getStatus()).isEqualTo(200);
        MockHttpServletResponse rep = mockMvc.perform(multipart("/api/v1/documents/" + id1 + "/replace")
                .file(new MockMultipartFile("file", "deed2.pdf", "application/pdf", PDF)).header("Authorization", "Bearer " + token("HOST_A")))
                .andReturn().getResponse();
        JsonNode v2 = data(rep);
        assertThat(v2.get("versionNo").asInt()).isEqualTo(2);
        assertThat(documentRepository.findById(UUID.fromString(id1)).orElseThrow().getStatus()).isEqualTo("SUPERSEDED");
        assertThat(mockMvc.perform(multipart("/api/v1/documents/" + id1 + "/replace")
                .file(new MockMultipartFile("file", "deed3.pdf", "application/pdf", PDF)).header("Authorization", "Bearer " + token("HOST_A")))
                .andReturn().getResponse().getStatus()).as("superseded versions cannot be replaced again").isEqualTo(409);
        JsonNode history = data(get("/api/v1/documents/" + v2.get("id").asText() + "/history", "HOST_A"));
        assertThat(history.findValuesAsText("toStatus")).containsSubsequence("UPLOADED", "REJECTED", "SUPERSEDED", "UPLOADED");
        assertThat(data(get("/api/v1/documents?ownerType=HOST_PROPERTY&ownerId=" + prop, "HOST_A")).size()).isEqualTo(1);
        assertThat(auditLogRepository.findAll()).extracting(a -> a.getAction()).contains("DOCUMENT_UPLOADED", "DOCUMENT_REJECTED",
                "DOCUMENT_REPLACED", "DOCUMENT_DOWNLOADED");
    }

    @Test
    void propertyDocumentsLockOnceReviewStartsAndValidationIsEnforced() throws Exception {
        assertThat(call("PUT", "/api/v1/host/profile", "{\"hostType\":\"BUSINESS\",\"legalName\":\"X\",\"contactName\":\"X\","
                + "\"contactEmail\":\"bad\",\"contactPhone\":\"1\"}", "HOST_A").getStatus()).isEqualTo(400);
        assertThat(call("POST", "/api/v1/host/properties", propertyJson("411001"), "HOST_A").getStatus()).as("profile first").isEqualTo(404);
        String prop = hostWithProperty("HOST_A", "560001");
        assertThat(text(get("/api/v1/host-properties/" + prop, "HOST_A"), "discomRegionId")).as("no PIN match: not routed").isEqualTo("null");
        assertThat(call("POST", "/api/v1/host/properties", propertyJson("411001").replace("\"parkingOffered\":2", "\"parkingOffered\":50"), "HOST_A").getStatus())
                .isEqualTo(400);
        String app = createApplication(prop, "HOST_A");
        uploadMandatoryDocs(prop, "HOST_A");
        act(app, "submit", "", "HOST_A");
        act(app, "start-review", "", "CPO1");
        assertThat(upload("HOST_PROPERTY", prop, "OTHER", "late.pdf", PDF, "HOST_A", 403)).isNull();
        assertThat(call("PUT", "/api/v1/host/properties/" + prop, propertyJson("560001"), "HOST_A").getStatus()).isEqualTo(409);
        act(app, "request-info", "{\"comment\":\"Upload a clearer deed\"}", "CPO1");
        assertThat(upload("HOST_PROPERTY", prop, "OTHER", "clear.pdf", PDF, "HOST_A")).isNotNull();
        assertThat(status(act(app, "respond", "{\"comment\":\"Uploaded\"}", "HOST_A"))).isEqualTo("UNDER_REVIEW");
        assertThat(status(act(app, "withdraw", "{}", "HOST_A"))).isEqualTo("WITHDRAWN");
        assertThat(act(app, "withdraw", "{}", "HOST_A").getStatus()).isEqualTo(409);
    }

    // ---------------------------------------------------------------- helpers

    private String hostWithProperty(String host, String pincode) throws Exception {
        assertThat(call("PUT", "/api/v1/host/profile", "{\"hostType\":\"BUSINESS\",\"legalName\":\"" + host + " Pvt Ltd\",\"contactName\":\"C\","
                + "\"contactEmail\":\"c@example.com\",\"contactPhone\":\"+91 98765 43210\",\"pincode\":\"411001\"}", host).getStatus()).isEqualTo(200);
        MockHttpServletResponse r = call("POST", "/api/v1/host/properties", propertyJson(pincode), host);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(201);
        return data(r).get("id").asText();
    }

    private static String propertyJson(String pincode) {
        return "{\"name\":\"Mall\",\"propertyType\":\"SHOPPING_MALL\",\"address\":\"FC Road\",\"city\":\"Pune\",\"state\":\"MH\",\"pincode\":\""
                + pincode + "\",\"latitude\":18.52,\"longitude\":73.85,\"parkingTotal\":40,\"parkingOffered\":2,\"ownershipBasis\":\"OWNED\","
                + "\"expectedCapacityKw\":60,\"preferredChargerType\":\"DC\",\"preferredPowerKw\":30}";
    }

    private String createApplication(String propertyId, String host) throws Exception {
        MockHttpServletResponse r = call("POST", "/api/v1/host/properties/" + propertyId + "/applications", "{}", host);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(201);
        return data(r).get("id").asText();
    }

    private Map<String, String> uploadMandatoryDocs(String propertyId, String host) throws Exception {
        Map<String, String> ids = new LinkedHashMap<>();
        ids.put("OWNERSHIP_PROOF", upload("HOST_PROPERTY", propertyId, "OWNERSHIP_PROOF", "deed.pdf", PDF, host).get("id").asText());
        ids.put("ELECTRICITY_BILL", upload("HOST_PROPERTY", propertyId, "ELECTRICITY_BILL", "bill.pdf", PDF, host).get("id").asText());
        ids.put("PROPERTY_PHOTO", upload("HOST_PROPERTY", propertyId, "PROPERTY_PHOTO", "bay.png", PNG, host).get("id").asText());
        return ids;
    }

    private JsonNode upload(String ownerType, String ownerId, String type, String filename, byte[] content, String actor) throws Exception {
        return upload(ownerType, ownerId, type, filename, content, actor, 201);
    }

    /** Returns the created document, or null when the expected status is an error (asserted). */
    private JsonNode upload(String ownerType, String ownerId, String type, String filename, byte[] content, String actor, int expected) throws Exception {
        MockHttpServletResponse r = mockMvc.perform(multipart("/api/v1/documents").file(new MockMultipartFile("file", filename, "application/octet-stream", content))
                .param("ownerType", ownerType).param("ownerId", ownerId).param("documentTypeCode", type)
                .header("Authorization", "Bearer " + token(actor))).andReturn().getResponse();
        assertThat(r.getStatus()).as(filename + " " + r.getContentAsString()).isEqualTo(expected);
        return expected == 201 ? data(r) : null;
    }

    private void milestone(String appId, String type, String status, String notes, String actor, int expected) throws Exception {
        String body = "{\"status\":\"" + status + "\"" + (notes == null ? "" : ",\"notes\":\"" + notes + "\"") + "}";
        MockHttpServletResponse r = call("PUT", "/api/v1/host-applications/" + appId + "/milestones/" + type, body, actor);
        assertThat(r.getStatus()).as(type + " " + r.getContentAsString()).isEqualTo(expected);
    }

    private void discomAction(String requestId, String action, String actor) throws Exception {
        MockHttpServletResponse r = call("POST", "/api/v1/discom-requests/" + requestId + "/actions", "{\"action\":\"" + action + "\"}", actor);
        assertThat(r.getStatus()).as(action + " " + r.getContentAsString()).isEqualTo(200);
    }

    private MockHttpServletResponse act(String appId, String action, String body, String actor) throws Exception {
        return call("POST", "/api/v1/host-applications/" + appId + "/" + action, body, actor);
    }

    private String status(MockHttpServletResponse r) throws Exception {
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        return data(r).get("status").asText();
    }

    private String text(MockHttpServletResponse r, String field) throws Exception {
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        return data(r).get(field).asText();
    }

    private JsonNode data(MockHttpServletResponse r) throws Exception {
        assertThat(r.getStatus()).as(r.getContentAsString()).isBetween(200, 201);
        return objectMapper.readTree(r.getContentAsString()).get("data");
    }

    private MockHttpServletResponse get(String url, String actor) throws Exception {
        return call("GET", url, "", actor);
    }

    private MockHttpServletResponse call(String method, String url, String body, String actor) throws Exception {
        MockHttpServletRequestBuilder req = request(HttpMethod.valueOf(method), url).header("Authorization", "Bearer " + token(actor));
        if (body != null && !body.isEmpty()) {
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

    private void user(String key, Organization org, Role... roles) {
        users.put(key, userRepository.save(User.builder().email("h-" + key.toLowerCase() + "@orelse.test")
                .passwordHash(passwordEncoder.encode("password123")).fullName(key).organization(org).role(roles[0])
                .roles(new LinkedHashSet<>(List.of(roles))).enabled(true).status("ACTIVE").build()));
    }

    private DiscomRegion region(DiscomRegion parent, String level, String code) {
        return regionRepository.save(DiscomRegion.builder().discomId(d1.getId()).parentId(parent == null ? null : parent.getId())
                .level(level).code(code).name(code).build());
    }

    private void officer(String key, DiscomRegion r) {
        DiscomOfficer o = officerRepository.save(DiscomOfficer.builder().userId(users.get(key).getId()).discomId(d1.getId()).build());
        officerRegionRepository.save(DiscomOfficerRegion.builder().officerId(o.getId()).regionId(r.getId()).build());
    }

    private void clean() {
        cmsRepository.deleteAll();
        milestoneRepository.deleteAll();
        stepRepository.deleteAll();
        applicationRepository.findAll().stream().filter(a -> a.getPreviousApplicationId() != null).forEach(applicationRepository::delete);
        applicationRepository.deleteAll();
        siteRepository.findAll().forEach(s -> { if (s.getHostPropertyId() != null) { s.setHostPropertyId(null); siteRepository.save(s); } });
        propertyRepository.deleteAll();
        profileRepository.deleteAll();
        documentRepository.findAll().stream().filter(d -> d.getReplacesDocumentId() != null)
                .sorted(Comparator.comparing(d -> -d.getVersionNo())).forEach(documentRepository::delete);
        documentRepository.deleteAll();
        requirementRepository.deleteAll();
        historyRepository.deleteAll();
        requestRepository.deleteAll();
        connectionRepository.deleteAll();
        codeRepository.deleteAll();
        officerRegionRepository.deleteAll();
        officerRepository.deleteAll();
        pincodeRepository.deleteAll();
        regionRepository.findAll().stream().filter(r -> r.getParentId() != null && regionRepository.findAll().stream()
                .noneMatch(x -> r.getId().equals(x.getParentId()))).forEach(regionRepository::delete);
        regionRepository.findAll().stream().filter(r -> r.getParentId() != null).forEach(regionRepository::delete);
        regionRepository.deleteAll();
        discomRepository.deleteAll();
        auditLogRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        invitationRepository.deleteAll();
        notificationUserStateRepository.deleteAll();
        notificationRepository.deleteAll();
        outboxRepository.deleteAll();
        financeSyncRepository.deleteAll();
        meterReadingRepository.deleteAll();
        sessionRepository.deleteAll();
        fleetDriverRepository.deleteAll();
        fleetVehicleRepository.deleteAll();
        userFleetAccessRepository.deleteAll();
        fleetRepository.deleteAll();
        vehicleRepository.deleteAll();
        connectorRepository.deleteAll();
        chargerRepository.deleteAll();
        stationRepository.deleteAll();
        tariffRepository.findAll().stream().filter(t -> t.getTariffCode().startsWith("H-")).forEach(tariffRepository::delete);
        userSiteAccessRepository.deleteAll();
        siteRepository.deleteAll();
        userRepository.deleteAll();
        ruleRepository.deleteAll();
        roleRepository.deleteAll();
        permissionRepository.deleteAll();
        organizationRepository.deleteAll();
    }
}
