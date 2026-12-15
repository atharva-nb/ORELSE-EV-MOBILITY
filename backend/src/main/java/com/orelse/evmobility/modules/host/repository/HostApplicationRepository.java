package com.orelse.evmobility.modules.host.repository;

import com.orelse.evmobility.modules.host.entity.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostApplicationRepository extends JpaRepository<HostApplication, UUID> {
    List<HostApplication> findByPropertyIdOrderByCreatedAtDesc(UUID propertyId);
    List<HostApplication> findByHostProfileIdOrderByCreatedAtDesc(UUID hostProfileId);
    List<HostApplication> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
    List<HostApplication> findAllByOrderByCreatedAtDesc();
    boolean existsByApplicationNumber(String applicationNumber);
    boolean existsByPropertyIdAndStatusNotIn(UUID propertyId, Collection<String> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from HostApplication a where a.id = :id")
    Optional<HostApplication> lockById(@Param("id") UUID id);
}
