package com.orelse.evmobility.modules.sessions.repository;

import com.orelse.evmobility.modules.sessions.entity.IdempotencyKey;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.*;

public interface IdempotencyKeyRepository extends JpaRepository<IdempotencyKey, UUID> {
    Optional<IdempotencyKey> findByUserIdAndIdemKeyAndEndpoint(UUID userId, String idemKey, String endpoint);

    @Modifying
    @Query("delete from IdempotencyKey k where k.expiresAt < :now")
    int deleteExpired(@Param("now") Instant now);
}
