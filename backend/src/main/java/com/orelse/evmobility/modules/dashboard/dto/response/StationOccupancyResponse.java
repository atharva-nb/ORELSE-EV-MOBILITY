package com.orelse.evmobility.modules.dashboard.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StationOccupancyResponse {

    private UUID stationId;
    private String stationCode;
    private String stationName;
    private UUID siteId;
    private String siteName;
    private String city;
    private int totalConnectors;
    private int occupiedConnectors;
    private int availableConnectors;
    private double occupancyPercentage;
    private double occupancyRatePercentage;
}
