package com.orelse.evmobility.modules.drivers.service;

import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.integration.common.service.LinkHealthService;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.entity.TariffReference;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorType;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.chargers.repository.ConnectorRepository;
import com.orelse.evmobility.modules.charging.service.AvailabilityResolver;
import com.orelse.evmobility.modules.charging.service.AvailabilityResolver.Display;
import com.orelse.evmobility.modules.charging.service.SessionLifecycleService;
import com.orelse.evmobility.modules.charging.service.TariffResolver;
import com.orelse.evmobility.modules.charging.service.VehicleCompatibility;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.entity.Station;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.modules.sites.repository.StationRepository;
import com.orelse.evmobility.modules.vehicles.entity.Vehicle;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

/**
 * Public station discovery (V3 §5.3). ORELSE's own database is the inventory; availability comes only from
 * {@link AvailabilityResolver}. Distances are straight-line (haversine), never presented as route distances.
 * The caller's coordinates are used for this request only and never stored or logged.
 */
@Service
@RequiredArgsConstructor
public class StationDiscoveryService {

    private static final double EARTH_KM = 6371.0088;

    private final SiteRepository siteRepository;
    private final StationRepository stationRepository;
    private final ChargerRepository chargerRepository;
    private final ConnectorRepository connectorRepository;
    private final ChargingSessionRepository sessionRepository;
    private final AvailabilityResolver availabilityResolver;
    private final TariffResolver tariffResolver;
    private final LinkHealthService linkHealth;

    @Value("${app.stations.max-radius-km:50}")
    private double maxRadiusKm = 50;

    public record Query(Double lat, Double lng, Double radiusKm, String q, Set<ConnectorType> connectorTypes,
                        BigDecimal minPowerKw, BigDecimal maxPowerKw, boolean availableOnly, BigDecimal maxPricePerKwh,
                        Vehicle vehicle, int page, int size) { }

    public record ConnectorSummary(String type, BigDecimal maxKw, Map<String, Integer> counts) { }

    public record StationItem(UUID siteId, String name, String address, String city, String state, String postalCode,
                              BigDecimal latitude, BigDecimal longitude, Double distanceKm, String distanceKind,
                              List<ConnectorSummary> connectors, int availableConnectors, int totalConnectors,
                              BigDecimal priceFromPerKwh, String currency, String openingHours, String amenities,
                              Boolean compatibleWithVehicle, Freshness statusFreshness) { }

    public record Freshness(Instant asOf, boolean live, String cmsMode, String cmsLink) { }

    public record SearchResult(List<StationItem> items, int page, int size, long total, double radiusKm,
                               String cmsMode, String cmsLink, String note) { }

    public record ConnectorDetail(UUID connectorId, Integer connectorIndex, String type, BigDecimal maxPowerKw, String powerType,
                                  String state, Instant statusAsOf, String tariffCode, BigDecimal ratePerKwh, BigDecimal idleFeePerMinute,
                                  Integer gracePeriodMins, String currency, Boolean compatibleWithVehicle, String unavailableReason) { }

    public record ChargerDetail(UUID chargerId, String label, String vendor, String model, BigDecimal maxPowerKw,
                                String powerType, List<ConnectorDetail> connectors) { }

    public record StationDetail(StationItem summary, List<ChargerDetail> chargers, String taxNote,
                                String directionsUrl, String appleMapsUrl) { }

    @Transactional(readOnly = true)
    public SearchResult search(Query query) {
        int size = Math.min(Math.max(query.size(), 1), 50);
        int page = Math.max(query.page(), 0);
        double radius = query.radiusKm() == null ? 10 : query.radiusKm();
        if (radius <= 0) throw new BadRequestException("radiusKm must be positive.");
        radius = Math.min(radius, maxRadiusKm);
        boolean located = query.lat() != null && query.lng() != null;
        if (located && (Math.abs(query.lat()) > 90 || Math.abs(query.lng()) > 180)) {
            throw new BadRequestException("Invalid coordinates.");
        }
        List<Site> candidates;
        if (located) {
            double dLat = radius / 111.0;
            double dLng = radius / (111.0 * Math.max(Math.cos(Math.toRadians(query.lat())), 0.01));
            candidates = siteRepository.findPublicInBox(bd(query.lat() - dLat), bd(query.lat() + dLat),
                    bd(query.lng() - dLng), bd(query.lng() + dLng));
        } else if (query.q() != null && !query.q().isBlank()) {
            candidates = siteRepository.searchPublic(query.q().trim());
        } else {
            throw new BadRequestException("Share your location or enter a place, station name or PIN code to search.");
        }

        String link = linkHealth.state(LinkHealthService.CMS);
        List<StationItem> items = new ArrayList<>();
        for (Site site : candidates) {
            if (query.q() != null && !query.q().isBlank() && located && !matches(site, query.q())) continue;
            Double distance = located && site.getLatitude() != null && site.getLongitude() != null
                    ? round(haversine(query.lat(), query.lng(), site.getLatitude().doubleValue(), site.getLongitude().doubleValue())) : null;
            if (located && (distance == null || distance > radius)) continue;
            StationItem item = summarize(site, distance, query, link);
            if (item == null) continue;
            items.add(item);
        }
        items.sort(Comparator.comparing((StationItem i) -> i.distanceKm() == null ? Double.MAX_VALUE : i.distanceKm())
                .thenComparing(StationItem::name));
        int from = Math.min(page * size, items.size());
        int to = Math.min(from + size, items.size());
        return new SearchResult(items.subList(from, to), page, size, items.size(), radius,
                linkHealth.mode(LinkHealthService.CMS), link,
                located ? "Distances are straight-line, not driving distance." : "Text search; no distances without your location.");
    }

    @Transactional(readOnly = true)
    public StationDetail detail(UUID siteId, Vehicle vehicle) {
        Site site = siteRepository.findById(siteId)
                .filter(s -> Boolean.TRUE.equals(s.getIsPublic()) && s.getStatus() == SiteStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Station", "id", siteId));
        String link = linkHealth.state(LinkHealthService.CMS);
        StationItem summary = summarize(site, null, new Query(null, null, null, null, Set.of(), null, null, false, null, vehicle, 0, 1), link);
        List<ChargerDetail> chargers = new ArrayList<>();
        for (Station station : stationRepository.findBySiteId(site.getId())) {
            for (Charger charger : chargerRepository.findByStationId(station.getId())) {
                List<ConnectorDetail> cds = new ArrayList<>();
                for (Connector c : connectorRepository.findByChargerId(charger.getId())) {
                    Display d = display(c, link);
                    Optional<TariffReference> t = tariffResolver.effective(c, Instant.now());
                    cds.add(new ConnectorDetail(c.getId(), c.getConnectorIndex(), c.getType().name(), c.getMaxPowerKw(),
                            charger.getPowerType() != null ? charger.getPowerType().name() : null, d.name(), c.getCmsStatusAt(),
                            t.map(TariffReference::getTariffCode).orElse(null), t.map(TariffReference::getEnergyRatePerKwh).orElse(null),
                            t.map(TariffReference::getIdleFeePerMinute).orElse(null), t.map(TariffReference::getGracePeriodMins).orElse(null),
                            t.map(TariffReference::getCurrency).orElse(null),
                            vehicle == null ? null : VehicleCompatibility.supports(vehicle, c.getType()),
                            d == Display.AVAILABLE ? null : SessionLifecycleService.availabilityMessage(d)));
                }
                cds.sort(Comparator.comparing(ConnectorDetail::connectorIndex));
                chargers.add(new ChargerDetail(charger.getId(), station.getName() + " / " + charger.getCmsChargerId(),
                        charger.getVendor(), charger.getModel(), charger.getMaxPowerOutputKw(),
                        charger.getPowerType() != null ? charger.getPowerType().name() : null, cds));
            }
        }
        String lat = site.getLatitude() != null ? site.getLatitude().toPlainString() : null;
        String lng = site.getLongitude() != null ? site.getLongitude().toPlainString() : null;
        // Navigation is a deep link (no API key, opened only when the driver taps it).
        String google = lat != null && lng != null ? "https://www.google.com/maps/dir/?api=1&destination=" + lat + "," + lng : null;
        String apple = lat != null && lng != null ? "https://maps.apple.com/?daddr=" + lat + "," + lng : null;
        return new StationDetail(summary, chargers, "Prices are per kWh. Taxes as applicable; the final amount is set by the invoice.",
                google, apple);
    }

    private StationItem summarize(Site site, Double distance, Query query, String link) {
        Map<String, ConnectorSummary> byType = new LinkedHashMap<>();
        int available = 0, total = 0;
        BigDecimal priceFrom = null;
        String currency = null;
        Instant asOf = null;
        boolean anyMatch = false, anyCompatible = false;
        for (Station station : stationRepository.findBySiteId(site.getId())) {
            for (Charger charger : chargerRepository.findByStationId(station.getId())) {
                for (Connector c : connectorRepository.findByChargerId(charger.getId())) {
                    Optional<TariffReference> tariff = tariffResolver.effective(c, Instant.now());
                    boolean typeOk = query.connectorTypes() == null || query.connectorTypes().isEmpty() || query.connectorTypes().contains(c.getType());
                    boolean powerOk = (query.minPowerKw() == null || c.getMaxPowerKw().compareTo(query.minPowerKw()) >= 0)
                            && (query.maxPowerKw() == null || c.getMaxPowerKw().compareTo(query.maxPowerKw()) <= 0);
                    boolean priceOk = query.maxPricePerKwh() == null
                            || tariff.map(t -> t.getEnergyRatePerKwh().compareTo(query.maxPricePerKwh()) <= 0).orElse(false);
                    if (!(typeOk && powerOk && priceOk)) continue;
                    Display d = display(c, link);
                    if (query.availableOnly() && d != Display.AVAILABLE) continue;
                    anyMatch = true;
                    total++;
                    if (d == Display.AVAILABLE) available++;
                    if (query.vehicle() != null && VehicleCompatibility.supports(query.vehicle(), c.getType())) anyCompatible = true;
                    if (c.getCmsStatusAt() != null && (asOf == null || c.getCmsStatusAt().isAfter(asOf))) asOf = c.getCmsStatusAt();
                    if (tariff.isPresent() && (priceFrom == null || tariff.get().getEnergyRatePerKwh().compareTo(priceFrom) < 0)) {
                        priceFrom = tariff.get().getEnergyRatePerKwh();
                        currency = tariff.get().getCurrency();
                    }
                    String key = c.getType().name() + "@" + c.getMaxPowerKw().stripTrailingZeros().toPlainString();
                    ConnectorSummary cs = byType.computeIfAbsent(key, k -> new ConnectorSummary(c.getType().name(), c.getMaxPowerKw(), new LinkedHashMap<>()));
                    cs.counts().merge(d.name(), 1, Integer::sum);
                }
            }
        }
        if (!anyMatch && hasFilters(query)) return null;
        return new StationItem(site.getId(), site.getName(), site.getAddress(), site.getCity(), site.getState(), site.getPostalCode(),
                site.getLatitude(), site.getLongitude(), distance, distance == null ? null : "STRAIGHT_LINE",
                new ArrayList<>(byType.values()), available, total, priceFrom, currency, site.getOpeningHours(), site.getAmenities(),
                query.vehicle() == null ? null : anyCompatible,
                new Freshness(asOf, "UP".equals(link), linkHealth.mode(LinkHealthService.CMS), link));
    }

    private Display display(Connector c, String link) {
        boolean busy = !sessionRepository.findByConnectorAndStatuses(c.getId(), SessionLifecycleService.OPEN).isEmpty();
        return availabilityResolver.resolve(c, busy, link);
    }

    private static boolean hasFilters(Query q) {
        return (q.connectorTypes() != null && !q.connectorTypes().isEmpty()) || q.minPowerKw() != null || q.maxPowerKw() != null
                || q.availableOnly() || q.maxPricePerKwh() != null;
    }

    private static boolean matches(Site s, String q) {
        String needle = q.trim().toLowerCase(Locale.ROOT);
        return Arrays.asList(s.getName(), s.getCity(), s.getAddress(), s.getPostalCode()).stream()
                .anyMatch(v -> v != null && v.toLowerCase(Locale.ROOT).contains(needle));
    }

    static double haversine(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1), dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * EARTH_KM * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    private static double round(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private static BigDecimal bd(double v) {
        return BigDecimal.valueOf(v);
    }
}
