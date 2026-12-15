package com.orelse.evmobility.integration.error.repository;

import com.orelse.evmobility.integration.error.entity.IntegrationError;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface IntegrationErrorRepository extends JpaRepository<IntegrationError, UUID> {

    List<IntegrationError> findByTargetSystemAndResolvedFalse(String targetSystem);

    Page<IntegrationError> findByResolved(Boolean resolved, Pageable pageable);

    long countByResolvedFalse();
}
