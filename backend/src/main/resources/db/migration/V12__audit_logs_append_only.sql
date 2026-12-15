-- ============================================================================
-- V12: Protect audit records from modification (Technical Design V3 §9.3)
-- audit_logs becomes append-only at the database level:
--   * DELETE is always rejected.
--   * UPDATE is rejected, except the foreign-key side effect of
--     "ON DELETE SET NULL" (actor_user_id / organization_id becoming NULL when a
--     referenced user or organization is removed), with every other column unchanged.
-- Recovery / maintenance (DBA only, documented in docs/DATABASE_MIGRATIONS.md):
--   DROP TRIGGER IF EXISTS trg_audit_logs_append_only ON audit_logs;
-- ============================================================================

CREATE OR REPLACE FUNCTION audit_logs_block_modification() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'audit_logs is append-only: DELETE is not permitted';
    END IF;

    IF TG_OP = 'UPDATE' THEN
        IF NEW.id IS DISTINCT FROM OLD.id
           OR NEW.actor_email IS DISTINCT FROM OLD.actor_email
           OR NEW.actor_roles IS DISTINCT FROM OLD.actor_roles
           OR NEW.action IS DISTINCT FROM OLD.action
           OR NEW.resource_type IS DISTINCT FROM OLD.resource_type
           OR NEW.resource_id IS DISTINCT FROM OLD.resource_id
           OR NEW.outcome IS DISTINCT FROM OLD.outcome
           OR NEW.details IS DISTINCT FROM OLD.details
           OR NEW.ip_address IS DISTINCT FROM OLD.ip_address
           OR NEW.http_method IS DISTINCT FROM OLD.http_method
           OR NEW.request_path IS DISTINCT FROM OLD.request_path
           OR NEW.created_at IS DISTINCT FROM OLD.created_at
           OR (NEW.actor_user_id IS DISTINCT FROM OLD.actor_user_id AND NEW.actor_user_id IS NOT NULL)
           OR (NEW.organization_id IS DISTINCT FROM OLD.organization_id AND NEW.organization_id IS NOT NULL)
        THEN
            RAISE EXCEPTION 'audit_logs is append-only: UPDATE is not permitted';
        END IF;
        RETURN NEW;
    END IF;

    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_audit_logs_append_only ON audit_logs;
CREATE TRIGGER trg_audit_logs_append_only
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION audit_logs_block_modification();
