package com.orelse.evmobility.modules.chargers.entity;

import com.orelse.evmobility.common.BaseEntity;
import com.orelse.evmobility.modules.chargers.entity.enums.ChargerStatus;
import com.orelse.evmobility.modules.chargers.entity.enums.PowerType;
import com.orelse.evmobility.modules.sites.entity.Station;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "chargers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Charger extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "station_id", nullable = false)
    private Station station;

    @Column(name = "cms_charger_id", nullable = false, unique = true)
    private String cmsChargerId;

    @Column(name = "serial_number")
    private String serialNumber;

    @Column(name = "vendor")
    private String vendor;

    @Column(name = "model")
    private String model;

    @Column(name = "firmware_version")
    private String firmwareVersion;

    @Column(name = "max_power_output_kw", nullable = false, precision = 8, scale = 2)
    private BigDecimal maxPowerOutputKw;

    @Enumerated(EnumType.STRING)
    @Column(name = "power_type", nullable = false)
    private PowerType powerType;

    @Enumerated(EnumType.STRING)
    @Column(name = "connectivity_status", nullable = false)
    @Builder.Default
    private ChargerStatus connectivityStatus = ChargerStatus.OFFLINE;

    @Column(name = "last_heartbeat_at")
    private Instant lastHeartbeatAt;

    @OneToMany(mappedBy = "charger", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Connector> connectors = new ArrayList<>();
}
