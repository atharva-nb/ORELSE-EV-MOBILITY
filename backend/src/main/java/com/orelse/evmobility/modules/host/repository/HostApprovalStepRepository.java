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

public interface HostApprovalStepRepository extends JpaRepository<HostApprovalStep, UUID> {
    List<HostApprovalStep> findByApplicationId(UUID applicationId);
    Optional<HostApprovalStep> findByApplicationIdAndTrack(UUID applicationId, String track);
    List<HostApprovalStep> findByDiscomRequestId(UUID discomRequestId);
}
