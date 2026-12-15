package com.orelse.evmobility.modules.chargers.service;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.chargers.dto.request.CreateChargerRequest;
import com.orelse.evmobility.modules.chargers.dto.request.UpdateChargerRequest;
import com.orelse.evmobility.modules.chargers.dto.response.ChargerResponse;
import com.orelse.evmobility.modules.chargers.dto.response.ChargerStatusResponse;
import com.orelse.evmobility.modules.chargers.entity.enums.ChargerStatus;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

public interface ChargerService {

    ChargerResponse createCharger(CreateChargerRequest request);

    ChargerResponse getChargerById(UUID id);

    ChargerResponse getChargerByCmsId(String cmsChargerId);

    PageResponse<ChargerResponse> filterChargers(UUID siteId, ChargerStatus status, Pageable pageable);

    List<ChargerResponse> getChargersBySiteId(UUID siteId);

    ChargerResponse updateCharger(UUID id, UpdateChargerRequest request);

    ChargerStatusResponse getChargerStatus(UUID id);

    void recordHeartbeat(String cmsChargerId);
}
