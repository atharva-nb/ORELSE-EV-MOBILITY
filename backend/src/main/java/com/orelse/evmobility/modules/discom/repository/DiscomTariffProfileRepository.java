package com.orelse.evmobility.modules.discom.repository;

import com.orelse.evmobility.modules.discom.entity.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

public interface DiscomTariffProfileRepository extends JpaRepository<DiscomTariffProfile, UUID>, JpaSpecificationExecutor<DiscomTariffProfile> {
    List<DiscomTariffProfile> findByDiscomIdOrderByCategoryCodeAscEffectiveFromDesc(UUID discomId);

    @Query("SELECT t FROM DiscomTariffProfile t WHERE t.discomId = :discomId AND t.categoryCode = :category "
            + "AND t.effectiveFrom <= :to AND (t.effectiveTo IS NULL OR t.effectiveTo >= :from)")
    List<DiscomTariffProfile> findOverlapping(@Param("discomId") UUID discomId, @Param("category") String category,
                                              @Param("from") LocalDate from, @Param("to") LocalDate to);
}
