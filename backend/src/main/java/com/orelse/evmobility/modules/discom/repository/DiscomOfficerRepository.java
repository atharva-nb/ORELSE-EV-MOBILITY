package com.orelse.evmobility.modules.discom.repository;

import com.orelse.evmobility.modules.discom.entity.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

public interface DiscomOfficerRepository extends JpaRepository<DiscomOfficer, UUID>, JpaSpecificationExecutor<DiscomOfficer> {
    List<DiscomOfficer> findByDiscomId(UUID discomId);
    List<DiscomOfficer> findByUserIdAndActiveTrue(UUID userId);
    Optional<DiscomOfficer> findByUserIdAndDiscomId(UUID userId, UUID discomId);
}
