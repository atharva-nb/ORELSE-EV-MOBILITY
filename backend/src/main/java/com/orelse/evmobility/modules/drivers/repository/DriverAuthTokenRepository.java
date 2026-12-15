package com.orelse.evmobility.modules.drivers.repository;

import com.orelse.evmobility.modules.drivers.entity.DriverAuthToken;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.*;

public interface DriverAuthTokenRepository extends JpaRepository<DriverAuthToken, UUID> {
    Optional<DriverAuthToken> findFirstByUserIdAndTokenTypeAndStatus(UUID userId, String tokenType, String status);
    Optional<DriverAuthToken> findByCmsIdTag(String cmsIdTag);
}
