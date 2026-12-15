package com.orelse.evmobility.modules.auth.repository;

import com.orelse.evmobility.modules.auth.entity.RoleAssignmentRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.UUID;

public interface RoleAssignmentRuleRepository extends JpaRepository<RoleAssignmentRule, UUID> {

    boolean existsByGrantorRole_NameInAndAssignableRole_Name(Collection<String> grantorRoleNames, String assignableRoleName);
}
