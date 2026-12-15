package com.orelse.evmobility.modules.fleets.mapper;

import com.orelse.evmobility.modules.fleets.dto.response.FleetDriverResponse;
import com.orelse.evmobility.modules.fleets.dto.response.FleetResponse;
import com.orelse.evmobility.modules.fleets.entity.Fleet;
import com.orelse.evmobility.modules.fleets.entity.FleetDriver;
import org.springframework.stereotype.Component;

@Component
public class FleetMapper {

    public FleetResponse toResponse(Fleet fleet) {
        if (fleet == null) {
            return null;
        }

        return FleetResponse.builder()
                .id(fleet.getId())
                .fleetCode(fleet.getFleetCode())
                .companyName(fleet.getCompanyName())
                .taxRegistrationNo(fleet.getTaxRegistrationNo())
                .billingModel(fleet.getBillingModel())
                .creditLimit(fleet.getCreditLimit())
                .currentBalance(fleet.getCurrentBalance())
                .managerUserId(fleet.getManagerUser() != null ? fleet.getManagerUser().getId() : null)
                .managerEmail(fleet.getManagerUser() != null ? fleet.getManagerUser().getEmail() : null)
                .managerName(fleet.getManagerUser() != null ? fleet.getManagerUser().getFullName() : null)
                .organizationId(fleet.getOrganization() != null ? fleet.getOrganization().getId() : null)
                .organizationName(fleet.getOrganization() != null ? fleet.getOrganization().getName() : null)
                .status(fleet.getStatus())
                .createdAt(fleet.getCreatedAt())
                .build();
    }

    public FleetDriverResponse toDriverResponse(FleetDriver driver) {
        if (driver == null) {
            return null;
        }

        return FleetDriverResponse.builder()
                .id(driver.getId())
                .fleetId(driver.getFleet() != null ? driver.getFleet().getId() : null)
                .fleetCode(driver.getFleet() != null ? driver.getFleet().getFleetCode() : null)
                .userId(driver.getUser() != null ? driver.getUser().getId() : null)
                .userEmail(driver.getUser() != null ? driver.getUser().getEmail() : null)
                .userName(driver.getUser() != null ? driver.getUser().getFullName() : null)
                .driverLicenseNumber(driver.getDriverLicenseNumber())
                .rfidTag(driver.getRfidTag())
                .dailyChargingKwhQuota(driver.getDailyChargingKwhQuota())
                .status(driver.getStatus())
                .createdAt(driver.getCreatedAt())
                .build();
    }
}
