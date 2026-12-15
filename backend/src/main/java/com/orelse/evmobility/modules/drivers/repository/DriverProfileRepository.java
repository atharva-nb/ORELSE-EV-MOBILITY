package com.orelse.evmobility.modules.drivers.repository;

import com.orelse.evmobility.modules.drivers.entity.DriverProfile;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.*;

public interface DriverProfileRepository extends JpaRepository<DriverProfile, UUID> {
    Optional<DriverProfile> findByUserId(UUID userId);
}
