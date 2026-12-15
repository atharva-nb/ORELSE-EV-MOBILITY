# Document Storage Design (Task A, proposal; not implemented)

Status: **design for approval. No code, no migration, no dependency added.** The owner approved a provider-independent architecture and **no paid cloud provider is selected or configured.**

References: V3 §8 (documents table, StoragePort), decisions D10 (retention) and D11 (storage provider).

## 1. Current state (inspected 2026-12-14)
- **No uploads exist anywhere.** The only multipart endpoint is the DISCOM meter-reading CSV import. It is parsed in memory (max 2 MB) and never stored.
- **No storage library or object-store client** is on the classpath (`pom.xml` has web, JPA, security, validation, actuator, Flyway, JJWT and springdoc only).
- **Reusable pieces:**
  - `AccessControlService` (organization, site and region scope).
  - `DiscomScope` (DISCOM region scope).
  - `assertOwnedByCurrentUser` (host and driver ownership, Phase 2).
  - Append-only `audit_logs`.
  - `workflow_history`.
  - `GlobalExceptionHandler`.
  - The multipart size limits already set for the CSV import.

## 2. Principles
1. **Private only.** There are no public URLs, bucket listings or static file serving. Storage keys are random UUIDs, never derived from file names or user input, and are never sent to clients.
2. **PostgreSQL holds metadata and the storage reference.** The storage holds bytes only. Bytes are never stored in the database.
3. **Every operation is authorized in a service against the owning resource**, never by document ID alone. This covers upload, list, metadata, download, verify, reject, replace and archive.
4. **Provider-independent.** Business code calls only `StoragePort`; adapters are swappable by configuration.
5. **Immutable files.** A replacement creates a new document version; the old file and its history are kept, subject to retention D10.

## 3. Components (planned package `modules/documents`, port in `integration/storage`)
| Component | Responsibility |
|---|---|
| `StoragePort` (interface) | `put(key, InputStream, length, sha256) → StoredObject`, `open(key) → InputStream`, `exists(key)`, `delete(key)`. Deletion is used only by the retention job. There are no listing or URL-producing methods, so a public link cannot be created. |
| `LocalPrivateDiskStorageAdapter` | **Development and default.** Files go under a configured directory **outside** the project and outside any web root (e.g. `D:/orelse/private_storage`), in sharded folders `ab/cd/<uuid>`. Writes are atomic (temp file, fsync, rename). No paid service is involved. |
| `S3CompatibleStorageAdapter` | **Future, needs approval (D11).** Works with MinIO, AWS S3 or another S3-compatible service; private bucket with server-side encryption. Credentials come by **name** from the secret manager, like `credential_ref`. Not built now. |
| `DocumentService` | Upload, validate, record metadata, status changes, replacement, download streaming, audit. |
| `DocumentOwnerPolicy` (one strategy per owner type) | Decides whether the current user may read or write documents of a given owner. Reuses the existing scope services (§5). |
| `ContentValidator` | Checks size, extension allow-list, declared vs. detected type (magic bytes), PDF/image structure, and computes SHA-256. |
| `MalwareScanPort` | Hook with a `NoScannerConfigured` implementation that sets `scan_status = NOT_SCANNED`. A real scanner (e.g. ClamAV) needs a separate approval. |

## 4. Proposed data model (migration V16, draft for review; not created)
```sql
CREATE TABLE documents (
    id                  UUID PRIMARY KEY,
    owner_type          VARCHAR(40)  NOT NULL,      -- HOST_PROFILE, HOST_PROPERTY, HOST_APPLICATION,
                                                    -- ELECTRICITY_CONNECTION, DISCOM_REQUEST
    owner_id            UUID         NOT NULL,
    organization_id     UUID REFERENCES organizations(id),   -- tenant scope copy, set by the service
    discom_id           UUID REFERENCES discoms(id),         -- set when the owner sits in a DISCOM region
    region_id           UUID REFERENCES discom_regions(id),
    document_type_code  VARCHAR(50)  NOT NULL,      -- DISCOM: discom_config_codes DOCUMENT_TYPE; Host: host doc types (Phase 4)
    title               VARCHAR(200),
    storage_provider    VARCHAR(20)  NOT NULL,      -- LOCAL_DISK | S3
    storage_key         VARCHAR(200) NOT NULL UNIQUE, -- random; never returned by the API
    original_filename   VARCHAR(255) NOT NULL,      -- sanitized; shown only, never used as a path
    content_type        VARCHAR(100) NOT NULL,      -- detected type, not the client's claim
    size_bytes          BIGINT       NOT NULL CHECK (size_bytes > 0 AND size_bytes <= 26214400),
    sha256              CHAR(64)     NOT NULL CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    version_no          INTEGER      NOT NULL DEFAULT 1 CHECK (version_no >= 1),
    replaces_document_id UUID REFERENCES documents(id),
    status              VARCHAR(20)  NOT NULL DEFAULT 'UPLOADED'
        CHECK (status IN ('UPLOADED','VERIFIED','REJECTED','SUPERSEDED','ARCHIVED')),
    scan_status         VARCHAR(20)  NOT NULL DEFAULT 'NOT_SCANNED'
        CHECK (scan_status IN ('NOT_SCANNED','PENDING','CLEAN','INFECTED','FAILED')),
    expiry_date         DATE,
    uploaded_by         UUID NOT NULL REFERENCES users(id),
    verified_by         UUID REFERENCES users(id),
    verified_at         TIMESTAMPTZ,
    rejection_reason    VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(), updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(), version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_documents_reject_reason CHECK (status <> 'REJECTED' OR rejection_reason IS NOT NULL)
);
CREATE INDEX idx_documents_owner ON documents (owner_type, owner_id, status);
CREATE INDEX idx_documents_org ON documents (organization_id);
CREATE INDEX idx_documents_region ON documents (region_id);
-- Only one current (non-superseded) version per replacement chain:
CREATE UNIQUE INDEX uq_documents_replaces ON documents (replaces_document_id) WHERE replaces_document_id IS NOT NULL;
```
- **History** (uploaded, verified, rejected, replaced, downloaded, archived): written to the existing append-only `workflow_history` (entity_type `DOCUMENT`) and to `audit_logs`. No new history table is needed.
- **Required documents per owner type:** in Phase 4 a `document_requirements` table (owner_type, document_type_code, mandatory, applies_to property type) lets the Host checklist show missing documents. DISCOM document types already exist as per-DISCOM `DOCUMENT_TYPE` config codes.
- **Fully additive.** No existing table changes. Rollback: drop the two new objects, since nothing references them yet.

## 5. Authorization (enforced in `DocumentService`; controllers only check the permission)
| Owner type | Read | Upload / replace | Verify / reject |
|---|---|---|---|
| HOST_PROFILE / HOST_PROPERTY / HOST_APPLICATION | The owning HOST (`assertOwnedByCurrentUser`); ORELSE reviewers with `HOST_APPLICATION_VIEW` in scope; Auditor (read-only) | Owning HOST, only while the application is editable (DRAFT / INFO_REQUESTED) | ORELSE reviewer with `HOST_APPLICATION_REVIEW` (existing V10 permission; no new permission needed) |
| ELECTRICITY_CONNECTION / DISCOM_REQUEST | Tenant roles with `ELEC_CONNECTION_VIEW` in organization/site scope; DISCOM officers whose region covers it (`DiscomScope`); Auditor | `ELEC_CONNECTION_MANAGE` in tenant write scope | DISCOM officer of that region with `DISCOM_REQUEST_DECIDE` |

- **Out-of-scope reads return 404** (same rule as Phase 3), and out-of-scope writes return 403.
- **Every access is checked against the owner**, never against the document row alone. This prevents IDOR by changing a document ID or owner ID.
- **Separation of duties:** a user cannot verify a document they uploaded.

## 6. Upload validation
- **Size:** 25 MB per file by default (configurable, and capped by the DB CHECK). The multipart limit is set to match.
- **Allow-list:** PDF, PNG and JPEG for Phase 4 (bills, deeds, authorization letters, photographs).
  - The type is **detected from magic bytes** (`%PDF-`, `\x89PNG`, `\xFF\xD8\xFF`), and the extension must match the detected type.
  - Anything else is rejected, including HTML, SVG, Office macros, archives and executables.
  - No new dependency is needed for these three types.
- **PDFs** containing `/JavaScript`, `/Launch` or `/EmbeddedFile` are rejected. This is a byte-level check, not a full parser. **Images** must state plausible dimensions in their headers.
- **File names:** normalized, path separators and control characters removed, truncated to 255 characters, stored for display only.
- **Hash and duplicates:** SHA-256 is computed while streaming. An identical hash for the same owner returns 409, so the same file isn't uploaded twice.
- **Malware scan:** `NOT_SCANNED` until a scanner is approved. Verification of a `NOT_SCANNED` document is allowed in dev only. The setting `documents.require-clean-scan` (true in production) blocks verification until the scan is CLEAN. **Owner decision D-DOC-2.**

## 7. Secure download
- **Endpoint:** `GET /api/v1/documents/{id}/content` needs a JWT and the read check above. The backend **streams** the bytes, with:
  - `Content-Disposition: attachment; filename*=UTF-8''<sanitized>`;
  - `Content-Type` set to the detected type;
  - `X-Content-Type-Options: nosniff`;
  - `Cache-Control: no-store`;
  - `Content-Security-Policy: sandbox`.
- **No signed URLs** while the local adapter is used. If the S3 adapter is approved later, it may return 5-minute pre-signed GET URLs (V3 §8) **only after** the same authorization check, and those URLs are never logged.
- **Downloads are audited** (`DOCUMENT_DOWNLOADED`, with document ID and actor, no content).

## 8. Lifecycle and history
UPLOADED → VERIFIED | REJECTED (reason required). Replacing a document makes a new row (`version_no + 1`, `replaces_document_id`) and marks the old one SUPERSEDED. A verified document can also be replaced, which supersedes it. ARCHIVED is set by the retention job (D10). Physical deletion only happens after retention, never through an API.

**Audit actions:** `DOCUMENT_UPLOADED`, `DOCUMENT_VERIFIED`, `DOCUMENT_REJECTED`, `DOCUMENT_REPLACED`, `DOCUMENT_DOWNLOADED`, `DOCUMENT_ACCESS_DENIED`, `DOCUMENT_ARCHIVED`. The details hold IDs, type and size only: never content, storage keys or paths.

## 9. Planned APIs (Phase 4 implementation)
| Method & path | Permission | Notes |
|---|---|---|
| `POST /api/v1/documents` (multipart: ownerType, ownerId, documentTypeCode, file) | per owner (§5) | 201 with metadata; no storage key |
| `GET /api/v1/documents?ownerType=&ownerId=` | per owner | current versions; `includeHistory=true` for superseded ones |
| `GET /api/v1/documents/{id}` | per owner | metadata |
| `GET /api/v1/documents/{id}/content` | per owner | streamed download (§7) |
| `POST /api/v1/documents/{id}/replace` (multipart) | per owner | new version |
| `POST /api/v1/documents/{id}/verify` / `/reject` | verifier per owner | reject needs a reason |

## 10. Tests planned with the implementation
- Every endpoint has `@PreAuthorize`.
- Per owner type: allowed, denied and cross-tenant cases, including another host's property, another organization's connection and another DISCOM region (404 / 403).
- Wrong type disguised by extension, oversize, empty file, PDF with JavaScript, path-traversal file name.
- A user cannot verify their own upload.
- Replacement chain integrity; download headers.
- Storage keys never appear in API responses, logs or audit records.
- Local adapter: writes are atomic and stay inside the root directory.
- PostgreSQL migration tests (fresh install and upgrade from V15).

## 11. Decisions needed
| # | Decision | Recommendation |
|---|---|---|
| D-DOC-1 | Location of the local private storage directory in dev and on any self-hosted server, and how it is backed up | `D:/orelse/private_storage` in dev; included in the same backup routine as the database |
| D-DOC-2 | Malware scanner, and whether verification requires a CLEAN scan in production | Require CLEAN in production; choose a scanner (self-hosted ClamAV is free) before go-live |
| D-DOC-3 | Production storage provider (D11): self-hosted MinIO vs. a cloud provider | Defer. MinIO is free and S3-compatible; any paid provider needs your approval |
| D-DOC-4 | Retention period for documents (D10) | Agreement term + 8 years, to be confirmed with legal |
