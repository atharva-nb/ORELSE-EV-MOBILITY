package com.orelse.evmobility.modules.discom.repository;

import com.orelse.evmobility.modules.discom.entity.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

public interface DiscomRegionPincodeRepository extends JpaRepository<DiscomRegionPincode, UUID>, JpaSpecificationExecutor<DiscomRegionPincode> {
    List<DiscomRegionPincode> findByRegionIdOrderByPincodeAsc(UUID regionId);
    boolean existsByRegionIdAndPincode(UUID regionId, String pincode);
    List<DiscomRegionPincode> findByPincode(String pincode);
}
