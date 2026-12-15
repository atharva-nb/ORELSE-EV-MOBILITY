package com.orelse.evmobility.modules.reports.dto.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportFilterRequest {

    private UUID siteId;
    private UUID fleetId;
    private Instant startDate;
    private Instant endDate;
    @Builder.Default
    private String format = "JSON"; // JSON, CSV
}
