package com.orelse.evmobility.modules.fleets.dto.response;

import com.orelse.evmobility.modules.fleets.entity.enums.BillingModel;
import com.orelse.evmobility.modules.fleets.entity.enums.FleetStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FleetUtilizationResponse {

    private UUID fleetId;
    private String fleetCode;
    private String companyName;
    private FleetStatus status;
    private BillingModel billingModel;
    private BigDecimal creditLimit;
    private BigDecimal currentBalance;
    private Double creditUtilizationPercentage;
    private long totalAssignedVehicles;
    private long activeAssignedVehicles;
    private long activeChargingSessions;
    private BigDecimal totalEnergyConsumedKwh;
    private BigDecimal totalDailyQuotaAllocatedKwh;
}
