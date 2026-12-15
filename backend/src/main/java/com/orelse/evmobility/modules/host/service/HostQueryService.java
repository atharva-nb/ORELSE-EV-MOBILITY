package com.orelse.evmobility.modules.host.service;

import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.discom.entity.DiscomRequest;
import com.orelse.evmobility.modules.discom.repository.DiscomRequestRepository;
import com.orelse.evmobility.modules.host.dto.HostDtos.*;
import com.orelse.evmobility.modules.host.entity.*;
import com.orelse.evmobility.modules.host.repository.*;
import com.orelse.evmobility.modules.workflow.entity.WorkflowHistory;
import com.orelse.evmobility.modules.workflow.repository.WorkflowHistoryRepository;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Read models for Host applications. Every record passes {@link HostAccess} before it is returned. */
@Service
@RequiredArgsConstructor
public class HostQueryService {

    private final HostAccess access;
    private final HostPortalService portal;
    private final HostApplicationRepository applicationRepository;
    private final HostPropertyRepository propertyRepository;
    private final HostProfileRepository profileRepository;
    private final HostApprovalStepRepository stepRepository;
    private final HostMilestoneRepository milestoneRepository;
    private final CmsRegistrationRepository cmsRepository;
    private final DiscomRequestRepository discomRequestRepository;
    private final ChargerRepository chargerRepository;
    private final WorkflowHistoryRepository historyRepository;

    @Transactional(readOnly = true)
    public List<ApplicationSummary> list(String status, UUID propertyId) {
        UserPrincipal p = access.principal();
        List<HostApplication> candidates;
        if (propertyId != null) {
            HostProperty pr = propertyRepository.findById(propertyId).orElseThrow(() -> new ResourceNotFoundException("Host property", "id", propertyId));
            access.viewerOf(pr);
            candidates = applicationRepository.findByPropertyIdOrderByCreatedAtDesc(propertyId);
        } else if (p.isSuperAdmin() || p.isDiscomOfficer()) {
            candidates = applicationRepository.findAllByOrderByCreatedAtDesc();
        } else if (p.isHost() && p.getRoleNames().size() == 1) {
            candidates = profileRepository.findByUserId(p.getId())
                    .map(hp -> applicationRepository.findByHostProfileIdOrderByCreatedAtDesc(hp.getId())).orElse(List.of());
        } else if (p.getOrganizationId() != null) {
            candidates = applicationRepository.findByOrganizationIdOrderByCreatedAtDesc(p.getOrganizationId());
        } else {
            candidates = List.of();
        }
        Map<UUID, HostProperty> props = new HashMap<>();
        return candidates.stream()
                .filter(a -> status == null || status.isBlank() || status.equals(a.getStatus()))
                .filter(a -> access.viewerOrNull(props.computeIfAbsent(a.getPropertyId(), id -> propertyRepository.findById(id).orElseThrow())) != null)
                .map(a -> summary(a, props.get(a.getPropertyId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public ApplicationDetail detail(UUID id) {
        HostApplication a = applicationRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Host application", "id", id));
        HostProperty pr = propertyRepository.findById(a.getPropertyId()).orElseThrow();
        HostAccess.Viewer viewer = access.viewerOf(pr);
        boolean discomOnly = viewer == HostAccess.Viewer.DISCOM;
        HostProfile hp = profileRepository.findById(a.getHostProfileId()).orElseThrow();
        HostSummary host = discomOnly ? null : new HostSummary(hp.getId(), hp.getHostType(), hp.getLegalName(), hp.getContactName(),
                hp.getContactEmail(), hp.getContactPhone());
        StepResponse orelse = discomOnly ? null : stepRepository.findByApplicationIdAndTrack(a.getId(), "ORELSE").map(this::step).orElse(null);
        StepResponse discom = stepRepository.findByApplicationIdAndTrack(a.getId(), "DISCOM").map(this::step).orElse(null);
        List<MilestoneResponse> milestones = discomOnly ? List.of() : milestoneRepository.findByApplicationIdOrderByCreatedAtAsc(a.getId()).stream()
                .sorted(Comparator.comparingInt(m -> HostLifecycleService.MILESTONES.indexOf(m.getMilestoneType())))
                .map(m -> new MilestoneResponse(m.getMilestoneType(), Boolean.TRUE.equals(m.getMandatory()), m.getStatus(), m.getNotes(),
                        m.getUpdatedBy(), m.getCompletedAt(), m.getUpdatedAt())).toList();
        List<CmsRegistrationResponse> cms = discomOnly ? List.of() : cmsRepository.findByApplicationIdOrderByCreatedAtAsc(a.getId()).stream()
                .map(r -> new CmsRegistrationResponse(r.getId(), r.getChargerId(),
                        chargerRepository.findById(r.getChargerId()).map(c -> c.getCmsChargerId()).orElse(null), r.getStatus(),
                        r.getVerificationSource(), r.getHeartbeatVerifiedAt(), r.getNotes(), r.getUpdatedAt())).toList();
        return new ApplicationDetail(a.getId(), a.getApplicationNumber(), a.getStatus(), a.getPreviousApplicationId(), a.getSubmittedAt(),
                a.getDecidedAt(), discomOnly ? null : a.getClosedReason(), a.getActivatedAt(), viewer.name(), portal.toProperty(pr), host,
                orelse, discom, milestones, cms, actions(a, pr, viewer), a.getCreatedAt(), a.getUpdatedAt());
    }

    @Transactional(readOnly = true)
    public List<HistoryResponse> history(UUID id) {
        HostApplication a = applicationRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Host application", "id", id));
        HostAccess.Viewer viewer = access.viewerOf(propertyRepository.findById(a.getPropertyId()).orElseThrow());
        if (viewer == HostAccess.Viewer.DISCOM) {
            throw new AccessDeniedException("The full application history is available to the host and ORELSE staff.");
        }
        List<HistoryResponse> out = new ArrayList<>();
        add(out, HostLifecycleService.ENTITY_APPLICATION, a.getId());
        stepRepository.findByApplicationId(a.getId()).forEach(s -> add(out, HostLifecycleService.ENTITY_STEP, s.getId()));
        milestoneRepository.findByApplicationIdOrderByCreatedAtAsc(a.getId()).forEach(m -> add(out, HostLifecycleService.ENTITY_MILESTONE, m.getId()));
        cmsRepository.findByApplicationIdOrderByCreatedAtAsc(a.getId()).forEach(r -> add(out, HostLifecycleService.ENTITY_CMS, r.getId()));
        out.sort(Comparator.comparing(HistoryResponse::at));
        return out;
    }

    private void add(List<HistoryResponse> out, String type, UUID id) {
        for (WorkflowHistory h : historyRepository.findByEntityTypeAndEntityIdOrderByCreatedAtAsc(type, id)) {
            out.add(new HistoryResponse(type, id, h.getFromStatus(), h.getToStatus(), h.getActorUserId(), h.getActorType(), h.getComment(), h.getCreatedAt()));
        }
    }

    /** Actions the caller may attempt now; the lifecycle service re-checks every rule. */
    private List<String> actions(HostApplication a, HostProperty pr, HostAccess.Viewer viewer) {
        List<String> out = new ArrayList<>();
        String s = a.getStatus();
        if (viewer == HostAccess.Viewer.DISCOM) return out;
        if (access.hostAllowed(pr, "HOST_APPLICATION_SUBMIT")) {
            if ("DRAFT".equals(s)) out.add("SUBMIT");
            if ("INFO_REQUESTED".equals(s)) out.add("RESPOND");
            if (Set.of("DRAFT", "SUBMITTED", "UNDER_REVIEW", "INFO_REQUESTED").contains(s)) out.add("WITHDRAW");
            if (Set.of("REJECTED", "WITHDRAWN", "CANCELLED").contains(s)
                    && !applicationRepository.existsByPropertyIdAndStatusNotIn(pr.getId(), HostPortalService.TERMINAL)) out.add("RESUBMIT");
        }
        if (access.isOwner(a.getHostProfileId(), access.principal())) return out;
        boolean review = access.staffAllowed(pr, "HOST_APPLICATION_REVIEW");
        boolean milestone = access.staffAllowed(pr, "HOST_MILESTONE_MANAGE");
        boolean activate = access.staffAllowed(pr, "SITE_ACTIVATE");
        boolean cms = access.staffAllowed(pr, "CMS_REGISTRATION_MANAGE");
        String orelse = stepRepository.findByApplicationIdAndTrack(a.getId(), "ORELSE").map(HostApprovalStep::getStatus).orElse(null);
        String discom = stepRepository.findByApplicationIdAndTrack(a.getId(), "DISCOM").map(HostApprovalStep::getStatus).orElse(null);
        boolean inReview = Set.of("SUBMITTED", "UNDER_REVIEW", "INFO_REQUESTED").contains(s);
        if (review) {
            if ("SUBMITTED".equals(s)) out.add("START_REVIEW");
            if ("UNDER_REVIEW".equals(s) && "IN_REVIEW".equals(orelse)) out.addAll(List.of("REQUEST_INFO", "DECIDE_ORELSE"));
            if (inReview && "NOT_STARTED".equals(discom)) out.addAll(List.of("LINK_DISCOM_REQUEST", "DISCOM_NOT_REQUIRED"));
            if (Set.of("APPROVED_FOR_INSTALLATION", "INSTALLATION_IN_PROGRESS", "READY_FOR_ACTIVATION").contains(s)) out.add("CANCEL");
        }
        if ((milestone || review) && !"DRAFT".equals(s) && !HostPortalService.TERMINAL.contains(s)) out.add("UPDATE_MILESTONE");
        if (milestone && "APPROVED_FOR_INSTALLATION".equals(s)) out.add("START_INSTALLATION");
        if (milestone && "INSTALLATION_IN_PROGRESS".equals(s)) out.add("READY_FOR_ACTIVATION");
        if (activate && pr.getSiteId() == null && Set.of("APPROVED_FOR_INSTALLATION", "INSTALLATION_IN_PROGRESS").contains(s)) out.add("CREATE_COMMISSIONING_SITE");
        if (cms && Set.of("INSTALLATION_IN_PROGRESS", "READY_FOR_ACTIVATION").contains(s)) out.add("MANAGE_CMS_REGISTRATION");
        if (activate && "READY_FOR_ACTIVATION".equals(s)) out.add("ACTIVATE");
        if (viewer != HostAccess.Viewer.HOST) out.add("VIEW_ACTIVATION_CHECK");
        return out;
    }

    private ApplicationSummary summary(HostApplication a, HostProperty pr) {
        String host = profileRepository.findById(a.getHostProfileId()).map(HostProfile::getLegalName).orElse(null);
        HostAccess.Viewer v = access.viewerOrNull(pr);
        String orelse = v == HostAccess.Viewer.DISCOM ? null
                : stepRepository.findByApplicationIdAndTrack(a.getId(), "ORELSE").map(HostApprovalStep::getStatus).orElse(null);
        String discom = stepRepository.findByApplicationIdAndTrack(a.getId(), "DISCOM").map(HostApprovalStep::getStatus).orElse(null);
        return new ApplicationSummary(a.getId(), a.getApplicationNumber(), a.getStatus(), pr.getId(), pr.getName(), pr.getPropertyType(),
                pr.getCity(), v == HostAccess.Viewer.DISCOM ? null : host, a.getOrganizationId(), orelse, discom, a.getSubmittedAt(),
                a.getCreatedAt(), a.getUpdatedAt());
    }

    private StepResponse step(HostApprovalStep s) {
        DiscomRequest r = s.getDiscomRequestId() == null ? null : discomRequestRepository.findById(s.getDiscomRequestId()).orElse(null);
        return new StepResponse(s.getTrack(), s.getStatus(), s.getDiscomRequestId(), r == null ? null : r.getRequestNumber(),
                r == null ? null : r.getStatus(), s.getEvidenceDocumentId(), s.getDecidedBy(), s.getDecidedAt(), s.getComment());
    }
}
