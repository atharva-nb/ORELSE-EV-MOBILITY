package com.orelse.evmobility.modules.host.service;

import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.discom.entity.Discom;
import com.orelse.evmobility.modules.discom.entity.DiscomRegion;
import com.orelse.evmobility.modules.discom.entity.DiscomRegionPincode;
import com.orelse.evmobility.modules.discom.entity.ElectricityConnection;
import com.orelse.evmobility.modules.discom.repository.DiscomRegionPincodeRepository;
import com.orelse.evmobility.modules.discom.repository.DiscomRegionRepository;
import com.orelse.evmobility.modules.discom.repository.DiscomRepository;
import com.orelse.evmobility.modules.discom.repository.ElectricityConnectionRepository;
import com.orelse.evmobility.modules.documents.entity.Document;
import com.orelse.evmobility.modules.documents.service.DocumentService;
import com.orelse.evmobility.modules.host.dto.HostDtos.*;
import com.orelse.evmobility.modules.host.entity.HostApplication;
import com.orelse.evmobility.modules.host.entity.HostDocumentRequirement;
import com.orelse.evmobility.modules.host.entity.HostProfile;
import com.orelse.evmobility.modules.host.entity.HostProperty;
import com.orelse.evmobility.modules.host.repository.*;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Host profile and property management. Workflow state changes live in {@link HostLifecycleService}. */
@Service
@RequiredArgsConstructor
public class HostPortalService {

    static final Set<String> TERMINAL = Set.of("REJECTED", "WITHDRAWN", "CANCELLED", "ACTIVE");
    /** Property data may change only while no application is under review or beyond. */
    static final Set<String> EDITABLE_APPLICATION_STATES = Set.of("DRAFT", "INFO_REQUESTED");

    private final HostAccess access;
    private final HostProfileRepository profileRepository;
    private final HostPropertyRepository propertyRepository;
    private final HostApplicationRepository applicationRepository;
    private final HostDocumentRequirementRepository requirementRepository;
    private final DiscomRepository discomRepository;
    private final DiscomRegionRepository regionRepository;
    private final DiscomRegionPincodeRepository pincodeRepository;
    private final ElectricityConnectionRepository connectionRepository;
    private final SiteRepository siteRepository;
    private final DocumentService documentService;
    private final AuditLogService auditLogService;

    // ---------------------------------------------------------------- profile (HOST self-service)

    @Transactional(readOnly = true)
    public Optional<ProfileResponse> ownProfile() {
        UserPrincipal p = access.principal();
        if (!p.isHost()) {
            throw new AccessDeniedException("Only Host accounts have a host profile.");
        }
        return profileRepository.findByUserId(p.getId()).map(this::toProfile);
    }

    @Transactional
    public ProfileResponse saveOwnProfile(ProfileRequest body) {
        UserPrincipal p = access.principal();
        if (!p.isHost()) {
            throw new AccessDeniedException("Only Host accounts have a host profile.");
        }
        if (p.getOrganizationId() == null) {
            throw new BadRequestException("Your account is not associated with an organization; contact ORELSE.");
        }
        HostProfile hp = profileRepository.findByUserId(p.getId()).orElse(null);
        boolean created = hp == null;
        if (created) {
            hp = HostProfile.builder().userId(p.getId()).organizationId(p.getOrganizationId()).build();
        }
        hp.setHostType(body.hostType());
        hp.setLegalName(body.legalName().trim());
        hp.setContactName(body.contactName().trim());
        hp.setContactEmail(body.contactEmail().trim().toLowerCase(Locale.ROOT));
        hp.setContactPhone(body.contactPhone().trim());
        hp.setAddress(blankToNull(body.address()));
        hp.setCity(blankToNull(body.city()));
        hp.setState(blankToNull(body.state()));
        hp.setPincode(blankToNull(body.pincode()));
        hp.setGstin(blankToNull(body.gstin()));
        hp = profileRepository.saveAndFlush(hp);
        auditLogService.logCurrentActor(created ? "HOST_PROFILE_CREATED" : "HOST_PROFILE_UPDATED", "HOST_PROFILE",
                hp.getId().toString(), "SUCCESS", "type=" + hp.getHostType());
        return toProfile(hp);
    }

    /** Staff view of host profiles in their organization (SUPER_ADMIN: all). */
    @Transactional(readOnly = true)
    public List<ProfileResponse> listProfiles() {
        UserPrincipal p = access.principal();
        List<HostProfile> all = p.isSuperAdmin() ? profileRepository.findAll() : List.of();
        if (!p.isSuperAdmin()) {
            if (p.isHost() || p.isDiscomOfficer() || p.getOrganizationId() == null) {
                throw new AccessDeniedException("Host profiles are visible to ORELSE staff only.");
            }
            all = profileRepository.findByOrganizationIdOrderByLegalNameAsc(p.getOrganizationId());
        }
        return all.stream().map(this::toProfile).filter(r -> p.isSuperAdmin() || visibleToStaff(r.id())).toList();
    }

    private boolean visibleToStaff(UUID profileId) {
        // Site-scoped staff only see hosts that have a property on one of their sites.
        return propertyRepository.findByHostProfileIdOrderByCreatedAtDesc(profileId).stream()
                .anyMatch(pr -> access.viewerOrNull(pr) != null)
                || access.principal().hasOrganizationWideOperationalScope();
    }

    // ---------------------------------------------------------------- properties

    @Transactional(readOnly = true)
    public List<PropertyResponse> ownProperties() {
        HostProfile hp = access.ownProfile();
        return propertyRepository.findByHostProfileIdOrderByCreatedAtDesc(hp.getId()).stream().map(this::toProperty).toList();
    }

    @Transactional(readOnly = true)
    public PropertyResponse getProperty(UUID id) {
        HostProperty pr = property(id);
        access.viewerOf(pr);
        return toProperty(pr);
    }

    @Transactional
    public PropertyResponse createProperty(PropertyRequest body) {
        HostProfile hp = access.ownProfile();
        if (!access.principal().hasAuthority("PROPERTY_MANAGE_OWN")) {
            throw new AccessDeniedException("You are not allowed to register properties.");
        }
        HostProperty pr = HostProperty.builder().hostProfileId(hp.getId()).organizationId(hp.getOrganizationId()).status("DRAFT").build();
        apply(pr, body);
        routeByPincode(pr);
        pr = propertyRepository.saveAndFlush(pr);
        auditLogService.logCurrentActor("HOST_PROPERTY_CREATED", "HOST_PROPERTY", pr.getId().toString(), "SUCCESS",
                pr.getPropertyType() + ", " + pr.getCity());
        return toProperty(pr);
    }

    @Transactional
    public PropertyResponse updateProperty(UUID id, PropertyRequest body) {
        HostProperty pr = lockedProperty(id);
        access.viewerOf(pr);
        access.requireHostOwner(pr, "PROPERTY_MANAGE_OWN");
        if (!editable(pr)) {
            throw new ConflictException("The property cannot be changed while its application is under review or later.");
        }
        String oldPincode = pr.getPincode();
        apply(pr, body);
        if (!Objects.equals(oldPincode, pr.getPincode()) && pr.getElectricityConnectionId() == null) {
            pr.setDiscomId(null);
            pr.setDiscomRegionId(null);
            routeByPincode(pr);
        }
        pr = propertyRepository.saveAndFlush(pr);
        auditLogService.logCurrentActor("HOST_PROPERTY_UPDATED", "HOST_PROPERTY", pr.getId().toString(), "SUCCESS", null);
        return toProperty(pr);
    }

    /** ORELSE staff route the property to a DISCOM region and optionally link an electricity connection of their organization. */
    @Transactional
    public PropertyResponse setElectricity(UUID id, PropertyElectricityRequest body) {
        HostProperty pr = lockedProperty(id);
        access.viewerOf(pr);
        access.requireStaff(pr, "ELEC_CONNECTION_MANAGE");
        if (pr.getSiteId() != null && "LIVE".equals(pr.getStatus())) {
            throw new ConflictException("The property is live; change its electricity details through the site's connection.");
        }
        UUID discomId = body.discomId();
        UUID regionId = body.regionId();
        if (body.electricityConnectionId() != null) {
            ElectricityConnection c = connectionRepository.findById(body.electricityConnectionId())
                    .orElseThrow(() -> new BadRequestException("Electricity connection does not exist."));
            if (!c.getOrganizationId().equals(pr.getOrganizationId())) {
                throw new BadRequestException("The electricity connection belongs to a different organization.");
            }
            if (discomId != null && !discomId.equals(c.getDiscomId()) || regionId != null && !regionId.equals(c.getRegionId())) {
                throw new BadRequestException("The electricity connection is served by a different DISCOM region.");
            }
            discomId = c.getDiscomId();
            regionId = c.getRegionId();
        }
        if (discomId == null && regionId != null) {
            throw new BadRequestException("discomId is required with regionId.");
        }
        if (discomId != null) {
            discomRepository.findById(discomId).orElseThrow(() -> new BadRequestException("DISCOM does not exist."));
        }
        if (regionId != null) {
            DiscomRegion r = regionRepository.findById(regionId).orElseThrow(() -> new BadRequestException("Region does not exist."));
            if (!r.getDiscomId().equals(discomId)) {
                throw new BadRequestException("The region belongs to a different DISCOM.");
            }
        }
        pr.setDiscomId(discomId);
        pr.setDiscomRegionId(regionId);
        pr.setElectricityConnectionId(body.electricityConnectionId());
        pr = propertyRepository.saveAndFlush(pr);
        auditLogService.logCurrentActor("HOST_PROPERTY_ELECTRICITY_SET", "HOST_PROPERTY", pr.getId().toString(), "SUCCESS",
                "discom=" + discomId + ", region=" + regionId + ", connection=" + body.electricityConnectionId());
        return toProperty(pr);
    }

    // ---------------------------------------------------------------- helpers shared with the lifecycle

    HostProperty property(UUID id) {
        return propertyRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Host property", "id", id));
    }

    HostProperty lockedProperty(UUID id) {
        return propertyRepository.lockById(id).orElseThrow(() -> new ResourceNotFoundException("Host property", "id", id));
    }

    boolean editable(HostProperty pr) {
        return editable(pr, applicationRepository);
    }

    static boolean editable(HostProperty pr, HostApplicationRepository applicationRepository) {
        if ("LIVE".equals(pr.getStatus()) || "ARCHIVED".equals(pr.getStatus())) return false;
        return applicationRepository.findByPropertyIdOrderByCreatedAtDesc(pr.getId()).stream()
                .filter(a -> !TERMINAL.contains(a.getStatus()))
                .allMatch(a -> EDITABLE_APPLICATION_STATES.contains(a.getStatus()));
    }

    /** Requirements for the property's type with the status of the current document of each type. */
    List<DocumentRequirement> requirements(HostProperty pr) {
        Map<String, HostDocumentRequirement> byType = new TreeMap<>();
        for (HostDocumentRequirement r : requirementRepository.findByPropertyTypeIn(List.of("*", pr.getPropertyType()))) {
            // A property-type specific row overrides the '*' default.
            if (!byType.containsKey(r.getDocumentTypeCode()) || !"*".equals(r.getPropertyType())) {
                byType.put(r.getDocumentTypeCode(), r);
            }
        }
        List<Document> docs = documentService.currentDocumentsInternal(HostDocumentPolicy.PROPERTY, pr.getId());
        List<DocumentRequirement> out = new ArrayList<>();
        byType.values().forEach(r -> out.add(new DocumentRequirement(r.getDocumentTypeCode(), Boolean.TRUE.equals(r.getMandatory()),
                r.getDescription(), bestStatus(docs, r.getDocumentTypeCode()))));
        return out;
    }

    /** VERIFIED beats UPLOADED beats REJECTED; null when nothing is uploaded. */
    static String bestStatus(List<Document> docs, String type) {
        String best = null;
        for (Document d : docs) {
            if (!d.getDocumentTypeCode().equals(type)) continue;
            if ("VERIFIED".equals(d.getStatus())) return "VERIFIED";
            if ("UPLOADED".equals(d.getStatus())) best = "UPLOADED";
            else if (best == null) best = d.getStatus();
        }
        return best;
    }

    PropertyResponse toProperty(HostProperty pr) {
        Discom d = pr.getDiscomId() == null ? null : discomRepository.findById(pr.getDiscomId()).orElse(null);
        DiscomRegion r = pr.getDiscomRegionId() == null ? null : regionRepository.findById(pr.getDiscomRegionId()).orElse(null);
        ElectricityConnection c = pr.getElectricityConnectionId() == null ? null
                : connectionRepository.findById(pr.getElectricityConnectionId()).orElse(null);
        var site = pr.getSiteId() == null ? null : siteRepository.findById(pr.getSiteId()).orElse(null);
        HostApplication latest = applicationRepository.findByPropertyIdOrderByCreatedAtDesc(pr.getId()).stream().findFirst().orElse(null);
        return new PropertyResponse(pr.getId(), pr.getHostProfileId(), pr.getOrganizationId(), pr.getName(), pr.getPropertyType(),
                pr.getAddress(), pr.getCity(), pr.getState(), pr.getPincode(), pr.getLatitude(), pr.getLongitude(),
                pr.getParkingTotal(), pr.getParkingOffered(), pr.getOwnershipBasis(), pr.getExpectedCapacityKw(),
                pr.getPreferredChargerType(), pr.getPreferredPowerKw(), pr.getExistingConsumerNumber(),
                pr.getExistingSanctionedLoadKw(), pr.getDiscomId(), d == null ? null : d.getCode(), pr.getDiscomRegionId(),
                r == null ? null : r.getName(), pr.getElectricityConnectionId(), c == null ? null : c.getConsumerNumber(),
                c == null ? null : c.getSanctionedLoadKw(), pr.getStatus(), pr.getSiteId(), site == null ? null : site.getName(),
                site == null ? null : site.getStatus().name(), latest == null ? null : latest.getId(),
                latest == null ? null : latest.getStatus(), editable(pr), requirements(pr), pr.getCreatedAt(), pr.getUpdatedAt());
    }

    private ProfileResponse toProfile(HostProfile hp) {
        int count = propertyRepository.findByHostProfileIdOrderByCreatedAtDesc(hp.getId()).size();
        return new ProfileResponse(hp.getId(), hp.getUserId(), hp.getOrganizationId(), hp.getHostType(), hp.getLegalName(),
                hp.getContactName(), hp.getContactEmail(), hp.getContactPhone(), hp.getAddress(), hp.getCity(), hp.getState(),
                hp.getPincode(), hp.getGstin(), count, hp.getCreatedAt(), hp.getUpdatedAt());
    }

    private void apply(HostProperty pr, PropertyRequest b) {
        if (b.parkingOffered() > b.parkingTotal()) {
            throw new BadRequestException("Parking spaces offered cannot exceed the total parking spaces.");
        }
        pr.setName(b.name().trim());
        pr.setPropertyType(b.propertyType());
        pr.setAddress(b.address().trim());
        pr.setCity(b.city().trim());
        pr.setState(b.state().trim());
        pr.setPincode(b.pincode());
        pr.setLatitude(b.latitude());
        pr.setLongitude(b.longitude());
        pr.setParkingTotal(b.parkingTotal());
        pr.setParkingOffered(b.parkingOffered());
        pr.setOwnershipBasis(b.ownershipBasis());
        pr.setExpectedCapacityKw(b.expectedCapacityKw());
        pr.setPreferredChargerType(b.preferredChargerType());
        pr.setPreferredPowerKw(b.preferredPowerKw());
        pr.setExistingConsumerNumber(blankToNull(b.existingConsumerNumber()));
        pr.setExistingSanctionedLoadKw(b.existingSanctionedLoadKw());
    }

    /** Routes the property to the DISCOM region whose PIN code list contains it, when exactly one active region matches. */
    private void routeByPincode(HostProperty pr) {
        if (pr.getDiscomRegionId() != null) return;
        List<DiscomRegion> matches = pincodeRepository.findByPincode(pr.getPincode()).stream()
                .map(DiscomRegionPincode::getRegionId).distinct()
                .map(rid -> regionRepository.findById(rid).orElse(null))
                .filter(r -> r != null && Boolean.TRUE.equals(r.getActive())).toList();
        if (matches.size() == 1) {
            pr.setDiscomId(matches.get(0).getDiscomId());
            pr.setDiscomRegionId(matches.get(0).getId());
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
