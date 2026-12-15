package com.orelse.evmobility.modules.sites.entity;

import com.orelse.evmobility.common.BaseEntity;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import jakarta.persistence.*;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "stations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Station extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "site_id", nullable = false)
    private Site site;

    @Column(name = "station_code", nullable = false, unique = true)
    private String stationCode;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "zone_location")
    private String zoneLocation;

    @Column(name = "station_type", nullable = false)
    @Builder.Default
    private String stationType = "COMMERCIAL_FAST_CHARGING";

    @Column(name = "status", nullable = false)
    @Builder.Default
    private String status = "ACTIVE";

    @OneToMany(mappedBy = "station", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Charger> chargers = new ArrayList<>();
}
