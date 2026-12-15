package com.orelse.evmobility.modules.sites.dto.request;

import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateSiteRequest {

    private String name;
    private String address;
    private String city;
    private String state;
    private String postalCode;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private BigDecimal totalGridCapacityKw;
    private SiteStatus status;
}
