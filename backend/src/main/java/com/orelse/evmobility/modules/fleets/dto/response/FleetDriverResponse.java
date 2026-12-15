package com.orelse.evmobility.modules.fleets.dto.response;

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
public class FleetDriverResponse {

    private UUID id;
    private UUID fleetId;
    private String fleetCode;
    private UUID userId;
    private String userEmail;
    private String userName;
    private String driverLicenseNumber;
    private String rfidTag;
    private BigDecimal dailyChargingKwhQuota;
    private String status;
    private Instant createdAt;
}
