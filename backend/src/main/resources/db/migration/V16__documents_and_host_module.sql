-- V16: private document storage metadata + Host Management module (Phase 4).
-- Additive only: new tables, one nullable column on sites, no data changes to existing rows.
-- Recovery: restore the pre-V16 backup; nothing here alters or deletes existing data.

-- ---------------------------------------------------------------- documents (DOCUMENT_STORAGE_DESIGN.md)
CREATE TABLE documents (
    id                    UUID PRIMARY KEY,
    owner_type            VARCHAR(40)  NOT NULL,
    owner_id              UUID         NOT NULL,
    organization_id       UUID         NOT NULL REFERENCES organizations (id),
    document_type_code    VARCHAR(50)  NOT NULL,
    storage_provider      VARCHAR(30)  NOT NULL,
    storage_key           VARCHAR(200) NOT NULL,
    original_filename     VARCHAR(255) NOT NULL,
    content_type          VARCHAR(100) NOT NULL,
    size_bytes            BIGINT       NOT NULL,
    sha256                VARCHAR(64)  NOT NULL,
    version_no            INTEGER      NOT NULL DEFAULT 1,
    replaces_document_id  UUID REFERENCES documents (id),
    status                VARCHAR(20)  NOT NULL DEFAULT 'UPLOADED',
    scan_status           VARCHAR(20)  NOT NULL DEFAULT 'NOT_SCANNED',
    expiry_date           DATE,
    uploaded_by           UUID         NOT NULL REFERENCES users (id),
    verified_by           UUID REFERENCES users (id),
    verified_at           TIMESTAMP WITH TIME ZONE,
    rejection_reason      VARCHAR(1000),
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version               BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_documents_storage_key UNIQUE (storage_key),
    CONSTRAINT chk_documents_owner_type CHECK (owner_type IN ('HOST_PROPERTY', 'HOST_APPLICATION', 'ELECTRICITY_CONNECTION')),
    CONSTRAINT chk_documents_status CHECK (status IN ('UPLOADED', 'VERIFIED', 'REJECTED', 'SUPERSEDED', 'ARCHIVED')),
    CONSTRAINT chk_documents_scan CHECK (scan_status IN ('NOT_SCANNED', 'PENDING', 'CLEAN', 'INFECTED', 'ERROR')),
    CONSTRAINT chk_documents_size CHECK (size_bytes > 0 AND size_bytes <= 26214400),
    CONSTRAINT chk_documents_sha CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT chk_documents_version CHECK (version_no >= 1),
    CONSTRAINT chk_documents_rejection CHECK (status <> 'REJECTED' OR rejection_reason IS NOT NULL)
);
CREATE INDEX idx_documents_owner ON documents (owner_type, owner_id, status);
CREATE INDEX idx_documents_org ON documents (organization_id);
-- A document can be replaced by at most one newer version.
CREATE UNIQUE INDEX uq_documents_replaces ON documents (replaces_document_id) WHERE replaces_document_id IS NOT NULL;

-- Which documents each property type needs. '*' applies to every property type. Configurable data, no code change.
CREATE TABLE host_document_requirements (
    id                 UUID PRIMARY KEY,
    property_type      VARCHAR(40) NOT NULL,
    document_type_code VARCHAR(50) NOT NULL,
    mandatory          BOOLEAN     NOT NULL DEFAULT TRUE,
    description        VARCHAR(300),
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version            BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_host_document_requirement UNIQUE (property_type, document_type_code)
);
INSERT INTO host_document_requirements (id, property_type, document_type_code, mandatory, description) VALUES
    ('c0000000-0000-0000-0000-000000000001', '*', 'OWNERSHIP_PROOF', TRUE, 'Proof of ownership, or the owner''s authorization to host'),
    ('c0000000-0000-0000-0000-000000000002', '*', 'ELECTRICITY_BILL', TRUE, 'Recent electricity bill for the property connection'),
    ('c0000000-0000-0000-0000-000000000003', '*', 'PROPERTY_PHOTO', TRUE, 'Photograph of the proposed parking / charging area'),
    ('c0000000-0000-0000-0000-000000000004', '*', 'AUTHORIZATION_LETTER', FALSE, 'Authorization letter (when the applicant is not the owner)'),
    ('c0000000-0000-0000-0000-000000000005', '*', 'LEASE_AGREEMENT', FALSE, 'Lease agreement (leased premises)');

-- ---------------------------------------------------------------- host profiles and properties
CREATE TABLE host_profiles (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL REFERENCES users (id),
    organization_id UUID NOT NULL REFERENCES organizations (id),
    host_type       VARCHAR(20)  NOT NULL,
    legal_name      VARCHAR(200) NOT NULL,
    contact_name    VARCHAR(150) NOT NULL,
    contact_email   VARCHAR(255) NOT NULL,
    contact_phone   VARCHAR(30)  NOT NULL,
    address         VARCHAR(500),
    city            VARCHAR(100),
    state           VARCHAR(100),
    pincode         VARCHAR(10),
    gstin           VARCHAR(15),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version         BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_host_profiles_user UNIQUE (user_id),
    CONSTRAINT chk_host_profiles_type CHECK (host_type IN ('INDIVIDUAL', 'BUSINESS')),
    CONSTRAINT chk_host_profiles_pincode CHECK (pincode IS NULL OR pincode ~ '^[1-9][0-9]{5}$'),
    CONSTRAINT chk_host_profiles_gstin CHECK (gstin IS NULL OR gstin ~ '^[0-9A-Z]{15}$')
);
CREATE INDEX idx_host_profiles_org ON host_profiles (organization_id);

CREATE TABLE host_properties (
    id                         UUID PRIMARY KEY,
    host_profile_id            UUID NOT NULL REFERENCES host_profiles (id),
    organization_id            UUID NOT NULL REFERENCES organizations (id),
    name                       VARCHAR(200) NOT NULL,
    property_type              VARCHAR(40)  NOT NULL,
    address                    VARCHAR(500) NOT NULL,
    city                       VARCHAR(100) NOT NULL,
    state                      VARCHAR(100) NOT NULL,
    pincode                    VARCHAR(10)  NOT NULL,
    latitude                   NUMERIC(9, 6) NOT NULL,
    longitude                  NUMERIC(9, 6) NOT NULL,
    parking_total              INTEGER NOT NULL,
    parking_offered            INTEGER NOT NULL,
    ownership_basis            VARCHAR(20) NOT NULL,
    expected_capacity_kw       NUMERIC(10, 2),
    preferred_charger_type     VARCHAR(10),
    preferred_power_kw         NUMERIC(10, 2),
    discom_id                  UUID REFERENCES discoms (id),
    discom_region_id           UUID REFERENCES discom_regions (id),
    electricity_connection_id  UUID REFERENCES electricity_connections (id),
    existing_consumer_number   VARCHAR(50),
    existing_sanctioned_load_kw NUMERIC(12, 3),
    status                     VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    site_id                    UUID REFERENCES sites (id),
    created_at                 TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at                 TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version                    BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_host_properties_site UNIQUE (site_id),
    CONSTRAINT chk_host_properties_type CHECK (property_type IN ('SHOPPING_MALL', 'HOTEL', 'RESTAURANT', 'PETROL_PUMP', 'OFFICE',
        'COMMERCIAL_BUILDING', 'APARTMENT_COMPLEX', 'PARKING_OPERATOR', 'OTHER')),
    CONSTRAINT chk_host_properties_status CHECK (status IN ('DRAFT', 'ACTIVE_LISTING', 'LIVE', 'ARCHIVED')),
    CONSTRAINT chk_host_properties_ownership CHECK (ownership_basis IN ('OWNED', 'LEASED', 'AUTHORIZED')),
    CONSTRAINT chk_host_properties_charger CHECK (preferred_charger_type IS NULL OR preferred_charger_type IN ('AC', 'DC', 'BOTH')),
    CONSTRAINT chk_host_properties_parking CHECK (parking_total > 0 AND parking_offered > 0 AND parking_offered <= parking_total),
    CONSTRAINT chk_host_properties_lat CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT chk_host_properties_lng CHECK (longitude BETWEEN -180 AND 180),
    CONSTRAINT chk_host_properties_pincode CHECK (pincode ~ '^[1-9][0-9]{5}$'),
    CONSTRAINT chk_host_properties_capacity CHECK (expected_capacity_kw IS NULL OR expected_capacity_kw > 0),
    CONSTRAINT chk_host_properties_power CHECK (preferred_power_kw IS NULL OR preferred_power_kw > 0),
    CONSTRAINT chk_host_properties_region CHECK (discom_region_id IS NULL OR discom_id IS NOT NULL)
);
CREATE INDEX idx_host_properties_profile ON host_properties (host_profile_id);
CREATE INDEX idx_host_properties_org ON host_properties (organization_id, status);
CREATE INDEX idx_host_properties_region ON host_properties (discom_region_id);
CREATE INDEX idx_host_properties_pincode ON host_properties (pincode);

-- One operational site per property, enforced from both sides (V3 §3.3 backstop against duplicate conversion).
ALTER TABLE sites ADD COLUMN host_property_id UUID REFERENCES host_properties (id);
ALTER TABLE sites ADD CONSTRAINT uq_sites_host_property UNIQUE (host_property_id);

-- ---------------------------------------------------------------- applications, independent approval tracks, milestones
CREATE TABLE host_applications (
    id                      UUID PRIMARY KEY,
    application_number      VARCHAR(40) NOT NULL,
    property_id             UUID NOT NULL REFERENCES host_properties (id),
    host_profile_id         UUID NOT NULL REFERENCES host_profiles (id),
    organization_id         UUID NOT NULL REFERENCES organizations (id),
    previous_application_id UUID REFERENCES host_applications (id),
    status                  VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    submitted_at            TIMESTAMP WITH TIME ZONE,
    decided_at              TIMESTAMP WITH TIME ZONE,
    closed_reason           VARCHAR(2000),
    activated_at            TIMESTAMP WITH TIME ZONE,
    activated_by            UUID REFERENCES users (id),
    created_by              UUID NOT NULL REFERENCES users (id),
    created_at              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version                 BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_host_application_number UNIQUE (application_number),
    CONSTRAINT chk_host_applications_status CHECK (status IN ('DRAFT', 'SUBMITTED', 'UNDER_REVIEW', 'INFO_REQUESTED',
        'APPROVED_FOR_INSTALLATION', 'INSTALLATION_IN_PROGRESS', 'READY_FOR_ACTIVATION', 'ACTIVE',
        'REJECTED', 'WITHDRAWN', 'CANCELLED')),
    CONSTRAINT chk_host_applications_not_self CHECK (previous_application_id IS NULL OR previous_application_id <> id)
);
-- At most one open (non-terminal) application per property.
CREATE UNIQUE INDEX uq_host_applications_open_property ON host_applications (property_id)
    WHERE status NOT IN ('REJECTED', 'WITHDRAWN', 'CANCELLED', 'ACTIVE');
CREATE INDEX idx_host_applications_org ON host_applications (organization_id, status);
CREATE INDEX idx_host_applications_profile ON host_applications (host_profile_id);

CREATE TABLE host_approval_steps (
    id                   UUID PRIMARY KEY,
    application_id       UUID NOT NULL REFERENCES host_applications (id),
    track                VARCHAR(10) NOT NULL,
    status               VARCHAR(20) NOT NULL,
    discom_request_id    UUID REFERENCES discom_requests (id),
    evidence_document_id UUID REFERENCES documents (id),
    decided_by           UUID REFERENCES users (id),
    decided_at           TIMESTAMP WITH TIME ZONE,
    comment              VARCHAR(2000),
    created_at           TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at           TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version              BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_host_approval_step UNIQUE (application_id, track),
    CONSTRAINT chk_host_approval_track CHECK (track IN ('ORELSE', 'DISCOM')),
    CONSTRAINT chk_host_approval_status CHECK (status IN ('PENDING', 'IN_REVIEW', 'INFO_REQUESTED', 'NOT_STARTED', 'SUBMITTED',
        'APPROVED', 'REJECTED', 'NOT_REQUIRED')),
    CONSTRAINT chk_host_approval_not_required CHECK (status <> 'NOT_REQUIRED'
        OR (track = 'DISCOM' AND evidence_document_id IS NOT NULL AND comment IS NOT NULL AND decided_by IS NOT NULL)),
    CONSTRAINT chk_host_approval_discom_link CHECK (discom_request_id IS NULL OR track = 'DISCOM')
);
CREATE INDEX idx_host_approval_discom_request ON host_approval_steps (discom_request_id);

CREATE TABLE host_milestones (
    id             UUID PRIMARY KEY,
    application_id UUID NOT NULL REFERENCES host_applications (id),
    milestone_type VARCHAR(30) NOT NULL,
    mandatory      BOOLEAN NOT NULL DEFAULT TRUE,
    status         VARCHAR(20) NOT NULL DEFAULT 'NOT_STARTED',
    notes          VARCHAR(2000),
    updated_by     UUID REFERENCES users (id),
    completed_at   TIMESTAMP WITH TIME ZONE,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version        BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_host_milestone UNIQUE (application_id, milestone_type),
    CONSTRAINT chk_host_milestone_type CHECK (milestone_type IN ('DOCUMENT_VERIFICATION', 'SITE_INSPECTION',
        'COMMERCIAL_AGREEMENT', 'INSTALLATION', 'COMMISSIONING_TEST')),
    CONSTRAINT chk_host_milestone_status CHECK (status IN ('NOT_STARTED', 'IN_PROGRESS', 'DONE', 'BLOCKED', 'WAIVED')),
    CONSTRAINT chk_host_milestone_waived CHECK (status <> 'WAIVED' OR notes IS NOT NULL)
);

-- CMS registration is tracked separately from installation (V3 §3.2). Recorded manually until a CMS API exists.
CREATE TABLE cms_registrations (
    id                     UUID PRIMARY KEY,
    application_id         UUID NOT NULL REFERENCES host_applications (id),
    charger_id             UUID NOT NULL REFERENCES chargers (id),
    status                 VARCHAR(30) NOT NULL DEFAULT 'REQUESTED',
    verification_source    VARCHAR(20) NOT NULL DEFAULT 'MANUAL',
    heartbeat_verified_at  TIMESTAMP WITH TIME ZONE,
    notes                  VARCHAR(2000),
    updated_by             UUID NOT NULL REFERENCES users (id),
    created_at             TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at             TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version                BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_cms_registration_charger UNIQUE (charger_id),
    CONSTRAINT chk_cms_registration_status CHECK (status IN ('REQUESTED', 'REGISTERED_IN_CMS', 'HEARTBEAT_VERIFIED', 'LINKED', 'FAILED')),
    CONSTRAINT chk_cms_registration_source CHECK (verification_source IN ('MANUAL', 'CMS_API')),
    CONSTRAINT chk_cms_registration_heartbeat CHECK (status NOT IN ('HEARTBEAT_VERIFIED', 'LINKED') OR heartbeat_verified_at IS NOT NULL)
);
CREATE INDEX idx_cms_registrations_application ON cms_registrations (application_id);
