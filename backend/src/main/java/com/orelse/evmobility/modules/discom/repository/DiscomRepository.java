package com.orelse.evmobility.modules.discom.repository;

import com.orelse.evmobility.modules.discom.entity.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

public interface DiscomRepository extends JpaRepository<Discom, UUID>, JpaSpecificationExecutor<Discom> {
    boolean existsByCode(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM Discom d WHERE d.id = :id")
    Optional<Discom> lockById(@Param("id") UUID id);
}
