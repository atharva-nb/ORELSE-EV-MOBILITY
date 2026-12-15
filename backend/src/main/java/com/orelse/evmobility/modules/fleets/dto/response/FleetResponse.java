package com.orelse.evmobility.modules.fleets.dto.response;

import com.orelse.evmobility.modules.fleets.entity.enums.BillingModel;
import com.orelse.evmobility.modules.fleets.entity.enums.FleetStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FleetResponse {

    private UUID id;
    private String fleetCode;
    private String companyName;
    private String taxRegistrationNo;
    private BillingModel billingModel;
    private BigDecimal creditLimit;
    private BigDecimal currentBalance;
    private UUID managerUserId;
    private String managerEmail;
    private String managerName;
    private UUID organizationId;
    private String organizationName;
    private FleetStatus status;
    private Instant createdAt;
}
