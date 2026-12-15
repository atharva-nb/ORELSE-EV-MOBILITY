package com.orelse.evmobility.modules.host.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "host_properties")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HostProperty extends BaseEntity {
    @Column(name = "host_profile_id", nullable = false)
    private UUID hostProfileId;
    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;
    @Column(name = "name", nullable = false)
    private String name;
    @Column(name = "property_type", nullable = false)
    private String propertyType;
    @Column(name = "address", nullable = false)
    private String address;
    @Column(name = "city", nullable = false)
    private String city;
    @Column(name = "state", nullable = false)
    private String state;
    @Column(name = "pincode", nullable = false)
    private String pincode;
    @Column(name = "latitude", nullable = false)
    private BigDecimal latitude;
    @Column(name = "longitude", nullable = false)
    private BigDecimal longitude;
    @Column(name = "parking_total", nullable = false)
    private Integer parkingTotal;
    @Column(name = "parking_offered", nullable = false)
    private Integer parkingOffered;
    @Column(name = "ownership_basis", nullable = false)
    private String ownershipBasis;
    @Column(name = "expected_capacity_kw")
    private BigDecimal expectedCapacityKw;
    @Column(name = "preferred_charger_type")
    private String preferredChargerType;
    @Column(name = "preferred_power_kw")
    private BigDecimal preferredPowerKw;
    @Column(name = "discom_id")
    private UUID discomId;
    @Column(name = "discom_region_id")
    private UUID discomRegionId;
    @Column(name = "electricity_connection_id")
    private UUID electricityConnectionId;
    @Column(name = "existing_consumer_number")
    private String existingConsumerNumber;
    @Column(name = "existing_sanctioned_load_kw")
    private BigDecimal existingSanctionedLoadKw;
    @Column(name = "status", nullable = false)
    @Builder.Default
    private String status = "DRAFT";
    @Column(name = "site_id")
    private UUID siteId;
}
