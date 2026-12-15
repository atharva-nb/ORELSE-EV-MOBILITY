package com.orelse.evmobility.modules.fleets.dto.request;

import com.orelse.evmobility.modules.fleets.entity.enums.BillingModel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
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
public class CreateFleetRequest {

    @NotBlank(message = "Fleet code is required (e.g. FLT-DHL-01)")
    private String fleetCode;

    @NotBlank(message = "Company name is required")
    private String companyName;

    private String taxRegistrationNo;

    @NotNull(message = "Billing model is required (PREPAID or POSTPAID_MONTHLY)")
    private BillingModel billingModel;

    @PositiveOrZero(message = "Credit limit cannot be negative")
    @Builder.Default
    private BigDecimal creditLimit = BigDecimal.ZERO;

    @NotNull(message = "Manager user ID is required")
    private UUID managerUserId;

    private UUID organizationId;
}
