package com.orelse.evmobility.modules.sessions.dto.response;

import com.orelse.evmobility.modules.sessions.entity.enums.AuthMethod;
import com.orelse.evmobility.modules.sessions.entity.enums.SessionStatus;
import com.orelse.evmobility.modules.sessions.entity.enums.StopReason;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChargingSessionResponse {

    private UUID id;
    private String sessionCode;
    private UUID connectorId;
    private Integer connectorIndex;
    private String cmsChargerId;
    private String siteName;
    private String cmsTransactionId;
    private UUID userId;
    private String userEmail;
    private UUID vehicleId;
    private String vehicleLicensePlate;
    private UUID fleetId;
    private String fleetCode;
    private AuthMethod authMethod;
    private SessionStatus status;
    private Instant startTime;
    private Instant stopTime;
    private BigDecimal startMeterKwh;
    private BigDecimal stopMeterKwh;
    private BigDecimal totalEnergyKwh;
    private BigDecimal peakPowerKw;
    private BigDecimal initialSocPercent;
    private BigDecimal finalSocPercent;
    private StopReason stopReason;
    private Instant createdAt;
    private String initiatedBy;
    private Instant startRequestedAt;
    private Instant startConfirmedAt;
    private Instant stopRequestedAt;
    private Instant stopConfirmedAt;
    private Instant lastEventAt;
    private BigDecimal livePowerKw;
    /** ORELSE live/usage estimate only. Not an invoice and not collected revenue. */
    private BigDecimal estimatedAmount;
    private String tariffCode;
    private BigDecimal tariffRatePerKwh;
    private String currency;
    private Boolean telemetryStale;
    private String failureReason;
}
