package com.orelse.evmobility.modules.charging.service;

import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.entity.TariffReference;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Optional;

/**
 * Driver-facing price for a connector: the connector's tariff reference, only if active and inside its
 * validity window. No fallback rate exists: without a configured tariff there is no estimate.
 * DISCOM tariff profiles are utility reference data and are never used here.
 */
@Component
public class TariffResolver {

    public Optional<TariffReference> effective(Connector connector, Instant at) {
        TariffReference t = connector.getTariffReference();
        if (t == null || !Boolean.TRUE.equals(t.getIsActive()) || t.getEnergyRatePerKwh() == null) return Optional.empty();
        if (t.getValidFrom() != null && at.isBefore(t.getValidFrom())) return Optional.empty();
        if (t.getValidTo() != null && !at.isBefore(t.getValidTo())) return Optional.empty();
        return Optional.of(t);
    }

    /** Estimate = energy x snapshot rate, rounded to paise. Returns null when no rate is known. */
    public static BigDecimal estimate(BigDecimal energyKwh, BigDecimal ratePerKwh) {
        if (energyKwh == null || ratePerKwh == null) return null;
        return energyKwh.multiply(ratePerKwh).setScale(2, RoundingMode.HALF_UP);
    }
}
