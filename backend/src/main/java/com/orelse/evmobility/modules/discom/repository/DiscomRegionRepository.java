package com.orelse.evmobility.modules.discom.repository;

import com.orelse.evmobility.modules.discom.entity.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

public interface DiscomRegionRepository extends JpaRepository<DiscomRegion, UUID>, JpaSpecificationExecutor<DiscomRegion> {
    List<DiscomRegion> findByDiscomIdOrderByLevelAscCodeAsc(UUID discomId);
    List<DiscomRegion> findByDiscomIdIn(Collection<UUID> discomIds);
    boolean existsByDiscomIdAndCode(UUID discomId, String code);
}
