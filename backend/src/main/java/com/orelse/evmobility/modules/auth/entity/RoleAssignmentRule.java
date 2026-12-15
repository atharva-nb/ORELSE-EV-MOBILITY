package com.orelse.evmobility.modules.auth.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

/** A holder of {@code grantorRole} (with ROLE_ASSIGN_DELEGATED) may assign {@code assignableRole} (V13). */
@Entity
@Table(name = "role_assignment_rules")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RoleAssignmentRule extends BaseEntity {

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "grantor_role_id", nullable = false)
    private Role grantorRole;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "assignable_role_id", nullable = false)
    private Role assignableRole;
}
