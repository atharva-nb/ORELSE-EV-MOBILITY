package com.orelse.evmobility.modules.host.service;

import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.documents.service.ContentValidator;
import com.orelse.evmobility.modules.documents.service.DocumentOwnerPolicy;
import com.orelse.evmobility.modules.host.entity.HostApplication;
import com.orelse.evmobility.modules.host.entity.HostProperty;
import com.orelse.evmobility.modules.host.repository.HostApplicationRepository;
import com.orelse.evmobility.modules.host.repository.HostPropertyRepository;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Ownership rules for Host documents.
 * <ul>
 *   <li>Read: whoever can see the property (owning host, organization staff, DISCOM officer of the region); staff and
 *       officers also need DOCUMENT_VIEW.</li>
 *   <li>Property documents: uploaded/replaced only by the owning host, and only while the property is editable.</li>
 *   <li>Application documents: the host may add information responses while information is requested; ORELSE staff add
 *       inspection, agreement, installation, commissioning and DISCOM evidence documents.</li>
 *   <li>Verify/reject: DOCUMENT_VERIFY within the owning organization, never by the applicant or the uploader.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class HostDocumentPolicy implements DocumentOwnerPolicy {

    public static final String PROPERTY = "HOST_PROPERTY";
    public static final String APPLICATION = "HOST_APPLICATION";

    private static final Set<String> ANY = Set.of(ContentValidator.PDF, ContentValidator.PNG, ContentValidator.JPEG);
    private static final Set<String> IMAGES = Set.of(ContentValidator.PNG, ContentValidator.JPEG);
    private static final Set<String> HOST_APPLICATION_TYPES = Set.of("INFO_RESPONSE", "OTHER");
    private static final Set<String> STAFF_APPLICATION_TYPES = Set.of("SITE_INSPECTION_REPORT", "COMMERCIAL_AGREEMENT",
            "INSTALLATION_CERTIFICATE", "COMMISSIONING_REPORT", "DISCOM_EVIDENCE");

    private final HostAccess access;
    private final HostPropertyRepository propertyRepository;
    private final HostApplicationRepository applicationRepository;

    @Override
    public Set<String> ownerTypes() {
        return Set.of(PROPERTY, APPLICATION);
    }

    @Override
    public Map<String, Set<String>> documentTypes(String ownerType) {
        if (PROPERTY.equals(ownerType)) {
            return Map.of("OWNERSHIP_PROOF", ANY, "ELECTRICITY_BILL", ANY, "PROPERTY_PHOTO", IMAGES,
                    "AUTHORIZATION_LETTER", ANY, "LEASE_AGREEMENT", ANY, "OTHER", ANY);
        }
        return Map.of("INFO_RESPONSE", ANY, "OTHER", ANY, "SITE_INSPECTION_REPORT", ANY, "COMMERCIAL_AGREEMENT", ANY,
                "INSTALLATION_CERTIFICATE", ANY, "COMMISSIONING_REPORT", ANY, "DISCOM_EVIDENCE", ANY);
    }

    @Override
    public Owner resolveReadable(String ownerType, UUID ownerId) {
        HostProperty property;
        String label;
        if (PROPERTY.equals(ownerType)) {
            property = propertyRepository.findById(ownerId).orElseThrow(() -> new ResourceNotFoundException("Host property", "id", ownerId));
            label = property.getName();
        } else {
            HostApplication a = applicationRepository.findById(ownerId)
                    .orElseThrow(() -> new ResourceNotFoundException("Host application", "id", ownerId));
            property = propertyRepository.findById(a.getPropertyId()).orElseThrow();
            label = a.getApplicationNumber();
        }
        HostAccess.Viewer viewer = access.viewerOrNull(property);
        UserPrincipal p = access.principal();
        if (viewer == null || viewer != HostAccess.Viewer.HOST && viewer != HostAccess.Viewer.SUPER && !p.hasAuthority("DOCUMENT_VIEW")) {
            throw new ResourceNotFoundException(PROPERTY.equals(ownerType) ? "Host property" : "Host application", "id", ownerId);
        }
        return new Owner(ownerType, ownerId, property.getOrganizationId(), label);
    }

    @Override
    public void assertCanUpload(Owner owner, String documentTypeCode) {
        if (PROPERTY.equals(owner.ownerType())) {
            HostProperty pr = propertyRepository.findById(owner.ownerId()).orElseThrow();
            access.requireHostOwner(pr, "DOCUMENT_UPLOAD_OWN");
            if (!HostPortalService.editable(pr, applicationRepository)) {
                throw new AccessDeniedException("Property documents cannot be changed while the application is under review or later.");
            }
            return;
        }
        HostApplication a = applicationRepository.findById(owner.ownerId()).orElseThrow();
        HostProperty pr = propertyRepository.findById(a.getPropertyId()).orElseThrow();
        if (HostPortalService.TERMINAL.contains(a.getStatus())) {
            throw new AccessDeniedException("Documents cannot be added to a closed application.");
        }
        if (HOST_APPLICATION_TYPES.contains(documentTypeCode)) {
            access.requireHostOwner(pr, "DOCUMENT_UPLOAD_OWN");
            if (!"INFO_REQUESTED".equals(a.getStatus()) && !"DRAFT".equals(a.getStatus())) {
                throw new AccessDeniedException("Hosts can add application documents only while the application is a draft or information is requested.");
            }
            return;
        }
        if (STAFF_APPLICATION_TYPES.contains(documentTypeCode)) {
            UserPrincipal p = access.principal();
            String perm = p.hasAuthority("HOST_APPLICATION_REVIEW") ? "HOST_APPLICATION_REVIEW" : "HOST_MILESTONE_MANAGE";
            access.requireStaff(pr, perm);
            access.requireNotApplicant(a);
            return;
        }
        throw new AccessDeniedException("Document type " + documentTypeCode + " cannot be uploaded here.");
    }

    @Override
    public void assertCanVerify(Owner owner) {
        HostProperty pr;
        HostApplication a = null;
        if (PROPERTY.equals(owner.ownerType())) {
            pr = propertyRepository.findById(owner.ownerId()).orElseThrow();
        } else {
            a = applicationRepository.findById(owner.ownerId()).orElseThrow();
            pr = propertyRepository.findById(a.getPropertyId()).orElseThrow();
        }
        access.requireStaff(pr, "DOCUMENT_VERIFY");
        if (access.isOwner(pr.getHostProfileId(), access.principal())) {
            throw new AccessDeniedException("You cannot verify documents for your own property.");
        }
    }
}
