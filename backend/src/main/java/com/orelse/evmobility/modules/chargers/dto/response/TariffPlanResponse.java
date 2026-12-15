package com.orelse.evmobility.modules.chargers.dto.response;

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
public class TariffPlanResponse {

    private UUID id;
    private String name;
    private String currency;
    private BigDecimal energyRatePerKwh;
    private BigDecimal idleFeePerMinute;
    private Integer gracePeriodMins;
    private Boolean isActive;
    private java.time.Instant validFrom;
    private java.time.Instant validTo;
    private String tariffCode;
}
