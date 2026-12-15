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

public interface HostMilestoneRepository extends JpaRepository<HostMilestone, UUID> {
    List<HostMilestone> findByApplicationIdOrderByCreatedAtAsc(UUID applicationId);
    Optional<HostMilestone> findByApplicationIdAndMilestoneType(UUID applicationId, String milestoneType);
}
