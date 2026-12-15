package com.orelse.evmobility.modules.discom.repository;

import com.orelse.evmobility.modules.discom.entity.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

public interface UtilityMeterRepository extends JpaRepository<UtilityMeter, UUID>, JpaSpecificationExecutor<UtilityMeter> {
    List<UtilityMeter> findByConnectionIdOrderByMeterNumberAsc(UUID connectionId);
    boolean existsByDiscomIdAndMeterNumber(UUID discomId, String meterNumber);
}
