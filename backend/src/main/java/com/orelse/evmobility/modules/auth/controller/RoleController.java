package com.orelse.evmobility.modules.auth.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.modules.auth.dto.request.UpdateRolePermissionsRequest;
import com.orelse.evmobility.modules.auth.dto.response.PermissionResponse;
import com.orelse.evmobility.modules.auth.dto.response.RoleResponse;
import com.orelse.evmobility.modules.auth.entity.Role;
import com.orelse.evmobility.modules.auth.repository.RoleRepository;
import com.orelse.evmobility.modules.auth.service.RoleGrantPolicy;
import com.orelse.evmobility.modules.auth.service.RoleService;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/roles")
@RequiredArgsConstructor
@Tag(name = "Roles & Permissions", description = "Endpoints for inspecting RBAC roles and managing role-to-permission matrices")
public class RoleController {

    private final RoleService roleService;
    private final RoleRepository roleRepository;
    private final RoleGrantPolicy roleGrantPolicy;
    private final AccessControlService accessControlService;

    @GetMapping("/assignable")
    @PreAuthorize("hasAnyAuthority('USER_CREATE', 'USER_ACCESS_ASSIGN')")
    @Operation(summary = "Role names the current user may assign (same RoleGrantPolicy the user endpoints enforce)")
    public ResponseEntity<ApiResponse<List<String>>> getAssignableRoles() {
        UserPrincipal actor = accessControlService.getCurrentPrincipal();
        List<String> names = roleRepository.findAll().stream()
                .filter(role -> roleGrantPolicy.canGrant(actor, role))
                .map(Role::getName)
                .sorted()
                .toList();
        return ResponseEntity.ok(ApiResponse.success(names));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ROLE_VIEW')")
    @Operation(summary = "List all system roles with their mapped permissions")
    public ResponseEntity<ApiResponse<List<RoleResponse>>> getAllRoles() {
        return ResponseEntity.ok(ApiResponse.success(roleService.getAllRoles()));
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('ROLE_VIEW')")
    @Operation(summary = "List all platform permissions grouped by module")
    public ResponseEntity<ApiResponse<List<PermissionResponse>>> getAllPermissions() {
        return ResponseEntity.ok(ApiResponse.success(roleService.getAllPermissions()));
    }

    @PutMapping("/{id}/permissions")
    @PreAuthorize("hasAuthority('ROLE_MANAGE')")
    @Operation(summary = "Update permissions assigned to a role")
    public ResponseEntity<ApiResponse<RoleResponse>> updateRolePermissions(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateRolePermissionsRequest request) {
        RoleResponse updated = roleService.updateRolePermissions(id, request);
        return ResponseEntity.ok(ApiResponse.success("Role permissions updated successfully", updated));
    }
}
