package com.orelse.evmobility.modules.auth.repository;

import com.orelse.evmobility.modules.auth.entity.UserInvitation;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserInvitationRepository extends JpaRepository<UserInvitation, UUID> {

    Optional<UserInvitation> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from UserInvitation i where i.tokenHash = :hash")
    Optional<UserInvitation> lockByTokenHash(@Param("hash") String hash);

    Optional<UserInvitation> findFirstByUserIdAndStatus(UUID userId, String status);

    @Query("select i from UserInvitation i where (:orgId is null or i.organizationId = :orgId) "
            + "and (:status is null or i.status = :status) order by i.createdAt desc")
    Page<UserInvitation> search(@Param("orgId") UUID orgId, @Param("status") String status, Pageable pageable);

    List<UserInvitation> findByStatusAndExpiresAtBefore(String status, Instant cutoff);
}
