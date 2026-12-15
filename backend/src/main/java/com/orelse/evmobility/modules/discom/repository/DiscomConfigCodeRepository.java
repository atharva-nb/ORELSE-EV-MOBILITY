package com.orelse.evmobility.modules.discom.repository;

import com.orelse.evmobility.modules.discom.entity.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

public interface DiscomConfigCodeRepository extends JpaRepository<DiscomConfigCode, UUID>, JpaSpecificationExecutor<DiscomConfigCode> {
    List<DiscomConfigCode> findByDiscomIdOrderByCodeTypeAscCodeAsc(UUID discomId);
    boolean existsByDiscomIdAndCodeTypeAndCodeAndActiveTrue(UUID discomId, String codeType, String code);
    boolean existsByDiscomIdAndCodeTypeAndCode(UUID discomId, String codeType, String code);
}
