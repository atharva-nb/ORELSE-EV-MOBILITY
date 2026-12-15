package com.orelse.evmobility.modules.sites.dto.response;

import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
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
public class SiteResponse {

    private UUID id;
    private String siteCode;
    private String name;
    private String address;
    private String city;
    private String state;
    private String postalCode;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private BigDecimal totalGridCapacityKw;
    private SiteStatus status;
    private UUID organizationId;
    private String organizationName;
    private BigDecimal activeLoadKw;
    private Long stationCount;
    private Long chargerCount;
    private Instant createdAt;
    private Instant updatedAt;
}
