package com.orelse.evmobility.migration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.flywaydb.core.api.output.ValidateResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs the real Flyway migrations against PostgreSQL (the unit-test profile uses H2
 * with Flyway disabled, so it cannot catch migration errors).
 *
 * <p>Opt-in: runs only when {@code MIGRATION_TEST_PG_URL} is set, e.g.
 * {@code jdbc:postgresql://localhost:5432/}. It only ever creates and drops databases
 * named {@code orelse_migration_test} and {@code orelse_upgrade_test}.
 * Credentials: {@code MIGRATION_TEST_PG_USER} / {@code MIGRATION_TEST_PG_PASSWORD}.
 *
 * <p>Optional read-only report: set {@code MIGRATION_TEST_VALIDATE_DB} to an existing database
 * (for example the dev database). Flyway validation and a schema comparison run against it;
 * nothing is written to it.
 */
@EnabledIfEnvironmentVariable(named = "MIGRATION_TEST_PG_URL", matches = "jdbc:postgresql://.+")
class FlywayPostgresMigrationTest {

    private static final String FRESH_DB = "orelse_migration_test";
    private static final String UPGRADE_DB = "orelse_upgrade_test";

    private final String baseUrl = ensureTrailingSlash(System.getenv("MIGRATION_TEST_PG_URL"));
    private final String user = envOr("MIGRATION_TEST_PG_USER", "postgres");
    private final String password = envOr("MIGRATION_TEST_PG_PASSWORD", "postgres");

    @Test
    void allMigrationsApplyToEmptyDatabaseAndSeedV3RoleMatrix() throws Exception {
        recreateDatabase(FRESH_DB, null);
        MigrateResult result = flyway(FRESH_DB).migrate();
        assertThat(result.success).isTrue();
        assertThat(result.targetSchemaVersion).isEqualTo(LATEST);

        try (Connection c = connect(FRESH_DB)) {
            assertRoleMatrix(c);
            assertAuditLogIsAppendOnly(c);
            assertPhase3Schema(c);
            assertHostSchema(c);
            assertChargingSchema(c);
        }
    }

    /**
     * Upgrade path V9 -> V12 with validation ON: a database at V9 (seed users, roles, organizations
     * from V2/V8) is upgraded; every user id, email, organization link and role link must survive.
     */
    private static final String LATEST = "17";

    /**
     * Phase 3 upgrade path V12 -> V15 with validation ON: data written at V12 (users, roles,
     * organizations, sites, chargers, sessions) must be unchanged; V13 and V14 only add.
     */
    @Test
    void upgradeFromV12ToLatestIsAdditiveAndPreservesData() throws Exception {
        recreateDatabase(UPGRADE_DB, null);
        Flyway.configure().dataSource(baseUrl + UPGRADE_DB, user, password)
                .locations("classpath:db/migration").target("12").load().migrate();
        List<String> before;
        List<String> tablesBefore;
        try (Connection c = connect(UPGRADE_DB)) {
            before = snapshot(c);
            before.addAll(column(c, "SELECT r.name || ':' || p.name FROM role_permissions rp JOIN roles r ON r.id = rp.role_id "
                    + "JOIN permissions p ON p.id = rp.permission_id ORDER BY 1"));
            before.addAll(column(c, "SELECT id::text || password_hash FROM users ORDER BY 1"));
            tablesBefore = column(c, "SELECT table_name || '.' || column_name || ':' || data_type FROM information_schema.columns "
                    + "WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history' ORDER BY 1");
        }
        MigrateResult result = flyway(UPGRADE_DB).migrate();
        assertThat(result.migrationsExecuted).isEqualTo(5);   // V13-V17
        assertThat(result.targetSchemaVersion).isEqualTo(LATEST);
        try (Connection c = connect(UPGRADE_DB)) {
            List<String> after = snapshot(c);
            after.addAll(column(c, "SELECT r.name || ':' || p.name FROM role_permissions rp JOIN roles r ON r.id = rp.role_id "
                    + "JOIN permissions p ON p.id = rp.permission_id WHERE p.name <> 'ROLE_ASSIGN_DELEGATED' ORDER BY 1"));
            after.addAll(column(c, "SELECT id::text || password_hash FROM users ORDER BY 1"));
            assertThat(after).as("users, passwords, organization links, role links and role permissions unchanged").isEqualTo(before);
            List<String> tablesAfter = column(c, "SELECT table_name || '.' || column_name || ':' || data_type FROM information_schema.columns "
                    + "WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history' ORDER BY 1");
            assertThat(tablesAfter).as("no existing column changed or removed").containsAll(tablesBefore);
            assertPhase3Schema(c);
        }
        assertThat(flyway(UPGRADE_DB).validateWithResult().validationSuccessful).isTrue();
    }

    /** Phase 4/5 upgrade V15 -> latest with validation ON: additive only; users, roles and sites unchanged. */
    @Test
    void upgradeFromV15ToLatestIsAdditive() throws Exception {
        recreateDatabase(UPGRADE_DB, null);
        Flyway.configure().dataSource(baseUrl + UPGRADE_DB, user, password)
                .locations("classpath:db/migration").target("15").load().migrate();
        List<String> before;
        List<String> colsBefore;
        String sitesSql = "SELECT id::text || site_code || status || COALESCE(organization_id::text, '-') FROM sites ORDER BY 1";
        try (Connection c = connect(UPGRADE_DB)) {
            before = snapshot(c);
            before.addAll(column(c, sitesSql));
            before.addAll(column(c, "SELECT r.name || ':' || p.name FROM role_permissions rp JOIN roles r ON r.id = rp.role_id "
                    + "JOIN permissions p ON p.id = rp.permission_id ORDER BY 1"));
            colsBefore = column(c, "SELECT table_name || '.' || column_name || ':' || data_type FROM information_schema.columns "
                    + "WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history' ORDER BY 1");
        }
        MigrateResult result = flyway(UPGRADE_DB).migrate();
        assertThat(result.migrationsExecuted).isEqualTo(2);
        assertThat(result.targetSchemaVersion).isEqualTo(LATEST);
        try (Connection c = connect(UPGRADE_DB)) {
            assertChargingSchema(c);
            List<String> after = snapshot(c);
            after.addAll(column(c, sitesSql));
            after.addAll(column(c, "SELECT r.name || ':' || p.name FROM role_permissions rp JOIN roles r ON r.id = rp.role_id "
                    + "JOIN permissions p ON p.id = rp.permission_id ORDER BY 1"));
            assertThat(after).as("users, passwords, roles, organizations, sites and permissions unchanged").isEqualTo(before);
            assertThat(column(c, "SELECT table_name || '.' || column_name || ':' || data_type FROM information_schema.columns "
                    + "WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history' ORDER BY 1")).containsAll(colsBefore);
            assertHostSchema(c);
        }
        assertThat(flyway(UPGRADE_DB).validateWithResult().validationSuccessful).isTrue();
    }

    /**
     * V17: one open session per connector, deduplicated inbound events, nullable usage amount (no invented tariff),
     * every existing site stays unpublished until an operator publishes it.
     */
    private void assertChargingSchema(Connection c) throws SQLException {
        assertThat(column(c, "SELECT indexname FROM pg_indexes WHERE schemaname = 'public' AND indexname IN "
                + "('uq_sessions_open_connector') ORDER BY 1")).containsExactly("uq_sessions_open_connector");
        assertThat(column(c, "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' AND table_name IN "
                + "('session_commands','session_status_history','inbound_events','idempotency_keys','integration_link_health',"
                + "'driver_profiles','driver_auth_tokens','driver_favourites') ORDER BY 1")).hasSize(8);
        assertThat(column(c, "SELECT is_nullable FROM information_schema.columns WHERE table_name = 'finance_syncs' "
                + "AND column_name = 'total_amount_billed'")).containsExactly("YES");
        assertThat(column(c, "SELECT COUNT(*)::text FROM sites WHERE is_public")).containsExactly("0");
        assertThat(column(c, "SELECT COUNT(*)::text FROM driver_auth_tokens")).containsExactly("0");
        assertThat(column(c, "SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conrelid = 'inbound_events'::regclass AND contype = 'u'"))
                .anyMatch(d -> d.contains("source") && d.contains("external_event_id"));
    }

    /** V16: one site per property, one open application per property, hashes only, no seeded host data. */
    private void assertHostSchema(Connection c) throws SQLException {
        assertThat(single(c, "SELECT COUNT(*) FROM host_profiles")).isZero();
        assertThat(single(c, "SELECT COUNT(*) FROM documents")).isZero();
        assertThat(single(c, "SELECT COUNT(*) FROM host_document_requirements WHERE mandatory")).isEqualTo(3);
        String userId = column(c, "SELECT id::text FROM users ORDER BY email LIMIT 1").get(0);
        String orgId = column(c, "SELECT id::text FROM organizations ORDER BY org_code LIMIT 1").get(0);
        exec(c, "INSERT INTO host_profiles (id, user_id, organization_id, host_type, legal_name, contact_name, contact_email, contact_phone) "
                + "VALUES ('f0000000-0000-0000-0000-000000000001', '" + userId + "', '" + orgId + "', 'BUSINESS', 'T', 'T', 't@t.t', '9999999999')");
        exec(c, "INSERT INTO host_properties (id, host_profile_id, organization_id, name, property_type, address, city, state, pincode, "
                + "latitude, longitude, parking_total, parking_offered, ownership_basis) VALUES ('f0000000-0000-0000-0000-000000000002', "
                + "'f0000000-0000-0000-0000-000000000001', '" + orgId + "', 'P', 'HOTEL', 'A', 'C', 'S', '560001', 12.9, 77.5, 10, 2, 'OWNED')");
        String app = "INSERT INTO host_applications (id, application_number, property_id, host_profile_id, organization_id, status, created_by) VALUES "
                + "('%s', '%s', 'f0000000-0000-0000-0000-000000000002', 'f0000000-0000-0000-0000-000000000001', '" + orgId + "', '%s', '" + userId + "')";
        exec(c, String.format(app, "f0000000-0000-0000-0000-000000000003", "HA-1", "SUBMITTED"));
        assertThatThrownBy(() -> exec(c, String.format(app, "f0000000-0000-0000-0000-000000000004", "HA-2", "DRAFT")))
                .as("second open application").hasMessageContaining("uq_host_applications_open_property");
        exec(c, String.format(app, "f0000000-0000-0000-0000-000000000005", "HA-3", "WITHDRAWN"));
        assertThatThrownBy(() -> exec(c, "INSERT INTO host_approval_steps (id, application_id, track, status) VALUES "
                + "('f0000000-0000-0000-0000-000000000006', 'f0000000-0000-0000-0000-000000000003', 'DISCOM', 'NOT_REQUIRED')"))
                .as("NOT_REQUIRED without evidence").hasMessageContaining("chk_host_approval_not_required");
        String siteId = column(c, "SELECT id::text FROM sites ORDER BY site_code LIMIT 1").isEmpty() ? null
                : column(c, "SELECT id::text FROM sites ORDER BY site_code LIMIT 1").get(0);
        if (siteId != null) {
            exec(c, "UPDATE sites SET host_property_id = 'f0000000-0000-0000-0000-000000000002' WHERE id = '" + siteId + "'");
            assertThatThrownBy(() -> exec(c, "UPDATE sites SET host_property_id = 'f0000000-0000-0000-0000-000000000002' "
                    + "WHERE id <> '" + siteId + "'")).as("two sites for one property").hasMessageContaining("uq_sites_host_property");
            exec(c, "UPDATE sites SET host_property_id = NULL WHERE id = '" + siteId + "'");
        }
        exec(c, "DELETE FROM host_applications");
        exec(c, "DELETE FROM host_properties");
        exec(c, "DELETE FROM host_profiles");
    }

    private void assertPhase3Schema(Connection c) throws SQLException {
        assertThat(column(c, "SELECT r.name FROM role_permissions rp JOIN roles r ON r.id = rp.role_id "
                + "JOIN permissions p ON p.id = rp.permission_id WHERE p.name = 'ROLE_ASSIGN_DELEGATED' ORDER BY 1"))
                .containsExactly("ORGANIZATION_ADMIN", "SUPER_ADMIN");
        assertThat(column(c, "SELECT g.name || '->' || a.name FROM role_assignment_rules x JOIN roles g ON g.id = x.grantor_role_id "
                + "JOIN roles a ON a.id = x.assignable_role_id ORDER BY 1")).containsExactly(
                "ORGANIZATION_ADMIN->AUDITOR", "ORGANIZATION_ADMIN->EV_OPERATOR", "ORGANIZATION_ADMIN->FINANCE_VIEWER",
                "ORGANIZATION_ADMIN->FLEET_MANAGER", "ORGANIZATION_ADMIN->SITE_MANAGER");
        assertThat(column(c, "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' ORDER BY 1")).contains(
                "discoms", "discom_regions", "discom_region_pincodes", "discom_officers", "discom_officer_regions",
                "discom_config_codes", "discom_integration_configs", "electricity_connections", "utility_meters",
                "utility_meter_readings", "discom_tariff_profiles", "discom_requests", "workflow_history", "role_assignment_rules");
        assertThat(single(c, "SELECT COUNT(*) FROM discoms")).as("no DISCOM data is seeded").isZero();
        // Integrity rules enforced by the database itself.
        try (Statement st = c.createStatement()) {
            st.executeUpdate("INSERT INTO discoms (id, code, name, state_code) VALUES ('d0000000-0000-0000-0000-000000000001', 'MIG-T', 'T', 'MH')");
        }
        assertThatThrownBy(() -> exec(c, "INSERT INTO discoms (id, code, name, state_code) VALUES ('d0000000-0000-0000-0000-000000000002', 'bad code', 'x', 'MH')")).hasMessageContaining("check");
        assertThatThrownBy(() -> exec(c, "INSERT INTO discom_integration_configs (id, discom_id, adapter_type, credential_ref) "
                + "VALUES ('d0000000-0000-0000-0000-000000000003', 'd0000000-0000-0000-0000-000000000001', 'MANUAL', 'sk_live_123')")).hasMessageContaining("check");
        exec(c, "INSERT INTO workflow_history (id, entity_type, entity_id, to_status, actor_type) "
                + "VALUES ('d0000000-0000-0000-0000-000000000004', 'MIG_TEST', 'd0000000-0000-0000-0000-000000000001', 'DRAFT', 'SYSTEM')");
        assertThatThrownBy(() -> exec(c, "UPDATE workflow_history SET to_status = 'X' WHERE entity_type = 'MIG_TEST'"))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> exec(c, "DELETE FROM workflow_history WHERE entity_type = 'MIG_TEST'"))
                .hasMessageContaining("append-only");
        assertInvitationSchema(c);
    }

    /** V15: invitations store a hash only, one pending invitation per user, known statuses only. */
    private void assertInvitationSchema(Connection c) throws SQLException {
        assertThat(single(c, "SELECT COUNT(*) FROM user_invitations")).as("no invitations seeded").isZero();
        String userId = column(c, "SELECT id::text FROM users ORDER BY email LIMIT 1").get(0);
        String hashA = "a".repeat(64);
        String hashB = "b".repeat(64);
        exec(c, "INSERT INTO user_invitations (id, user_id, email, role_names, token_hash, expires_at) VALUES "
                + "('e0000000-0000-0000-0000-000000000001', '" + userId + "', 'x@y.z', 'AUDITOR', '" + hashA + "', NOW() + INTERVAL '1 day')");
        assertThatThrownBy(() -> exec(c, "INSERT INTO user_invitations (id, user_id, email, role_names, token_hash, expires_at) VALUES "
                + "('e0000000-0000-0000-0000-000000000002', '" + userId + "', 'x@y.z', 'AUDITOR', '" + hashB + "', NOW())"))
                .as("second pending invitation for the same user").hasMessageContaining("uq_user_invitations_pending_user");
        assertThatThrownBy(() -> exec(c, "INSERT INTO user_invitations (id, user_id, email, role_names, token_hash, status, expires_at) VALUES "
                + "('e0000000-0000-0000-0000-000000000003', '" + userId + "', 'x@y.z', 'AUDITOR', 'raw-token-not-a-hash', 'REVOKED', NOW())"))
                .hasMessageContaining("check");
        assertThatThrownBy(() -> exec(c, "UPDATE user_invitations SET status = 'USED' WHERE id = 'e0000000-0000-0000-0000-000000000001'"))
                .hasMessageContaining("check");
        exec(c, "DELETE FROM user_invitations WHERE id = 'e0000000-0000-0000-0000-000000000001'");
    }

    private void exec(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.executeUpdate(sql);
        }
    }

    @Test
    void upgradeFromV9PreservesUsersRolesAndOrganizations() throws Exception {
        recreateDatabase(UPGRADE_DB, null);
        MigrateResult toV9 = Flyway.configure().dataSource(baseUrl + UPGRADE_DB, user, password)
                .locations("classpath:db/migration").target("9").load().migrate();
        assertThat(toV9.targetSchemaVersion).isEqualTo("9");

        List<String> before;
        try (Connection c = connect(UPGRADE_DB)) {
            before = snapshot(c);
        }
        assertThat(before).isNotEmpty();

        MigrateResult result = flyway(UPGRADE_DB).migrate();   // validateOnMigrate = true
        assertThat(result.success).isTrue();
        assertThat(result.migrationsExecuted).isEqualTo(8);   // V10-V17
        assertThat(result.targetSchemaVersion).isEqualTo(LATEST);

        try (Connection c = connect(UPGRADE_DB)) {
            assertThat(snapshot(c)).as("users, organization links and role links preserved").isEqualTo(before);
            assertRoleMatrix(c);
            assertAuditLogIsAppendOnly(c);
        }
        assertThat(flyway(UPGRADE_DB).migrate().migrationsExecuted).as("re-run is a no-op").isZero();
        assertThat(flyway(UPGRADE_DB).validateWithResult().validationSuccessful).isTrue();
    }

    /**
     * Read-only report on an existing database (e.g. the dev database): runs Flyway's normal
     * validation WITHOUT changing anything, and compares its schema with a fresh V1-V12 build.
     * Expected: validation passes (VER-01 repaired on dev 2026-12-14) and no schema drift.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "MIGRATION_TEST_VALIDATE_DB", matches = ".+")
    void existingDatabaseValidationAndSchemaDriftReport() throws Exception {
        String db = System.getenv("MIGRATION_TEST_VALIDATE_DB");
        ValidateResult validation = Flyway.configure().dataSource(baseUrl + db, user, password)
                .locations("classpath:db/migration").load().validateWithResult();
        List<String> problems = validation.invalidMigrations.stream()
                .map(m -> "V" + m.version + " " + m.errorDetails.errorCode + ": " + m.errorDetails.errorMessage.lines().findFirst().orElse(""))
                .toList();
        System.out.println("[VER-01] Flyway validation of " + db + ": successful=" + validation.validationSuccessful + " " + problems);
        // VER-01 was resolved on the dev database by the approved Flyway repair of 2026-12-14.
        assertThat(problems).as("Flyway validation problems").isEmpty();
        assertThat(validation.validationSuccessful).isTrue();

        recreateDatabase(FRESH_DB, null);
        flyway(FRESH_DB).migrate();
        try (Connection fresh = connect(FRESH_DB); Connection existing = connect(db)) {
            String schemaSql = "SELECT table_name || '.' || column_name || ':' || data_type || ':' || is_nullable "
                    + "FROM information_schema.columns WHERE table_schema = 'public' ORDER BY 1";
            assertThat(column(existing, schemaSql)).as("no schema drift vs. a fresh V1-V12 build").isEqualTo(column(fresh, schemaSql));
            String constraintSql = "SELECT conrelid::regclass || ':' || conname FROM pg_constraint "
                    + "WHERE connamespace = 'public'::regnamespace ORDER BY 1";
            List<String> onlyExisting = new ArrayList<>(column(existing, constraintSql));
            onlyExisting.removeAll(column(fresh, constraintSql));
            List<String> onlyFresh = new ArrayList<>(column(fresh, constraintSql));
            onlyFresh.removeAll(column(existing, constraintSql));
            System.out.println("[VER-02] constraints only in " + db + ": " + onlyExisting);
            System.out.println("[VER-02] constraints only in fresh build: " + onlyFresh);
            // Names generated by PostgreSQL can differ; compare constraint definitions instead.
            String defSql = "SELECT conrelid::regclass::text || ':' || contype::text || ':' || pg_get_constraintdef(oid) FROM pg_constraint "
                    + "WHERE connamespace = 'public'::regnamespace ORDER BY 1";
            // PostgreSQL may print the same IN-list check two ways depending on how the expression was stored
            // (ARRAY[('X'::varchar)::text] vs (ARRAY['X'::varchar])::text[]); normalize before comparing.
            List<String> existingDefs = normalizeDefs(column(existing, defSql));
            List<String> freshDefs = normalizeDefs(column(fresh, defSql));
            List<String> defOnlyExisting = new ArrayList<>(existingDefs);
            defOnlyExisting.removeAll(freshDefs);
            List<String> defOnlyFresh = new ArrayList<>(freshDefs);
            defOnlyFresh.removeAll(existingDefs);
            System.out.println("[VER-02] constraint definitions only in " + db + ": " + defOnlyExisting);
            System.out.println("[VER-02] constraint definitions only in fresh build: " + defOnlyFresh);
            assertThat(defOnlyExisting).as("no extra constraint definitions in " + db).isEmpty();
            assertThat(defOnlyFresh).as("no missing constraint definitions in " + db).isEmpty();
            assertThat(single(existing, "SELECT COUNT(*) FROM flyway_schema_history WHERE NOT success")).isZero();
            assertThat(single(existing, "SELECT COUNT(*) FROM pg_trigger WHERE tgname = 'trg_audit_logs_append_only' AND tgenabled = 'O'"))
                    .as("audit trigger active").isEqualTo(1);
        }
    }

    static List<String> normalizeDefs(List<String> defs) {
        List<String> out = new ArrayList<>();
        for (String d : defs) {
            String n = d.replaceAll("\\(('(?:[^']|'')*'::character varying)\\)::text", "$1")
                    .replaceAll("\\(ARRAY\\[([^\\]]*)\\]\\)::text\\[\\]", "ARRAY[$1]");
            out.add(n);
        }
        return out;
    }

    private List<String> snapshot(Connection c) throws SQLException {
        List<String> rows = new ArrayList<>();
        rows.addAll(column(c, "SELECT 'U:' || id || ':' || email || ':' || COALESCE(organization_id::text, '-') || ':' "
                + "|| COALESCE(role_id::text, '-') || ':' || enabled || ':' || password_hash FROM users ORDER BY id"));
        rows.addAll(column(c, "SELECT 'UR:' || user_id || ':' || role_id FROM user_roles ORDER BY 1"));
        rows.addAll(column(c, "SELECT 'O:' || id || ':' || org_code || ':' || name FROM organizations ORDER BY id"));
        rows.addAll(column(c, "SELECT 'SA:' || user_id || ':' || site_id FROM user_site_access ORDER BY 1"));
        return rows;
    }

    private void assertRoleMatrix(Connection c) throws SQLException {
        assertThat(column(c, "SELECT name FROM roles ORDER BY name")).containsAll(List.of(
                "SUPER_ADMIN", "ORGANIZATION_ADMIN", "CPO_ADMIN", "SITE_MANAGER", "EV_OPERATOR",
                "FLEET_MANAGER", "FINANCE_VIEWER", "AUDITOR", "HOST", "DISCOM_OFFICER", "DRIVER"));

        long permissionCount = single(c, "SELECT COUNT(*) FROM permissions");
        assertThat(single(c, "SELECT COUNT(*) FROM role_permissions rp JOIN roles r ON r.id = rp.role_id WHERE r.name = 'SUPER_ADMIN'"))
                .as("SUPER_ADMIN holds every permission").isEqualTo(permissionCount);

        assertThat(rolePermissions(c, "DRIVER"))
                .contains("SESSION_VIEW", "DRIVER_SESSION_VIEW_OWN", "DRIVER_VEHICLE_MANAGE_OWN")
                .doesNotContain("DASHBOARD_VIEW", "SITE_VIEW", "CHARGER_VIEW", "USER_VIEW", "FINANCE_VIEW");
        assertThat(rolePermissions(c, "HOST"))
                .contains("PROPERTY_MANAGE_OWN", "HOST_APPLICATION_SUBMIT")
                .doesNotContain("SITE_VIEW", "SESSION_VIEW", "USER_VIEW", "HOST_APPLICATION_REVIEW", "SITE_ACTIVATE");
        assertThat(rolePermissions(c, "DISCOM_OFFICER"))
                .contains("DISCOM_REQUEST_DECIDE")
                .doesNotContain("SITE_VIEW", "SESSION_VIEW", "USER_VIEW", "DISCOM_MANAGE");
        assertThat(rolePermissions(c, "AUDITOR")).noneMatch(p ->
                p.endsWith("_CREATE") || p.endsWith("_UPDATE") || p.endsWith("_MANAGE") || p.endsWith("_DECIDE"));
        assertThat(rolePermissions(c, "CPO_ADMIN"))
                .as("CPO_ADMIN can grant SITE_MANAGER and EV_OPERATOR (permission superset)")
                .containsAll(rolePermissions(c, "SITE_MANAGER"))
                .containsAll(rolePermissions(c, "EV_OPERATOR"))
                .doesNotContain("ROLE_MANAGE", "ORGANIZATION_MANAGE");
        assertThat(rolePermissions(c, "ORGANIZATION_ADMIN")).doesNotContain("ROLE_MANAGE", "ORGANIZATION_MANAGE");
    }

    private void assertAuditLogIsAppendOnly(Connection c) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.executeUpdate("INSERT INTO audit_logs (action, resource_type, outcome) VALUES ('MIGRATION_TEST', 'TEST', 'SUCCESS')");
        }
        assertThatThrownBy(() -> {
            try (Statement st = c.createStatement()) {
                st.executeUpdate("UPDATE audit_logs SET outcome = 'TAMPERED' WHERE action = 'MIGRATION_TEST'");
            }
        }).hasMessageContaining("append-only");
        assertThatThrownBy(() -> {
            try (Statement st = c.createStatement()) {
                st.executeUpdate("DELETE FROM audit_logs WHERE action = 'MIGRATION_TEST'");
            }
        }).hasMessageContaining("append-only");
    }

    // --- helpers --------------------------------------------------------------------

    private Flyway flyway(String database) {
        return flyway(database, true);
    }

    private Flyway flyway(String database, boolean validateOnMigrate) {
        return Flyway.configure()
                .dataSource(baseUrl + database, user, password)
                .locations("classpath:db/migration")
                .validateOnMigrate(validateOnMigrate)
                .load();
    }

    private void recreateDatabase(String name, String template) throws SQLException {
        if (!name.equals(FRESH_DB) && !name.equals(UPGRADE_DB)) {
            throw new IllegalArgumentException("Refusing to recreate database " + name);
        }
        try (Connection admin = DriverManager.getConnection(baseUrl + "postgres", user, password);
             Statement st = admin.createStatement()) {
            st.executeUpdate("DROP DATABASE IF EXISTS " + name);
            st.executeUpdate("CREATE DATABASE " + name + (template != null ? " TEMPLATE \"" + template.replace("\"", "") + "\"" : ""));
        }
    }

    private Connection connect(String database) throws SQLException {
        return DriverManager.getConnection(baseUrl + database, user, password);
    }

    private List<String> rolePermissions(Connection c, String role) throws SQLException {
        return column(c, "SELECT p.name FROM role_permissions rp JOIN roles r ON r.id = rp.role_id "
                + "JOIN permissions p ON p.id = rp.permission_id WHERE r.name = '" + role + "' ORDER BY p.name");
    }

    private static List<String> column(Connection c, String sql) throws SQLException {
        List<String> values = new ArrayList<>();
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) values.add(rs.getString(1));
        }
        return values;
    }

    private static long single(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static String ensureTrailingSlash(String url) {
        return url == null ? null : (url.endsWith("/") ? url : url + "/");
    }

    private static String envOr(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }
}
