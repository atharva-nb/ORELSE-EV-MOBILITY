package com.orelse.evmobility.modules.chargers.service.impl;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.chargers.dto.request.CreateChargerRequest;
import com.orelse.evmobility.modules.chargers.dto.request.UpdateChargerRequest;
import com.orelse.evmobility.modules.chargers.dto.response.ChargerResponse;
import com.orelse.evmobility.modules.chargers.dto.response.ChargerStatusResponse;
import com.orelse.evmobility.modules.chargers.dto.response.ConnectorStatusSummaryDto;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.entity.TariffReference;
import com.orelse.evmobility.modules.chargers.entity.enums.ChargerStatus;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorType;
import com.orelse.evmobility.modules.chargers.entity.enums.PowerType;
import com.orelse.evmobility.modules.chargers.mapper.ChargerMapper;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.chargers.repository.TariffReferenceRepository;
import com.orelse.evmobility.modules.chargers.service.ChargerService;
import com.orelse.evmobility.modules.notifications.service.NotificationService;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.entity.Station;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.modules.sites.repository.StationRepository;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChargerServiceImpl implements ChargerService {

    private final ChargerRepository chargerRepository;
    private final StationRepository stationRepository;
    private final SiteRepository siteRepository;
    private final TariffReferenceRepository tariffReferenceRepository;
    private final ChargerMapper chargerMapper;
    private final AccessControlService accessControlService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    @Override
    @Transactional
    public ChargerResponse createCharger(CreateChargerRequest request) {
        log.info("Registering charger with CMS ID: {}", request.getCmsChargerId());
        if (chargerRepository.existsByCmsChargerId(request.getCmsChargerId())) {
            throw new ConflictException("Charger with CMS ID already exists: " + request.getCmsChargerId());
        }

        Station station;
        if (request.getStationId() != null) {
            station = stationRepository.findById(request.getStationId())
                    .orElseThrow(() -> new ResourceNotFoundException("Station", "id", request.getStationId()));
            accessControlService.assertSiteAccess(station.getSite());
        } else if (request.getSiteId() != null) {
            Site site = siteRepository.findById(request.getSiteId())
                    .orElseThrow(() -> new ResourceNotFoundException("Site", "id", request.getSiteId()));
            accessControlService.assertSiteAccess(site);

            List<Station> existingStations = stationRepository.findBySiteId(site.getId());
            if (!existingStations.isEmpty()) {
                station = existingStations.get(0);
            } else {
                station = Station.builder()
                        .site(site)
                        .stationCode(site.getSiteCode() + "-STN-01")
                        .name(site.getName() + " - Main Station")
                        .build();
                station = stationRepository.save(station);
            }
        } else {
            throw new BadRequestException("Either stationId or siteId must be provided.");
        }

        Charger charger = Charger.builder()
                .station(station)
                .cmsChargerId(request.getCmsChargerId().trim())
                .serialNumber(request.getSerialNumber())
                .vendor(request.getVendor())
                .model(request.getModel())
                .firmwareVersion(request.getFirmwareVersion())
                .maxPowerOutputKw(request.getMaxPowerOutputKw())
                .powerType(request.getPowerType())
                .connectivityStatus(ChargerStatus.ONLINE)
                .lastHeartbeatAt(Instant.now())
                .build();

        ConnectorType connectorType = request.getPowerType() == PowerType.DC ? ConnectorType.CCS2 : ConnectorType.TYPE_2;
        BigDecimal connectorPower = request.getMaxPowerOutputKw().divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        TariffReference defaultTariff = tariffReferenceRepository.findAll().stream().findFirst().orElse(null);

        charger.getConnectors().add(Connector.builder()
                .charger(charger)
                .connectorIndex(1)
                .type(connectorType)
                .maxPowerKw(connectorPower)
                .currentStatus(ConnectorStatus.AVAILABLE)
                .tariffReference(defaultTariff)
                .build());
        charger.getConnectors().add(Connector.builder()
                .charger(charger)
                .connectorIndex(2)
                .type(connectorType)
                .maxPowerKw(connectorPower)
                .currentStatus(ConnectorStatus.AVAILABLE)
                .tariffReference(defaultTariff)
                .build());

        Charger saved = chargerRepository.save(charger);
        auditLogService.logCurrentActor(
                "CHARGER_CREATED",
                "CHARGER",
                saved.getId().toString(),
                "SUCCESS",
                "Registered charger " + saved.getCmsChargerId() + " at site " + station.getSite().getSiteCode()
        );
        return chargerMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public ChargerResponse getChargerById(UUID id) {
        Charger charger = chargerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Charger", "id", id));
        accessControlService.assertChargerAccess(charger);
        return chargerMapper.toResponse(charger);
    }

    @Override
    @Transactional(readOnly = true)
    public ChargerResponse getChargerByCmsId(String cmsChargerId) {
        Charger charger = chargerRepository.findByCmsChargerId(cmsChargerId)
                .orElseThrow(() -> new ResourceNotFoundException("Charger", "cmsChargerId", cmsChargerId));
        accessControlService.assertChargerAccess(charger);
        return chargerMapper.toResponse(charger);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ChargerResponse> filterChargers(UUID siteId, ChargerStatus status, Pageable pageable) {
        UserPrincipal principal = accessControlService.getCurrentPrincipal();
        UUID orgId = accessControlService.resolveOrganizationScope(null);
        Set<UUID> allowedSiteFilter = accessControlService.resolveAllowedSiteFilter(siteId);
        boolean useSiteFilter = allowedSiteFilter != null && siteId == null;

        if (useSiteFilter && allowedSiteFilter.isEmpty()) {
            return PageResponse.from(Page.empty(pageable));
        }

        Page<Charger> page = chargerRepository.filterScopedChargers(
                orgId,
                useSiteFilter,
                useSiteFilter ? allowedSiteFilter : List.of(UUID.randomUUID()),
                siteId,
                status,
                pageable
        );
        return PageResponse.from(page.map(chargerMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChargerResponse> getChargersBySiteId(UUID siteId) {
        Site site = siteRepository.findById(siteId)
                .orElseThrow(() -> new ResourceNotFoundException("Site", "id", siteId));
        accessControlService.assertSiteAccess(site);
        return chargerRepository.findBySiteId(siteId).stream()
                .map(chargerMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public ChargerResponse updateCharger(UUID id, UpdateChargerRequest request) {
        log.info("Updating charger: {}", id);
        Charger charger = chargerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Charger", "id", id));
        accessControlService.assertChargerAccess(charger);

        ChargerStatus previousStatus = charger.getConnectivityStatus();

        if (request.getSerialNumber() != null) charger.setSerialNumber(request.getSerialNumber());
        if (request.getVendor() != null) charger.setVendor(request.getVendor());
        if (request.getModel() != null) charger.setModel(request.getModel());
        if (request.getFirmwareVersion() != null) charger.setFirmwareVersion(request.getFirmwareVersion());
        if (request.getMaxPowerOutputKw() != null) charger.setMaxPowerOutputKw(request.getMaxPowerOutputKw());
        if (request.getConnectivityStatus() != null) charger.setConnectivityStatus(request.getConnectivityStatus());

        Charger updated = chargerRepository.save(charger);
        if (request.getConnectivityStatus() != null && request.getConnectivityStatus() != previousStatus) {
            if (updated.getConnectivityStatus() == ChargerStatus.OFFLINE) {
                notificationService.notifyChargerOffline(updated, "Connectivity status changed to OFFLINE.");
            } else if (updated.getConnectivityStatus() == ChargerStatus.FAULTED) {
                notificationService.notifyChargerFault(updated, "Connectivity status changed to FAULTED.");
            }
        }
        auditLogService.logCurrentActor(
                "CHARGER_UPDATED",
                "CHARGER",
                updated.getId().toString(),
                "SUCCESS",
                "Updated charger " + updated.getCmsChargerId()
        );
        return chargerMapper.toResponse(updated);
    }

    @Override
    @Transactional(readOnly = true)
    public ChargerStatusResponse getChargerStatus(UUID id) {
        Charger charger = chargerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Charger", "id", id));
        accessControlService.assertChargerAccess(charger);

        List<ConnectorStatusSummaryDto> connectorDtos = new ArrayList<>();
        if (charger.getConnectors() != null) {
            for (Connector conn : charger.getConnectors()) {
                connectorDtos.add(ConnectorStatusSummaryDto.builder()
                        .connectorId(conn.getId())
                        .connectorIndex(conn.getConnectorIndex())
                        .type(conn.getType())
                        .currentStatus(conn.getCurrentStatus())
                        .maxPowerKw(conn.getMaxPowerKw())
                        .tariffCode(conn.getTariffReference() != null ? conn.getTariffReference().getTariffCode() : null)
                        .build());
            }
        }

        UUID siteId = null;
        String siteName = null;
        if (charger.getStation() != null && charger.getStation().getSite() != null) {
            siteId = charger.getStation().getSite().getId();
            siteName = charger.getStation().getSite().getName();
        }

        return ChargerStatusResponse.builder()
                .chargerId(charger.getId())
                .cmsChargerId(charger.getCmsChargerId())
                .serialNumber(charger.getSerialNumber())
                .vendor(charger.getVendor())
                .model(charger.getModel())
                .connectivityStatus(charger.getConnectivityStatus())
                .lastHeartbeatAt(charger.getLastHeartbeatAt())
                .maxPowerOutputKw(charger.getMaxPowerOutputKw())
                .powerType(charger.getPowerType())
                .siteId(siteId)
                .siteName(siteName)
                .connectors(connectorDtos)
                .build();
    }

    @Override
    @Transactional
    public void recordHeartbeat(String cmsChargerId) {
        chargerRepository.findByCmsChargerId(cmsChargerId).ifPresent(charger -> {
            charger.setLastHeartbeatAt(Instant.now());
            charger.setConnectivityStatus(ChargerStatus.ONLINE);
            chargerRepository.save(charger);
        });
    }
}
