package com.orelse.evmobility.modules.auth.repository;

import com.orelse.evmobility.modules.auth.entity.UserSiteAccess;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Repository
public interface UserSiteAccessRepository extends JpaRepository<UserSiteAccess, UUID> {

    List<UserSiteAccess> findByUserId(UUID userId);

    @Query("SELECT usa.site.id FROM UserSiteAccess usa WHERE usa.user.id = :userId")
    Set<UUID> findSiteIdsByUserId(@Param("userId") UUID userId);

    boolean existsByUserIdAndSiteId(UUID userId, UUID siteId);

    void deleteByUserId(UUID userId);
}
