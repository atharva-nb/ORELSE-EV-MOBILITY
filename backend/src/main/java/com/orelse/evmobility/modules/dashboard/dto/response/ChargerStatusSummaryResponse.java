package com.orelse.evmobility.modules.dashboard.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChargerStatusSummaryResponse {

    private long totalChargers;
    private long onlineChargers;
    private long offlineChargers;
    private double uptimePercentage;
}
