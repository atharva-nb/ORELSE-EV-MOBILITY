package com.orelse.evmobility.modules.auth.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.Set;
import java.util.UUID;

public final class InvitationRequests {
    private InvitationRequests() {}

    public record CreateInvitation(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(max = 255) String fullName,
            @Size(max = 30) String phoneNumber,
            UUID organizationId,
            @NotEmpty Set<String> roles,
            Set<UUID> assignedSiteIds,
            Set<UUID> assignedFleetIds) {}

    /** The token travels in the request body only, never in a URL or query string. */
    public record InspectInvitation(@NotBlank @Size(max = 200) String token) {}

    public record AcceptInvitation(
            @NotBlank @Size(max = 200) String token,
            @NotBlank @Size(min = 10, max = 128, message = "Password must be 10 to 128 characters") String password) {}
}
