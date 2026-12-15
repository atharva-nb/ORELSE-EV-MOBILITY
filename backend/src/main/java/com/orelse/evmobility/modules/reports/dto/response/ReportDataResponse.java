package com.orelse.evmobility.modules.reports.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportDataResponse {

    private String reportType;
    private Instant generatedAt;
    private long totalSessionsAnalyzed;
    private BigDecimal totalEnergyDispensedKwh;
    private BigDecimal totalRevenueGenerated;
    private BigDecimal averageEnergyPerSessionKwh;
    private List<Map<String, Object>> records;
}
