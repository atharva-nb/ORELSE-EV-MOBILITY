package com.orelse.evmobility.modules.reports.service;

import com.orelse.evmobility.modules.reports.dto.request.ReportFilterRequest;
import com.orelse.evmobility.modules.reports.dto.response.ReportDataResponse;

public interface ReportService {

    ReportDataResponse generateEnergyConsumptionReport(ReportFilterRequest request);

    ReportDataResponse generateFleetUtilizationReport(ReportFilterRequest request);

    ReportDataResponse generateFinancialAuditReport(ReportFilterRequest request);
}
