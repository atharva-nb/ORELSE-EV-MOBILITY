package com.orelse.evmobility.modules.discom.repository;

import com.orelse.evmobility.modules.discom.entity.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

public interface UtilityMeterReadingRepository extends JpaRepository<UtilityMeterReading, UUID>, JpaSpecificationExecutor<UtilityMeterReading> {
    List<UtilityMeterReading> findByMeterIdOrderByReadingAtDesc(UUID meterId, org.springframework.data.domain.Pageable pageable);
    List<UtilityMeterReading> findByMeterIdAndReadingAtBetweenOrderByReadingAtAsc(UUID meterId, Instant from, Instant to);
    Optional<UtilityMeterReading> findFirstByMeterIdAndReadingAtLessThanOrderByReadingAtDesc(UUID meterId, Instant at);
    Optional<UtilityMeterReading> findFirstByMeterIdAndReadingAtGreaterThanOrderByReadingAtAsc(UUID meterId, Instant at);
    boolean existsByMeterIdAndReadingAtAndSource(UUID meterId, Instant readingAt, String source);
}
