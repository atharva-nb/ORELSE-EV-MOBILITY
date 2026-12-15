package com.orelse.evmobility.modules.chargers.service;

import com.orelse.evmobility.modules.chargers.dto.request.CreateTariffRequest;
import com.orelse.evmobility.modules.chargers.dto.response.TariffPlanResponse;

import java.util.List;
import java.util.UUID;

public interface TariffService {

    TariffPlanResponse createTariff(CreateTariffRequest request);

    TariffPlanResponse getTariffById(UUID id);

    List<TariffPlanResponse> getActiveTariffs();
}
