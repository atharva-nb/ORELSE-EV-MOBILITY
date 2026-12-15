package com.orelse.evmobility.modules.auth.service;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.auth.dto.request.AssignUserAccessRequest;
import com.orelse.evmobility.modules.auth.dto.request.CreateUserRequest;
import com.orelse.evmobility.modules.auth.dto.request.UpdateUserRequest;
import com.orelse.evmobility.modules.auth.dto.request.UpdateUserStatusRequest;
import com.orelse.evmobility.modules.auth.dto.response.UserResponse;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface UserManagementService {

    PageResponse<UserResponse> searchUsers(UUID organizationId, Boolean enabled, String roleName, String query, Pageable pageable);

    UserResponse getUserById(UUID id);

    UserResponse createUser(CreateUserRequest request);

    /** Creates a disabled account in status INVITED with an unusable password; used only by invitations. */
    com.orelse.evmobility.modules.auth.entity.User createInvitedUser(CreateUserRequest request);

    UserResponse updateUser(UUID id, UpdateUserRequest request);

    UserResponse updateUserStatus(UUID id, UpdateUserStatusRequest request);

    UserResponse assignUserAccess(UUID id, AssignUserAccessRequest request);
}
