package com.orelse.evmobility.modules.auth.service;

import com.orelse.evmobility.modules.auth.dto.request.LoginRequest;
import com.orelse.evmobility.modules.auth.dto.request.RefreshTokenRequest;
import com.orelse.evmobility.modules.auth.dto.request.RegisterRequest;
import com.orelse.evmobility.modules.auth.dto.response.AuthResponse;
import com.orelse.evmobility.modules.auth.dto.response.UserResponse;
import com.orelse.evmobility.security.UserPrincipal;

import java.util.UUID;

public interface AuthService {

    AuthResponse login(LoginRequest request);

    UserResponse register(RegisterRequest request);

    AuthResponse refreshToken(RefreshTokenRequest request);

    void logout(UserPrincipal currentUser, String refreshToken);

    UserResponse getCurrentUserProfile(UUID userId);
}
