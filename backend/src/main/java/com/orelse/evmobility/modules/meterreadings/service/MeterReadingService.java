package com.orelse.evmobility.modules.meterreadings.service;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.meterreadings.dto.request.IngestMeterReadingRequest;
import com.orelse.evmobility.modules.meterreadings.dto.response.MeterReadingResponse;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface MeterReadingService {

    MeterReadingResponse ingestMeterReading(IngestMeterReadingRequest request);

    List<MeterReadingResponse> getSessionTelemetryHistory(UUID sessionId);

    PageResponse<MeterReadingResponse> getPagedSessionTelemetry(UUID sessionId, Pageable pageable);

    MeterReadingResponse getLatestTelemetry(UUID sessionId);

    BigDecimal getPeakPowerForSession(UUID sessionId);
}
