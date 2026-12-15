package com.orelse.evmobility.modules.chargers.service.impl;

import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.chargers.dto.request.CreateConnectorRequest;
import com.orelse.evmobility.modules.chargers.dto.response.ConnectorResponse;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.entity.TariffReference;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorStatus;
import com.orelse.evmobility.modules.chargers.mapper.ConnectorMapper;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.chargers.repository.ConnectorRepository;
import com.orelse.evmobility.modules.chargers.repository.TariffReferenceRepository;
import com.orelse.evmobility.modules.chargers.service.ConnectorService;
import com.orelse.evmobility.modules.notifications.service.NotificationService;
import com.orelse.evmobility.security.AccessControlService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ConnectorServiceImpl implements ConnectorService {

    private final ConnectorRepository connectorRepository;
    private final ChargerRepository chargerRepository;
    private final TariffReferenceRepository tariffReferenceRepository;
    private final ConnectorMapper connectorMapper;
    private final AccessControlService accessControlService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    @Override
    @Transactional
    public ConnectorResponse createConnector(CreateConnectorRequest request) {
        log.info("Creating connector {} for charger {}", request.getConnectorIndex(), request.getChargerId());
        Charger charger = chargerRepository.findById(request.getChargerId())
                .orElseThrow(() -> new ResourceNotFoundException("Charger", "id", request.getChargerId()));
        accessControlService.assertChargerAccess(charger);

        if (connectorRepository.findByChargerIdAndConnectorIndex(charger.getId(), request.getConnectorIndex()).isPresent()) {
            throw new ConflictException(String.format("Connector index %d already exists on charger %s",
                    request.getConnectorIndex(), charger.getCmsChargerId()));
        }

        TariffReference tariffReference = null;
        if (request.getTariffPlanId() != null) {
            tariffReference = tariffReferenceRepository.findById(request.getTariffPlanId())
                    .orElseThrow(() -> new ResourceNotFoundException("TariffReference", "id", request.getTariffPlanId()));
        }

        Connector connector = Connector.builder()
                .charger(charger)
                .connectorIndex(request.getConnectorIndex())
                .type(request.getType())
                .maxPowerKw(request.getMaxPowerKw())
                .currentStatus(ConnectorStatus.AVAILABLE)
                .tariffReference(tariffReference)
                .build();

        Connector saved = connectorRepository.save(connector);
        auditLogService.logCurrentActor(
                "CONNECTOR_CREATED",
                "CONNECTOR",
                saved.getId().toString(),
                "SUCCESS",
                "Added connector #" + saved.getConnectorIndex() + " to charger " + charger.getCmsChargerId()
        );
        return connectorMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public ConnectorResponse getConnectorById(UUID id) {
        Connector connector = connectorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Connector", "id", id));
        accessControlService.assertChargerAccess(connector.getCharger());
        return connectorMapper.toResponse(connector);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConnectorResponse> getConnectorsByChargerId(UUID chargerId) {
        Charger charger = chargerRepository.findById(chargerId)
                .orElseThrow(() -> new ResourceNotFoundException("Charger", "id", chargerId));
        accessControlService.assertChargerAccess(charger);
        return connectorRepository.findByChargerId(chargerId).stream()
                .map(connectorMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public void updateConnectorStatus(UUID id, ConnectorStatus newStatus) {
        Connector connector = connectorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Connector", "id", id));
        accessControlService.assertChargerAccess(connector.getCharger());
        auditLogService.logCurrentActor("CONNECTOR_STATUS_OVERRIDE_REFUSED", "CONNECTOR", connector.getId().toString(), "DENIED",
                "Manual live-status override refused (requested " + newStatus + "); live status is owned by the CMS");
        throw new com.orelse.evmobility.exception.ConflictException(
                "Live connector status is reported by the CMS and cannot be set manually. Use a maintenance block instead.");
    }

    @Override
    @Transactional
    public ConnectorResponse setOpsBlock(UUID id, boolean blocked, String reason) {
        Connector connector = connectorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Connector", "id", id));
        accessControlService.assertChargerAccess(connector.getCharger());
        if (blocked && (reason == null || reason.isBlank())) {
            throw new com.orelse.evmobility.exception.BadRequestException("A reason is required to block a connector.");
        }
        connector.setOpsBlocked(blocked);
        connector.setOpsBlockReason(blocked ? reason.trim() : null);
        Connector saved = connectorRepository.save(connector);
        auditLogService.logCurrentActor(blocked ? "CONNECTOR_OPS_BLOCKED" : "CONNECTOR_OPS_UNBLOCKED", "CONNECTOR",
                saved.getId().toString(), "SUCCESS", blocked ? "Maintenance block: " + reason.trim() : "Maintenance block removed");
        return connectorMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public void updateStatusByCmsChargerId(String cmsChargerId, Integer connectorIndex, ConnectorStatus newStatus) {
        log.info("Updating status to {} for CMS Charger {} connector {}", newStatus, cmsChargerId, connectorIndex);
        Connector connector = connectorRepository.findByCmsChargerIdAndIndex(cmsChargerId, connectorIndex)
                .orElseThrow(() -> new ResourceNotFoundException("Connector", "cmsChargerId / index", cmsChargerId + " / " + connectorIndex));
        ConnectorStatus previous = connector.getCurrentStatus();
        connector.setCurrentStatus(newStatus);
        connector.setCmsStatusAt(java.time.Instant.now());
        connectorRepository.save(connector);

        if (newStatus == ConnectorStatus.FAULTED && previous != ConnectorStatus.FAULTED) {
            notificationService.notifyConnectorFault(connector, "CMS webhook reported connector FAULTED.");
        }
    }
}
