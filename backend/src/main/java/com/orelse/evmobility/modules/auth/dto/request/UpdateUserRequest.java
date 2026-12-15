package com.orelse.evmobility.modules.auth.dto.request;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateUserRequest {

    private String fullName;

    private String phoneNumber;

    @Size(min = 8, message = "Password must have at least 8 characters")
    private String password;

    private UUID organizationId;

    private Set<String> roles;

    private Set<UUID> assignedSiteIds;

    private Set<UUID> assignedFleetIds;

    private Boolean enabled;

    private String status;
}
