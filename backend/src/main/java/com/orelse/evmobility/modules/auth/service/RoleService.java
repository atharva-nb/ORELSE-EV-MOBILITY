package com.orelse.evmobility.modules.auth.service;

import com.orelse.evmobility.modules.auth.dto.request.UpdateRolePermissionsRequest;
import com.orelse.evmobility.modules.auth.dto.response.PermissionResponse;
import com.orelse.evmobility.modules.auth.dto.response.RoleResponse;

import java.util.List;
import java.util.UUID;

public interface RoleService {

    List<RoleResponse> getAllRoles();

    List<PermissionResponse> getAllPermissions();

    RoleResponse updateRolePermissions(UUID roleId, UpdateRolePermissionsRequest request);
}
