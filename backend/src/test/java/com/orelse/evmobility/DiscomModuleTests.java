package com.orelse.evmobility;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orelse.evmobility.modules.audit.repository.AuditLogRepository;
import com.orelse.evmobility.modules.auth.entity.*;
import com.orelse.evmobility.modules.auth.repository.*;
import com.orelse.evmobility.modules.discom.entity.*;
import com.orelse.evmobility.modules.discom.repository.*;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.*;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Phase 3 DISCOM module: permission and resource-scope checks for every role, cross-organization
 * and cross-region isolation, validation and workflow rules. Uses the real V10-V13 role matrix.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DiscomModuleTests {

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
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private DiscomRepository discomRepository;
    @Autowired private DiscomRegionRepository regionRepository;
    @Autowired private DiscomRegionPincodeRepository pincodeRepository;
    @Autowired private DiscomOfficerRepository officerRepository;
    @Autowired private DiscomOfficerRegionRepository officerRegionRepository;
    @Autowired private DiscomConfigCodeRepository codeRepository;
    @Autowired private DiscomIntegrationConfigRepository integrationRepository;
    @Autowired private DiscomTariffProfileRepository tariffRepository;
    @Autowired private ElectricityConnectionRepository connectionRepository;
    @Autowired private UtilityMeterRepository meterRepository;
    @Autowired private UtilityMeterReadingRepository readingRepository;
    @Autowired private DiscomRequestRepository requestRepository;
    @Autowired private WorkflowHistoryRepository historyRepository;

    private Organization org1, org2;
    private Site site1A, site1B, site2A;
    private Discom d1, d2;
    private DiscomRegion z1, c1, c2, z9;
    private final Map<String, User> users = new HashMap<>();
    private final Map<String, String> tokens = new HashMap<>();

    @BeforeEach
    void setup() {
        clean();
        org1 = organizationRepository.save(Organization.builder().orgCode("D-ORG-1").name("Org 1").build());
        org2 = organizationRepository.save(Organization.builder().orgCode("D-ORG-2").name("Org 2").build());
        Map<String, Permission> perms = new HashMap<>();
        for (String p : Phase2VerificationTests.ALL_PERMISSIONS) {
            perms.put(p, permissionRepository.save(Permission.builder().name(p).module("X").description(p).build()));
        }
        Map<String, Role> roles = new HashMap<>();
        Phase2VerificationTests.MATRIX.forEach((name, list) -> roles.put(name, roleRepository.save(Role.builder().name(name)
                .description(name).permissions(new LinkedHashSet<>(list.stream().map(perms::get).toList())).build())));

        site1A = site("D-S1A", org1);
        site1B = site("D-S1B", org1);
        site2A = site("D-S2A", org2);

        user("SUPER", roles.get("SUPER_ADMIN"), org1);
        user("OA1", roles.get("ORGANIZATION_ADMIN"), org1);
        user("OA2", roles.get("ORGANIZATION_ADMIN"), org2);
        user("CPO1", roles.get("CPO_ADMIN"), org1);
        user("SM1", roles.get("SITE_MANAGER"), org1);
        user("EVO1", roles.get("EV_OPERATOR"), org1);
        user("AUD1", roles.get("AUDITOR"), org1);
        user("FV1", roles.get("FINANCE_VIEWER"), org1);
        user("HOST", roles.get("HOST"), null);
        user("DRIVER", roles.get("DRIVER"), null);
        user("OFF_C1", roles.get("DISCOM_OFFICER"), null);
        user("OFF_Z1", roles.get("DISCOM_OFFICER"), null);
        user("OFF_D2", roles.get("DISCOM_OFFICER"), null);
        user("OFF_NONE", roles.get("DISCOM_OFFICER"), org1);
        for (String r : List.of("SM1", "EVO1")) {
            userSiteAccessRepository.save(UserSiteAccess.builder().user(users.get(r)).site(site1A).build());
        }

        d1 = discomRepository.save(Discom.builder().code("D-MH").name("Maharashtra DISCOM").stateCode("MH").build());
        d2 = discomRepository.save(Discom.builder().code("D-KA").name("Karnataka DISCOM").stateCode("KA").build());
        z1 = region(d1, null, "ZONE", "Z1");
        c1 = region(d1, z1, "CIRCLE", "C1");
        c2 = region(d1, z1, "CIRCLE", "C2");
        z9 = region(d2, null, "ZONE", "Z9");
        // Different vocabularies per DISCOM: nothing is hard-coded.
        code(d1, "CONNECTION_TYPE", "LT-COMM");
        code(d1, "CONSUMER_CATEGORY", "LT-X-EV");
        code(d1, "REQUEST_TYPE", "LOAD_ENH");
        code(d1, "METER_TYPE", "CT-3P");
        code(d2, "CONNECTION_TYPE", "HT-EV");
        code(d2, "CONSUMER_CATEGORY", "HT-2C");
        officer("OFF_C1", d1, c1);
        officer("OFF_Z1", d1, z1);
        officer("OFF_D2", d2, z9);
    }

    @AfterEach
    void tearDown() {
        clean();
    }

    // ---------------------------------------------------------------- master data

    @Test
    void discomMasterDataIsManagedBySuperAdminOnly() throws Exception {
        String body = "{\"code\":\"D-TN\",\"name\":\"Tamil Nadu DISCOM\",\"stateCode\":\"TN\"}";
        for (String actor : List.of("OA1", "CPO1", "OFF_C1", "AUD1")) {
            assertThat(call("POST", "/api/v1/discoms", body, actor).getStatus()).as(actor).isEqualTo(403);
        }
        assertThat(call("POST", "/api/v1/discoms", body, "SUPER").getStatus()).isEqualTo(201);
        assertThat(call("POST", "/api/v1/discoms", body, "SUPER").getStatus()).as("duplicate code").isEqualTo(409);
        assertThat(call("POST", "/api/v1/discoms", "{\"code\":\"bad code\",\"name\":\"x\",\"stateCode\":\"TN\"}", "SUPER").getStatus()).isEqualTo(400);
        assertThat(call("POST", "/api/v1/discoms/" + d1.getId() + "/regions",
                "{\"level\":\"CIRCLE\",\"code\":\"C3\",\"name\":\"x\",\"parentId\":\"" + z1.getId() + "\"}", "OA1").getStatus()).isEqualTo(403);
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "DISCOM_CREATED".equals(a.getAction()));
    }

    @Test
    void regionHierarchyIsValidated() throws Exception {
        assertThat(call("POST", "/api/v1/discoms/" + d1.getId() + "/regions",
                "{\"level\":\"ZONE\",\"code\":\"Z2\",\"name\":\"x\",\"parentId\":\"" + c1.getId() + "\"}", "SUPER").getStatus())
                .as("a ZONE under a CIRCLE").isEqualTo(400);
        assertThat(call("POST", "/api/v1/discoms/" + d1.getId() + "/regions",
                "{\"level\":\"DIVISION\",\"code\":\"DV1\",\"name\":\"x\",\"parentId\":\"" + z9.getId() + "\"}", "SUPER").getStatus())
                .as("parent from another DISCOM").isEqualTo(400);
        assertThat(call("PUT", "/api/v1/discoms/" + d1.getId() + "/regions/" + z1.getId(),
                "{\"level\":\"ZONE\",\"code\":\"Z1\",\"name\":\"x\",\"parentId\":\"" + z1.getId() + "\"}", "SUPER").getStatus())
                .as("self parent").isEqualTo(400);
        assertThat(call("POST", "/api/v1/discoms/" + d1.getId() + "/regions/" + c1.getId() + "/pincodes", "{\"pincode\":\"012345\"}", "SUPER").getStatus())
                .isEqualTo(400);
        assertThat(call("POST", "/api/v1/discoms/" + d1.getId() + "/regions/" + c1.getId() + "/pincodes", "{\"pincode\":\"411001\"}", "SUPER").getStatus())
                .isEqualTo(201);
    }

    @Test
    void officersSeeOnlyTheirOwnDiscom() throws Exception {
        assertThat(ids(call("GET", "/api/v1/discoms", "", "OFF_D2"))).containsExactly(d2.getId().toString());
        assertThat(call("GET", "/api/v1/discoms/" + d1.getId(), "", "OFF_D2").getStatus()).isEqualTo(404);
        assertThat(call("GET", "/api/v1/discoms/" + d1.getId() + "/officers", "", "OFF_D2").getStatus()).isEqualTo(404);
        assertThat(call("GET", "/api/v1/discoms/" + d1.getId() + "/officers", "", "OA1").getStatus()).isEqualTo(403);
        assertThat(call("GET", "/api/v1/discoms/" + d1.getId() + "/officers", "", "AUD1").getStatus()).isEqualTo(200);
        assertThat(ids(call("GET", "/api/v1/discoms", "", "OFF_NONE"))).isEmpty();
        for (String actor : List.of("HOST", "DRIVER", "FV1")) {
            assertThat(call("GET", "/api/v1/discoms", "", actor).getStatus()).as(actor).isEqualTo(403);
        }
    }

    @Test
    void codesAreConfiguredPerDiscomAndNotHardCoded() throws Exception {
        // D-KA's codes are not valid for D-MH, and vice versa.
        assertThat(createConnection("OA1", d1, c2, site1B, "C-1", "HT-EV", "LT-X-EV").getStatus()).isEqualTo(400);
        assertThat(createConnection("OA1", d2, z9, site1B, "C-1", "HT-EV", "HT-2C").getStatus()).isEqualTo(201);
        assertThat(createConnection("OA1", d1, c2, site1B, "C-1", "LT-COMM", "LT-X-EV").getStatus())
                .as("same consumer number, different DISCOM").isEqualTo(201);
        assertThat(createConnection("OA1", d1, c2, site1B, "C-1", "LT-COMM", "LT-X-EV").getStatus())
                .as("duplicate consumer number within DISCOM").isEqualTo(409);
        assertThat(createConnection("OA1", d1, z9, site1B, "C-2", "LT-COMM", "LT-X-EV").getStatus())
                .as("region of another DISCOM").isEqualTo(400);
    }

    // ---------------------------------------------------------------- connection scope

    @Test
    void connectionsAreIsolatedByOrganizationSiteAndRegion() throws Exception {
        UUID conn1 = id(createConnection("OA1", d1, c2, site1B, "ORG1-SITE1B", "LT-COMM", "LT-X-EV"));
        UUID conn1A = id(createConnection("OA1", d1, c1, site1A, "ORG1-SITE1A", "LT-COMM", "LT-X-EV"));
        UUID conn2 = id(createConnection("OA2", d1, c1, site2A, "ORG2-SITE2A", "LT-COMM", "LT-X-EV"));

        Map<String, Set<UUID>> expected = new LinkedHashMap<>();
        expected.put("SUPER", Set.of(conn1, conn1A, conn2));
        expected.put("OA1", Set.of(conn1, conn1A));
        expected.put("CPO1", Set.of(conn1, conn1A));
        expected.put("AUD1", Set.of(conn1, conn1A));
        expected.put("OA2", Set.of(conn2));
        expected.put("SM1", Set.of(conn1A));
        expected.put("EVO1", Set.of(conn1A));
        expected.put("OFF_C1", Set.of(conn1A, conn2));
        expected.put("OFF_Z1", Set.of(conn1, conn1A, conn2));
        expected.put("OFF_D2", Set.of());
        expected.put("OFF_NONE", Set.of());
        Set<UUID> all = Set.of(conn1, conn1A, conn2);
        for (var e : expected.entrySet()) {
            assertThat(listIds("/api/v1/electricity-connections?size=100", e.getKey())).as("list " + e.getKey()).isEqualTo(e.getValue());
            for (UUID c : all) {
                int status = call("GET", "/api/v1/electricity-connections/" + c, "", e.getKey()).getStatus();
                assertThat(status).as(e.getKey() + " GET " + c).isEqualTo(e.getValue().contains(c) ? 200 : 404);
                int meters = call("GET", "/api/v1/electricity-connections/" + c + "/meters", "", e.getKey()).getStatus();
                if (meters != 403) {
                    assertThat(meters).as(e.getKey() + " meters " + c).isEqualTo(e.getValue().contains(c) ? 200 : 404);
                }
            }
        }
        for (String actor : List.of("HOST", "DRIVER", "FV1")) {
            assertThat(call("GET", "/api/v1/electricity-connections", "", actor).getStatus()).as(actor).isEqualTo(403);
        }
    }

    @Test
    void connectionWritesStayInsideTheTenant() throws Exception {
        UUID conn2 = id(createConnection("OA2", d1, c1, site2A, "ORG2-ONLY", "LT-COMM", "LT-X-EV"));
        assertThat(call("PUT", "/api/v1/electricity-connections/" + conn2, "{\"sanctionedLoadKw\":999}", "OA1").getStatus()).isEqualTo(404);
        assertThat(createConnection("OA1", d1, c1, site2A, "FOREIGN-SITE", "LT-COMM", "LT-X-EV").getStatus()).as("site of org2").isEqualTo(400);
        String crossOrg = connectionJson(d1, c1, null, "X-ORG", "LT-COMM", "LT-X-EV").replace("{", "{\"organizationId\":\"" + org2.getId() + "\",");
        assertThat(call("POST", "/api/v1/electricity-connections", crossOrg, "CPO1").getStatus()).isEqualTo(403);
        for (String actor : List.of("SM1", "EVO1", "AUD1", "OFF_C1")) {
            assertThat(createConnection(actor, d1, c1, site1A, "NOPE-" + actor, "LT-COMM", "LT-X-EV").getStatus()).as(actor).isEqualTo(403);
            assertThat(call("PUT", "/api/v1/electricity-connections/" + conn2, "{\"sanctionedLoadKw\":5}", actor).getStatus()).as(actor).isIn(403, 404);
        }
        assertThat(connectionRepository.findById(conn2).orElseThrow().getSanctionedLoadKw()).isEqualByComparingTo("100");
    }

    @Test
    void connectionStatusTransitionsAreValidated() throws Exception {
        UUID conn = id(createConnection("OA1", d1, c1, site1A, "ST-1", "LT-COMM", "LT-X-EV"));
        assertThat(call("PUT", "/api/v1/electricity-connections/" + conn, "{\"status\":\"ACTIVE\"}", "OA1").getStatus())
                .as("ACTIVE needs energizedOn").isEqualTo(400);
        assertThat(call("PUT", "/api/v1/electricity-connections/" + conn, "{\"status\":\"DISCONNECTED\"}", "OA1").getStatus())
                .as("APPLIED -> DISCONNECTED").isEqualTo(400);
        assertThat(call("PUT", "/api/v1/electricity-connections/" + conn,
                "{\"status\":\"ACTIVE\",\"appliedOn\":\"2026-01-10\",\"energizedOn\":\"2026-01-05\"}", "OA1").getStatus())
                .as("energized before applied").isEqualTo(400);
        assertThat(call("PUT", "/api/v1/electricity-connections/" + conn,
                "{\"status\":\"ACTIVE\",\"appliedOn\":\"2026-01-05\",\"energizedOn\":\"2026-01-10\"}", "OA1").getStatus()).isEqualTo(200);
        assertThat(call("PUT", "/api/v1/electricity-connections/" + conn, "{\"status\":\"CLOSED\"}", "OA1").getStatus()).isEqualTo(200);
        assertThat(call("PUT", "/api/v1/electricity-connections/" + conn, "{\"status\":\"ACTIVE\"}", "OA1").getStatus()).isEqualTo(409);
        assertThat(call("PUT", "/api/v1/electricity-connections/" + conn, "{\"phase\":2}", "OA1").getStatus()).isIn(400, 409);
    }

    // ---------------------------------------------------------------- meters, readings, consumption

    @Test
    void metersAndReadingsAreValidatedAndScoped() throws Exception {
        UUID conn1 = id(createConnection("OA1", d1, c2, site1B, "M-ORG1", "LT-COMM", "LT-X-EV"));
        UUID conn2 = id(createConnection("OA2", d1, c1, site2A, "M-ORG2", "LT-COMM", "LT-X-EV"));
        UUID m1 = id(call("POST", "/api/v1/electricity-connections/" + conn1 + "/meters",
                "{\"meterNumber\":\"MTR-1\",\"meterTypeCode\":\"CT-3P\",\"multiplyingFactor\":2,\"installedOn\":\"2026-01-01\"}", "OA1"));
        assertThat(call("POST", "/api/v1/electricity-connections/" + conn1 + "/meters",
                "{\"meterNumber\":\"MTR-1\",\"meterTypeCode\":\"CT-3P\"}", "OA1").getStatus()).as("duplicate meter").isEqualTo(409);
        assertThat(call("POST", "/api/v1/electricity-connections/" + conn1 + "/meters",
                "{\"meterNumber\":\"MTR-X\",\"meterTypeCode\":\"NOT-A-CODE\"}", "OA1").getStatus()).isEqualTo(400);
        UUID m2 = id(call("POST", "/api/v1/electricity-connections/" + conn2 + "/meters",
                "{\"meterNumber\":\"MTR-2\",\"meterTypeCode\":\"CT-3P\"}", "OA2"));

        assertThat(reading(m1, "2026-02-01T00:00:00Z", "100", "OA1")).isEqualTo(201);
        assertThat(reading(m1, "2026-03-01T00:00:00Z", "90", "OA1")).as("register decreased").isEqualTo(400);
        assertThat(reading(m1, "2026-03-01T00:00:00Z", "160", "OA1")).isEqualTo(201);
        assertThat(reading(m1, "2026-03-01T00:00:00Z", "160", "OA1")).as("duplicate").isEqualTo(409);
        assertThat(reading(m1, "2099-01-01T00:00:00Z", "999", "OA1")).as("future").isEqualTo(400);
        assertThat(reading(m1, "2025-06-01T00:00:00Z", "1", "OA1")).as("before installation").isEqualTo(400);

        // DISCOM officer of the region may record readings; outside the region it cannot even see the meter.
        assertThat(reading(m2, "2026-02-01T00:00:00Z", "10", "OFF_C1")).isEqualTo(201);
        assertThat(reading(m1, "2026-04-01T00:00:00Z", "170", "OFF_C1")).isEqualTo(404);
        assertThat(reading(m1, "2026-04-01T00:00:00Z", "170", "OA2")).isEqualTo(404);
        assertThat(reading(m1, "2026-04-01T00:00:00Z", "170", "AUD1")).isEqualTo(403);
        assertThat(call("GET", "/api/v1/utility-meters/" + m1 + "/readings", "", "OA2").getStatus()).isEqualTo(404);
        assertThat(call("GET", "/api/v1/utility-meters/" + m1 + "/readings", "", "AUD1").getStatus()).isEqualTo(200);

        JsonNode consumption = data(call("GET", "/api/v1/electricity-connections/" + conn1
                + "/consumption?from=2026-01-15T00:00:00Z&to=2026-03-15T00:00:00Z", "", "OA1"));
        assertThat(consumption.get("totalKwh").decimalValue()).as("(160-100) x MF 2").isEqualByComparingTo("120");
        assertThat(call("GET", "/api/v1/electricity-connections/" + conn1
                + "/consumption?from=2026-03-15T00:00:00Z&to=2026-01-15T00:00:00Z", "", "OA1").getStatus()).isEqualTo(400);
    }

    @Test
    void csvImportIsAllOrNothing() throws Exception {
        UUID conn = id(createConnection("OA1", d1, c1, site1A, "CSV-1", "LT-COMM", "LT-X-EV"));
        UUID m = id(call("POST", "/api/v1/electricity-connections/" + conn + "/meters", "{\"meterNumber\":\"CSV-M\",\"meterTypeCode\":\"CT-3P\"}", "OA1"));
        String good = "reading_at,kwh,kvah,kvarh,max_demand_kva\n2026-01-01T00:00:00Z,10,11,1,5\n2026-02-01T00:00:00Z,20,,,\n2026-03-01T00:00:00Z,35,,,6\n";
        assertThat(upload(m, good, "OA1").getStatus()).isEqualTo(200);
        assertThat(readingRepository.findAll()).hasSize(3);
        String bad = "reading_at,kwh\n2026-04-01T00:00:00Z,40\n2026-05-01T00:00:00Z,30\n";
        MockHttpServletResponse res = upload(m, bad, "OA1");
        assertThat(res.getStatus()).isEqualTo(400);
        assertThat(res.getContentAsString()).contains("No readings were imported");
        assertThat(readingRepository.findAll()).as("nothing from the rejected file").hasSize(3);
        assertThat(upload(m, "kwh,reading_at\n1,2026-06-01T00:00:00Z\n", "OA1").getStatus()).isEqualTo(400);
        assertThat(upload(m, "reading_at,kwh\nnot-a-date,5\n", "OA1").getStatus()).isEqualTo(400);
        assertThat(upload(m, good, "OA2").getStatus()).isEqualTo(404);
        assertThat(upload(m, good, "AUD1").getStatus()).isEqualTo(403);
    }

    // ---------------------------------------------------------------- tariff profiles

    @Test
    void tariffProfilesAreMaintainedByTheDiscomsOwnOfficers() throws Exception {
        String t1 = "{\"categoryCode\":\"LT-X-EV\",\"effectiveFrom\":\"2026-04-01\",\"effectiveTo\":\"2027-03-31\","
                + "\"components\":{\"energyChargePerKwh\":7.25,\"fixedChargePerKvaMonth\":150},\"sourceReference\":\"MERC order 2026\"}";
        assertThat(call("POST", "/api/v1/discoms/" + d1.getId() + "/tariff-profiles", t1, "OFF_D2").getStatus()).as("other DISCOM").isEqualTo(403);
        assertThat(call("POST", "/api/v1/discoms/" + d1.getId() + "/tariff-profiles", t1, "OA1").getStatus()).isEqualTo(403);
        assertThat(call("POST", "/api/v1/discoms/" + d1.getId() + "/tariff-profiles", t1, "OFF_C1").getStatus()).isEqualTo(201);
        String overlapping = t1.replace("2026-04-01", "2027-01-01").replace("2027-03-31", "2027-12-31");
        assertThat(call("POST", "/api/v1/discoms/" + d1.getId() + "/tariff-profiles", overlapping, "OFF_Z1").getStatus()).isEqualTo(409);
        String next = t1.replace("2026-04-01", "2027-04-01").replace("\"effectiveTo\":\"2027-03-31\",", "");
        assertThat(call("POST", "/api/v1/discoms/" + d1.getId() + "/tariff-profiles", next, "OFF_Z1").getStatus()).isEqualTo(201);
        assertThat(call("POST", "/api/v1/discoms/" + d1.getId() + "/tariff-profiles",
                next.replace("2027-04-01", "2030-01-01"), "OFF_Z1").getStatus()).as("open-ended overlap").isEqualTo(409);
        assertThat(call("POST", "/api/v1/discoms/" + d1.getId() + "/tariff-profiles",
                t1.replace("LT-X-EV", "HT-2C").replace("2026-04-01", "2030-01-01").replace("2027-03-31", "2030-12-31"), "OFF_C1").getStatus())
                .as("category of another DISCOM").isEqualTo(400);
        assertThat(call("POST", "/api/v1/discoms/" + d1.getId() + "/tariff-profiles",
                t1.replace("{\"energyChargePerKwh\":7.25,\"fixedChargePerKvaMonth\":150}", "[1,2]").replace("2026-04-01", "2031-01-01").replace("2027-03-31", "2031-12-31"),
                "OFF_C1").getStatus()).as("components must be an object").isEqualTo(400);
        assertThat(call("GET", "/api/v1/discoms/" + d1.getId() + "/tariff-profiles", "", "AUD1").getStatus()).isEqualTo(200);
        assertThat(call("GET", "/api/v1/discoms/" + d1.getId() + "/tariff-profiles", "", "SM1").getStatus()).isEqualTo(403);
    }

    // ---------------------------------------------------------------- requests and workflow

    @Test
    void requestWorkflowEnforcesSidesStatesAndRegions() throws Exception {
        UUID conn = id(createConnection("OA1", d1, c2, site1B, "WF-1", "LT-COMM", "LT-X-EV"));
        String create = "{\"discomId\":\"" + d1.getId() + "\",\"regionId\":\"" + c2.getId() + "\",\"connectionId\":\"" + conn
                + "\",\"requestTypeCode\":\"LOAD_ENH\",\"title\":\"Raise load to 150 kW\",\"requestedLoadKw\":150}";
        assertThat(call("POST", "/api/v1/discom-requests", create, "OFF_Z1").getStatus()).as("officers do not create").isEqualTo(403);
        assertThat(call("POST", "/api/v1/discom-requests", create.replace("LOAD_ENH", "HT-EV"), "OA1").getStatus()).isEqualTo(400);
        UUID req = id(call("POST", "/api/v1/discom-requests", create, "OA1"));

        assertThat(act(req, "ACKNOWLEDGE", null, "OFF_Z1")).as("still DRAFT").isEqualTo(400);
        assertThat(act(req, "SUBMIT", null, "OA1")).isEqualTo(200);
        assertThat(act(req, "ACKNOWLEDGE", null, "OFF_C1")).as("region C2 is outside C1").isEqualTo(404);
        assertThat(act(req, "ACKNOWLEDGE", null, "OFF_D2")).isEqualTo(404);
        assertThat(act(req, "ACKNOWLEDGE", null, "OA1")).as("requester cannot decide").isEqualTo(403);
        assertThat(act(req, "ACKNOWLEDGE", null, "OFF_Z1")).isEqualTo(200);
        assertThat(act(req, "APPROVE", null, "OFF_Z1")).as("not under review yet").isEqualTo(400);
        assertThat(act(req, "START_REVIEW", null, "OFF_Z1")).isEqualTo(200);
        assertThat(act(req, "REQUEST_INFO", null, "OFF_Z1")).as("comment required").isEqualTo(400);
        assertThat(act(req, "REQUEST_INFO", "Send the load calculation", "OFF_Z1")).isEqualTo(200);
        assertThat(act(req, "RESPOND", "Attached in portal", "OA2")).isEqualTo(404);
        assertThat(act(req, "RESPOND", "Load calculation sent by post", "OA1")).isEqualTo(200);
        assertThat(act(req, "APPROVE", "Approved vide letter 42", "OFF_Z1")).isEqualTo(200);
        assertThat(act(req, "CANCEL", "late", "OA1")).as("cannot cancel after decision").isEqualTo(400);
        assertThat(act(req, "CLOSE", null, "OFF_Z1")).isEqualTo(200);

        JsonNode detail = data(call("GET", "/api/v1/discom-requests/" + req, "", "OA1"));
        assertThat(detail.get("status").asText()).isEqualTo("CLOSED");
        assertThat(detail.get("history")).hasSize(8);
        assertThat(detail.get("decisionComment").asText()).isEqualTo("Approved vide letter 42");
        assertThat(connectionRepository.findById(conn).orElseThrow().getSanctionedLoadKw())
                .as("approval never changes the connection automatically").isEqualByComparingTo("100");
        assertThat(auditLogRepository.findAll()).extracting(a -> a.getAction())
                .contains("DISCOM_REQUEST_CREATED", "DISCOM_REQUEST_SUBMIT", "DISCOM_REQUEST_APPROVE", "DISCOM_REQUEST_CLOSE");

        for (String actor : List.of("OA2", "SM1", "OFF_C1", "OFF_D2", "OFF_NONE")) {
            assertThat(call("GET", "/api/v1/discom-requests/" + req, "", actor).getStatus()).as(actor).isEqualTo(404);
            assertThat(listIds("/api/v1/discom-requests?size=100", actor)).as(actor).doesNotContain(req);
        }
        assertThat(call("GET", "/api/v1/discom-requests/" + req, "", "AUD1").getStatus()).isEqualTo(200);
        assertThat(call("GET", "/api/v1/discom-requests", "", "HOST").getStatus()).isEqualTo(403);
        assertThat(act(req, "CLOSE", null, "AUD1")).isEqualTo(403);
    }

    @Test
    void siteManagerRequestsAreLimitedToAssignedSites() throws Exception {
        String base = "{\"discomId\":\"" + d1.getId() + "\",\"regionId\":\"" + c1.getId() + "\",\"requestTypeCode\":\"LOAD_ENH\",\"title\":\"t\",";
        assertThat(call("POST", "/api/v1/discom-requests", base + "\"siteId\":\"" + site1B.getId() + "\"}", "SM1").getStatus()).isEqualTo(403);
        assertThat(call("POST", "/api/v1/discom-requests", base + "\"siteId\":\"" + site1A.getId() + "\"}", "SM1").getStatus()).isEqualTo(201);
        assertThat(call("POST", "/api/v1/discom-requests", base + "\"siteId\":\"" + site2A.getId() + "\"}", "OA1").getStatus()).isEqualTo(400);
    }

    // ---------------------------------------------------------------- integration

    @Test
    void onlyTheManualAdapterCanBeConfiguredAndNoSecretIsStored() throws Exception {
        String url = "/api/v1/discoms/" + d1.getId() + "/integration";
        assertThat(call("PUT", url, "{\"adapterType\":\"REST\"}", "SUPER").getStatus()).isEqualTo(400);
        assertThat(call("PUT", url, "{\"adapterType\":\"DOCUMENT\"}", "SUPER").getStatus()).isEqualTo(400);
        assertThat(call("PUT", url, "{\"adapterType\":\"MANUAL\",\"credentialRef\":\"sk_live_abc123\"}", "SUPER").getStatus()).isEqualTo(400);
        assertThat(call("PUT", url, "{\"adapterType\":\"MANUAL\",\"credentialRef\":\"DISCOM_MH_API_KEY\"}", "OA1").getStatus()).isEqualTo(403);
        MockHttpServletResponse ok = call("PUT", url, "{\"adapterType\":\"MANUAL\",\"credentialRef\":\"DISCOM_MH_API_KEY\"}", "SUPER");
        assertThat(ok.getStatus()).isEqualTo(200);
        JsonNode cfg = data(call("GET", url, "", "OFF_C1"));
        assertThat(cfg.get("adapterType").asText()).isEqualTo("MANUAL");
        assertThat(cfg.get("submitsElectronically").asBoolean()).isFalse();
        assertThat(cfg.get("syncsStatus").asBoolean()).isFalse();
        assertThat(call("GET", url, "", "OFF_D2").getStatus()).isEqualTo(404);
    }

    // ---------------------------------------------------------------- every endpoint guarded

    @Test
    void everyDiscomEndpointHasAPreAuthorizeRule() {
        List<String> unguarded = new ArrayList<>();
        for (Class<?> controller : List.of(com.orelse.evmobility.modules.discom.controller.DiscomController.class,
                com.orelse.evmobility.modules.discom.controller.ElectricityConnectionController.class,
                com.orelse.evmobility.modules.discom.controller.DiscomRequestController.class)) {
            for (Method m : controller.getDeclaredMethods()) {
                boolean mapped = m.isAnnotationPresent(GetMapping.class) || m.isAnnotationPresent(PostMapping.class)
                        || m.isAnnotationPresent(PutMapping.class) || m.isAnnotationPresent(DeleteMapping.class)
                        || m.isAnnotationPresent(PatchMapping.class) || m.isAnnotationPresent(RequestMapping.class);
                if (mapped && !m.isAnnotationPresent(PreAuthorize.class)) {
                    unguarded.add(controller.getSimpleName() + "." + m.getName());
                }
            }
        }
        assertThat(unguarded).isEmpty();
    }

    // ---------------------------------------------------------------- helpers

    private MockHttpServletResponse createConnection(String actor, Discom d, DiscomRegion r, Site s, String consumer, String type, String cat) throws Exception {
        return call("POST", "/api/v1/electricity-connections", connectionJson(d, r, s, consumer, type, cat), actor);
    }

    private String connectionJson(Discom d, DiscomRegion r, Site s, String consumer, String type, String cat) {
        return "{\"discomId\":\"" + d.getId() + "\"," + (r != null ? "\"regionId\":\"" + r.getId() + "\"," : "")
                + (s != null ? "\"siteId\":\"" + s.getId() + "\"," : "")
                + "\"consumerNumber\":\"" + consumer + "\",\"connectionTypeCode\":\"" + type + "\",\"consumerCategoryCode\":\"" + cat
                + "\",\"supplyVoltageKv\":0.415,\"phase\":3,\"sanctionedLoadKw\":100}";
    }

    private int reading(UUID meter, String at, String kwh, String actor) throws Exception {
        return call("POST", "/api/v1/utility-meters/" + meter + "/readings", "{\"readingAt\":\"" + at + "\",\"kwh\":" + kwh + "}", actor).getStatus();
    }

    private int act(UUID req, String action, String comment, String actor) throws Exception {
        String body = "{\"action\":\"" + action + "\"" + (comment != null ? ",\"comment\":\"" + comment + "\"" : "") + "}";
        return call("POST", "/api/v1/discom-requests/" + req + "/actions", body, actor).getStatus();
    }

    private MockHttpServletResponse upload(UUID meter, String csv, String actor) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "readings.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        return mockMvc.perform(multipart("/api/v1/utility-meters/" + meter + "/readings/import").file(file)
                .header("Authorization", "Bearer " + token(actor))).andReturn().getResponse();
    }

    private JsonNode data(MockHttpServletResponse res) throws Exception {
        assertThat(res.getStatus()).as(res.getContentAsString()).isLessThan(300);
        return objectMapper.readTree(res.getContentAsString()).get("data");
    }

    private UUID id(MockHttpServletResponse res) throws Exception {
        return UUID.fromString(data(res).get("id").asText());
    }

    private List<String> ids(MockHttpServletResponse res) throws Exception {
        List<String> out = new ArrayList<>();
        data(res).forEach(n -> out.add(n.get("id").asText()));
        return out;
    }

    private Set<UUID> listIds(String url, String actor) throws Exception {
        Set<UUID> out = new HashSet<>();
        data(call("GET", url, "", actor)).get("content").forEach(n -> out.add(UUID.fromString(n.get("id").asText())));
        return out;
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

    private void user(String key, Role role, Organization org) {
        users.put(key, userRepository.save(User.builder().email("d-" + key.toLowerCase() + "@orelse.test")
                .passwordHash(passwordEncoder.encode("password123")).fullName(key).organization(org).role(role)
                .roles(new LinkedHashSet<>(List.of(role))).enabled(true).status("ACTIVE").build()));
    }

    private Site site(String code, Organization org) {
        return siteRepository.save(Site.builder().siteCode(code).name(code).address("A").city("Pune").state("MH").postalCode("411001")
                .latitude(new BigDecimal("18.5")).longitude(new BigDecimal("73.8")).totalGridCapacityKw(new BigDecimal("200"))
                .status(SiteStatus.ACTIVE).organization(org).build());
    }

    private DiscomRegion region(Discom d, DiscomRegion parent, String level, String code) {
        return regionRepository.save(DiscomRegion.builder().discomId(d.getId()).parentId(parent == null ? null : parent.getId())
                .level(level).code(code).name(code).build());
    }

    private void code(Discom d, String type, String code) {
        codeRepository.save(DiscomConfigCode.builder().discomId(d.getId()).codeType(type).code(code).label(code).build());
    }

    private void officer(String key, Discom d, DiscomRegion r) {
        DiscomOfficer o = officerRepository.save(DiscomOfficer.builder().userId(users.get(key).getId()).discomId(d.getId()).build());
        officerRegionRepository.save(DiscomOfficerRegion.builder().officerId(o.getId()).regionId(r.getId()).build());
    }

    private void clean() {
        historyRepository.deleteAll();
        requestRepository.deleteAll();
        readingRepository.deleteAll();
        meterRepository.deleteAll();
        connectionRepository.deleteAll();
        tariffRepository.deleteAll();
        integrationRepository.deleteAll();
        codeRepository.deleteAll();
        officerRegionRepository.deleteAll();
        officerRepository.deleteAll();
        pincodeRepository.deleteAll();
        regionRepository.findAll().stream().filter(r -> r.getParentId() != null).forEach(regionRepository::delete);
        regionRepository.deleteAll();
        discomRepository.deleteAll();
        auditLogRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        userSiteAccessRepository.deleteAll();
        siteRepository.deleteAll();
        userRepository.deleteAll();
        roleRepository.deleteAll();
        permissionRepository.deleteAll();
        organizationRepository.deleteAll();
    }
}
