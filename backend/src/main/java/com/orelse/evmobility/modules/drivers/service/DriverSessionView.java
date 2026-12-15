package com.orelse.evmobility.modules.drivers.service;

import com.orelse.evmobility.modules.finance.entity.FinanceSync;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * What a driver (or operator) sees for one session. Amounts are kept apart by owner:
 * estimatedAmount = ORELSE estimate; usageAmount = submitted to Finance; finalAmount / collectedAmount = Finance only.
 */
public record DriverSessionView(
        UUID id, String sessionCode, String status, String failureReason,
        UUID siteId, String siteName, String chargerLabel, Integer connectorIndex, String connectorType,
        String vehiclePlate,
        Instant startRequestedAt, Instant startTime, Instant stopRequestedAt, Instant stopTime, Instant lastEventAt,
        BigDecimal energyKwh, BigDecimal livePowerKw, BigDecimal peakPowerKw, BigDecimal socPercent,
        String tariffCode, BigDecimal ratePerKwh, String currency,
        BigDecimal estimatedAmount, boolean telemetryStale,
        Finance finance) {

    public record Finance(String syncStatus, String integrationMode, BigDecimal usageAmount, String invoiceRef,
                          String invoiceStatus, BigDecimal finalAmount, String paymentStatus, BigDecimal collectedAmount,
                          String refundStatus, String settlementStatus) { }

    public static DriverSessionView of(ChargingSession s, FinanceSync f) {
        var site = s.getCharger() != null && s.getCharger().getStation() != null ? s.getCharger().getStation().getSite() : null;
        Finance fin = f == null ? null : new Finance(f.getSyncStatus() != null ? f.getSyncStatus().name() : null, f.getIntegrationMode(),
                f.getTotalAmountBilled(), f.getFinanceInvoiceRef(), f.getInvoiceStatus(), f.getFinalAmount(), f.getPaymentStatus(),
                "PAID".equals(f.getPaymentStatus()) || "PARTIALLY_PAID".equals(f.getPaymentStatus()) ? f.getCollectedAmount() : null,
                f.getRefundStatus(), f.getSettlementStatus());
        return new DriverSessionView(s.getId(), s.getSessionCode(), s.getStatus().name(), s.getFailureReason(),
                site != null ? site.getId() : null, site != null ? site.getName() : null,
                s.getCharger() != null ? (s.getCharger().getStation() != null ? s.getCharger().getStation().getName() + " / " : "") + s.getCharger().getCmsChargerId() : null,
                s.getConnector() != null ? s.getConnector().getConnectorIndex() : null,
                s.getConnector() != null ? s.getConnector().getType().name() : null,
                s.getVehicle() != null ? s.getVehicle().getLicensePlate() : null,
                s.getStartRequestedAt(), s.getStartTime(), s.getStopRequestedAt(), s.getStopTime(), s.getLastEventAt(),
                s.getTotalEnergyKwh(), s.getLivePowerKw(), s.getPeakPowerKw(), s.getFinalSocPercent(),
                s.getTariffCode(), s.getTariffRatePerKwh(), s.getTariffCurrency(),
                s.getEstimatedAmount(), Boolean.TRUE.equals(s.getTelemetryStale()), fin);
    }
}
