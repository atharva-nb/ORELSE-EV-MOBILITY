package com.orelse.evmobility.modules.audit.repository;

import com.orelse.evmobility.modules.audit.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.UUID;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    @Query("SELECT a FROM AuditLog a WHERE " +
           "(:organizationId IS NULL OR a.organizationId = :organizationId) AND " +
           "(:actorUserId IS NULL OR a.actorUserId = :actorUserId) AND " +
           "(:action IS NULL OR LOWER(a.action) LIKE :action) AND " +
           "(:resourceType IS NULL OR a.resourceType = :resourceType) AND " +
           "(:outcome IS NULL OR a.outcome = :outcome) AND " +
           "(:query IS NULL OR LOWER(a.actorEmail) LIKE :query OR LOWER(a.details) LIKE :query OR LOWER(a.action) LIKE :query OR LOWER(a.resourceId) LIKE :query) AND " +
           "(cast(:startDate as timestamp) IS NULL OR a.createdAt >= :startDate) AND " +
           "(cast(:endDate as timestamp) IS NULL OR a.createdAt <= :endDate)")
    Page<AuditLog> filterAuditLogs(@Param("organizationId") UUID organizationId,
                                   @Param("actorUserId") UUID actorUserId,
                                   @Param("action") String action,
                                   @Param("resourceType") String resourceType,
                                   @Param("outcome") String outcome,
                                   @Param("query") String query,
                                   @Param("startDate") Instant startDate,
                                   @Param("endDate") Instant endDate,
                                   Pageable pageable);
}
