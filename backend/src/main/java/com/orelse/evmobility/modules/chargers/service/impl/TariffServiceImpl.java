package com.orelse.evmobility.modules.chargers.service.impl;

import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.chargers.dto.request.CreateTariffRequest;
import com.orelse.evmobility.modules.chargers.dto.response.TariffPlanResponse;
import com.orelse.evmobility.modules.chargers.entity.TariffReference;
import com.orelse.evmobility.modules.chargers.repository.TariffReferenceRepository;
import com.orelse.evmobility.modules.chargers.service.TariffService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TariffServiceImpl implements TariffService {

    private final TariffReferenceRepository tariffReferenceRepository;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public TariffPlanResponse createTariff(CreateTariffRequest request) {
        if (request.getValidFrom() != null && request.getValidTo() != null && !request.getValidTo().isAfter(request.getValidFrom())) {
            throw new com.orelse.evmobility.exception.BadRequestException("validTo must be after validFrom.");
        }
        log.info("Creating tariff reference: {}", request.getName());

        String tariffCode = "TRF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        TariffReference tariff = TariffReference.builder()
                .tariffCode(tariffCode)
                .name(request.getName().trim())
                .currency(request.getCurrency().toUpperCase().trim())
                .energyRatePerKwh(request.getEnergyRatePerKwh())
                .idleFeePerMinute(request.getIdleFeePerMinute())
                .gracePeriodMins(request.getGracePeriodMins())
                .isActive(true)
                .validFrom(request.getValidFrom())
                .validTo(request.getValidTo())
                .build();

        TariffReference saved = tariffReferenceRepository.save(tariff);
        auditLogService.logCurrentActor(
                "TARIFF_CREATED",
                "TARIFF",
                saved.getId().toString(),
                "SUCCESS",
                "Created tariff plan " + saved.getTariffCode()
        );
        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public TariffPlanResponse getTariffById(UUID id) {
        TariffReference tariff = tariffReferenceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("TariffReference", "id", id));
        return mapToResponse(tariff);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TariffPlanResponse> getActiveTariffs() {
        return tariffReferenceRepository.findByIsActiveTrue().stream()
                .map(this::mapToResponse)
                .toList();
    }

    private TariffPlanResponse mapToResponse(TariffReference tariff) {
        return TariffPlanResponse.builder()
                .id(tariff.getId())
                .name(tariff.getName())
                .currency(tariff.getCurrency())
                .energyRatePerKwh(tariff.getEnergyRatePerKwh())
                .idleFeePerMinute(tariff.getIdleFeePerMinute())
                .gracePeriodMins(tariff.getGracePeriodMins())
                .isActive(tariff.getIsActive())
                .validFrom(tariff.getValidFrom())
                .validTo(tariff.getValidTo())
                .tariffCode(tariff.getTariffCode())
                .build();
    }
}
