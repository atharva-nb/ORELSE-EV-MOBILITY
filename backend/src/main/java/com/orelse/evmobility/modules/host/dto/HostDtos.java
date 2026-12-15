package com.orelse.evmobility.modules.host.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class HostDtos {
    private HostDtos() {}

    // ---------------------------------------------------------------- profile

    public record ProfileRequest(
            @NotBlank @Pattern(regexp = "INDIVIDUAL|BUSINESS") String hostType,
            @NotBlank @Size(max = 200) String legalName,
            @NotBlank @Size(max = 150) String contactName,
            @NotBlank @Email @Size(max = 255) String contactEmail,
            @NotBlank @Pattern(regexp = "^[+0-9 ()-]{7,30}$", message = "must be a valid phone number") String contactPhone,
            @Size(max = 500) String address,
            @Size(max = 100) String city,
            @Size(max = 100) String state,
            @Pattern(regexp = "^[1-9][0-9]{5}$", message = "must be a 6-digit PIN code") String pincode,
            @Pattern(regexp = "^[0-9A-Z]{15}$", message = "must be a 15-character GSTIN") String gstin) { }

    public record ProfileResponse(UUID id, UUID userId, UUID organizationId, String hostType, String legalName, String contactName,
                                  String contactEmail, String contactPhone, String address, String city, String state,
                                  String pincode, String gstin, int propertyCount, Instant createdAt, Instant updatedAt) { }

    // ---------------------------------------------------------------- property

    public record PropertyRequest(
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Pattern(regexp = "SHOPPING_MALL|HOTEL|RESTAURANT|PETROL_PUMP|OFFICE|COMMERCIAL_BUILDING|APARTMENT_COMPLEX|PARKING_OPERATOR|OTHER")
            String propertyType,
            @NotBlank @Size(max = 500) String address,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Pattern(regexp = "^[1-9][0-9]{5}$", message = "must be a 6-digit PIN code") String pincode,
            @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
            @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
            @NotNull @Min(1) @Max(100000) Integer parkingTotal,
            @NotNull @Min(1) @Max(100000) Integer parkingOffered,
            @NotBlank @Pattern(regexp = "OWNED|LEASED|AUTHORIZED") String ownershipBasis,
            @DecimalMin(value = "0", inclusive = false) @DecimalMax("100000") BigDecimal expectedCapacityKw,
            @Pattern(regexp = "AC|DC|BOTH") String preferredChargerType,
            @DecimalMin(value = "0", inclusive = false) @DecimalMax("10000") BigDecimal preferredPowerKw,
            @Size(max = 50) String existingConsumerNumber,
            @DecimalMin(value = "0", inclusive = false) BigDecimal existingSanctionedLoadKw) { }

    /** Staff-only: route the property to a DISCOM region and/or link an existing electricity connection record. */
    public record PropertyElectricityRequest(UUID discomId, UUID regionId, UUID electricityConnectionId) { }

    public record DocumentRequirement(String documentTypeCode, boolean mandatory, String description, String currentStatus) { }

    public record PropertyResponse(UUID id, UUID hostProfileId, UUID organizationId, String name, String propertyType, String address,
                                   String city, String state, String pincode, BigDecimal latitude, BigDecimal longitude,
                                   int parkingTotal, int parkingOffered, String ownershipBasis, BigDecimal expectedCapacityKw,
                                   String preferredChargerType, BigDecimal preferredPowerKw, String existingConsumerNumber,
                                   BigDecimal existingSanctionedLoadKw, UUID discomId, String discomCode, UUID discomRegionId,
                                   String discomRegionName, UUID electricityConnectionId, String electricityConsumerNumber,
                                   BigDecimal connectionSanctionedLoadKw, String status, UUID siteId, String siteName, String siteStatus,
                                   UUID latestApplicationId, String latestApplicationStatus, boolean editable,
                                   List<DocumentRequirement> documentRequirements, Instant createdAt, Instant updatedAt) { }

    // ---------------------------------------------------------------- application

    public record ApplicationCreate(UUID previousApplicationId) { }

    public record CommentRequest(@NotBlank @Size(max = 2000) String comment) { }

    public record OptionalCommentRequest(@Size(max = 2000) String comment) { }

    public record DecisionRequest(@NotBlank @Pattern(regexp = "APPROVE|REJECT") String decision, @Size(max = 2000) String comment) { }

    public record LinkDiscomRequest(@NotNull UUID discomRequestId) { }

    public record NotRequiredRequest(@NotBlank @Size(max = 2000) String reason, @NotNull UUID evidenceDocumentId) { }

    public record MilestoneUpdate(@NotBlank @Pattern(regexp = "NOT_STARTED|IN_PROGRESS|DONE|BLOCKED|WAIVED") String status,
                                  @Size(max = 2000) String notes) { }

    public record CmsRegistrationCreate(@NotNull UUID chargerId, @Size(max = 2000) String notes) { }

    public record CmsRegistrationUpdate(@NotBlank @Pattern(regexp = "REQUESTED|REGISTERED_IN_CMS|HEARTBEAT_VERIFIED|FAILED") String status,
                                        @Size(max = 2000) String notes) { }

    public record HostSummary(UUID id, String hostType, String legalName, String contactName, String contactEmail, String contactPhone) { }

    public record StepResponse(String track, String status, UUID discomRequestId, String discomRequestNumber, String discomRequestStatus,
                               UUID evidenceDocumentId, UUID decidedBy, Instant decidedAt, String comment) { }

    public record MilestoneResponse(String milestoneType, boolean mandatory, String status, String notes, UUID updatedBy,
                                    Instant completedAt, Instant updatedAt) { }

    public record CmsRegistrationResponse(UUID id, UUID chargerId, String chargerCmsId, String status, String verificationSource,
                                          Instant heartbeatVerifiedAt, String notes, Instant updatedAt) { }

    public record ApplicationSummary(UUID id, String applicationNumber, String status, UUID propertyId, String propertyName,
                                     String propertyType, String city, String hostName, UUID organizationId, String orelseStatus,
                                     String discomStatus, Instant submittedAt, Instant createdAt, Instant updatedAt) { }

    public record ApplicationDetail(UUID id, String applicationNumber, String status, UUID previousApplicationId, Instant submittedAt,
                                    Instant decidedAt, String closedReason, Instant activatedAt, String viewer,
                                    PropertyResponse property, HostSummary host, StepResponse orelseStep, StepResponse discomStep,
                                    List<MilestoneResponse> milestones, List<CmsRegistrationResponse> cmsRegistrations,
                                    List<String> allowedActions, Instant createdAt, Instant updatedAt) { }

    public record ActivationCheck(String code, String label, boolean passed, String detail) { }

    public record ActivationReport(boolean ready, List<ActivationCheck> checks) { }

    public record HistoryResponse(String entityType, UUID entityId, String fromStatus, String toStatus, UUID actorUserId,
                                  String actorType, String comment, Instant at) { }
}
