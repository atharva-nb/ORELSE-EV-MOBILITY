package com.orelse.evmobility.modules.auth.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateUserRequest {

    @NotBlank(message = "Email is required")
    @Email(message = "Must be a valid email address")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 8, message = "Password must have at least 8 characters")
    private String password;

    @NotBlank(message = "Full name is required")
    private String fullName;

    private String phoneNumber;

    private UUID organizationId;

    @NotEmpty(message = "At least one role is required")
    @Builder.Default
    private Set<String> roles = new LinkedHashSet<>();

    @Builder.Default
    private Set<UUID> assignedSiteIds = new LinkedHashSet<>();

    @Builder.Default
    private Set<UUID> assignedFleetIds = new LinkedHashSet<>();

    @Builder.Default
    private Boolean enabled = true;
}
