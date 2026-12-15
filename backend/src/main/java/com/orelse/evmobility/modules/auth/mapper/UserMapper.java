package com.orelse.evmobility.modules.auth.mapper;

import com.orelse.evmobility.modules.auth.dto.response.UserResponse;
import com.orelse.evmobility.modules.auth.entity.Permission;
import com.orelse.evmobility.modules.auth.entity.Role;
import com.orelse.evmobility.modules.auth.entity.User;
import com.orelse.evmobility.modules.auth.entity.enums.RoleType;
import com.orelse.evmobility.modules.auth.repository.UserFleetAccessRepository;
import com.orelse.evmobility.modules.auth.repository.UserSiteAccessRepository;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
@RequiredArgsConstructor
public class UserMapper {

    private final UserSiteAccessRepository userSiteAccessRepository;
    private final UserFleetAccessRepository userFleetAccessRepository;

    public UserResponse toResponse(User user) {
        if (user == null) {
            return null;
        }

        Set<Role> effectiveRoles = new LinkedHashSet<>();
        if (user.getRoles() != null && !user.getRoles().isEmpty()) {
            effectiveRoles.addAll(user.getRoles());
        } else if (user.getRole() != null) {
            effectiveRoles.add(user.getRole());
        }

        List<String> roleNames = new ArrayList<>();
        Set<String> permissionNames = new TreeSet<>();

        for (Role r : effectiveRoles) {
            String normalized = UserPrincipal.normalizeRoleName(r.getName());
            if (!roleNames.contains(normalized)) {
                roleNames.add(normalized);
            }
            if (r.getPermissions() != null) {
                for (Permission p : r.getPermissions()) {
                    permissionNames.add(p.getName());
                }
            }
        }

        RoleType primaryRole = null;
        if (!roleNames.isEmpty()) {
            try {
                primaryRole = RoleType.valueOf(roleNames.get(0));
            } catch (IllegalArgumentException ex) {
                // Unknown role names are not mapped to a privileged default.
                primaryRole = null;
            }
        }

        List<UUID> siteIds = user.getId() != null
                ? new ArrayList<>(userSiteAccessRepository.findSiteIdsByUserId(user.getId()))
                : Collections.emptyList();

        List<UUID> fleetIds = user.getId() != null
                ? new ArrayList<>(userFleetAccessRepository.findFleetIdsByUserId(user.getId()))
                : Collections.emptyList();

        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .phoneNumber(user.getPhoneNumber())
                .role(primaryRole)
                .roles(roleNames)
                .permissions(new ArrayList<>(permissionNames))
                .organizationId(user.getOrganization() != null ? user.getOrganization().getId() : null)
                .organizationCode(user.getOrganization() != null ? user.getOrganization().getOrgCode() : null)
                .organizationName(user.getOrganization() != null ? user.getOrganization().getName() : null)
                .assignedSiteIds(siteIds)
                .assignedFleetIds(fleetIds)
                .status(user.getStatus())
                .userType(user.getUserType())
                .enabled(user.isAccountEnabled())
                .lastLoginAt(user.getLastLoginAt())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
