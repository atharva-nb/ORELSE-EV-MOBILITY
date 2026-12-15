package com.orelse.evmobility.modules.operations.service;

import com.orelse.evmobility.integration.common.service.LinkHealthService;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.chargers.repository.ConnectorRepository;
import com.orelse.evmobility.modules.charging.service.AvailabilityResolver;
import com.orelse.evmobility.modules.charging.service.SessionLifecycleService;
import com.orelse.evmobility.modules.finance.entity.FinanceSync;
import com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.modules.sessions.entity.SessionStatusHistory;
import com.orelse.evmobility.modules.sessions.entity.enums.SessionStatus;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import com.orelse.evmobility.modules.sessions.repository.SessionStatusHistoryRepository;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Predicate;

/**
 * Operator live dashboard (V3 §7). Every figure is limited to the caller's organization, assigned sites and
 * (for fleet managers) assigned fleets. Estimated, submitted, invoiced and collected amounts are never added together.
 */
@Service
@RequiredArgsConstructor
public class OperationsService {

    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final ChargerRepository chargerRepository;
    private final ConnectorRepository connectorRepository;
    private final ChargingSessionRepository sessionRepository;
    private final FinanceSyncRepository financeSyncRepository;
    private final SessionStatusHistoryRepository historyRepository;
    private final AvailabilityResolver availabilityResolver;
    private final LinkHealthService linkHealth;
    private final AccessControlService accessControlService;

    public record Integration(String mode, String link, Instant lastInboundAt, Instant lastOutboundOkAt, Instant lastErrorAt) { }

    public record ActiveSession(UUID id, String sessionCode, String status, String siteName, String chargerId, Integer connectorIndex,
                                String connectorType, String driver, String vehicle, Instant startRequestedAt, Instant startTime,
                                BigDecimal energyKwh, BigDecimal livePowerKw, BigDecimal estimatedAmount, String currency,
                                boolean telemetryStale, Instant lastEventAt, String failureReason) { }

    public record RecentSession(UUID id, String sessionCode, String status, String siteName, String chargerId, Instant startTime,
                                Instant stopTime, BigDecimal energyKwh, BigDecimal estimatedAmount, String failureReason,
                                String syncStatus, BigDecimal usageAmount, BigDecimal finalAmount, String invoiceStatus,
                                String paymentStatus, BigDecimal collectedAmount, String financeMode) { }

    public record Totals(int activeSessions, BigDecimal activePowerKw, BigDecimal activeEnergyKwh, BigDecimal estimatedActiveAmount,
                         int completedToday, int failedToday, int needsReconciliation, BigDecimal energyToday,
                         BigDecimal usageSubmittedToday, BigDecimal invoicedToday, BigDecimal collectedToday) { }

    public record LiveView(Instant generatedAt, Map<String, Integer> connectorStates, int totalConnectors, int totalChargers,
                           Totals totals, List<ActiveSession> activeSessions, List<RecentSession> recentSessions,
                           Integration cms, Integration finance, String note) { }

    public record EnergyRow(UUID siteId, String siteName, int sessions, BigDecimal energyKwh, BigDecimal usageSubmitted,
                            BigDecimal invoiced, BigDecimal collected) { }

    public record EnergySummary(LocalDate from, LocalDate to, List<EnergyRow> sites, BigDecimal totalEnergyKwh, int totalSessions,
                                List<Map<String, Object>> daily) { }

    @Transactional(readOnly = true)
    public LiveView live() {
        UserPrincipal p = accessControlService.getCurrentPrincipal();
        Predicate<Site> siteOk = siteScope(p);
        Predicate<ChargingSession> sessionOk = sessionScope(p, siteOk);
        boolean pii = p.isSuperAdmin() || p.getAuthorities().stream().anyMatch(a -> "DRIVER_PII_VIEW".equals(a.getAuthority()));
        String link = linkHealth.state(LinkHealthService.CMS);

        List<ChargingSession> open = sessionRepository.findOpen(SessionLifecycleService.OPEN).stream().filter(sessionOk).toList();
        Set<UUID> busyConnectors = new HashSet<>();
        open.forEach(s -> busyConnectors.add(s.getConnector().getId()));

        Map<String, Integer> states = new LinkedHashMap<>();
        for (AvailabilityResolver.Display d : AvailabilityResolver.Display.values()) states.put(d.name(), 0);
        int chargers = 0, connectors = 0;
        for (Charger c : chargerRepository.findAll()) {
            Site site = c.getStation() != null ? c.getStation().getSite() : null;
            if (site == null || !siteOk.test(site)) continue;
            chargers++;
            for (Connector con : connectorRepository.findByChargerId(c.getId())) {
                connectors++;
                states.merge(availabilityResolver.resolve(con, busyConnectors.contains(con.getId()), link).name(), 1, Integer::sum);
            }
        }

        BigDecimal power = BigDecimal.ZERO, energy = BigDecimal.ZERO, estimate = BigDecimal.ZERO;
        List<ActiveSession> active = new ArrayList<>();
        for (ChargingSession s : open) {
            if (s.getStatus() == SessionStatus.IN_PROGRESS || s.getStatus() == SessionStatus.STOP_PENDING) {
                if (s.getLivePowerKw() != null) power = power.add(s.getLivePowerKw());
                if (s.getTotalEnergyKwh() != null) energy = energy.add(s.getTotalEnergyKwh());
                if (s.getEstimatedAmount() != null) estimate = estimate.add(s.getEstimatedAmount());
            }
            active.add(new ActiveSession(s.getId(), s.getSessionCode(), s.getStatus().name(), siteName(s), s.getCharger().getCmsChargerId(),
                    s.getConnector().getConnectorIndex(), s.getConnector().getType().name(), driver(s, pii), vehicle(s, pii),
                    s.getStartRequestedAt(), s.getStartTime(), s.getTotalEnergyKwh(), s.getLivePowerKw(), s.getEstimatedAmount(),
                    s.getTariffCurrency(), Boolean.TRUE.equals(s.getTelemetryStale()), s.getLastEventAt(), s.getFailureReason()));
        }

        Instant dayStart = LocalDate.now(IST).atStartOfDay(IST).toInstant();
        List<ChargingSession> recent = sessionRepository.findByStatusIn(List.of(SessionStatus.COMPLETED, SessionStatus.FAILED,
                        SessionStatus.NEEDS_RECONCILIATION)).stream()
                .filter(sessionOk)
                .filter(s -> latest(s) != null && !latest(s).isBefore(dayStart.minus(Duration.ofDays(1))))
                .sorted(Comparator.comparing(OperationsService::latest).reversed()).toList();
        int completedToday = 0, failedToday = 0, recon = 0;
        BigDecimal energyToday = BigDecimal.ZERO, usageToday = BigDecimal.ZERO, invoicedToday = BigDecimal.ZERO, collectedToday = BigDecimal.ZERO;
        List<RecentSession> recentRows = new ArrayList<>();
        for (ChargingSession s : recent) {
            FinanceSync f = financeSyncRepository.findBySessionId(s.getId()).orElse(null);
            boolean today = !latest(s).isBefore(dayStart);
            if (today && s.getStatus() == SessionStatus.COMPLETED) {
                completedToday++;
                if (s.getTotalEnergyKwh() != null) energyToday = energyToday.add(s.getTotalEnergyKwh());
                if (f != null && f.getTotalAmountBilled() != null) usageToday = usageToday.add(f.getTotalAmountBilled());
                if (f != null && f.getFinalAmount() != null) invoicedToday = invoicedToday.add(f.getFinalAmount());
                if (f != null && f.getCollectedAmount() != null && isPaid(f)) collectedToday = collectedToday.add(f.getCollectedAmount());
            }
            if (today && s.getStatus() == SessionStatus.FAILED) failedToday++;
            if (s.getStatus() == SessionStatus.NEEDS_RECONCILIATION) recon++;
            if (recentRows.size() < 50) recentRows.add(recentRow(s, f));
        }
        recon += (int) open.stream().filter(s -> s.getStatus() == SessionStatus.NEEDS_RECONCILIATION).count();

        return new LiveView(Instant.now(), states, connectors, chargers,
                new Totals(open.size(), power, energy, estimate, completedToday, failedToday, recon, energyToday, usageToday,
                        invoicedToday, collectedToday),
                active, recentRows, integration(LinkHealthService.CMS), integration(LinkHealthService.FINANCE),
                "Estimated amounts are ORELSE estimates while charging. Invoiced and collected amounts come only from Finance.");
    }

    @Transactional(readOnly = true)
    public EnergySummary energy(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) throw new com.orelse.evmobility.exception.BadRequestException("'to' must not be before 'from'.");
        if (Duration.between(from.atStartOfDay(), to.atStartOfDay()).toDays() > 366) {
            throw new com.orelse.evmobility.exception.BadRequestException("Choose a period of at most one year.");
        }
        UserPrincipal p = accessControlService.getCurrentPrincipal();
        Predicate<Site> siteOk = siteScope(p);
        Predicate<ChargingSession> sessionOk = sessionScope(p, siteOk);
        Instant a = from.atStartOfDay(IST).toInstant(), b = to.plusDays(1).atStartOfDay(IST).toInstant();
        Map<UUID, EnergyRow> rows = new LinkedHashMap<>();
        Map<LocalDate, BigDecimal> daily = new TreeMap<>();
        BigDecimal total = BigDecimal.ZERO;
        int count = 0;
        for (ChargingSession s : sessionRepository.findCompletedBetween(a, b)) {
            if (!sessionOk.test(s)) continue;
            Site site = s.getCharger().getStation().getSite();
            FinanceSync f = financeSyncRepository.findBySessionId(s.getId()).orElse(null);
            BigDecimal e = s.getTotalEnergyKwh() == null ? BigDecimal.ZERO : s.getTotalEnergyKwh();
            EnergyRow r = rows.getOrDefault(site.getId(), new EnergyRow(site.getId(), site.getName(), 0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
            rows.put(site.getId(), new EnergyRow(r.siteId(), r.siteName(), r.sessions() + 1, r.energyKwh().add(e),
                    r.usageSubmitted().add(f != null && f.getTotalAmountBilled() != null ? f.getTotalAmountBilled() : BigDecimal.ZERO),
                    r.invoiced().add(f != null && f.getFinalAmount() != null ? f.getFinalAmount() : BigDecimal.ZERO),
                    r.collected().add(f != null && f.getCollectedAmount() != null && isPaid(f) ? f.getCollectedAmount() : BigDecimal.ZERO)));
            daily.merge(s.getStopTime().atZone(IST).toLocalDate(), e, BigDecimal::add);
            total = total.add(e);
            count++;
        }
        List<Map<String, Object>> dailyRows = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            dailyRows.add(Map.of("date", d.toString(), "energyKwh", daily.getOrDefault(d, BigDecimal.ZERO)));
        }
        List<EnergyRow> sorted = new ArrayList<>(rows.values());
        sorted.sort(Comparator.comparing(EnergyRow::energyKwh).reversed());
        return new EnergySummary(from, to, sorted, total, count, dailyRows);
    }

    @Transactional(readOnly = true)
    public List<SessionStatusHistory> history(UUID sessionId) {
        ChargingSession s = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new com.orelse.evmobility.exception.ResourceNotFoundException("ChargingSession", "id", sessionId));
        accessControlService.assertSessionAccess(s);
        return historyRepository.findBySessionIdOrderByAtAsc(sessionId);
    }

    public Integration integration(String name) {
        var h = linkHealth.snapshot(name);
        return new Integration(linkHealth.mode(name), linkHealth.state(name), h.getLastInboundAt(), h.getLastOutboundOkAt(), h.getLastErrorAt());
    }

    private Predicate<Site> siteScope(UserPrincipal p) {
        UUID org = p.isSuperAdmin() ? null : accessControlService.resolveOrganizationScope(null);
        Set<UUID> sites = accessControlService.resolveAllowedSiteFilter(null);
        return site -> (org == null || (site.getOrganization() != null && org.equals(site.getOrganization().getId())))
                && (sites == null || sites.contains(site.getId()));
    }

    private Predicate<ChargingSession> sessionScope(UserPrincipal p, Predicate<Site> siteOk) {
        Set<UUID> fleets = accessControlService.resolveAllowedFleetFilter(null);
        return s -> {
            Site site = s.getCharger() != null && s.getCharger().getStation() != null ? s.getCharger().getStation().getSite() : null;
            if (site == null || !siteOk.test(site)) return false;
            return fleets == null || (s.getFleet() != null && fleets.contains(s.getFleet().getId()));
        };
    }

    private RecentSession recentRow(ChargingSession s, FinanceSync f) {
        return new RecentSession(s.getId(), s.getSessionCode(), s.getStatus().name(), siteName(s), s.getCharger().getCmsChargerId(),
                s.getStartTime(), s.getStopTime(), s.getTotalEnergyKwh(), s.getEstimatedAmount(), s.getFailureReason(),
                f != null && f.getSyncStatus() != null ? f.getSyncStatus().name() : null,
                f != null ? f.getTotalAmountBilled() : null, f != null ? f.getFinalAmount() : null,
                f != null ? f.getInvoiceStatus() : null, f != null ? f.getPaymentStatus() : null,
                f != null && isPaid(f) ? f.getCollectedAmount() : null, f != null ? f.getIntegrationMode() : null);
    }

    private static boolean isPaid(FinanceSync f) {
        return "PAID".equals(f.getPaymentStatus()) || "PARTIALLY_PAID".equals(f.getPaymentStatus());
    }

    private static Instant latest(ChargingSession s) {
        return s.getStopTime() != null ? s.getStopTime() : s.getUpdatedAt() != null ? s.getUpdatedAt() : s.getCreatedAt();
    }

    private static String siteName(ChargingSession s) {
        return s.getCharger() != null && s.getCharger().getStation() != null && s.getCharger().getStation().getSite() != null
                ? s.getCharger().getStation().getSite().getName() : null;
    }

    private static String driver(ChargingSession s, boolean pii) {
        if (s.getUser() == null) return null;
        String name = s.getUser().getFullName() != null ? s.getUser().getFullName() : "Driver";
        if (pii) return name;
        String[] parts = name.trim().split("\\s+");
        return parts[0] + (parts.length > 1 ? " " + parts[parts.length - 1].charAt(0) + "." : "");
    }

    private static String vehicle(ChargingSession s, boolean pii) {
        if (s.getVehicle() == null) return null;
        String plate = s.getVehicle().getLicensePlate();
        if (pii || plate == null || plate.length() <= 4) return plate;
        return "••" + plate.substring(plate.length() - 4);
    }
}
