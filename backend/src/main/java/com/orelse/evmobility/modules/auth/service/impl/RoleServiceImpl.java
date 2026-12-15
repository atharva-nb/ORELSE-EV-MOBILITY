package com.orelse.evmobility.modules.auth.service.impl;

import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.auth.dto.request.UpdateRolePermissionsRequest;
import com.orelse.evmobility.modules.auth.dto.response.PermissionResponse;
import com.orelse.evmobility.modules.auth.dto.response.RoleResponse;
import com.orelse.evmobility.modules.auth.entity.Permission;
import com.orelse.evmobility.modules.auth.entity.Role;
import com.orelse.evmobility.modules.auth.repository.PermissionRepository;
import com.orelse.evmobility.modules.auth.repository.RoleRepository;
import com.orelse.evmobility.modules.auth.service.RoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final AuditLogService auditLogService;

    @Override
    @Transactional(readOnly = true)
    public List<RoleResponse> getAllRoles() {
        return roleRepository.findAllByOrderByNameAsc().stream()
                .map(this::toRoleResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PermissionResponse> getAllPermissions() {
        return permissionRepository.findAllByOrderByModuleAscNameAsc().stream()
                .map(this::toPermissionResponse)
                .toList();
    }

    @Override
    @Transactional
    public RoleResponse updateRolePermissions(UUID roleId, UpdateRolePermissionsRequest request) {
        Role role = roleRepository.findById(roleId)
                .orElseThrow(() -> new ResourceNotFoundException("Role", "id", roleId));

        if ("SUPER_ADMIN".equalsIgnoreCase(role.getName())) {
            throw new BadRequestException("SUPER_ADMIN always retains full system permissions and cannot be restricted.");
        }

        List<Permission> matched = permissionRepository.findByNameIn(request.getPermissionNames());
        role.setPermissions(new LinkedHashSet<>(matched));
        Role saved = roleRepository.save(role);

        auditLogService.logCurrentActor(
                "ROLE_PERMISSIONS_UPDATED",
                "ROLE",
                saved.getId().toString(),
                "SUCCESS",
                "Updated permissions for role " + saved.getName() + " (" + matched.size() + " permissions)"
        );

        return toRoleResponse(saved);
    }

    private RoleResponse toRoleResponse(Role role) {
        List<PermissionResponse> perms = role.getPermissions() == null
                ? Collections.emptyList()
                : role.getPermissions().stream()
                .sorted(Comparator.comparing(Permission::getModule).thenComparing(Permission::getName))
                .map(this::toPermissionResponse)
                .toList();

        return RoleResponse.builder()
                .id(role.getId())
                .name(role.getName())
                .description(role.getDescription())
                .permissions(perms)
                .build();
    }

    private PermissionResponse toPermissionResponse(Permission permission) {
        return PermissionResponse.builder()
                .id(permission.getId())
                .name(permission.getName())
                .module(permission.getModule())
                .description(permission.getDescription())
                .build();
    }
}
