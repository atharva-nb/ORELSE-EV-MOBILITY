package com.orelse.evmobility.modules.auth.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.modules.auth.dto.request.LoginRequest;
import com.orelse.evmobility.modules.auth.dto.request.RefreshTokenRequest;
import com.orelse.evmobility.modules.auth.dto.request.RegisterRequest;
import com.orelse.evmobility.modules.auth.dto.response.AuthResponse;
import com.orelse.evmobility.modules.auth.dto.response.UserResponse;
import com.orelse.evmobility.modules.auth.service.AuthService;
import com.orelse.evmobility.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Endpoints for user authentication, registration, token refresh, logout, and profile retrieval")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    @Operation(summary = "Authenticate user and issue JWT access and refresh tokens")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success("Authentication successful", response));
    }

    @PostMapping("/register")
    @PreAuthorize("hasAuthority('USER_CREATE')")
    @Operation(summary = "Register a new user (Requires USER_CREATE permission)")
    public ResponseEntity<ApiResponse<UserResponse>> register(@Valid @RequestBody RegisterRequest request) {
        UserResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("User registered successfully", response));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Generate new access token using a valid refresh token")
    public ResponseEntity<ApiResponse<AuthResponse>> refreshToken(@Valid @RequestBody RefreshTokenRequest request) {
        AuthResponse response = authService.refreshToken(request);
        return ResponseEntity.ok(ApiResponse.success("Token refreshed successfully", response));
    }

    @PostMapping("/logout")
    @Operation(summary = "Sign out: revokes the supplied refresh token and records the event in the audit log")
    public ResponseEntity<ApiResponse<Void>> logout(@AuthenticationPrincipal UserPrincipal currentUser,
                                                    @RequestBody(required = false) RefreshTokenRequest request) {
        authService.logout(currentUser, request != null ? request.getRefreshToken() : null);
        return ResponseEntity.ok(ApiResponse.message("Signed out successfully"));
    }

    @GetMapping({"/me", "/profile"})
    @Operation(summary = "Get currently authenticated user's profile, roles, permissions, and scope")
    public ResponseEntity<ApiResponse<UserResponse>> getProfile(@AuthenticationPrincipal UserPrincipal currentUser) {
        UserResponse response = authService.getCurrentUserProfile(currentUser.getId());
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
