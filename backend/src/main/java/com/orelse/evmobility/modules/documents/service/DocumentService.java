package com.orelse.evmobility.modules.documents.service;

import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.documents.dto.DocumentDtos.*;
import com.orelse.evmobility.modules.documents.entity.Document;
import com.orelse.evmobility.modules.documents.repository.DocumentRepository;
import com.orelse.evmobility.modules.documents.scan.MalwareScanPort;
import com.orelse.evmobility.modules.documents.storage.StoragePort;
import com.orelse.evmobility.modules.documents.storage.UnconfiguredStorage;
import com.orelse.evmobility.modules.workflow.entity.WorkflowHistory;
import com.orelse.evmobility.modules.workflow.repository.WorkflowHistoryRepository;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

/**
 * All document operations. Every call resolves the owner through its {@link DocumentOwnerPolicy}
 * (404 when the owner is not visible, 403 when the action is not allowed), so no endpoint can bypass ownership.
 */
@Slf4j
@Service
public class DocumentService {

    public static final String ENTITY_TYPE = "DOCUMENT";
    private static final Set<String> CURRENT = Set.of("UPLOADED", "VERIFIED", "REJECTED");

    /** Bytes plus safe metadata for a download response. */
    public record Download(Document document, InputStream stream) { }

    private final Map<String, DocumentOwnerPolicy> policies = new HashMap<>();
    private final DocumentRepository repository;
    private final StoragePort storage;
    private final MalwareScanPort scanner;
    private final ContentValidator validator;
    private final WorkflowHistoryRepository historyRepository;
    private final AuditLogService auditLogService;
    private final AccessControlService accessControlService;
    private final boolean requireCleanScan;

    public DocumentService(List<DocumentOwnerPolicy> ownerPolicies, DocumentRepository repository, StoragePort storage,
                           MalwareScanPort scanner, ContentValidator validator, WorkflowHistoryRepository historyRepository,
                           AuditLogService auditLogService, AccessControlService accessControlService,
                           @Value("${app.documents.require-clean-scan:true}") boolean requireCleanScan) {
        for (DocumentOwnerPolicy p : ownerPolicies) {
            p.ownerTypes().forEach(t -> policies.put(t, p));
        }
        this.repository = repository;
        this.storage = storage;
        this.scanner = scanner;
        this.validator = validator;
        this.historyRepository = historyRepository;
        this.auditLogService = auditLogService;
        this.accessControlService = accessControlService;
        this.requireCleanScan = requireCleanScan;
    }

    // ---------------------------------------------------------------- reads

    @Transactional(readOnly = true)
    public List<DocumentTypeInfo> documentTypes(String ownerType) {
        return policy(ownerType).documentTypes(ownerType).entrySet().stream()
                .map(e -> new DocumentTypeInfo(e.getKey(), e.getValue().stream().map(ContentValidator::label).sorted().toList()))
                .sorted(Comparator.comparing(DocumentTypeInfo::code)).toList();
    }

    @Transactional(readOnly = true)
    public List<DocumentResponse> list(String ownerType, UUID ownerId, boolean includeSuperseded) {
        DocumentOwnerPolicy policy = policy(ownerType);
        DocumentOwnerPolicy.Owner owner = policy.resolveReadable(ownerType, ownerId);
        return repository.findByOwnerTypeAndOwnerIdOrderByCreatedAtDesc(ownerType, ownerId).stream()
                .filter(d -> includeSuperseded || CURRENT.contains(d.getStatus()))
                .map(d -> toResponse(d, policy, owner)).toList();
    }

    /** Current (latest, not superseded) documents of an owner, without authorization: for internal workflow checks only. */
    @Transactional(readOnly = true)
    public List<Document> currentDocumentsInternal(String ownerType, UUID ownerId) {
        return repository.findByOwnerTypeAndOwnerIdAndStatusIn(ownerType, ownerId, CURRENT);
    }

    @Transactional(readOnly = true)
    public DocumentResponse get(UUID id) {
        Document d = readable(id);
        DocumentOwnerPolicy policy = policy(d.getOwnerType());
        return toResponse(d, policy, policy.resolveReadable(d.getOwnerType(), d.getOwnerId()));
    }

    /** Readable document entity (404 if its owner is not visible to the current user). */
    @Transactional(readOnly = true)
    public Document readable(UUID id) {
        Document d = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Document", "id", id));
        policy(d.getOwnerType()).resolveReadable(d.getOwnerType(), d.getOwnerId());
        return d;
    }

    @Transactional
    public Download download(UUID id) {
        Document d = readable(id);
        try {
            InputStream in = storage.open(d.getStorageKey());
            auditLogService.logCurrentActor("DOCUMENT_DOWNLOADED", ENTITY_TYPE, d.getId().toString(), "SUCCESS",
                    d.getOwnerType() + " " + d.getDocumentTypeCode() + " v" + d.getVersionNo());
            return new Download(d, in);
        } catch (IOException e) {
            log.error("Stored object unavailable for document {}", d.getId());
            throw new ConflictException("The file for this document is not available.");
        }
    }

    @Transactional(readOnly = true)
    public List<HistoryEntry> history(UUID id) {
        Document d = readable(id);
        // Walk back to the first version, then forward through replacements.
        Document first = d;
        while (first.getReplacesDocumentId() != null) {
            first = repository.findById(first.getReplacesDocumentId()).orElse(null);
            if (first == null) break;
        }
        List<HistoryEntry> out = new ArrayList<>();
        Document cur = first == null ? d : first;
        Set<UUID> seen = new HashSet<>();
        while (cur != null && seen.add(cur.getId())) {
            Document doc = cur;
            historyRepository.findByEntityTypeAndEntityIdOrderByCreatedAtAsc(ENTITY_TYPE, doc.getId()).forEach(h ->
                    out.add(new HistoryEntry(doc.getId(), doc.getVersionNo(), h.getFromStatus(), h.getToStatus(),
                            h.getActorUserId(), h.getActorType(), h.getComment(), h.getCreatedAt())));
            cur = repository.findByReplacesDocumentId(doc.getId()).orElse(null);
        }
        return out;
    }

    // ---------------------------------------------------------------- writes

    @Transactional
    public DocumentResponse upload(String ownerType, UUID ownerId, String documentTypeCode, LocalDate expiryDate, MultipartFile file) {
        DocumentOwnerPolicy policy = policy(ownerType);
        DocumentOwnerPolicy.Owner owner = policy.resolveReadable(ownerType, ownerId);
        String type = normalizeType(documentTypeCode);
        policy.assertCanUpload(owner, type);
        Document saved = store(policy, owner, type, expiryDate, file, null, 1);
        history(saved, null, "UPLOADED", null);
        audit("DOCUMENT_UPLOADED", saved, "SUCCESS", ownerType + " " + type + " v1, " + saved.getSizeBytes() + " bytes, scan=" + saved.getScanStatus());
        return toResponse(saved, policy, owner);
    }

    @Transactional
    public DocumentResponse replace(UUID id, LocalDate expiryDate, MultipartFile file) {
        readable(id);
        Document old = repository.lockById(id).orElseThrow(() -> new ResourceNotFoundException("Document", "id", id));
        DocumentOwnerPolicy policy = policy(old.getOwnerType());
        DocumentOwnerPolicy.Owner owner = policy.resolveReadable(old.getOwnerType(), old.getOwnerId());
        policy.assertCanUpload(owner, old.getDocumentTypeCode());
        if (!CURRENT.contains(old.getStatus())) {
            throw new ConflictException("Only the current version of a document can be replaced (this one is " + old.getStatus() + ").");
        }
        Document saved = store(policy, owner, old.getDocumentTypeCode(), expiryDate, file, old.getId(), old.getVersionNo() + 1);
        String from = old.getStatus();
        old.setStatus("SUPERSEDED");
        repository.saveAndFlush(old);
        history(old, from, "SUPERSEDED", "Replaced by version " + saved.getVersionNo());
        history(saved, null, "UPLOADED", "Replaces version " + old.getVersionNo());
        audit("DOCUMENT_REPLACED", saved, "SUCCESS", "v" + old.getVersionNo() + " -> v" + saved.getVersionNo());
        return toResponse(saved, policy, owner);
    }

    @Transactional
    public DocumentResponse verify(UUID id) {
        return decide(id, true, null);
    }

    @Transactional
    public DocumentResponse reject(UUID id, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BadRequestException("A rejection reason is required.");
        }
        return decide(id, false, reason.trim());
    }

    private DocumentResponse decide(UUID id, boolean approve, String reason) {
        readable(id);
        Document d = repository.lockById(id).orElseThrow(() -> new ResourceNotFoundException("Document", "id", id));
        DocumentOwnerPolicy policy = policy(d.getOwnerType());
        DocumentOwnerPolicy.Owner owner = policy.resolveReadable(d.getOwnerType(), d.getOwnerId());
        policy.assertCanVerify(owner);
        UserPrincipal p = accessControlService.getCurrentPrincipal();
        if (p.getId().equals(d.getUploadedBy())) {
            audit("DOCUMENT_SELF_VERIFY_DENIED", d, "DENIED", "Uploader attempted to decide on own document");
            throw new AccessDeniedException("You cannot verify or reject a document you uploaded.");
        }
        if (!"UPLOADED".equals(d.getStatus())) {
            throw new ConflictException("Only documents awaiting verification can be decided (this one is " + d.getStatus() + ").");
        }
        if (approve && requireCleanScan && !"CLEAN".equals(d.getScanStatus())) {
            throw new ConflictException("This environment requires a clean malware scan before verification; scan status is "
                    + d.getScanStatus() + ".");
        }
        if (approve && d.getExpiryDate() != null && d.getExpiryDate().isBefore(LocalDate.now(ZoneOffset.UTC))) {
            throw new ConflictException("The document has expired and cannot be verified.");
        }
        String to = approve ? "VERIFIED" : "REJECTED";
        d.setStatus(to);
        d.setVerifiedBy(p.getId());
        d.setVerifiedAt(Instant.now());
        d.setRejectionReason(reason);
        repository.saveAndFlush(d);
        history(d, "UPLOADED", to, reason);
        audit(approve ? "DOCUMENT_VERIFIED" : "DOCUMENT_REJECTED", d, "SUCCESS", d.getOwnerType() + " " + d.getDocumentTypeCode() + " v" + d.getVersionNo());
        return toResponse(d, policy, owner);
    }

    // ---------------------------------------------------------------- internals

    private Document store(DocumentOwnerPolicy policy, DocumentOwnerPolicy.Owner owner, String type, LocalDate expiryDate,
                           MultipartFile file, UUID replaces, int versionNo) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("A file is required.");
        }
        if (file.getSize() > validator.maxBytes()) {
            throw new BadRequestException("The file is larger than " + (validator.maxBytes() / (1024 * 1024)) + " MB.");
        }
        Set<String> allowed = policy.documentTypes(owner.ownerType()).get(type);
        if (allowed == null) {
            throw new BadRequestException("Document type " + type + " is not accepted for " + owner.ownerType() + ".");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("The file could not be read.");
        }
        String detected = validator.validate(bytes, file.getOriginalFilename(), allowed);
        MalwareScanPort.Result scan = scanner.scan(bytes, detected);
        if (scan == MalwareScanPort.Result.INFECTED) {
            auditLogService.logCurrentActor("DOCUMENT_UPLOAD_BLOCKED", ENTITY_TYPE, null, "DENIED", "Malware scanner flagged the upload");
            throw new BadRequestException("The file was rejected by the malware scanner.");
        }
        String key = newKey();
        try {
            storage.put(key, bytes);
        } catch (IOException e) {
            log.error("Document storage write failed: {}", e.getClass().getSimpleName());
            throw new ConflictException(UnconfiguredStorage.MESSAGE.equals(e.getMessage()) ? e.getMessage() : "The file could not be stored.");
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        storage.deleteQuietly(key);
                    }
                }
            });
        }
        UserPrincipal p = accessControlService.getCurrentPrincipal();
        try {
            return repository.saveAndFlush(Document.builder().ownerType(owner.ownerType()).ownerId(owner.ownerId())
                    .organizationId(owner.organizationId()).documentTypeCode(type).storageProvider(storage.providerName())
                    .storageKey(key).originalFilename(ContentValidator.safeFilename(file.getOriginalFilename(), detected))
                    .contentType(detected).sizeBytes((long) bytes.length).sha256(sha256(bytes)).versionNo(versionNo)
                    .replacesDocumentId(replaces).status("UPLOADED").scanStatus(scan.name()).expiryDate(expiryDate)
                    .uploadedBy(p.getId()).build());
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("This document was already replaced by a newer version.");
        }
    }

    private DocumentResponse toResponse(Document d, DocumentOwnerPolicy policy, DocumentOwnerPolicy.Owner owner) {
        List<String> actions = new ArrayList<>();
        UserPrincipal p = accessControlService.getCurrentPrincipal();
        if (CURRENT.contains(d.getStatus()) && allowed(() -> policy.assertCanUpload(owner, d.getDocumentTypeCode()))) {
            actions.add("REPLACE");
        }
        if ("UPLOADED".equals(d.getStatus()) && !p.getId().equals(d.getUploadedBy()) && allowed(() -> policy.assertCanVerify(owner))) {
            if (!requireCleanScan || "CLEAN".equals(d.getScanStatus())) {
                actions.add("VERIFY");
            }
            actions.add("REJECT");
        }
        return new DocumentResponse(d.getId(), d.getOwnerType(), d.getOwnerId(), d.getDocumentTypeCode(), d.getOriginalFilename(),
                d.getContentType(), d.getSizeBytes(), d.getSha256(), d.getVersionNo(), d.getReplacesDocumentId(), d.getStatus(),
                d.getScanStatus(), d.getExpiryDate(), d.getUploadedBy(), d.getCreatedAt(), d.getVerifiedBy(), d.getVerifiedAt(),
                d.getRejectionReason(), actions);
    }

    private static boolean allowed(Runnable check) {
        try {
            check.run();
            return true;
        } catch (AccessDeniedException | ConflictException | BadRequestException e) {
            return false;
        }
    }

    private DocumentOwnerPolicy policy(String ownerType) {
        DocumentOwnerPolicy p = ownerType == null ? null : policies.get(ownerType);
        if (p == null) {
            throw new BadRequestException("Unknown document owner type.");
        }
        return p;
    }

    private static String normalizeType(String code) {
        if (code == null || !code.matches("[A-Za-z_]{2,50}")) {
            throw new BadRequestException("documentTypeCode is invalid.");
        }
        return code.toUpperCase(Locale.ROOT);
    }

    private static String newKey() {
        Instant now = Instant.now();
        var date = now.atZone(ZoneOffset.UTC);
        return String.format("%04d/%02d/%s", date.getYear(), date.getMonthValue(), UUID.randomUUID());
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void history(Document d, String from, String to, String comment) {
        UserPrincipal p = accessControlService.getCurrentPrincipal();
        historyRepository.save(WorkflowHistory.builder().entityType(ENTITY_TYPE).entityId(d.getId()).fromStatus(from).toStatus(to)
                .actorUserId(p.getId()).actorType(p.isSuperAdmin() ? "SUPER_ADMIN" : p.isHost() ? "HOST" : p.isDiscomOfficer() ? "DISCOM" : "STAFF")
                .comment(comment).build());
    }

    private void audit(String action, Document d, String outcome, String details) {
        auditLogService.logCurrentActor(action, ENTITY_TYPE, d.getId().toString(), outcome, details);
    }
}
