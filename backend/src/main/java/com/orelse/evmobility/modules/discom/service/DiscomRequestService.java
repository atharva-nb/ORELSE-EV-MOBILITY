package com.orelse.evmobility.modules.discom.service;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.discom.dto.DiscomDtos.*;
import com.orelse.evmobility.modules.discom.entity.*;
import com.orelse.evmobility.modules.discom.repository.*;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.modules.workflow.entity.WorkflowHistory;
import com.orelse.evmobility.modules.workflow.repository.WorkflowHistoryRepository;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * DISCOM requests (new connection, load enhancement and other per-DISCOM request types) and their
 * workflow (V3 §4.2):
 * <pre>
 * DRAFT -SUBMIT-> SUBMITTED -ACKNOWLEDGE-> ACKNOWLEDGED -START_REVIEW-> UNDER_REVIEW
 * UNDER_REVIEW -REQUEST_INFO-> INFO_REQUESTED -RESPOND-> UNDER_REVIEW
 * UNDER_REVIEW -APPROVE/REJECT-> APPROVED | REJECTED -CLOSE-> CLOSED
 * DRAFT..INFO_REQUESTED -CANCEL-> CANCELLED
 * </pre>
 * Requester actions need DISCOM_REQUEST_CREATE and tenant scope; DISCOM actions need
 * DISCOM_REQUEST_DECIDE and the request's region in the officer's scope (SUPER_ADMIN may record
 * either side, e.g. a decision received on paper). An approval is a record only: it never changes
 * the electricity connection automatically. Every transition is written to workflow_history and
 * the audit log.
 */
@Service
@RequiredArgsConstructor
public class DiscomRequestService {

    public static final String ENTITY_TYPE = "DISCOM_REQUEST";

    enum Side { REQUESTER, DISCOM }

    enum Action {
        SUBMIT(Side.REQUESTER, Set.of("DRAFT"), "SUBMITTED", false),
        ACKNOWLEDGE(Side.DISCOM, Set.of("SUBMITTED"), "ACKNOWLEDGED", false),
        START_REVIEW(Side.DISCOM, Set.of("ACKNOWLEDGED"), "UNDER_REVIEW", false),
        REQUEST_INFO(Side.DISCOM, Set.of("UNDER_REVIEW"), "INFO_REQUESTED", true),
        RESPOND(Side.REQUESTER, Set.of("INFO_REQUESTED"), "UNDER_REVIEW", true),
        APPROVE(Side.DISCOM, Set.of("UNDER_REVIEW"), "APPROVED", false),
        REJECT(Side.DISCOM, Set.of("UNDER_REVIEW"), "REJECTED", true),
        CLOSE(Side.DISCOM, Set.of("APPROVED", "REJECTED"), "CLOSED", false),
        CANCEL(Side.REQUESTER, Set.of("DRAFT", "SUBMITTED", "ACKNOWLEDGED", "UNDER_REVIEW", "INFO_REQUESTED"), "CANCELLED", true);

        final Side side;
        final Set<String> from;
        final String to;
        final boolean commentRequired;

        Action(Side side, Set<String> from, String to, boolean commentRequired) {
            this.side = side;
            this.from = from;
            this.to = to;
            this.commentRequired = commentRequired;
        }
    }

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private final DiscomRequestRepository requestRepository;
    private final ElectricityConnectionRepository connectionRepository;
    private final DiscomRegionRepository regionRepository;
    private final SiteRepository siteRepository;
    private final WorkflowHistoryRepository historyRepository;
    private final DiscomMasterService master;
    private final DiscomScope scope;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public PageResponse<DiscomRequestResponse> list(UUID discomId, String status, int page, int size) {
        Specification<DiscomRequest> spec = scope.filter(scope.current());
        if (discomId != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("discomId"), discomId));
        }
        if (status != null && !status.isBlank()) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("status"), status));
        }
        var result = requestRepository.findAll(spec, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"))).map(r -> toResponse(r, false));
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public DiscomRequestResponse get(UUID id) {
        return toResponse(readable(id), true);
    }

    private DiscomRequest readable(UUID id) {
        DiscomRequest r = requestRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("DISCOM request", "id", id));
        scope.require(r.getOrganizationId(), r.getSiteId(), r.getRegionId(), "DISCOM request", id);
        return r;
    }

    @Transactional
    public DiscomRequestResponse create(DiscomRequestCreate body) {
        UserPrincipal p = scope.principal();
        Discom discom = master.existingDiscom(body.discomId());
        if (!"ACTIVE".equals(discom.getStatus())) {
            throw new BadRequestException("DISCOM " + discom.getCode() + " is inactive.");
        }
        master.regionOf(body.discomId(), body.regionId());
        master.requireActiveCode(body.discomId(), "REQUEST_TYPE", body.requestTypeCode());

        UUID orgId = p.isSuperAdmin() ? body.organizationId() : p.getOrganizationId();
        if (orgId == null) {
            throw new BadRequestException(p.isSuperAdmin() ? "organizationId is required." : "Your account is not associated with an organization.");
        }
        if (!p.isSuperAdmin() && body.organizationId() != null && !body.organizationId().equals(orgId)) {
            throw new AccessDeniedException("Cross-organization access is denied.");
        }
        UUID siteId = body.siteId();
        if (body.connectionId() != null) {
            ElectricityConnection c = connectionRepository.findById(body.connectionId())
                    .orElseThrow(() -> new BadRequestException("Electricity connection " + body.connectionId() + " does not exist."));
            if (!c.getOrganizationId().equals(orgId)) {
                throw new BadRequestException("The electricity connection belongs to a different organization.");
            }
            if (!c.getDiscomId().equals(body.discomId())) {
                throw new BadRequestException("The electricity connection is served by a different DISCOM.");
            }
            if (siteId == null) {
                siteId = c.getSiteId();
            } else if (c.getSiteId() != null && !c.getSiteId().equals(siteId)) {
                throw new BadRequestException("The electricity connection is attached to a different site.");
            }
        }
        if (siteId != null) {
            Site site = siteRepository.findById(siteId).orElseThrow(() -> new BadRequestException("Site does not exist."));
            if (site.getOrganization() == null || !site.getOrganization().getId().equals(orgId)) {
                throw new BadRequestException("The site belongs to a different organization.");
            }
        }
        scope.requireTenantWrite(orgId, siteId);

        DiscomRequest r = requestRepository.save(DiscomRequest.builder().requestNumber(newRequestNumber(discom.getCode()))
                .discomId(body.discomId()).regionId(body.regionId()).organizationId(orgId).siteId(siteId)
                .connectionId(body.connectionId()).requestTypeCode(body.requestTypeCode()).title(body.title().trim())
                .description(body.description()).requestedLoadKw(body.requestedLoadKw()).status("DRAFT").createdBy(p.getId()).build());
        history(r, null, "DRAFT", p, "REQUESTER", "Created");
        audit("DISCOM_REQUEST_CREATED", r, "type=" + r.getRequestTypeCode() + ", discom=" + discom.getCode());
        return toResponse(r, true);
    }

    @Transactional
    public DiscomRequestResponse act(UUID id, DiscomRequestAction body) {
        UserPrincipal p = scope.principal();
        DiscomRequest r = readable(id);
        Action action = Action.valueOf(body.action());
        if (!allowedActions(r, p).contains(action)) {
            if (!action.from.contains(r.getStatus())) {
                throw new BadRequestException("Action " + action + " is not possible while the request is " + r.getStatus() + ".");
            }
            throw new AccessDeniedException("You are not allowed to perform " + action + " on this request.");
        }
        String comment = body.comment() == null ? null : body.comment().trim();
        if (action.commentRequired && (comment == null || comment.isEmpty())) {
            throw new BadRequestException("A comment is required for " + action + ".");
        }
        String from = r.getStatus();
        r.setStatus(action.to);
        Instant now = Instant.now();
        if (action == Action.SUBMIT) {
            r.setSubmittedAt(now);
        }
        if (action == Action.APPROVE || action == Action.REJECT) {
            r.setDecidedAt(now);
            r.setDecidedBy(p.getId());
            r.setDecisionComment(comment);
        }
        if (body.externalReference() != null && !body.externalReference().isBlank()) {
            r.setExternalReference(body.externalReference().trim());
        }
        requestRepository.saveAndFlush(r);
        history(r, from, action.to, p, action.side.name(), comment);
        audit("DISCOM_REQUEST_" + action.name(), r, from + " -> " + action.to);
        eventPublisher.publishEvent(new DiscomRequestStatusChanged(r.getId(), from, action.to, comment));
        return toResponse(r, true);
    }

    /** Actions the principal may take now (drives the UI; the same rule is enforced in {@link #act}). */
    private List<Action> allowedActions(DiscomRequest r, UserPrincipal p) {
        List<Action> result = new ArrayList<>();
        for (Action a : Action.values()) {
            if (!a.from.contains(r.getStatus())) continue;
            if (a.side == Side.REQUESTER && canRequest(r, p)) result.add(a);
            if (a.side == Side.DISCOM && canDecide(r, p)) result.add(a);
        }
        return result;
    }

    private boolean canRequest(DiscomRequest r, UserPrincipal p) {
        if (!p.hasAuthority("DISCOM_REQUEST_CREATE")) return false;
        if (p.isSuperAdmin()) return true;
        DiscomScope.Scope s = scope.current();
        return s.mode() != DiscomScope.Mode.REGIONS && scope.allows(s, r.getOrganizationId(), r.getSiteId(), null);
    }

    private boolean canDecide(DiscomRequest r, UserPrincipal p) {
        if (!p.hasAuthority("DISCOM_REQUEST_DECIDE")) return false;
        if (p.isSuperAdmin()) return true;
        DiscomScope.Scope s = scope.current();
        return s.mode() == DiscomScope.Mode.REGIONS && s.ids().contains(r.getRegionId());
    }

    private String newRequestNumber(String discomCode) {
        for (int i = 0; i < 5; i++) {
            String candidate = "DR-" + discomCode + "-" + DAY.format(Instant.now()) + "-" + String.format("%05d", RANDOM.nextInt(100000));
            if (candidate.length() > 40) candidate = candidate.substring(0, 40);
            if (!requestRepository.existsByRequestNumber(candidate)) return candidate;
        }
        throw new IllegalStateException("Could not allocate a request number.");
    }

    private void history(DiscomRequest r, String from, String to, UserPrincipal p, String actorType, String comment) {
        historyRepository.save(WorkflowHistory.builder().entityType(ENTITY_TYPE).entityId(r.getId()).fromStatus(from).toStatus(to)
                .actorUserId(p.getId()).actorType(p.isSuperAdmin() ? "SUPER_ADMIN_" + actorType : actorType).comment(comment).build());
    }

    private DiscomRequestResponse toResponse(DiscomRequest r, boolean withHistory) {
        Discom d = master.existingDiscom(r.getDiscomId());
        String regionName = regionRepository.findById(r.getRegionId()).map(DiscomRegion::getName).orElse(null);
        String siteName = r.getSiteId() == null ? null : siteRepository.findById(r.getSiteId()).map(Site::getName).orElse(null);
        String consumer = r.getConnectionId() == null ? null
                : connectionRepository.findById(r.getConnectionId()).map(ElectricityConnection::getConsumerNumber).orElse(null);
        List<String> actions = allowedActions(r, scope.principal()).stream().map(Enum::name).toList();
        List<HistoryResponse> history = withHistory
                ? historyRepository.findByEntityTypeAndEntityIdOrderByCreatedAtAsc(ENTITY_TYPE, r.getId()).stream()
                .map(h -> new HistoryResponse(h.getId(), h.getFromStatus(), h.getToStatus(), h.getActorUserId(), h.getActorType(),
                        h.getComment(), h.getCreatedAt())).toList()
                : List.of();
        return new DiscomRequestResponse(r.getId(), r.getRequestNumber(), r.getDiscomId(), d.getCode(), r.getRegionId(), regionName,
                r.getOrganizationId(), r.getSiteId(), siteName, r.getConnectionId(), consumer, r.getRequestTypeCode(), r.getTitle(),
                r.getDescription(), r.getRequestedLoadKw(), r.getStatus(), r.getExternalReference(), r.getSubmittedAt(),
                r.getDecidedAt(), r.getDecidedBy(), r.getDecisionComment(), r.getCreatedBy(), r.getCreatedAt(), r.getUpdatedAt(),
                actions, history);
    }

    private void audit(String action, DiscomRequest r, String details) {
        auditLogService.logCurrentActor(action, ENTITY_TYPE, r.getId().toString(), "SUCCESS",
                r.getRequestNumber() + ": " + details);
    }
}
