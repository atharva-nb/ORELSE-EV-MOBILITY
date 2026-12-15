package com.orelse.evmobility.modules.meterreadings.entity;

import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "meter_readings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MeterReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    private ChargingSession session;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "charger_id", nullable = false)
    private Charger charger;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "connector_id", nullable = false)
    private Connector connector;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "energy_meter_kwh", nullable = false, precision = 12, scale = 3)
    private BigDecimal energyMeterKwh;

    @Column(name = "active_power_kw", nullable = false, precision = 8, scale = 2)
    private BigDecimal activePowerKw;

    @Column(name = "current_amperage", precision = 8, scale = 2)
    private BigDecimal currentAmperage;

    @Column(name = "voltage", precision = 8, scale = 2)
    private BigDecimal voltage;

    @Column(name = "soc_percent", precision = 5, scale = 2)
    private BigDecimal socPercent;
}
