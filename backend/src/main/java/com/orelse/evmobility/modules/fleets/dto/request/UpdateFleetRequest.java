package com.orelse.evmobility.modules.fleets.dto.request;

import com.orelse.evmobility.modules.fleets.entity.enums.BillingModel;
import com.orelse.evmobility.modules.fleets.entity.enums.FleetStatus;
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
public class UpdateFleetRequest {

    private String companyName;
    private String taxRegistrationNo;
    private BillingModel billingModel;
    private BigDecimal creditLimit;
    private UUID managerUserId;
    private FleetStatus status;
}
