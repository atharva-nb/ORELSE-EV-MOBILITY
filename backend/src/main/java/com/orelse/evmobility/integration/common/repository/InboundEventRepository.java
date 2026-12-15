package com.orelse.evmobility.integration.common.repository;

import com.orelse.evmobility.integration.common.entity.InboundEvent;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.*;

public interface InboundEventRepository extends JpaRepository<InboundEvent, UUID> {
    boolean existsBySourceAndExternalEventId(String source, String externalEventId);
    Optional<com.orelse.evmobility.integration.common.entity.InboundEvent> findBySourceAndExternalEventId(String source, String externalEventId);
}
