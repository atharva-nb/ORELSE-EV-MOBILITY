package com.orelse.evmobility.modules.energymanagement.service;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.energymanagement.dto.response.GridCapacityResponse;
import com.orelse.evmobility.modules.energymanagement.dto.response.SiteEnergyUsageResponse;
import com.orelse.evmobility.modules.energymanagement.dto.response.SiteLoadSummaryResponse;
import com.orelse.evmobility.modules.meterreadings.dto.response.MeterReadingResponse;
import com.orelse.evmobility.modules.reports.dto.request.ReportFilterRequest;
import com.orelse.evmobility.modules.reports.dto.response.ReportDataResponse;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.UUID;

public interface EnergyManagementService {

    SiteLoadSummaryResponse getSiteLoadSummary(UUID siteId);

    GridCapacityResponse getNetworkGridCapacityOverview();

    SiteEnergyUsageResponse getSiteEnergyUsage(UUID siteId, Instant startDate, Instant endDate);

    ReportDataResponse getEnergyReport(ReportFilterRequest filter);

    PageResponse<MeterReadingResponse> getMeterReadings(UUID sessionId, UUID chargerId, UUID connectorId, Pageable pageable);
}
