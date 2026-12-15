package com.orelse.evmobility.modules.discom.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Request and response payloads of the DISCOM module (Phase 3). */
public final class DiscomDtos {

    private DiscomDtos() {
    }

    // ---------------------------------------------------------------- DISCOM master data

    public record DiscomRequestBody(
            @NotBlank @Pattern(regexp = "^[A-Z0-9_-]{2,30}$", message = "must be 2-30 upper-case letters, digits, _ or -") String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 255) String legalName,
            @NotBlank @Pattern(regexp = "^[A-Z]{2,5}$", message = "must be a 2-5 letter state code") String stateCode,
            @Pattern(regexp = "^(ACTIVE|INACTIVE)$") String status,
            @Email @Size(max = 255) String contactEmail,
            @Size(max = 30) String contactPhone,
            @Size(max = 255) String website,
            UUID organizationId) { }

    public record DiscomResponse(UUID id, String code, String name, String legalName, String stateCode, String status,
                                 String contactEmail, String contactPhone, String website, UUID organizationId,
                                 long regionCount, long officerCount) { }

    public record RegionRequest(
            @NotBlank @Pattern(regexp = "^(ZONE|CIRCLE|DIVISION|SUBDIVISION)$") String level,
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{1,40}$") String code,
            @NotBlank @Size(max = 200) String name,
            UUID parentId,
            Boolean active) { }

    public record RegionResponse(UUID id, UUID discomId, UUID parentId, String level, String code, String name, boolean active) { }

    public record PincodeRequest(@NotBlank @Pattern(regexp = "^[1-9][0-9]{5}$", message = "must be a 6-digit Indian PIN code") String pincode) { }

    public record PincodeResponse(UUID id, UUID regionId, String pincode) { }

    public record OfficerRequest(@NotNull UUID userId, @Size(max = 120) String designation, Boolean active,
                                 @NotNull List<UUID> regionIds) { }

    public record OfficerResponse(UUID id, UUID userId, String fullName, String email, UUID discomId, String designation,
                                  boolean active, List<UUID> regionIds) { }

    public record ConfigCodeRequest(
            @NotBlank @Pattern(regexp = "^(CONNECTION_TYPE|CONSUMER_CATEGORY|REQUEST_TYPE|METER_TYPE|DOCUMENT_TYPE)$") String codeType,
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9_.-]{1,50}$") String code,
            @NotBlank @Size(max = 200) String label,
            Boolean active) { }

    public record ConfigCodeResponse(UUID id, UUID discomId, String codeType, String code, String label, boolean active) { }

    public record IntegrationConfigRequest(
            @NotBlank @Pattern(regexp = "^(MANUAL|DOCUMENT|REST)$") String adapterType,
            @Pattern(regexp = "^[A-Z][A-Z0-9_]{2,119}$", message = "must be the NAME of an environment/secret key, not a secret")
            String credentialRef,
            @Size(max = 500) String notes) { }

    public record IntegrationConfigResponse(UUID discomId, String adapterType, String credentialRef, Instant credentialRotatedAt,
                                            String notes, boolean submitsElectronically, boolean syncsStatus,
                                            boolean fetchesMeterReadings, String capabilityDescription,
                                            List<IntegrationErrorResponse> openErrors) { }

    public record IntegrationErrorResponse(UUID id, String operation, String errorCode, String errorMessage, Instant occurredAt) { }

    public record TariffProfileRequest(
            @NotBlank @Size(max = 50) String categoryCode,
            @NotNull LocalDate effectiveFrom,
            LocalDate effectiveTo,
            @NotNull JsonNode components,
            @NotBlank @Size(max = 255) String sourceReference) { }

    public record TariffProfileResponse(UUID id, UUID discomId, String categoryCode, LocalDate effectiveFrom, LocalDate effectiveTo,
                                        JsonNode components, String sourceReference, UUID approvedByUserId, Instant createdAt) { }

    // ---------------------------------------------------------------- connections and meters

    public record ConnectionRequest(
            @NotNull UUID discomId,
            UUID regionId,
            UUID organizationId,
            UUID siteId,
            @NotBlank @Size(max = 50) String consumerNumber,
            @NotBlank @Size(max = 50) String connectionTypeCode,
            @NotBlank @Size(max = 50) String consumerCategoryCode,
            @NotNull @DecimalMin(value = "0.001") @Digits(integer = 5, fraction = 3) BigDecimal supplyVoltageKv,
            @NotNull Short phase,
            @DecimalMin(value = "0.001") @Digits(integer = 9, fraction = 3) BigDecimal sanctionedLoadKw,
            @DecimalMin(value = "0.001") @Digits(integer = 9, fraction = 3) BigDecimal contractDemandKva,
            LocalDate appliedOn) { }

    public record ConnectionUpdateRequest(
            UUID regionId,
            UUID siteId,
            @Size(max = 50) String connectionTypeCode,
            @Size(max = 50) String consumerCategoryCode,
            @DecimalMin(value = "0.001") @Digits(integer = 5, fraction = 3) BigDecimal supplyVoltageKv,
            Short phase,
            @DecimalMin(value = "0.001") @Digits(integer = 9, fraction = 3) BigDecimal sanctionedLoadKw,
            @DecimalMin(value = "0.001") @Digits(integer = 9, fraction = 3) BigDecimal contractDemandKva,
            @Pattern(regexp = "^(APPLIED|ACTIVE|DISCONNECTED|CLOSED)$") String status,
            LocalDate appliedOn,
            LocalDate energizedOn) { }

    public record ConnectionResponse(UUID id, UUID discomId, String discomCode, String discomName, UUID regionId, String regionName,
                                     UUID organizationId, UUID siteId, String siteName, String consumerNumber,
                                     String connectionTypeCode, String consumerCategoryCode, BigDecimal supplyVoltageKv, Short phase,
                                     BigDecimal sanctionedLoadKw, BigDecimal contractDemandKva, String status,
                                     LocalDate appliedOn, LocalDate energizedOn, Instant updatedAt) { }

    public record MeterRequest(
            @NotBlank @Size(max = 50) String meterNumber,
            @NotBlank @Size(max = 50) String meterTypeCode,
            @Size(max = 20) String ctRatio,
            @Size(max = 20) String ptRatio,
            @DecimalMin(value = "0.0001") @Digits(integer = 6, fraction = 4) BigDecimal multiplyingFactor,
            LocalDate installedOn,
            LocalDate removedOn) { }

    public record MeterResponse(UUID id, UUID connectionId, String meterNumber, String meterTypeCode, String ctRatio, String ptRatio,
                                BigDecimal multiplyingFactor, LocalDate installedOn, LocalDate removedOn,
                                ReadingResponse latestReading) { }

    public record ReadingRequest(
            @NotNull @PastOrPresent Instant readingAt,
            @NotNull @DecimalMin("0") @Digits(integer = 11, fraction = 3) BigDecimal kwh,
            @DecimalMin("0") @Digits(integer = 11, fraction = 3) BigDecimal kvah,
            @DecimalMin("0") @Digits(integer = 11, fraction = 3) BigDecimal kvarh,
            @DecimalMin("0") @Digits(integer = 9, fraction = 3) BigDecimal maxDemandKva,
            @Pattern(regexp = "^(MANUAL|BILL)$") String source) { }

    public record ReadingResponse(UUID id, UUID meterId, Instant readingAt, BigDecimal kwh, BigDecimal kvah, BigDecimal kvarh,
                                  BigDecimal maxDemandKva, String source, boolean verified, UUID enteredBy) { }

    public record ImportResult(int imported, List<String> errors) { }

    public record ConsumptionResponse(UUID connectionId, Instant from, Instant to, BigDecimal totalKwh,
                                      List<MeterConsumption> meters, String note) { }

    public record MeterConsumption(UUID meterId, String meterNumber, BigDecimal multiplyingFactor, Instant firstReadingAt,
                                   Instant lastReadingAt, BigDecimal registerDeltaKwh, BigDecimal consumptionKwh,
                                   BigDecimal maxDemandKva, int readings) { }

    // ---------------------------------------------------------------- DISCOM requests

    public record DiscomRequestCreate(
            @NotNull UUID discomId,
            @NotNull UUID regionId,
            UUID organizationId,
            UUID siteId,
            UUID connectionId,
            @NotBlank @Size(max = 50) String requestTypeCode,
            @NotBlank @Size(max = 200) String title,
            @Size(max = 4000) String description,
            @DecimalMin(value = "0.001") @Digits(integer = 9, fraction = 3) BigDecimal requestedLoadKw) { }

    public record DiscomRequestAction(
            @NotBlank @Pattern(regexp = "^(SUBMIT|ACKNOWLEDGE|START_REVIEW|REQUEST_INFO|RESPOND|APPROVE|REJECT|CLOSE|CANCEL)$") String action,
            @Size(max = 2000) String comment,
            @Size(max = 100) String externalReference) { }

    public record DiscomRequestResponse(UUID id, String requestNumber, UUID discomId, String discomCode, UUID regionId, String regionName,
                                        UUID organizationId, UUID siteId, String siteName, UUID connectionId, String consumerNumber,
                                        String requestTypeCode, String title, String description, BigDecimal requestedLoadKw,
                                        String status, String externalReference, Instant submittedAt, Instant decidedAt,
                                        UUID decidedBy, String decisionComment, UUID createdBy, Instant createdAt, Instant updatedAt,
                                        List<String> availableActions, List<HistoryResponse> history) { }

    public record HistoryResponse(UUID id, String fromStatus, String toStatus, UUID actorUserId, String actorType,
                                  String comment, Instant at) { }

    public record ValidList<T>(@Valid List<T> items) { }
}
