package com.orelse.evmobility.modules.chargers.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateTariffRequest {

    @NotBlank(message = "Tariff name is required")
    private String name;

    @NotBlank(message = "Currency code is required")
    @Builder.Default
    private String currency = "INR";

    @NotNull(message = "Energy rate per kWh is required")
    @Positive(message = "Energy rate must be positive")
    private BigDecimal energyRatePerKwh;

    @Builder.Default
    private BigDecimal idleFeePerMinute = BigDecimal.ZERO;

    @Builder.Default
    private Integer gracePeriodMins = 15;

    /** Optional validity window for this driver-facing price (effective-dated tariffs). */
    private java.time.Instant validFrom;

    private java.time.Instant validTo;
}
