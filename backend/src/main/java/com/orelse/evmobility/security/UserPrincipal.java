package com.orelse.evmobility.security;

import com.orelse.evmobility.modules.auth.entity.Permission;
import com.orelse.evmobility.modules.auth.entity.Role;
import com.orelse.evmobility.modules.auth.entity.User;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.*;

@Getter
public class UserPrincipal implements UserDetails {

    private final UUID id;
    private final String email;
    private final String password;
    private final String fullName;
    private final UUID organizationId;
    private final String organizationName;
    private final Set<String> roleNames;
    private final Set<String> permissionNames;
    private final Set<UUID> assignedSiteIds;
    private final Set<UUID> assignedFleetIds;
    private final Collection<? extends GrantedAuthority> authorities;
    private final boolean active;

    public UserPrincipal(
            UUID id,
            String email,
            String password,
            String fullName,
            UUID organizationId,
            String organizationName,
            Set<String> roleNames,
            Set<String> permissionNames,
            Set<UUID> assignedSiteIds,
            Set<UUID> assignedFleetIds,
            Collection<? extends GrantedAuthority> authorities,
            boolean active) {
        this.id = id;
        this.email = email;
        this.password = password;
        this.fullName = fullName;
        this.organizationId = organizationId;
        this.organizationName = organizationName;
        this.roleNames = roleNames != null ? Collections.unmodifiableSet(roleNames) : Collections.emptySet();
        this.permissionNames = permissionNames != null ? Collections.unmodifiableSet(permissionNames) : Collections.emptySet();
        this.assignedSiteIds = assignedSiteIds != null ? Collections.unmodifiableSet(assignedSiteIds) : Collections.emptySet();
        this.assignedFleetIds = assignedFleetIds != null ? Collections.unmodifiableSet(assignedFleetIds) : Collections.emptySet();
        this.authorities = authorities;
        this.active = active;
    }

    public static UserPrincipal create(User user, Set<UUID> assignedSiteIds, Set<UUID> assignedFleetIds) {
        Set<String> roleNames = new LinkedHashSet<>();
        Set<String> permissionNames = new LinkedHashSet<>();
        List<GrantedAuthority> grantedAuthorities = new ArrayList<>();

        Set<Role> effectiveRoles = new LinkedHashSet<>();
        if (user.getRoles() != null && !user.getRoles().isEmpty()) {
            effectiveRoles.addAll(user.getRoles());
        } else if (user.getRole() != null) {
            effectiveRoles.add(user.getRole());
        }

        // Fail closed: an account without roles gets no roles and no permissions
        // (previously it silently became DRIVER).
        for (Role role : effectiveRoles) {
            String cleanRoleName = normalizeRoleName(role.getName());
            roleNames.add(cleanRoleName);
            grantedAuthorities.add(new SimpleGrantedAuthority("ROLE_" + cleanRoleName));

            if (role.getPermissions() != null) {
                for (Permission permission : role.getPermissions()) {
                    if (permissionNames.add(permission.getName())) {
                        grantedAuthorities.add(new SimpleGrantedAuthority(permission.getName()));
                    }
                }
            }
        }

        UUID orgId = user.getOrganization() != null ? user.getOrganization().getId() : null;
        String orgName = user.getOrganization() != null ? user.getOrganization().getName() : null;

        return new UserPrincipal(
                user.getId(),
                user.getEmail(),
                user.getPasswordHash(),
                user.getFullName(),
                orgId,
                orgName,
                roleNames,
                permissionNames,
                assignedSiteIds,
                assignedFleetIds,
                grantedAuthorities,
                user.isAccountEnabled()
        );
    }

    public static UserPrincipal create(User user) {
        return create(user, Collections.emptySet(), Collections.emptySet());
    }

    public static String normalizeRoleName(String rawRole) {
        if (rawRole == null || rawRole.isBlank()) {
            return "DRIVER";
        }
        String trimmed = rawRole.trim().toUpperCase();
        if (trimmed.startsWith("ROLE_")) {
            trimmed = trimmed.substring(5);
        }
        if ("OPERATOR".equals(trimmed)) {
            return "EV_OPERATOR";
        }
        return trimmed;
    }

    public boolean hasRole(String roleName) {
        return roleNames.contains(normalizeRoleName(roleName));
    }

    public boolean hasAuthority(String authority) {
        return permissionNames.contains(authority)
                || authorities.stream().anyMatch(a -> a.getAuthority().equals(authority));
    }

    public boolean isSuperAdmin() {
        return hasRole("SUPER_ADMIN");
    }

    public boolean isOrganizationAdmin() {
        return hasRole("ORGANIZATION_ADMIN");
    }

    public boolean isSiteManager() {
        return hasRole("SITE_MANAGER");
    }

    public boolean isFleetManager() {
        return hasRole("FLEET_MANAGER");
    }

    public boolean isEvOperator() {
        return hasRole("EV_OPERATOR");
    }

    public boolean isFinanceViewer() {
        return hasRole("FINANCE_VIEWER");
    }

    public boolean isAuditor() {
        return hasRole("AUDITOR");
    }

    public boolean isCpoAdmin() {
        return hasRole("CPO_ADMIN");
    }

    public boolean isHost() {
        return hasRole("HOST");
    }

    public boolean isDiscomOfficer() {
        return hasRole("DISCOM_OFFICER");
    }

    /**
     * True when DRIVER is the account's only role. Such principals are limited to their
     * own records (sessions, vehicles, profile) and never get organization-wide data.
     */
    public boolean isDriverOnly() {
        return roleNames.size() == 1 && roleNames.contains("DRIVER");
    }

    /** Roles with organization-wide (not site/fleet-restricted) visibility of operational data. */
    public boolean hasOrganizationWideOperationalScope() {
        return isSuperAdmin() || isOrganizationAdmin() || isCpoAdmin() || isAuditor() || isFinanceViewer();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return active;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }
}
