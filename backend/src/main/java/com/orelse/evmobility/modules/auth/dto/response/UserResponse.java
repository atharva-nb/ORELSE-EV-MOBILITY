package com.orelse.evmobility.modules.auth.dto.response;

import com.orelse.evmobility.modules.auth.entity.enums.RoleType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserResponse {

    private UUID id;
    private String email;
    private String fullName;
    private String phoneNumber;
    private RoleType role;
    private List<String> roles;
    private List<String> permissions;
    private UUID organizationId;
    private String organizationCode;
    private String organizationName;
    private List<UUID> assignedSiteIds;
    private List<UUID> assignedFleetIds;
    private String status;
    private String userType;
    private boolean enabled;
    private Instant lastLoginAt;
    private Instant createdAt;
}
