package com.orelse.evmobility.modules.documents.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class DocumentDtos {
    private DocumentDtos() {}

    /** Never contains the storage key, provider path or any URL. */
    public record DocumentResponse(UUID id, String ownerType, UUID ownerId, String documentTypeCode, String originalFilename,
                                   String contentType, long sizeBytes, String sha256, int versionNo, UUID replacesDocumentId,
                                   String status, String scanStatus, LocalDate expiryDate, UUID uploadedBy, Instant uploadedAt,
                                   UUID verifiedBy, Instant verifiedAt, String rejectionReason, List<String> allowedActions) { }

    public record RejectRequest(@NotBlank @Size(max = 1000) String reason) { }

    public record HistoryEntry(UUID documentId, int versionNo, String fromStatus, String toStatus, UUID actorUserId,
                               String actorType, String comment, Instant at) { }

    public record DocumentTypeInfo(String code, List<String> acceptedFormats) { }
}
