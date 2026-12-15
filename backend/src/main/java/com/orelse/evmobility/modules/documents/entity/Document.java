package com.orelse.evmobility.modules.documents.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Metadata of a privately stored file. The bytes live behind {@code StoragePort}; storageKey is never exposed to clients. */
@Entity
@Table(name = "documents")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Document extends BaseEntity {
    @Column(name = "owner_type", nullable = false, length = 40)
    private String ownerType;
    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;
    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;
    @Column(name = "document_type_code", nullable = false, length = 50)
    private String documentTypeCode;
    @Column(name = "storage_provider", nullable = false, length = 30)
    private String storageProvider;
    @Column(name = "storage_key", nullable = false, length = 200)
    private String storageKey;
    @Column(name = "original_filename", nullable = false)
    private String originalFilename;
    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;
    @Column(name = "size_bytes", nullable = false)
    private Long sizeBytes;
    @Column(name = "sha256", nullable = false, length = 64)
    private String sha256;
    @Column(name = "version_no", nullable = false)
    private Integer versionNo;
    @Column(name = "replaces_document_id")
    private UUID replacesDocumentId;
    @Column(name = "status", nullable = false, length = 20)
    private String status;
    @Column(name = "scan_status", nullable = false, length = 20)
    private String scanStatus;
    @Column(name = "expiry_date")
    private LocalDate expiryDate;
    @Column(name = "uploaded_by", nullable = false)
    private UUID uploadedBy;
    @Column(name = "verified_by")
    private UUID verifiedBy;
    @Column(name = "verified_at")
    private Instant verifiedAt;
    @Column(name = "rejection_reason", length = 1000)
    private String rejectionReason;
}
