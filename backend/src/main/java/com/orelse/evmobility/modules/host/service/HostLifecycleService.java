package com.orelse.evmobility.modules.host.service;

import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.auth.repository.OrganizationRepository;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.chargers.repository.ConnectorRepository;
import com.orelse.evmobility.modules.discom.entity.DiscomRequest;
import com.orelse.evmobility.modules.discom.entity.ElectricityConnection;
import com.orelse.evmobility.modules.discom.repository.DiscomRequestRepository;
import com.orelse.evmobility.modules.discom.repository.ElectricityConnectionRepository;
import com.orelse.evmobility.modules.discom.service.DiscomRequestStatusChanged;
import com.orelse.evmobility.modules.documents.entity.Document;
import com.orelse.evmobility.modules.documents.repository.DocumentRepository;
import com.orelse.evmobility.modules.host.dto.HostDtos.*;
import com.orelse.evmobility.modules.host.entity.*;
import com.orelse.evmobility.modules.host.repository.*;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.modules.workflow.entity.WorkflowHistory;
import com.orelse.evmobility.modules.workflow.repository.WorkflowHistoryRepository;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * The single enforcer of the Host application lifecycle (V3 §3): host registration → property → documents →
 * independent ORELSE and DISCOM approvals → inspection → installation → CMS registration → activation.
 * <p>
 * Rules that matter most:
 * <ul>
 *   <li>The ORELSE and DISCOM tracks are recorded separately; neither changes the other. Only the aggregate rule reads both.</li>
 *   <li>Approval never creates a site. A COMMISSIONING site is created only by an explicit SITE_ACTIVATE action, and
 *       it becomes ACTIVE only through {@link #activate}, after every guard check passes under a row lock.</li>
 *   <li>INSTALLATION done does not imply CMS registration; CMS registration is its own record.</li>
 *   <li>A host never acts on review steps, and staff never act on their own host application.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class HostLifecycleService {

    public static final String ENTITY_APPLICATION = "HOST_APPLICATION";
    public static final String ENTITY_STEP = "HOST_APPROVAL_STEP";
    public static final String ENTITY_MILESTONE = "HOST_MILESTONE";
    public static final String ENTITY_CMS = "CMS_REGISTRATION";

    static final List<String> MILESTONES = List.of("DOCUMENT_VERIFICATION", "SITE_INSPECTION", "COMMERCIAL_AGREEMENT",
            "INSTALLATION", "COMMISSIONING_TEST");
    private static final Set<String> REVIEW_STATES = Set.of("SUBMITTED", "UNDER_REVIEW", "INFO_REQUESTED");
    private static final Set<String> WITHDRAWABLE = Set.of("DRAFT", "SUBMITTED", "UNDER_REVIEW", "INFO_REQUESTED");
    private static final Set<String> CANCELLABLE = Set.of("APPROVED_FOR_INSTALLATION", "INSTALLATION_IN_PROGRESS", "READY_FOR_ACTIVATION");
    private static final Set<String> RESUBMITTABLE = Set.of("REJECTED", "WITHDRAWN", "CANCELLED");
    private static final Set<String> CMS_OK = Set.of("HEARTBEAT_VERIFIED", "LINKED");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final HostAccess access;
    private final HostPortalService portal;
    private final HostApplicationRepository applicationRepository;
    private final HostPropertyRepository propertyRepository;
    private final HostApprovalStepRepository stepRepository;
    private final HostMilestoneRepository milestoneRepository;
    private final CmsRegistrationRepository cmsRepository;
    private final DiscomRequestRepository discomRequestRepository;
    private final ElectricityConnectionRepository connectionRepository;
    private final DocumentRepository documentRepository;
    private final SiteRepository siteRepository;
    private final OrganizationRepository organizationRepository;
    private final ChargerRepository chargerRepository;
    private final ConnectorRepository connectorRepository;
    private final WorkflowHistoryRepository historyRepository;
    private final AuditLogService auditLogService;

    @Value("${app.host.cms-verification-max-age-hours:72}")
    private long cmsVerificationMaxAgeHours;

    // ================================================================ host actions

    @Transactional
    public HostApplication create(UUID propertyId, ApplicationCreate body) {
        HostProperty pr = portal.lockedProperty(propertyId);
        access.viewerOf(pr);
        access.requireHostOwner(pr, "HOST_APPLICATION_SUBMIT");
        if ("LIVE".equals(pr.getStatus()) || "ARCHIVED".equals(pr.getStatus())) {
            throw new ConflictException("This property is " + pr.getStatus() + " and cannot get a new application.");
        }
        if (applicationRepository.existsByPropertyIdAndStatusNotIn(pr.getId(), HostPortalService.TERMINAL)) {
            throw new ConflictException("This property already has an open application.");
        }
        UUID previous = body == null ? null : body.previousApplicationId();
        if (previous != null) {
            HostApplication prev = applicationRepository.findById(previous)
                    .orElseThrow(() -> new BadRequestException("The previous application does not exist."));
            if (!prev.getPropertyId().equals(pr.getId()) || !RESUBMITTABLE.contains(prev.getStatus())) {
                throw new BadRequestException("Only a rejected, withdrawn or cancelled application of this property can be resubmitted.");
            }
        }
        HostApplication a;
        try {
            a = applicationRepository.saveAndFlush(HostApplication.builder().applicationNumber(newNumber()).propertyId(pr.getId())
                    .hostProfileId(pr.getHostProfileId()).organizationId(pr.getOrganizationId()).previousApplicationId(previous)
                    .status("DRAFT").createdBy(access.principal().getId()).build());
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("This property already has an open application.");
        }
        history(ENTITY_APPLICATION, a.getId(), null, "DRAFT", previous == null ? "Created" : "Resubmission of an earlier application");
        audit(previous == null ? "HOST_APPLICATION_CREATED" : "HOST_APPLICATION_RESUBMITTED", a, "property=" + pr.getId());
        return a;
    }

    @Transactional
    public HostApplication submit(UUID id) {
        HostApplication a = locked(id);
        HostProperty pr = propertyOf(a);
        access.requireHostOwner(pr, "HOST_APPLICATION_SUBMIT");
        requireStatus(a, "DRAFT");
        List<String> missing = portal.requirements(pr).stream()
                .filter(r -> r.mandatory() && !("UPLOADED".equals(r.currentStatus()) || "VERIFIED".equals(r.currentStatus())))
                .map(DocumentRequirement::documentTypeCode).toList();
        if (!missing.isEmpty()) {
            throw new BadRequestException("Upload the mandatory documents before submitting: " + String.join(", ", missing) + ".");
        }
        // Approval tracks and milestones are created fresh for every application; nothing carries over from earlier ones.
        stepRepository.save(HostApprovalStep.builder().applicationId(a.getId()).track("ORELSE").status("PENDING").build());
        stepRepository.save(HostApprovalStep.builder().applicationId(a.getId()).track("DISCOM").status("NOT_STARTED").build());
        for (String m : MILESTONES) {
            milestoneRepository.save(HostMilestone.builder().applicationId(a.getId()).milestoneType(m).mandatory(true).status("NOT_STARTED").build());
        }
        a.setSubmittedAt(Instant.now());
        transition(a, "SUBMITTED", null);
        if ("DRAFT".equals(pr.getStatus())) {
            pr.setStatus("ACTIVE_LISTING");
            propertyRepository.save(pr);
        }
        audit("HOST_APPLICATION_SUBMITTED", a, null);
        return a;
    }

    @Transactional
    public HostApplication respond(UUID id, String comment) {
        HostApplication a = locked(id);
        access.requireHostOwner(propertyOf(a), "HOST_APPLICATION_SUBMIT");
        requireStatus(a, "INFO_REQUESTED");
        HostApprovalStep orelse = step(a, "ORELSE");
        if ("INFO_REQUESTED".equals(orelse.getStatus())) {
            setStep(orelse, "IN_REVIEW", comment, false);
        }
        transition(a, "UNDER_REVIEW", comment);
        audit("HOST_APPLICATION_INFO_PROVIDED", a, null);
        return a;
    }

    @Transactional
    public HostApplication withdraw(UUID id, String comment) {
        HostApplication a = locked(id);
        access.requireHostOwner(propertyOf(a), "HOST_APPLICATION_SUBMIT");
        if (!WITHDRAWABLE.contains(a.getStatus())) {
            throw new ConflictException("An application that is " + a.getStatus() + " cannot be withdrawn.");
        }
        a.setClosedReason(comment);
        transition(a, "WITHDRAWN", comment);
        audit("HOST_APPLICATION_WITHDRAWN", a, null);
        return a;
    }

    // ================================================================ ORELSE review track

    @Transactional
    public HostApplication startReview(UUID id) {
        HostApplication a = locked(id);
        reviewer(a, "HOST_APPLICATION_REVIEW");
        requireStatus(a, "SUBMITTED");
        setStep(step(a, "ORELSE"), "IN_REVIEW", null, false);
        transition(a, "UNDER_REVIEW", null);
        audit("HOST_APPLICATION_REVIEW_STARTED", a, null);
        return a;
    }

    @Transactional
    public HostApplication requestInfo(UUID id, String comment) {
        HostApplication a = locked(id);
        reviewer(a, "HOST_APPLICATION_REVIEW");
        requireStatus(a, "UNDER_REVIEW");
        HostApprovalStep orelse = step(a, "ORELSE");
        if (!"IN_REVIEW".equals(orelse.getStatus())) {
            throw new ConflictException("The ORELSE review is " + orelse.getStatus() + "; information can only be requested while it is in review.");
        }
        setStep(orelse, "INFO_REQUESTED", comment, false);
        transition(a, "INFO_REQUESTED", comment);
        audit("HOST_APPLICATION_INFO_REQUESTED", a, null);
        return a;
    }

    @Transactional
    public HostApplication decideOrelse(UUID id, DecisionRequest body) {
        HostApplication a = locked(id);
        reviewer(a, "HOST_APPLICATION_REVIEW");
        requireStatus(a, "UNDER_REVIEW");
        HostApprovalStep orelse = step(a, "ORELSE");
        if (!"IN_REVIEW".equals(orelse.getStatus())) {
            throw new ConflictException("The ORELSE review is already " + orelse.getStatus() + ".");
        }
        boolean approve = "APPROVE".equals(body.decision());
        String comment = body.comment() == null || body.comment().isBlank() ? null : body.comment().trim();
        if (!approve && comment == null) {
            throw new BadRequestException("A reason is required to reject.");
        }
        if (approve) {
            List<String> unverified = portal.requirements(propertyOf(a)).stream()
                    .filter(r -> r.mandatory() && !"VERIFIED".equals(r.currentStatus()))
                    .map(DocumentRequirement::documentTypeCode).toList();
            if (!unverified.isEmpty()) {
                throw new ConflictException("Verify the mandatory documents before approving: " + String.join(", ", unverified) + ".");
            }
        }
        setStep(orelse, approve ? "APPROVED" : "REJECTED", comment, true);
        audit(approve ? "HOST_ORELSE_APPROVED" : "HOST_ORELSE_REJECTED", a, comment);
        evaluate(a);
        return a;
    }

    // ================================================================ DISCOM track (mirrors a DISCOM request)

    @Transactional
    public HostApplication linkDiscomRequest(UUID id, UUID discomRequestId) {
        HostApplication a = locked(id);
        HostProperty pr = reviewer(a, "HOST_APPLICATION_REVIEW");
        if (!REVIEW_STATES.contains(a.getStatus())) {
            throw new ConflictException("A DISCOM request can be linked only while the application is in review.");
        }
        HostApprovalStep discom = step(a, "DISCOM");
        if (!"NOT_STARTED".equals(discom.getStatus()) || discom.getDiscomRequestId() != null) {
            throw new ConflictException("The DISCOM track already has a request or decision.");
        }
        DiscomRequest r = discomRequestRepository.findById(discomRequestId)
                .orElseThrow(() -> new BadRequestException("The DISCOM request does not exist."));
        if (!r.getOrganizationId().equals(a.getOrganizationId())) {
            throw new BadRequestException("The DISCOM request belongs to a different organization.");
        }
        if (Set.of("CANCELLED", "REJECTED").contains(r.getStatus())) {
            throw new BadRequestException("A " + r.getStatus() + " DISCOM request cannot be linked.");
        }
        if (pr.getDiscomId() != null && !pr.getDiscomId().equals(r.getDiscomId())) {
            throw new BadRequestException("The DISCOM request is for a different DISCOM than the property's.");
        }
        boolean usedElsewhere = stepRepository.findByDiscomRequestId(r.getId()).stream()
                .map(s -> applicationRepository.findById(s.getApplicationId()).orElse(null))
                .anyMatch(other -> other != null && !other.getId().equals(a.getId()) && !HostPortalService.TERMINAL.contains(other.getStatus()));
        if (usedElsewhere) {
            throw new ConflictException("The DISCOM request is already linked to another open application.");
        }
        discom.setDiscomRequestId(r.getId());
        setStep(discom, mapDiscomStatus(r.getStatus(), discom.getStatus()), "Linked " + r.getRequestNumber(), false);
        audit("HOST_DISCOM_REQUEST_LINKED", a, r.getRequestNumber());
        evaluate(a);
        return a;
    }

    /** DISCOM approval not required: only with a linked connection whose sanctioned load covers the request, plus verified evidence. */
    @Transactional
    public HostApplication discomNotRequired(UUID id, NotRequiredRequest body) {
        HostApplication a = locked(id);
        HostProperty pr = reviewer(a, "HOST_APPLICATION_REVIEW");
        if (!REVIEW_STATES.contains(a.getStatus())) {
            throw new ConflictException("The DISCOM track can be closed only while the application is in review.");
        }
        HostApprovalStep discom = step(a, "DISCOM");
        if (!"NOT_STARTED".equals(discom.getStatus()) || discom.getDiscomRequestId() != null) {
            throw new ConflictException("The DISCOM track already has a request or decision.");
        }
        if (pr.getElectricityConnectionId() == null) {
            throw new ConflictException("Link the property to an existing electricity connection first.");
        }
        ElectricityConnection c = connectionRepository.findById(pr.getElectricityConnectionId()).orElseThrow();
        if (!"ACTIVE".equals(c.getStatus())) {
            throw new ConflictException("The linked electricity connection is not ACTIVE.");
        }
        if (pr.getExpectedCapacityKw() == null || c.getSanctionedLoadKw() == null
                || c.getSanctionedLoadKw().compareTo(pr.getExpectedCapacityKw()) < 0) {
            throw new ConflictException("The connection's sanctioned load must be recorded and cover the expected charging capacity.");
        }
        Document evidence = documentRepository.findById(body.evidenceDocumentId())
                .orElseThrow(() -> new BadRequestException("The evidence document does not exist."));
        boolean ownsEvidence = HostDocumentPolicy.APPLICATION.equals(evidence.getOwnerType()) && evidence.getOwnerId().equals(a.getId())
                || HostDocumentPolicy.PROPERTY.equals(evidence.getOwnerType()) && evidence.getOwnerId().equals(pr.getId());
        if (!ownsEvidence || !"VERIFIED".equals(evidence.getStatus())) {
            throw new BadRequestException("The evidence must be a VERIFIED document of this application or property.");
        }
        discom.setEvidenceDocumentId(evidence.getId());
        setStep(discom, "NOT_REQUIRED", body.reason().trim(), true);
        audit("HOST_DISCOM_NOT_REQUIRED", a, body.reason().trim());
        evaluate(a);
        return a;
    }

    /** Keeps the DISCOM track in step with the linked DISCOM request (decided by the officer in the DISCOM module). */
    @EventListener
    @Transactional
    public void onDiscomRequestChanged(DiscomRequestStatusChanged event) {
        for (HostApprovalStep s : stepRepository.findByDiscomRequestId(event.requestId())) {
            HostApplication a = applicationRepository.lockById(s.getApplicationId()).orElse(null);
            if (a == null || HostPortalService.TERMINAL.contains(a.getStatus())) continue;
            if ("CANCELLED".equals(event.toStatus())) {
                s.setDiscomRequestId(null);
                setStep(s, "NOT_STARTED", "Linked DISCOM request was cancelled", false);
            } else {
                String mapped = mapDiscomStatus(event.toStatus(), s.getStatus());
                if (!mapped.equals(s.getStatus())) {
                    setStep(s, mapped, event.comment(), Set.of("APPROVED", "REJECTED").contains(mapped));
                }
            }
            evaluate(a);
        }
    }

    static String mapDiscomStatus(String requestStatus, String current) {
        return switch (requestStatus) {
            case "DRAFT" -> "NOT_STARTED";
            case "SUBMITTED", "ACKNOWLEDGED", "UNDER_REVIEW" -> "SUBMITTED";
            case "INFO_REQUESTED" -> "INFO_REQUESTED";
            case "APPROVED" -> "APPROVED";
            case "REJECTED" -> "REJECTED";
            default -> current; // CLOSED keeps the decision already recorded
        };
    }

    /** The only rule that reads both tracks. */
    private void evaluate(HostApplication a) {
        if (!REVIEW_STATES.contains(a.getStatus())) return;
        HostApprovalStep orelse = step(a, "ORELSE");
        HostApprovalStep discom = step(a, "DISCOM");
        if ("REJECTED".equals(orelse.getStatus()) || "REJECTED".equals(discom.getStatus())) {
            String reason = "REJECTED".equals(orelse.getStatus()) ? "ORELSE: " + orelse.getComment() : "DISCOM: " + discom.getComment();
            a.setDecidedAt(Instant.now());
            a.setClosedReason(reason);
            transition(a, "REJECTED", reason);
            audit("HOST_APPLICATION_REJECTED", a, reason);
            return;
        }
        boolean discomOk = "APPROVED".equals(discom.getStatus()) || "NOT_REQUIRED".equals(discom.getStatus());
        if ("UNDER_REVIEW".equals(a.getStatus()) && "APPROVED".equals(orelse.getStatus()) && discomOk) {
            a.setDecidedAt(Instant.now());
            transition(a, "APPROVED_FOR_INSTALLATION", "ORELSE approved; DISCOM " + discom.getStatus());
            audit("HOST_APPLICATION_APPROVED_FOR_INSTALLATION", a, null);
        }
    }

    // ================================================================ milestones and installation

    @Transactional
    public HostApplication updateMilestone(UUID id, String type, MilestoneUpdate body) {
        HostApplication a = locked(id);
        HostProperty pr = propertyOf(a);
        UserPrincipal p = access.principal();
        boolean waive = "WAIVED".equals(body.status());
        access.requireStaff(pr, waive ? "HOST_APPLICATION_REVIEW" : "HOST_MILESTONE_MANAGE");
        access.requireNotApplicant(a);
        if ("DRAFT".equals(a.getStatus()) || HostPortalService.TERMINAL.contains(a.getStatus())) {
            throw new ConflictException("Milestones cannot change while the application is " + a.getStatus() + ".");
        }
        HostMilestone m = milestoneRepository.findByApplicationIdAndMilestoneType(a.getId(), type)
                .orElseThrow(() -> new ResourceNotFoundException("Milestone", "type", type));
        String notes = body.notes() == null || body.notes().isBlank() ? null : body.notes().trim();
        if (waive && notes == null) {
            throw new BadRequestException("A reason is required to waive a milestone.");
        }
        if ("DONE".equals(body.status()) && Set.of("INSTALLATION", "COMMISSIONING_TEST").contains(type)
                && !Set.of("INSTALLATION_IN_PROGRESS", "READY_FOR_ACTIVATION").contains(a.getStatus())) {
            throw new ConflictException(type + " can be completed only after installation has started.");
        }
        if (Set.of("DONE", "WAIVED").contains(m.getStatus()) && "READY_FOR_ACTIVATION".equals(a.getStatus())) {
            throw new ConflictException("Completed milestones are locked once the application is ready for activation.");
        }
        String from = m.getStatus();
        m.setStatus(body.status());
        m.setNotes(notes);
        m.setUpdatedBy(p.getId());
        m.setCompletedAt(Set.of("DONE", "WAIVED").contains(body.status()) ? Instant.now() : null);
        milestoneRepository.saveAndFlush(m);
        history(ENTITY_MILESTONE, m.getId(), from, body.status(), type + (notes == null ? "" : ": " + notes));
        audit("HOST_MILESTONE_" + body.status(), a, type);
        return a;
    }

    @Transactional
    public HostApplication startInstallation(UUID id) {
        HostApplication a = locked(id);
        HostProperty pr = propertyOf(a);
        access.requireStaff(pr, "HOST_MILESTONE_MANAGE");
        access.requireNotApplicant(a);
        requireStatus(a, "APPROVED_FOR_INSTALLATION");
        List<String> open = openMilestones(a, List.of("SITE_INSPECTION", "COMMERCIAL_AGREEMENT"));
        if (!open.isEmpty()) {
            throw new ConflictException("Complete these milestones before installation: " + String.join(", ", open) + ".");
        }
        transition(a, "INSTALLATION_IN_PROGRESS", null);
        audit("HOST_INSTALLATION_STARTED", a, null);
        return a;
    }

    /** Explicit creation of the (not yet operational) site record that chargers are installed under. */
    @Transactional
    public HostApplication createCommissioningSite(UUID id) {
        HostApplication a = locked(id);
        HostProperty pr = portal.lockedProperty(a.getPropertyId());
        access.requireStaff(pr, "SITE_ACTIVATE");
        access.requireNotApplicant(a);
        if (!Set.of("APPROVED_FOR_INSTALLATION", "INSTALLATION_IN_PROGRESS").contains(a.getStatus())) {
            throw new ConflictException("A commissioning site can be created only after both approvals.");
        }
        if (pr.getSiteId() != null) {
            throw new ConflictException("This property already has a site.");
        }
        Site site;
        try {
            site = siteRepository.saveAndFlush(Site.builder().siteCode("HS-" + a.getApplicationNumber().substring(3))
                    .name(pr.getName()).address(pr.getAddress()).city(pr.getCity()).state(pr.getState()).postalCode(pr.getPincode())
                    .latitude(pr.getLatitude()).longitude(pr.getLongitude()).totalGridCapacityKw(pr.getExpectedCapacityKw())
                    .status(SiteStatus.COMMISSIONING).organization(organizationRepository.getReferenceById(pr.getOrganizationId()))
                    .hostPropertyId(pr.getId()).build());
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("A site already exists for this property.");
        }
        pr.setSiteId(site.getId());
        propertyRepository.saveAndFlush(pr);
        history(ENTITY_APPLICATION, a.getId(), a.getStatus(), a.getStatus(), "Commissioning site " + site.getSiteCode() + " created (not operational)");
        audit("HOST_COMMISSIONING_SITE_CREATED", a, site.getSiteCode());
        return a;
    }

    @Transactional
    public HostApplication addCmsRegistration(UUID id, CmsRegistrationCreate body) {
        HostApplication a = locked(id);
        HostProperty pr = propertyOf(a);
        access.requireStaff(pr, "CMS_REGISTRATION_MANAGE");
        access.requireNotApplicant(a);
        if (!Set.of("INSTALLATION_IN_PROGRESS", "READY_FOR_ACTIVATION").contains(a.getStatus())) {
            throw new ConflictException("CMS registration is recorded during installation.");
        }
        Charger charger = chargerRepository.findById(body.chargerId())
                .orElseThrow(() -> new BadRequestException("The charger does not exist."));
        if (pr.getSiteId() == null || charger.getStation() == null || !pr.getSiteId().equals(charger.getStation().getSite().getId())) {
            throw new BadRequestException("The charger must be installed at this property's site.");
        }
        if (cmsRepository.findByChargerId(charger.getId()).isPresent()) {
            throw new ConflictException("This charger already has a CMS registration record.");
        }
        CmsRegistration r = cmsRepository.saveAndFlush(CmsRegistration.builder().applicationId(a.getId()).chargerId(charger.getId())
                .status("REQUESTED").verificationSource("MANUAL").notes(body.notes()).updatedBy(access.principal().getId()).build());
        history(ENTITY_CMS, r.getId(), null, "REQUESTED", charger.getCmsChargerId());
        audit("HOST_CMS_REGISTRATION_REQUESTED", a, charger.getCmsChargerId());
        return a;
    }

    /** Manual CMS registration tracking (no CMS API is integrated; recorded as verification_source=MANUAL). */
    @Transactional
    public HostApplication updateCmsRegistration(UUID id, UUID registrationId, CmsRegistrationUpdate body) {
        HostApplication a = locked(id);
        access.requireStaff(propertyOf(a), "CMS_REGISTRATION_MANAGE");
        access.requireNotApplicant(a);
        if (!Set.of("INSTALLATION_IN_PROGRESS", "READY_FOR_ACTIVATION").contains(a.getStatus())) {
            throw new ConflictException("CMS registration can change only during installation.");
        }
        CmsRegistration r = cmsRepository.findById(registrationId)
                .filter(x -> x.getApplicationId().equals(a.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("CMS registration", "id", registrationId));
        Map<String, Set<String>> allowed = Map.of(
                "REQUESTED", Set.of("REGISTERED_IN_CMS", "FAILED"),
                "REGISTERED_IN_CMS", Set.of("HEARTBEAT_VERIFIED", "FAILED"),
                "HEARTBEAT_VERIFIED", Set.of("HEARTBEAT_VERIFIED", "FAILED"),
                "FAILED", Set.of("REQUESTED"));
        if (!allowed.getOrDefault(r.getStatus(), Set.of()).contains(body.status())) {
            throw new ConflictException("CMS registration cannot move from " + r.getStatus() + " to " + body.status() + ".");
        }
        String notes = body.notes() == null || body.notes().isBlank() ? null : body.notes().trim();
        if ("HEARTBEAT_VERIFIED".equals(body.status()) && notes == null) {
            throw new BadRequestException("Describe how the heartbeat was verified (manual record; no CMS API is connected).");
        }
        if ("READY_FOR_ACTIVATION".equals(a.getStatus()) && "FAILED".equals(body.status())) {
            transition(a, "INSTALLATION_IN_PROGRESS", "CMS registration failed for a charger");
        }
        String from = r.getStatus();
        r.setStatus(body.status());
        r.setNotes(notes);
        r.setUpdatedBy(access.principal().getId());
        r.setHeartbeatVerifiedAt("HEARTBEAT_VERIFIED".equals(body.status()) ? Instant.now() : "FAILED".equals(body.status()) || "REQUESTED".equals(body.status()) ? null : r.getHeartbeatVerifiedAt());
        cmsRepository.saveAndFlush(r);
        history(ENTITY_CMS, r.getId(), from, body.status(), notes);
        audit("HOST_CMS_REGISTRATION_" + body.status(), a, r.getChargerId().toString());
        return a;
    }

    @Transactional
    public HostApplication readyForActivation(UUID id) {
        HostApplication a = locked(id);
        HostProperty pr = propertyOf(a);
        access.requireStaff(pr, "HOST_MILESTONE_MANAGE");
        access.requireNotApplicant(a);
        requireStatus(a, "INSTALLATION_IN_PROGRESS");
        List<String> open = openMilestones(a, List.of("INSTALLATION"));
        if (!open.isEmpty()) {
            throw new ConflictException("Installation must be completed first.");
        }
        if (pr.getSiteId() == null) {
            throw new ConflictException("Create the commissioning site first.");
        }
        if (cmsRepository.findByApplicationIdOrderByCreatedAtAsc(a.getId()).stream().noneMatch(r -> CMS_OK.contains(r.getStatus()))) {
            throw new ConflictException("At least one charger needs a verified CMS heartbeat.");
        }
        transition(a, "READY_FOR_ACTIVATION", null);
        audit("HOST_READY_FOR_ACTIVATION", a, null);
        return a;
    }

    @Transactional
    public HostApplication cancel(UUID id, String reason) {
        HostApplication a = locked(id);
        HostProperty pr = portal.lockedProperty(a.getPropertyId());
        access.requireStaff(pr, "HOST_APPLICATION_REVIEW");
        access.requireNotApplicant(a);
        if (!CANCELLABLE.contains(a.getStatus())) {
            throw new ConflictException("An application that is " + a.getStatus() + " cannot be cancelled.");
        }
        if (pr.getSiteId() != null) {
            siteRepository.findById(pr.getSiteId()).filter(s -> s.getStatus() == SiteStatus.COMMISSIONING).ifPresent(s -> {
                s.setStatus(SiteStatus.DECOMMISSIONED);
                siteRepository.save(s);
            });
        }
        a.setClosedReason(reason);
        transition(a, "CANCELLED", reason);
        audit("HOST_APPLICATION_CANCELLED", a, reason);
        return a;
    }

    // ================================================================ activation guard (V3 §3.3)

    @Transactional(readOnly = true)
    public ActivationReport activationCheck(UUID id) {
        HostApplication a = applicationRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Host application", "id", id));
        HostProperty pr = propertyOf(a);
        HostAccess.Viewer v = access.viewerOf(pr);
        if (v == HostAccess.Viewer.HOST || v == HostAccess.Viewer.DISCOM) {
            throw new AccessDeniedException("The activation checklist is available to ORELSE staff.");
        }
        return checks(a, pr);
    }

    @Transactional
    public HostApplication activate(UUID id) {
        HostApplication a = locked(id);
        HostProperty pr = portal.lockedProperty(a.getPropertyId());
        access.viewerOf(pr);
        access.requireStaff(pr, "SITE_ACTIVATE");
        access.requireNotApplicant(a);
        ActivationReport report = checks(a, pr);
        if (!report.ready()) {
            String failed = report.checks().stream().filter(c -> !c.passed()).map(ActivationCheck::label).reduce((x, y) -> x + "; " + y).orElse("");
            audit("HOST_ACTIVATION_BLOCKED", a, failed);
            throw new ConflictException("Activation blocked: " + failed + ".");
        }
        Site site = siteRepository.findById(pr.getSiteId()).orElseThrow();
        site.setStatus(SiteStatus.ACTIVE);
        siteRepository.saveAndFlush(site);
        Instant now = Instant.now();
        for (CmsRegistration r : cmsRepository.findByApplicationIdOrderByCreatedAtAsc(a.getId())) {
            if ("HEARTBEAT_VERIFIED".equals(r.getStatus())) {
                r.setStatus("LINKED");
                cmsRepository.save(r);
                history(ENTITY_CMS, r.getId(), "HEARTBEAT_VERIFIED", "LINKED", "Linked at activation");
            }
        }
        pr.setStatus("LIVE");
        propertyRepository.saveAndFlush(pr);
        a.setActivatedAt(now);
        a.setActivatedBy(access.principal().getId());
        transition(a, "ACTIVE", "Site " + site.getSiteCode() + " activated");
        audit("HOST_SITE_ACTIVATED", a, site.getSiteCode());
        return a;
    }

    private ActivationReport checks(HostApplication a, HostProperty pr) {
        List<ActivationCheck> c = new ArrayList<>();
        c.add(new ActivationCheck("STATUS", "Application is ready for activation", "READY_FOR_ACTIVATION".equals(a.getStatus()), a.getStatus()));
        HostApprovalStep orelse = stepRepository.findByApplicationIdAndTrack(a.getId(), "ORELSE").orElse(null);
        HostApprovalStep discom = stepRepository.findByApplicationIdAndTrack(a.getId(), "DISCOM").orElse(null);
        c.add(new ActivationCheck("ORELSE_APPROVAL", "ORELSE approval recorded", orelse != null && "APPROVED".equals(orelse.getStatus()),
                orelse == null ? "missing" : orelse.getStatus()));
        boolean discomOk = discom != null && ("APPROVED".equals(discom.getStatus())
                || "NOT_REQUIRED".equals(discom.getStatus()) && discom.getEvidenceDocumentId() != null);
        c.add(new ActivationCheck("DISCOM_APPROVAL", "DISCOM approval recorded (or not required, with evidence)", discomOk,
                discom == null ? "missing" : discom.getStatus()));
        List<String> open = openMilestones(a, MILESTONES);
        c.add(new ActivationCheck("MILESTONES", "All mandatory milestones done or waived", open.isEmpty(),
                open.isEmpty() ? "all complete" : "open: " + String.join(", ", open)));
        Site site = pr.getSiteId() == null ? null : siteRepository.findById(pr.getSiteId()).orElse(null);
        boolean siteOk = site != null && site.getStatus() == SiteStatus.COMMISSIONING && pr.getId().equals(site.getHostPropertyId());
        c.add(new ActivationCheck("SITE", "One commissioning site linked to this property", siteOk,
                site == null ? "no site" : site.getSiteCode() + " " + site.getStatus()));
        Instant freshAfter = Instant.now().minus(Duration.ofHours(cmsVerificationMaxAgeHours));
        long verified = cmsRepository.findByApplicationIdOrderByCreatedAtAsc(a.getId()).stream()
                .filter(r -> CMS_OK.contains(r.getStatus()) && r.getHeartbeatVerifiedAt() != null && r.getHeartbeatVerifiedAt().isAfter(freshAfter))
                .count();
        c.add(new ActivationCheck("CMS_HEARTBEAT", "At least one charger with a CMS heartbeat verified in the last "
                + cmsVerificationMaxAgeHours + " h (manual record)", verified > 0, verified + " verified"));
        List<Connector> connectors = site == null ? List.of() : chargerRepository.findBySiteId(site.getId()).stream()
                .flatMap(ch -> connectorRepository.findByChargerId(ch.getId()).stream()).toList();
        long withoutTariff = connectors.stream().filter(x -> x.getTariffReference() == null).count();
        c.add(new ActivationCheck("TARIFFS", "Every connector has a tariff", !connectors.isEmpty() && withoutTariff == 0,
                connectors.isEmpty() ? "no connectors" : withoutTariff + " of " + connectors.size() + " without tariff"));
        return new ActivationReport(c.stream().allMatch(ActivationCheck::passed), c);
    }

    // ================================================================ helpers

    HostApplication locked(UUID id) {
        HostApplication a = applicationRepository.lockById(id).orElseThrow(() -> new ResourceNotFoundException("Host application", "id", id));
        access.viewerOf(propertyOf(a));
        return a;
    }

    HostProperty propertyOf(HostApplication a) {
        return propertyRepository.findById(a.getPropertyId()).orElseThrow();
    }

    private HostProperty reviewer(HostApplication a, String permission) {
        HostProperty pr = propertyOf(a);
        access.requireStaff(pr, permission);
        access.requireNotApplicant(a);
        return pr;
    }

    private static void requireStatus(HostApplication a, String status) {
        if (!status.equals(a.getStatus())) {
            throw new ConflictException("This action needs the application to be " + status + "; it is " + a.getStatus() + ".");
        }
    }

    private HostApprovalStep step(HostApplication a, String track) {
        return stepRepository.findByApplicationIdAndTrack(a.getId(), track)
                .orElseThrow(() -> new ConflictException("The application has not been submitted."));
    }

    private List<String> openMilestones(HostApplication a, List<String> types) {
        List<String> open = new ArrayList<>();
        for (String t : types) {
            HostMilestone m = milestoneRepository.findByApplicationIdAndMilestoneType(a.getId(), t).orElse(null);
            if (m == null || Boolean.TRUE.equals(m.getMandatory()) && !Set.of("DONE", "WAIVED").contains(m.getStatus())) {
                open.add(t);
            }
        }
        return open;
    }

    private void setStep(HostApprovalStep s, String to, String comment, boolean decision) {
        String from = s.getStatus();
        s.setStatus(to);
        if (comment != null) s.setComment(comment);
        if (decision) {
            s.setDecidedBy(access.principal().getId());
            s.setDecidedAt(Instant.now());
        }
        stepRepository.saveAndFlush(s);
        history(ENTITY_STEP, s.getId(), from, to, s.getTrack() + (comment == null ? "" : ": " + comment));
    }

    private void transition(HostApplication a, String to, String comment) {
        String from = a.getStatus();
        a.setStatus(to);
        applicationRepository.saveAndFlush(a);
        history(ENTITY_APPLICATION, a.getId(), from, to, comment);
    }

    private void history(String type, UUID id, String from, String to, String comment) {
        UserPrincipal p = access.principal();
        String actor = p.isSuperAdmin() ? "SUPER_ADMIN" : p.isHost() ? "HOST" : p.isDiscomOfficer() ? "DISCOM" : "STAFF";
        historyRepository.save(WorkflowHistory.builder().entityType(type).entityId(id).fromStatus(from).toStatus(to)
                .actorUserId(p.getId()).actorType(actor).comment(comment == null ? null : comment.length() > 2000 ? comment.substring(0, 2000) : comment).build());
    }

    private void audit(String action, HostApplication a, String details) {
        auditLogService.logCurrentActor(action, ENTITY_APPLICATION, a.getId().toString(), "SUCCESS",
                a.getApplicationNumber() + (details == null ? "" : ": " + details));
    }

    private String newNumber() {
        for (int i = 0; i < 5; i++) {
            String n = "HA-" + DAY.format(Instant.now()) + "-" + String.format("%05d", RANDOM.nextInt(100000));
            if (!applicationRepository.existsByApplicationNumber(n)) return n;
        }
        throw new IllegalStateException("Could not allocate an application number.");
    }
}
