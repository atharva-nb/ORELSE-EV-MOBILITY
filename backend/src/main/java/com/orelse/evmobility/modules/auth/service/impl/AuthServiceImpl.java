package com.orelse.evmobility.modules.auth.service.impl;

import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.auth.dto.request.LoginRequest;
import com.orelse.evmobility.modules.auth.dto.request.RefreshTokenRequest;
import com.orelse.evmobility.modules.auth.dto.request.RegisterRequest;
import com.orelse.evmobility.modules.auth.dto.response.AuthResponse;
import com.orelse.evmobility.modules.auth.dto.response.UserResponse;
import com.orelse.evmobility.modules.auth.entity.Organization;
import com.orelse.evmobility.modules.auth.entity.Role;
import com.orelse.evmobility.modules.auth.entity.User;
import com.orelse.evmobility.modules.auth.mapper.UserMapper;
import com.orelse.evmobility.modules.auth.repository.OrganizationRepository;
import com.orelse.evmobility.modules.auth.repository.RoleRepository;
import com.orelse.evmobility.modules.auth.repository.UserFleetAccessRepository;
import com.orelse.evmobility.modules.auth.repository.UserRepository;
import com.orelse.evmobility.modules.auth.repository.UserSiteAccessRepository;
import com.orelse.evmobility.modules.auth.service.AuthService;
import com.orelse.evmobility.modules.auth.service.RefreshTokenService;
import com.orelse.evmobility.modules.auth.service.RoleGrantPolicy;
import io.jsonwebtoken.Claims;
import java.util.List;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.JwtTokenProvider;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AccountStatusException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final OrganizationRepository organizationRepository;
    private final UserSiteAccessRepository userSiteAccessRepository;
    private final UserFleetAccessRepository userFleetAccessRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final UserMapper userMapper;
    private final AuditLogService auditLogService;
    private final AccessControlService accessControlService;
    private final RefreshTokenService refreshTokenService;
    private final RoleGrantPolicy roleGrantPolicy;
    private final com.orelse.evmobility.security.ratelimit.RateLimiter rateLimiter;
    private final com.orelse.evmobility.security.ratelimit.RateLimitProperties rateLimitProperties;

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        String cleanEmail = request.getEmail().toLowerCase().trim();
        log.info("Attempting login for email: {}", cleanEmail);

        // Per-account brute-force protection: after too many failures the password is not even checked.
        String failureKey = "login-fail:" + cleanEmail;
        var failureLimit = rateLimitProperties.getLoginFailuresPerAccount();
        long lockedFor = rateLimitProperties.isEnabled() ? rateLimiter.blockedFor(failureKey, failureLimit.getMax()) : 0;
        if (lockedFor > 0) {
            auditLogService.logEvent(null, cleanEmail, "UNKNOWN", null, "LOGIN_RATE_LIMITED", "AUTH", cleanEmail, "DENIED",
                    "Too many failed logins for this account; attempt refused without checking the password", null);
            throw new com.orelse.evmobility.exception.TooManyRequestsException(
                    "Too many failed sign-in attempts. Try again in " + lockedFor + " seconds.", lockedFor);
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(cleanEmail, request.getPassword())
            );
        } catch (AccountStatusException ex) {
            userRepository.findByEmail(cleanEmail).ifPresent(u -> auditLogService.logEvent(
                    u.getId(),
                    cleanEmail,
                    u.getRole() != null ? UserPrincipal.normalizeRoleName(u.getRole().getName()) : "UNKNOWN",
                    u.getOrganization() != null ? u.getOrganization().getId() : null,
                    "LOGIN_BLOCKED_DISABLED",
                    "AUTH",
                    u.getId().toString(),
                    "DENIED",
                    "Login rejected because user account is disabled or inactive",
                    null
            ));
            throw ex;
        } catch (BadCredentialsException ex) {
            if (rateLimitProperties.isEnabled()) {
                rateLimiter.hit(failureKey, failureLimit.getMax(), failureLimit.getWindowSeconds());
            }
            auditLogService.logEvent(
                    null,
                    cleanEmail,
                    "UNKNOWN",
                    null,
                    "LOGIN_FAILURE",
                    "AUTH",
                    cleanEmail,
                    "FAILURE",
                    "Invalid email or password presented during authentication",
                    null
            );
            throw ex;
        }

        rateLimiter.reset(failureKey);
        SecurityContextHolder.getContext().setAuthentication(authentication);
        UserPrincipal userPrincipal = (UserPrincipal) authentication.getPrincipal();

        String accessToken = tokenProvider.generateAccessToken(authentication);
        String refreshToken = refreshTokenService.issue(userPrincipal);

        User user = userRepository.findById(userPrincipal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userPrincipal.getId()));
        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        auditLogService.logEvent(
                user.getId(),
                user.getEmail(),
                String.join(",", userPrincipal.getRoleNames()),
                userPrincipal.getOrganizationId(),
                "LOGIN_SUCCESS",
                "AUTH",
                user.getId().toString(),
                "SUCCESS",
                "User authenticated successfully",
                null
        );

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .user(userMapper.toResponse(user))
                .build();
    }

    @Override
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String cleanEmail = request.getEmail().toLowerCase().trim();
        log.info("Registering new user with email: {}", cleanEmail);
        if (userRepository.existsByEmail(cleanEmail)) {
            throw new ConflictException("Email is already registered: " + cleanEmail);
        }

        UserPrincipal actor = accessControlService.getCurrentPrincipal();
        if (!actor.isSuperAdmin()) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Only SUPER_ADMIN can set a password for another user. Send an invitation instead.");
        }
        String roleName = UserPrincipal.normalizeRoleName(request.getRole().name());

        // Roles are created only by migrations; an unknown role is rejected rather than invented.
        Role role = roleRepository.findByName(roleName)
                .orElseThrow(() -> new BadRequestException("Unknown role: " + roleName));
        roleGrantPolicy.assertCanGrant(actor, List.of(role));

        UUID targetOrgId = accessControlService.resolveOrganizationScope(request.getOrganizationId());
        Organization organization = targetOrgId != null
                ? organizationRepository.findById(targetOrgId)
                        .orElseThrow(() -> new ResourceNotFoundException("Organization", "id", targetOrgId))
                : organizationRepository.findAllByOrderByNameAsc().stream().findFirst().orElse(null);

        Set<Role> roles = new LinkedHashSet<>();
        roles.add(role);

        User user = User.builder()
                .email(cleanEmail)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName().trim())
                .phoneNumber(request.getPhoneNumber())
                .role(role)
                .roles(roles)
                .organization(organization)
                .userType(RoleGrantPolicy.userTypeFor(roles))
                .status("ACTIVE")
                .enabled(true)
                .build();

        User savedUser = userRepository.save(user);

        auditLogService.logCurrentActor(
                "USER_CREATED",
                "USER",
                savedUser.getId().toString(),
                "SUCCESS",
                "Registered user " + savedUser.getEmail() + " with role " + roleName
        );

        return userMapper.toResponse(savedUser);
    }

    @Override
    @Transactional
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        String token = request.getRefreshToken();
        Claims claims = tokenProvider.parseClaims(token)
                .filter(tokenProvider::isRefreshToken)
                .orElseThrow(() -> new BadRequestException("Invalid or expired refresh token"));

        String userId = claims.getSubject();
        User user = userRepository.findById(UUID.fromString(userId))
                .orElseThrow(() -> new BadRequestException("Invalid or expired refresh token"));

        if (!user.isAccountEnabled()) {
            throw new DisabledException("User account is disabled or inactive.");
        }

        if (refreshTokenService.check(claims) == RefreshTokenService.Check.REVOKED_OR_UNKNOWN) {
            auditLogService.logEvent(user.getId(), user.getEmail(), "UNKNOWN", null, "TOKEN_REFRESH_REJECTED", "AUTH",
                    user.getId().toString(), "DENIED", "Revoked or unknown refresh token presented", null);
            throw new BadRequestException("Invalid or expired refresh token");
        }

        Set<UUID> siteIds = userSiteAccessRepository.findSiteIdsByUserId(user.getId());
        Set<UUID> fleetIds = userFleetAccessRepository.findFleetIdsByUserId(user.getId());
        UserPrincipal principal = UserPrincipal.create(user, siteIds, fleetIds);

        Authentication authentication = new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities()
        );

        String newAccessToken = tokenProvider.generateAccessToken(authentication);
        String newRefreshToken = refreshTokenService.issue(principal);
        refreshTokenService.markRotated(claims, newRefreshToken);

        auditLogService.logEvent(
                user.getId(),
                user.getEmail(),
                String.join(",", principal.getRoleNames()),
                principal.getOrganizationId(),
                "TOKEN_REFRESH",
                "AUTH",
                user.getId().toString(),
                "SUCCESS",
                "JWT access token refreshed",
                null
        );

        return AuthResponse.builder()
                .accessToken(newAccessToken)
                .refreshToken(newRefreshToken)
                .tokenType("Bearer")
                .user(userMapper.toResponse(user))
                .build();
    }

    @Override
    @Transactional
    public void logout(UserPrincipal currentUser, String refreshToken) {
        if (currentUser != null) {
            refreshTokenService.revoke(refreshToken, currentUser.getId(), RefreshTokenService.REASON_LOGOUT);
            auditLogService.logEvent(
                    currentUser.getId(),
                    currentUser.getEmail(),
                    String.join(",", currentUser.getRoleNames()),
                    currentUser.getOrganizationId(),
                    "LOGOUT",
                    "AUTH",
                    currentUser.getId().toString(),
                    "SUCCESS",
                    "User signed out",
                    null
            );
        }
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentUserProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
        return userMapper.toResponse(user);
    }
}
