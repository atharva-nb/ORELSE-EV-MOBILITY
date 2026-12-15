package com.orelse.evmobility.modules.auth.repository;

import com.orelse.evmobility.modules.auth.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    @Query("SELECT DISTINCT u FROM User u LEFT JOIN u.roles r WHERE " +
           "(:organizationId IS NULL OR u.organization.id = :organizationId) AND " +
           "(:enabled IS NULL OR u.enabled = :enabled) AND " +
           "(:roleName IS NULL OR r.name = :roleName OR u.role.name = :roleName) AND " +
           "(:query IS NULL OR LOWER(u.fullName) LIKE :query OR LOWER(u.email) LIKE :query)")
    Page<User> filterUsers(@Param("organizationId") UUID organizationId,
                           @Param("enabled") Boolean enabled,
                           @Param("roleName") String roleName,
                           @Param("query") String query,
                           Pageable pageable);
}
