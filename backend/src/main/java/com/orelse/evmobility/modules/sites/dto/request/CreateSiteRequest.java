package com.orelse.evmobility.modules.sites.dto.request;

import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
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
public class CreateSiteRequest {

    @NotBlank(message = "Site code is required (e.g., SITE-BLR-01)")
    private String siteCode;

    @NotBlank(message = "Site name is required")
    private String name;

    @NotBlank(message = "Address is required")
    private String address;

    @NotBlank(message = "City is required")
    private String city;

    @NotBlank(message = "State is required")
    private String state;

    @NotBlank(message = "Postal code is required")
    private String postalCode;

    @NotNull(message = "Latitude is required")
    private BigDecimal latitude;

    @NotNull(message = "Longitude is required")
    private BigDecimal longitude;

    @NotNull(message = "Total grid capacity is required")
    @Positive(message = "Capacity must be positive")
    private BigDecimal totalGridCapacityKw;

    @Builder.Default
    private SiteStatus status = SiteStatus.ACTIVE;

    private UUID organizationId;
}
