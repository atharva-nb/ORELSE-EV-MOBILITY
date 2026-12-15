package com.orelse.evmobility.modules.auth.service;

import com.orelse.evmobility.modules.auth.entity.Permission;
import com.orelse.evmobility.modules.auth.entity.Role;
import com.orelse.evmobility.security.UserPrincipal;
import org.springframework.security.access.AccessDeniedException;
import com.orelse.evmobility.modules.auth.repository.RoleAssignmentRuleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Central rules for who may grant which roles (prevents privilege escalation).
 *
 * <ul>
 *   <li>Nobody may change their own roles or account status.</li>
 *   <li>SUPER_ADMIN, DISCOM_OFFICER, HOST and DRIVER are granted only by SUPER_ADMIN.</li>
 *   <li>Subset rule: any other actor may grant a role whose every permission it already holds.</li>
 *   <li>Delegation rule (V13): an actor holding {@code ROLE_ASSIGN_DELEGATED} may also grant a role
 *       listed for one of its roles in {@code role_assignment_rules}, provided every permission of
 *       that role it does not hold is in {@link #DELEGABLE_WITHOUT_HOLDING}. The actor's own
 *       permissions never change; a new permission later added to a delegable role that is not in
 *       that set blocks the delegation again (fails closed).</li>
 * </ul>
 * Organization scope (target user in the actor's organization) is enforced by the caller.
 */
@Component
@RequiredArgsConstructor
public class RoleGrantPolicy {

    public static final String DELEGATION_PERMISSION = "ROLE_ASSIGN_DELEGATED";

    /** Roles that are account types or platform-level and are never delegated. */
    public static final Set<String> SUPER_ADMIN_ONLY_ROLES = Set.of("SUPER_ADMIN", "DISCOM_OFFICER", "HOST", "DRIVER");

    /**
     * Permissions a delegated role may carry although the granting administrator does not hold
     * them. Both are scope-bound Host-workflow capabilities (site-assigned milestones, read-only
     * application view); approval, activation, verification and platform permissions are excluded.
     */
    public static final Set<String> DELEGABLE_WITHOUT_HOLDING = Set.of("HOST_MILESTONE_MANAGE", "HOST_APPLICATION_VIEW");

    private final RoleAssignmentRuleRepository ruleRepository;

    public void assertNotSelf(UserPrincipal actor, UUID targetUserId, String what) {
        if (actor.getId().equals(targetUserId)) {
            throw new AccessDeniedException("You cannot change your own " + what + ".");
        }
    }

    public void assertCanGrant(UserPrincipal actor, Collection<Role> roles) {
        for (Role role : roles) {
            String denial = denialReason(actor, role);
            if (denial != null) {
                throw new AccessDeniedException(denial);
            }
        }
    }

    /** True if {@link #assertCanGrant} would accept this single role. */
    public boolean canGrant(UserPrincipal actor, Role role) {
        return denialReason(actor, role) == null;
    }

    /** Permissions of the role that the actor does not hold (empty for SUPER_ADMIN). */
    public Set<String> permissionsNotHeld(UserPrincipal actor, Role role) {
        if (actor.isSuperAdmin() || role.getPermissions() == null) {
            return Set.of();
        }
        Set<String> missing = new TreeSet<>();
        for (Permission permission : role.getPermissions()) {
            if (!actor.hasAuthority(permission.getName())) {
                missing.add(permission.getName());
            }
        }
        return missing;
    }

    private String denialReason(UserPrincipal actor, Role role) {
        if (actor.isSuperAdmin()) {
            return null;
        }
        String name = UserPrincipal.normalizeRoleName(role.getName());
        if (SUPER_ADMIN_ONLY_ROLES.contains(name)) {
            return "Only SUPER_ADMIN may grant the " + name + " role.";
        }
        Set<String> missing = permissionsNotHeld(actor, role);
        if (missing.isEmpty()) {
            return null;
        }
        if (!actor.hasAuthority(DELEGATION_PERMISSION)) {
            return "You cannot grant role " + name + " because it includes permission "
                    + missing.iterator().next() + " that you do not hold.";
        }
        if (actor.getRoleNames().isEmpty()
                || !ruleRepository.existsByGrantorRole_NameInAndAssignableRole_Name(actor.getRoleNames(), name)) {
            return "Your role is not allowed to assign role " + name + ".";
        }
        for (String permission : missing) {
            if (!DELEGABLE_WITHOUT_HOLDING.contains(permission)) {
                return "You cannot grant role " + name + " because it includes permission "
                        + permission + " that cannot be delegated.";
            }
        }
        return null;
    }

    /** Portal/user type implied by a set of roles. */
    public static String userTypeFor(Collection<Role> roles) {
        boolean staff = false, host = false, discom = false, driver = false;
        for (Role role : roles) {
            switch (UserPrincipal.normalizeRoleName(role.getName())) {
                case "HOST" -> host = true;
                case "DISCOM_OFFICER" -> discom = true;
                case "DRIVER" -> driver = true;
                default -> staff = true;
            }
        }
        if (staff) return "STAFF";
        if (discom) return "DISCOM";
        if (host) return "HOST";
        if (driver) return "DRIVER";
        return "STAFF";
    }
}
