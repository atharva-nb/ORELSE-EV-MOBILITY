package com.orelse.evmobility.modules.auth.repository;

import com.orelse.evmobility.modules.auth.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RoleRepository extends JpaRepository<Role, UUID> {

    Optional<Role> findByName(String name);

    List<Role> findByNameIn(Collection<String> names);

    List<Role> findAllByOrderByNameAsc();

    boolean existsByName(String name);
}
