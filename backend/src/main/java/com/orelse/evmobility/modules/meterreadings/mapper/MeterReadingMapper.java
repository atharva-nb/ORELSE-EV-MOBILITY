package com.orelse.evmobility.modules.meterreadings.mapper;

import com.orelse.evmobility.modules.meterreadings.dto.response.MeterReadingResponse;
import com.orelse.evmobility.modules.meterreadings.entity.MeterReading;
import org.springframework.stereotype.Component;

@Component
public class MeterReadingMapper {

    public MeterReadingResponse toResponse(MeterReading reading) {
        if (reading == null) {
            return null;
        }
        return MeterReadingResponse.builder()
                .id(reading.getId())
                .sessionId(reading.getSession() != null ? reading.getSession().getId() : null)
                .connectorId(reading.getConnector() != null ? reading.getConnector().getId() : null)
                .recordedAt(reading.getRecordedAt())
                .energyMeterKwh(reading.getEnergyMeterKwh())
                .activePowerKw(reading.getActivePowerKw())
                .currentAmperage(reading.getCurrentAmperage())
                .voltage(reading.getVoltage())
                .socPercent(reading.getSocPercent())
                .build();
    }
}
