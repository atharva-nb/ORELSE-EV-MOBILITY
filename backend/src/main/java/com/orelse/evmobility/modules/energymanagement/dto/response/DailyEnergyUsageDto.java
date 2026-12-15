package com.orelse.evmobility.modules.energymanagement.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DailyEnergyUsageDto {

    private LocalDate date;
    private BigDecimal energyKwh;
    private BigDecimal peakPowerKw;
    private long sessionCount;
}
