package com.orelse.evmobility.modules.sites.entity;

import com.orelse.evmobility.common.BaseEntity;
import com.orelse.evmobility.modules.auth.entity.Organization;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "sites")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Site extends BaseEntity {

    @Column(name = "site_code", nullable = false, unique = true)
    private String siteCode;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "address", nullable = false, columnDefinition = "TEXT")
    private String address;

    @Column(name = "city", nullable = false)
    private String city;

    @Column(name = "state", nullable = false)
    private String state;

    @Column(name = "postal_code", nullable = false)
    private String postalCode;

    @Column(name = "latitude", nullable = false, precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "total_grid_capacity_kw", nullable = false, precision = 8, scale = 2)
    private BigDecimal totalGridCapacityKw;

    /** Set only for sites created from a Host property (V16); unique so one property never yields two sites. */
    @Column(name = "host_property_id", unique = true)
    private java.util.UUID hostPropertyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private SiteStatus status = SiteStatus.ACTIVE;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id")
    private Organization organization;

    @OneToMany(mappedBy = "site", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Station> stations = new ArrayList<>();

    @Column(name = "is_public", nullable = false)
    @Builder.Default
    private Boolean isPublic = false;

    @Column(name = "opening_hours", length = 200)
    private String openingHours;

    @Column(name = "amenities", length = 500)
    private String amenities;
}
