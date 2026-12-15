package com.orelse.evmobility.modules.auth.repository;

import com.orelse.evmobility.modules.auth.entity.UserFleetAccess;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Repository
public interface UserFleetAccessRepository extends JpaRepository<UserFleetAccess, UUID> {

    List<UserFleetAccess> findByUserId(UUID userId);

    @Query("SELECT ufa.fleet.id FROM UserFleetAccess ufa WHERE ufa.user.id = :userId")
    Set<UUID> findFleetIdsByUserId(@Param("userId") UUID userId);

    boolean existsByUserIdAndFleetId(UUID userId, UUID fleetId);

    void deleteByUserId(UUID userId);
}
