package com.orelse.evmobility.integration.outbox.repository;

import com.orelse.evmobility.integration.outbox.entity.IntegrationOutbox;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface IntegrationOutboxRepository extends JpaRepository<IntegrationOutbox, UUID> {

    @Query("SELECT o FROM IntegrationOutbox o WHERE o.status = :status AND o.nextRetryAt <= :now ORDER BY o.createdAt ASC")
    List<IntegrationOutbox> findPendingEventsToProcess(@Param("status") String status,
                                                       @Param("now") Instant now,
                                                       Pageable pageable);

    List<IntegrationOutbox> findByAggregateTypeAndAggregateId(String aggregateType, String aggregateId);
}
