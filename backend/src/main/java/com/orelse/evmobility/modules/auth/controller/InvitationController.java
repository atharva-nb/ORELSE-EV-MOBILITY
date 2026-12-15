package com.orelse.evmobility.modules.auth.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.auth.dto.request.InvitationRequests.AcceptInvitation;
import com.orelse.evmobility.modules.auth.dto.request.InvitationRequests.CreateInvitation;
import com.orelse.evmobility.modules.auth.dto.request.InvitationRequests.InspectInvitation;
import com.orelse.evmobility.modules.auth.dto.response.InvitationResponse;
import com.orelse.evmobility.modules.auth.service.InvitationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
@Tag(name = "User Invitations", description = "Invitation-based account activation")
public class InvitationController {

    private final InvitationService invitationService;

    @PostMapping("/api/v1/users/invitations")
    @PreAuthorize("hasAuthority('USER_CREATE')")
    @Operation(summary = "Invite a user. The activation token is returned once in this response and never again.")
    public ResponseEntity<ApiResponse<InvitationResponse>> invite(@Valid @RequestBody CreateInvitation request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(invitationService.invite(request)));
    }

    @GetMapping("/api/v1/users/invitations")
    @PreAuthorize("hasAuthority('USER_VIEW')")
    public ResponseEntity<ApiResponse<PageResponse<InvitationResponse>>> list(
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(invitationService.list(organizationId, status,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)))));
    }

    @PostMapping("/api/v1/users/invitations/{id}/revoke")
    @PreAuthorize("hasAuthority('USER_CREATE')")
    public ResponseEntity<ApiResponse<InvitationResponse>> revoke(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(invitationService.revoke(id)));
    }

    @PostMapping("/api/v1/users/invitations/{id}/resend")
    @PreAuthorize("hasAuthority('USER_CREATE')")
    @Operation(summary = "Revoke the pending invitation and issue a new token (returned once).")
    public ResponseEntity<ApiResponse<InvitationResponse>> resend(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(invitationService.resend(id)));
    }

    /** Public: the token is the credential. It is sent in the body, never in the URL. */
    @PostMapping("/api/v1/auth/invitations/inspect")
    public ResponseEntity<ApiResponse<InvitationResponse>> inspect(@Valid @RequestBody InspectInvitation request) {
        return ResponseEntity.ok(ApiResponse.success(invitationService.inspect(request.token())));
    }

    @PostMapping("/api/v1/auth/invitations/accept")
    public ResponseEntity<ApiResponse<Void>> accept(@Valid @RequestBody AcceptInvitation request) {
        invitationService.accept(request);
        return ResponseEntity.ok(ApiResponse.message("Your account is active. You can now sign in."));
    }
}
