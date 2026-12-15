package com.orelse.evmobility.modules.discom.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.integration.discom.DiscomAdapter;
import com.orelse.evmobility.integration.discom.DiscomAdapterRegistry;
import com.orelse.evmobility.integration.error.repository.IntegrationErrorRepository;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.auth.entity.User;
import com.orelse.evmobility.modules.auth.repository.OrganizationRepository;
import com.orelse.evmobility.modules.auth.repository.UserRepository;
import com.orelse.evmobility.modules.discom.dto.DiscomDtos.*;
import com.orelse.evmobility.modules.discom.entity.*;
import com.orelse.evmobility.modules.discom.repository.*;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * DISCOM master data: DISCOMs, regions, PIN codes, officers, configuration codes, integration
 * configuration and tariff reference profiles.
 *
 * <p>Write access: DISCOM_MANAGE (SUPER_ADMIN) for master data; DISCOM_TARIFF_MANAGE for tariff
 * profiles, limited to officers of that DISCOM. Read access: DISCOM reference data (name, regions,
 * codes) is visible to holders of the controller permission; a DISCOM_OFFICER sees only the DISCOMs
 * it is an officer of. Officer lists are limited to SUPER_ADMIN, AUDITOR, CPO_ADMIN and that
 * DISCOM's own officers.
 */
@Service
@RequiredArgsConstructor
public class DiscomMasterService {

    private static final LocalDate OPEN_END = LocalDate.of(9999, 12, 31);

    private final DiscomRepository discomRepository;
    private final DiscomRegionRepository regionRepository;
    private final DiscomRegionPincodeRepository pincodeRepository;
    private final DiscomOfficerRepository officerRepository;
    private final DiscomOfficerRegionRepository officerRegionRepository;
    private final DiscomConfigCodeRepository configCodeRepository;
    private final DiscomIntegrationConfigRepository integrationConfigRepository;
    private final DiscomTariffProfileRepository tariffRepository;
    private final IntegrationErrorRepository integrationErrorRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final DiscomAdapterRegistry adapterRegistry;
    private final DiscomScope scope;
    private final DbDiscomRegionScopeProvider regionScopeProvider;
    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;

    // ---------------------------------------------------------------- access helpers

    /** Loads a DISCOM the current user may read (404 otherwise, so existence is not leaked). */
    public Discom readableDiscom(UUID discomId) {
        Discom discom = discomRepository.findById(discomId)
                .orElseThrow(() -> new ResourceNotFoundException("DISCOM", "id", discomId));
        UserPrincipal p = scope.principal();
        if (p.isDiscomOfficer() && !p.isSuperAdmin() && !regionScopeProvider.officerDiscomIds(p.getId()).contains(discomId)) {
            throw new ResourceNotFoundException("DISCOM", "id", discomId);
        }
        return discom;
    }

    public Discom existingDiscom(UUID discomId) {
        return discomRepository.findById(discomId).orElseThrow(() -> new ResourceNotFoundException("DISCOM", "id", discomId));
    }

    public DiscomRegion regionOf(UUID discomId, UUID regionId) {
        DiscomRegion region = regionRepository.findById(regionId)
                .orElseThrow(() -> new BadRequestException("Region " + regionId + " does not exist."));
        if (!region.getDiscomId().equals(discomId)) {
            throw new BadRequestException("Region " + region.getCode() + " does not belong to the selected DISCOM.");
        }
        return region;
    }

    public void requireActiveCode(UUID discomId, String codeType, String code) {
        if (!configCodeRepository.existsByDiscomIdAndCodeTypeAndCodeAndActiveTrue(discomId, codeType, code)) {
            throw new BadRequestException("'" + code + "' is not an active " + codeType + " code for this DISCOM. "
                    + "Codes are configured per DISCOM under DISCOM settings.");
        }
    }

    // ---------------------------------------------------------------- DISCOMs

    @Transactional(readOnly = true)
    public List<DiscomResponse> list() {
        UserPrincipal p = scope.principal();
        List<Discom> all = discomRepository.findAll().stream().sorted(Comparator.comparing(Discom::getCode)).toList();
        if (p.isDiscomOfficer() && !p.isSuperAdmin()) {
            Set<UUID> own = regionScopeProvider.officerDiscomIds(p.getId());
            all = all.stream().filter(d -> own.contains(d.getId())).toList();
        } else if (!p.isSuperAdmin()) {
            all = all.stream().filter(d -> "ACTIVE".equals(d.getStatus())).toList();
        }
        return all.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public DiscomResponse get(UUID id) {
        return toResponse(readableDiscom(id));
    }

    @Transactional
    public DiscomResponse create(DiscomRequestBody body) {
        if (discomRepository.existsByCode(body.code())) {
            throw new ConflictException("A DISCOM with code " + body.code() + " already exists.");
        }
        validateOrganization(body.organizationId());
        Discom discom = discomRepository.save(Discom.builder()
                .code(body.code()).name(body.name().trim()).legalName(body.legalName()).stateCode(body.stateCode())
                .status(body.status() == null ? "ACTIVE" : body.status()).contactEmail(body.contactEmail())
                .contactPhone(body.contactPhone()).website(body.website()).organizationId(body.organizationId()).build());
        integrationConfigRepository.save(DiscomIntegrationConfig.builder().discomId(discom.getId()).adapterType("MANUAL").build());
        audit("DISCOM_CREATED", "DISCOM", discom.getId(), "code=" + discom.getCode() + ", state=" + discom.getStateCode());
        return toResponse(discom);
    }

    @Transactional
    public DiscomResponse update(UUID id, DiscomRequestBody body) {
        Discom discom = existingDiscom(id);
        if (!discom.getCode().equals(body.code())) {
            throw new BadRequestException("The DISCOM code cannot be changed once created.");
        }
        validateOrganization(body.organizationId());
        String before = discom.getStatus();
        discom.setName(body.name().trim());
        discom.setLegalName(body.legalName());
        discom.setStateCode(body.stateCode());
        if (body.status() != null) {
            discom.setStatus(body.status());
        }
        discom.setContactEmail(body.contactEmail());
        discom.setContactPhone(body.contactPhone());
        discom.setWebsite(body.website());
        discom.setOrganizationId(body.organizationId());
        discomRepository.save(discom);
        audit("DISCOM_UPDATED", "DISCOM", id, "status " + before + " -> " + discom.getStatus());
        return toResponse(discom);
    }

    private void validateOrganization(UUID organizationId) {
        if (organizationId == null) {
            return;
        }
        var org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new BadRequestException("Organization " + organizationId + " does not exist."));
        if (!"DISCOM".equals(org.getOrgType())) {
            throw new BadRequestException("A DISCOM can only be linked to an organization of type DISCOM.");
        }
    }

    // ---------------------------------------------------------------- regions and PIN codes

    @Transactional(readOnly = true)
    public List<RegionResponse> regions(UUID discomId) {
        readableDiscom(discomId);
        return regionRepository.findByDiscomIdOrderByLevelAscCodeAsc(discomId).stream().map(this::toResponse).toList();
    }

    @Transactional
    public RegionResponse createRegion(UUID discomId, RegionRequest body) {
        existingDiscom(discomId);
        if (regionRepository.existsByDiscomIdAndCode(discomId, body.code())) {
            throw new ConflictException("Region code " + body.code() + " already exists for this DISCOM.");
        }
        validateParent(discomId, null, body.parentId(), body.level());
        DiscomRegion region = regionRepository.save(DiscomRegion.builder().discomId(discomId).parentId(body.parentId())
                .level(body.level()).code(body.code()).name(body.name().trim())
                .active(body.active() == null || body.active()).build());
        audit("DISCOM_REGION_CREATED", "DISCOM_REGION", region.getId(), "discom=" + discomId + ", code=" + region.getCode());
        return toResponse(region);
    }

    @Transactional
    public RegionResponse updateRegion(UUID discomId, UUID regionId, RegionRequest body) {
        DiscomRegion region = regionOfOrNotFound(discomId, regionId);
        if (!region.getCode().equals(body.code()) && regionRepository.existsByDiscomIdAndCode(discomId, body.code())) {
            throw new ConflictException("Region code " + body.code() + " already exists for this DISCOM.");
        }
        validateParent(discomId, regionId, body.parentId(), body.level());
        region.setParentId(body.parentId());
        region.setLevel(body.level());
        region.setCode(body.code());
        region.setName(body.name().trim());
        if (body.active() != null) {
            region.setActive(body.active());
        }
        regionRepository.save(region);
        audit("DISCOM_REGION_UPDATED", "DISCOM_REGION", regionId, "code=" + region.getCode() + ", active=" + region.getActive());
        return toResponse(region);
    }

    private DiscomRegion regionOfOrNotFound(UUID discomId, UUID regionId) {
        return regionRepository.findById(regionId).filter(r -> r.getDiscomId().equals(discomId))
                .orElseThrow(() -> new ResourceNotFoundException("DISCOM region", "id", regionId));
    }

    private static final List<String> LEVELS = List.of("ZONE", "CIRCLE", "DIVISION", "SUBDIVISION");

    private void validateParent(UUID discomId, UUID selfId, UUID parentId, String level) {
        if (parentId == null) {
            return;
        }
        DiscomRegion parent = regionOf(discomId, parentId);
        if (LEVELS.indexOf(parent.getLevel()) >= LEVELS.indexOf(level)) {
            throw new BadRequestException("A " + level + " cannot be placed under a " + parent.getLevel() + ".");
        }
        // Reject cycles: walk up from the parent.
        UUID cursor = parentId;
        Set<UUID> seen = new HashSet<>();
        while (cursor != null) {
            if (cursor.equals(selfId) || !seen.add(cursor)) {
                throw new BadRequestException("This parent would create a cycle in the region hierarchy.");
            }
            cursor = regionRepository.findById(cursor).map(DiscomRegion::getParentId).orElse(null);
        }
    }

    @Transactional(readOnly = true)
    public List<PincodeResponse> pincodes(UUID discomId, UUID regionId) {
        readableDiscom(discomId);
        regionOfOrNotFound(discomId, regionId);
        return pincodeRepository.findByRegionIdOrderByPincodeAsc(regionId).stream()
                .map(pc -> new PincodeResponse(pc.getId(), pc.getRegionId(), pc.getPincode())).toList();
    }

    @Transactional
    public PincodeResponse addPincode(UUID discomId, UUID regionId, PincodeRequest body) {
        regionOfOrNotFound(discomId, regionId);
        if (pincodeRepository.existsByRegionIdAndPincode(regionId, body.pincode())) {
            throw new ConflictException("PIN code " + body.pincode() + " is already mapped to this region.");
        }
        DiscomRegionPincode pc = pincodeRepository.save(DiscomRegionPincode.builder().regionId(regionId).pincode(body.pincode()).build());
        audit("DISCOM_PINCODE_ADDED", "DISCOM_REGION", regionId, "pincode=" + body.pincode());
        return new PincodeResponse(pc.getId(), regionId, pc.getPincode());
    }

    @Transactional
    public void removePincode(UUID discomId, UUID regionId, UUID pincodeId) {
        regionOfOrNotFound(discomId, regionId);
        DiscomRegionPincode pc = pincodeRepository.findById(pincodeId).filter(p -> p.getRegionId().equals(regionId))
                .orElseThrow(() -> new ResourceNotFoundException("PIN code mapping", "id", pincodeId));
        pincodeRepository.delete(pc);
        audit("DISCOM_PINCODE_REMOVED", "DISCOM_REGION", regionId, "pincode=" + pc.getPincode());
    }

    // ---------------------------------------------------------------- officers

    @Transactional(readOnly = true)
    public List<OfficerResponse> officers(UUID discomId) {
        readableDiscom(discomId);
        UserPrincipal p = scope.principal();
        boolean allowed = p.isSuperAdmin() || p.isAuditor() || p.isCpoAdmin()
                || (p.isDiscomOfficer() && regionScopeProvider.officerDiscomIds(p.getId()).contains(discomId));
        if (!allowed) {
            throw new AccessDeniedException("You are not allowed to view this DISCOM's officers.");
        }
        return officerRepository.findByDiscomId(discomId).stream().map(this::toResponse).toList();
    }

    @Transactional
    public OfficerResponse assignOfficer(UUID discomId, OfficerRequest body) {
        existingDiscom(discomId);
        User user = userRepository.findById(body.userId())
                .orElseThrow(() -> new BadRequestException("User " + body.userId() + " does not exist."));
        boolean hasRole = user.getRoles().stream().anyMatch(r -> "DISCOM_OFFICER".equals(r.getName()));
        if (!hasRole) {
            throw new BadRequestException("Only users with the DISCOM_OFFICER role can be assigned as DISCOM officers.");
        }
        if (officerRepository.findByUserIdAndDiscomId(body.userId(), discomId).isPresent()) {
            throw new ConflictException("This user is already an officer of this DISCOM.");
        }
        DiscomOfficer officer = officerRepository.save(DiscomOfficer.builder().userId(body.userId()).discomId(discomId)
                .designation(body.designation()).active(body.active() == null || body.active()).build());
        replaceRegions(officer, discomId, body.regionIds());
        audit("DISCOM_OFFICER_ASSIGNED", "DISCOM_OFFICER", officer.getId(),
                "user=" + body.userId() + ", discom=" + discomId + ", regions=" + body.regionIds());
        return toResponse(officer);
    }

    @Transactional
    public OfficerResponse updateOfficer(UUID discomId, UUID officerId, OfficerRequest body) {
        DiscomOfficer officer = officerRepository.findById(officerId).filter(o -> o.getDiscomId().equals(discomId))
                .orElseThrow(() -> new ResourceNotFoundException("DISCOM officer", "id", officerId));
        if (!officer.getUserId().equals(body.userId())) {
            throw new BadRequestException("The user of an officer record cannot be changed; assign a new officer instead.");
        }
        List<UUID> before = officerRegionRepository.findByOfficerId(officerId).stream().map(DiscomOfficerRegion::getRegionId).toList();
        officer.setDesignation(body.designation());
        if (body.active() != null) {
            officer.setActive(body.active());
        }
        officerRepository.save(officer);
        replaceRegions(officer, discomId, body.regionIds());
        audit("DISCOM_OFFICER_SCOPE_CHANGED", "DISCOM_OFFICER", officerId,
                "regions " + before + " -> " + body.regionIds() + ", active=" + officer.getActive());
        return toResponse(officer);
    }

    private void replaceRegions(DiscomOfficer officer, UUID discomId, List<UUID> regionIds) {
        Set<UUID> unique = new LinkedHashSet<>(regionIds);
        for (UUID regionId : unique) {
            regionOf(discomId, regionId);
        }
        officerRegionRepository.deleteByOfficerId(officer.getId());
        officerRegionRepository.flush();
        for (UUID regionId : unique) {
            officerRegionRepository.save(DiscomOfficerRegion.builder().officerId(officer.getId()).regionId(regionId).build());
        }
    }

    // ---------------------------------------------------------------- configuration codes

    @Transactional(readOnly = true)
    public List<ConfigCodeResponse> configCodes(UUID discomId, String codeType) {
        readableDiscom(discomId);
        return configCodeRepository.findByDiscomIdOrderByCodeTypeAscCodeAsc(discomId).stream()
                .filter(c -> codeType == null || codeType.equals(c.getCodeType()))
                .map(this::toResponse).toList();
    }

    @Transactional
    public ConfigCodeResponse createConfigCode(UUID discomId, ConfigCodeRequest body) {
        existingDiscom(discomId);
        if (configCodeRepository.existsByDiscomIdAndCodeTypeAndCode(discomId, body.codeType(), body.code())) {
            throw new ConflictException(body.codeType() + " code " + body.code() + " already exists for this DISCOM.");
        }
        DiscomConfigCode code = configCodeRepository.save(DiscomConfigCode.builder().discomId(discomId).codeType(body.codeType())
                .code(body.code()).label(body.label().trim()).active(body.active() == null || body.active()).build());
        audit("DISCOM_CONFIG_CODE_CREATED", "DISCOM", discomId, body.codeType() + "=" + body.code());
        return toResponse(code);
    }

    @Transactional
    public ConfigCodeResponse updateConfigCode(UUID discomId, UUID codeId, ConfigCodeRequest body) {
        DiscomConfigCode code = configCodeRepository.findById(codeId).filter(c -> c.getDiscomId().equals(discomId))
                .orElseThrow(() -> new ResourceNotFoundException("Configuration code", "id", codeId));
        if (!code.getCodeType().equals(body.codeType()) || !code.getCode().equals(body.code())) {
            throw new BadRequestException("Code type and code cannot be changed (records may refer to them); deactivate it and add a new one.");
        }
        code.setLabel(body.label().trim());
        if (body.active() != null) {
            code.setActive(body.active());
        }
        configCodeRepository.save(code);
        audit("DISCOM_CONFIG_CODE_UPDATED", "DISCOM", discomId, body.codeType() + "=" + body.code() + ", active=" + code.getActive());
        return toResponse(code);
    }

    // ---------------------------------------------------------------- integration

    @Transactional(readOnly = true)
    public IntegrationConfigResponse integration(UUID discomId) {
        Discom discom = readableDiscom(discomId);
        DiscomIntegrationConfig config = integrationConfigRepository.findByDiscomId(discomId)
                .orElseGet(() -> DiscomIntegrationConfig.builder().discomId(discomId).adapterType("MANUAL").build());
        DiscomAdapter.Capabilities caps = adapterRegistry.isAvailable(config.getAdapterType())
                ? adapterRegistry.get(config.getAdapterType()).capabilities()
                : new DiscomAdapter.Capabilities(false, false, false, "Configured adapter is not implemented.");
        List<IntegrationErrorResponse> errors = integrationErrorRepository.findByTargetSystemAndResolvedFalse("DISCOM:" + discom.getCode())
                .stream().map(e -> new IntegrationErrorResponse(e.getId(), e.getOperationName(), e.getErrorCode(),
                        e.getErrorMessage(), e.getOccurredAt())).toList();
        return new IntegrationConfigResponse(discomId, config.getAdapterType(), config.getCredentialRef(), config.getCredentialRotatedAt(),
                config.getNotes(), caps.submitsElectronically(), caps.syncsStatus(), caps.fetchesMeterReadings(), caps.description(), errors);
    }

    @Transactional
    public IntegrationConfigResponse updateIntegration(UUID discomId, IntegrationConfigRequest body) {
        existingDiscom(discomId);
        adapterRegistry.get(body.adapterType()); // rejects adapters that are not implemented
        DiscomIntegrationConfig config = integrationConfigRepository.findByDiscomId(discomId)
                .orElseGet(() -> DiscomIntegrationConfig.builder().discomId(discomId).build());
        String beforeRef = config.getCredentialRef();
        config.setAdapterType(body.adapterType());
        config.setNotes(body.notes());
        if (!Objects.equals(beforeRef, body.credentialRef())) {
            config.setCredentialRef(body.credentialRef());
            config.setCredentialRotatedAt(Instant.now());
        }
        integrationConfigRepository.save(config);
        // Only the reference NAME is logged; there is no secret value anywhere in this record.
        audit("DISCOM_INTEGRATION_CONFIG_CHANGED", "DISCOM", discomId,
                "adapter=" + body.adapterType() + ", credentialRefChanged=" + !Objects.equals(beforeRef, body.credentialRef()));
        return integration(discomId);
    }

    // ---------------------------------------------------------------- tariff reference profiles

    @Transactional(readOnly = true)
    public List<TariffProfileResponse> tariffs(UUID discomId) {
        readableDiscom(discomId);
        return tariffRepository.findByDiscomIdOrderByCategoryCodeAscEffectiveFromDesc(discomId).stream().map(this::toResponse).toList();
    }

    @Transactional
    public TariffProfileResponse createTariff(UUID discomId, TariffProfileRequest body) {
        UserPrincipal p = scope.principal();
        if (!p.isSuperAdmin() && !regionScopeProvider.officerDiscomIds(p.getId()).contains(discomId)) {
            throw new AccessDeniedException("Only officers of this DISCOM may maintain its tariff profiles.");
        }
        discomRepository.lockById(discomId).orElseThrow(() -> new ResourceNotFoundException("DISCOM", "id", discomId));
        requireActiveCode(discomId, "CONSUMER_CATEGORY", body.categoryCode());
        if (body.effectiveTo() != null && body.effectiveTo().isBefore(body.effectiveFrom())) {
            throw new BadRequestException("effectiveTo must not be before effectiveFrom.");
        }
        if (!body.components().isObject() || body.components().isEmpty()) {
            throw new BadRequestException("components must be a non-empty JSON object of the charges as published in the tariff order.");
        }
        LocalDate to = body.effectiveTo() == null ? OPEN_END : body.effectiveTo();
        if (!tariffRepository.findOverlapping(discomId, body.categoryCode(), body.effectiveFrom(), to).isEmpty()) {
            throw new ConflictException("Another tariff profile for category " + body.categoryCode()
                    + " overlaps these dates. Close the earlier profile first.");
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(body.components());
        } catch (JsonProcessingException e) {
            throw new BadRequestException("components is not valid JSON.");
        }
        DiscomTariffProfile t = tariffRepository.save(DiscomTariffProfile.builder().discomId(discomId).categoryCode(body.categoryCode())
                .effectiveFrom(body.effectiveFrom()).effectiveTo(body.effectiveTo()).components(json)
                .sourceReference(body.sourceReference().trim()).approvedByUserId(p.getId()).build());
        audit("DISCOM_TARIFF_PROFILE_CREATED", "DISCOM_TARIFF_PROFILE", t.getId(),
                "discom=" + discomId + ", category=" + body.categoryCode() + ", from=" + body.effectiveFrom() + ", to=" + body.effectiveTo());
        return toResponse(t);
    }

    @Transactional
    public TariffProfileResponse closeTariff(UUID discomId, UUID tariffId, LocalDate effectiveTo) {
        UserPrincipal p = scope.principal();
        if (!p.isSuperAdmin() && !regionScopeProvider.officerDiscomIds(p.getId()).contains(discomId)) {
            throw new AccessDeniedException("Only officers of this DISCOM may maintain its tariff profiles.");
        }
        discomRepository.lockById(discomId).orElseThrow(() -> new ResourceNotFoundException("DISCOM", "id", discomId));
        DiscomTariffProfile t = tariffRepository.findById(tariffId).filter(x -> x.getDiscomId().equals(discomId))
                .orElseThrow(() -> new ResourceNotFoundException("Tariff profile", "id", tariffId));
        if (t.getEffectiveTo() != null) {
            throw new ConflictException("This tariff profile already has an end date.");
        }
        if (effectiveTo == null || effectiveTo.isBefore(t.getEffectiveFrom())) {
            throw new BadRequestException("effectiveTo must be on or after " + t.getEffectiveFrom() + ".");
        }
        t.setEffectiveTo(effectiveTo);
        tariffRepository.save(t);
        audit("DISCOM_TARIFF_PROFILE_CLOSED", "DISCOM_TARIFF_PROFILE", tariffId, "effectiveTo=" + effectiveTo);
        return toResponse(t);
    }

    // ---------------------------------------------------------------- mapping

    private DiscomResponse toResponse(Discom d) {
        long regions = regionRepository.findByDiscomIdOrderByLevelAscCodeAsc(d.getId()).size();
        long officers = officerRepository.findByDiscomId(d.getId()).stream().filter(DiscomOfficer::getActive).count();
        return new DiscomResponse(d.getId(), d.getCode(), d.getName(), d.getLegalName(), d.getStateCode(), d.getStatus(),
                d.getContactEmail(), d.getContactPhone(), d.getWebsite(), d.getOrganizationId(), regions, officers);
    }

    private RegionResponse toResponse(DiscomRegion r) {
        return new RegionResponse(r.getId(), r.getDiscomId(), r.getParentId(), r.getLevel(), r.getCode(), r.getName(), r.getActive());
    }

    private ConfigCodeResponse toResponse(DiscomConfigCode c) {
        return new ConfigCodeResponse(c.getId(), c.getDiscomId(), c.getCodeType(), c.getCode(), c.getLabel(), c.getActive());
    }

    private OfficerResponse toResponse(DiscomOfficer o) {
        User u = userRepository.findById(o.getUserId()).orElse(null);
        List<UUID> regions = officerRegionRepository.findByOfficerId(o.getId()).stream().map(DiscomOfficerRegion::getRegionId).toList();
        return new OfficerResponse(o.getId(), o.getUserId(), u != null ? u.getFullName() : null, u != null ? u.getEmail() : null,
                o.getDiscomId(), o.getDesignation(), o.getActive(), regions);
    }

    private TariffProfileResponse toResponse(DiscomTariffProfile t) {
        JsonNode components;
        try {
            components = objectMapper.readTree(t.getComponents());
        } catch (JsonProcessingException e) {
            components = objectMapper.getNodeFactory().textNode(t.getComponents());
        }
        return new TariffProfileResponse(t.getId(), t.getDiscomId(), t.getCategoryCode(), t.getEffectiveFrom(), t.getEffectiveTo(),
                components, t.getSourceReference(), t.getApprovedByUserId(), t.getCreatedAt());
    }

    private void audit(String action, String type, UUID id, String details) {
        auditLogService.logCurrentActor(action, type, String.valueOf(id), "SUCCESS", details);
    }
}
