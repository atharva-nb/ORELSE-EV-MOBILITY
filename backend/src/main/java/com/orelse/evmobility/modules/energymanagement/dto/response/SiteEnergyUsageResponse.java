package com.orelse.evmobility.modules.energymanagement.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SiteEnergyUsageResponse {

    private UUID siteId;
    private String siteCode;
    private String siteName;
    private BigDecimal totalGridCapacityKw;
    private BigDecimal totalEnergyConsumedKwh;
    private BigDecimal peakPowerRecordedKw;
    private long totalSessionsCount;
    private Instant startDate;
    private Instant endDate;
    private List<DailyEnergyUsageDto> dailyUsageBreakdown;
}
