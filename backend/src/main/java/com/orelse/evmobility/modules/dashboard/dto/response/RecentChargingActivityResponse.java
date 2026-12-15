package com.orelse.evmobility.modules.dashboard.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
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
public class RecentChargingActivityResponse {

    private UUID sessionId;
    private String sessionCode;
    private String cmsSessionReference;
    private String siteName;
    private String chargerCmsId;
    private String connectorType;
    private String userFullName;
    private String vehicleLicensePlate;
    private String fleetName;
    private String status;
    private BigDecimal totalEnergyKwh;
    private BigDecimal peakPowerKw;
    private Instant startTime;
    private Instant stopTime;
    private Instant createdAt;

    @JsonProperty("id")
    public UUID getId() {
        return sessionId;
    }

    @JsonProperty("userName")
    public String getUserName() {
        return userFullName;
    }

    @JsonProperty("vehiclePlate")
    public String getVehiclePlate() {
        return vehicleLicensePlate;
    }
}
