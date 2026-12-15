package com.orelse.evmobility.modules.chargers.dto.request;

import com.orelse.evmobility.modules.chargers.entity.enums.ChargerStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateChargerRequest {

    private String serialNumber;
    private String vendor;
    private String model;
    private String firmwareVersion;
    private BigDecimal maxPowerOutputKw;
    private ChargerStatus connectivityStatus;
}
