package com.orelse.evmobility.modules.drivers.repository;

import com.orelse.evmobility.modules.drivers.entity.DriverFavourite;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.*;

public interface DriverFavouriteRepository extends JpaRepository<DriverFavourite, UUID> {
    List<DriverFavourite> findByUserIdOrderByCreatedAtDesc(UUID userId);
    Optional<DriverFavourite> findByUserIdAndSiteId(UUID userId, UUID siteId);
}
