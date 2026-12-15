package com.orelse.evmobility.modules.sessions.entity;

import com.orelse.evmobility.common.BaseEntity;
import com.orelse.evmobility.modules.auth.entity.User;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.fleets.entity.Fleet;
import com.orelse.evmobility.modules.sessions.entity.enums.AuthMethod;
import com.orelse.evmobility.modules.sessions.entity.enums.SessionStatus;
import com.orelse.evmobility.modules.sessions.entity.enums.StopReason;
import com.orelse.evmobility.modules.vehicles.entity.Vehicle;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "charging_sessions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChargingSession extends BaseEntity {

    @Column(name = "session_code", nullable = false, unique = true)
    private String sessionCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "charger_id", nullable = false)
    private Charger charger;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "connector_id", nullable = false)
    private Connector connector;

    @Column(name = "cms_session_reference", unique = true)
    private String cmsSessionReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id")
    private Vehicle vehicle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fleet_id")
    private Fleet fleet;

    @Enumerated(EnumType.STRING)
    @Column(name = "auth_method", nullable = false)
    private AuthMethod authMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private SessionStatus status;

    @Column(name = "start_time")
    private Instant startTime;

    @Column(name = "stop_time")
    private Instant stopTime;

    @Column(name = "start_meter_kwh", precision = 12, scale = 3)
    private BigDecimal startMeterKwh;

    @Column(name = "stop_meter_kwh", precision = 12, scale = 3)
    private BigDecimal stopMeterKwh;

    @Column(name = "total_energy_kwh", nullable = false, precision = 12, scale = 3)
    @Builder.Default
    private BigDecimal totalEnergyKwh = BigDecimal.ZERO;

    @Column(name = "peak_power_kw", nullable = false, precision = 8, scale = 2)
    @Builder.Default
    private BigDecimal peakPowerKw = BigDecimal.ZERO;

    @Column(name = "initial_soc_percent", precision = 5, scale = 2)
    private BigDecimal initialSocPercent;

    @Column(name = "final_soc_percent", precision = 5, scale = 2)
    private BigDecimal finalSocPercent;

    @Enumerated(EnumType.STRING)
    @Column(name = "stop_reason")
    private StopReason stopReason;

    @Column(name = "initiated_by", nullable = false, length = 20)
    @Builder.Default
    private String initiatedBy = "ORELSE";

    @Column(name = "start_requested_at")
    private Instant startRequestedAt;

    @Column(name = "start_confirmed_at")
    private Instant startConfirmedAt;

    @Column(name = "stop_requested_at")
    private Instant stopRequestedAt;

    @Column(name = "stop_confirmed_at")
    private Instant stopConfirmedAt;

    @Column(name = "last_event_at")
    private Instant lastEventAt;

    @Column(name = "live_power_kw", precision = 8, scale = 2)
    private BigDecimal livePowerKw;

    /** ORELSE estimate only (tariff snapshot x energy). Never an invoice or a collected amount. */
    @Column(name = "estimated_amount", precision = 12, scale = 2)
    private BigDecimal estimatedAmount;

    @Column(name = "tariff_code", length = 50)
    private String tariffCode;

    @Column(name = "tariff_rate_per_kwh", precision = 10, scale = 2)
    private BigDecimal tariffRatePerKwh;

    @Column(name = "tariff_currency", length = 3)
    private String tariffCurrency;

    @Column(name = "telemetry_stale", nullable = false)
    @Builder.Default
    private Boolean telemetryStale = false;

    @Column(name = "failure_reason", length = 100)
    private String failureReason;

    /** Opaque id tag sent to the CMS for this session (never the internal user id). */
    @Column(name = "cms_id_tag", length = 64)
    private String cmsIdTag;
}
