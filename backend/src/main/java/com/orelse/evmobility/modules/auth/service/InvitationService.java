package com.orelse.evmobility.modules.auth.service;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.auth.dto.request.CreateUserRequest;
import com.orelse.evmobility.modules.auth.dto.request.InvitationRequests.AcceptInvitation;
import com.orelse.evmobility.modules.auth.dto.request.InvitationRequests.CreateInvitation;
import com.orelse.evmobility.modules.auth.dto.response.InvitationResponse;
import com.orelse.evmobility.modules.auth.entity.Organization;
import com.orelse.evmobility.modules.auth.entity.Role;
import com.orelse.evmobility.modules.auth.entity.User;
import com.orelse.evmobility.modules.auth.entity.UserInvitation;
import com.orelse.evmobility.modules.auth.repository.OrganizationRepository;
import com.orelse.evmobility.modules.auth.repository.UserInvitationRepository;
import com.orelse.evmobility.modules.auth.repository.UserRepository;
import com.orelse.evmobility.modules.auth.service.impl.UserManagementServiceImpl;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Invitation-based activation.
 * <ul>
 *   <li>The inviting administrator needs the same rights as for creating the user (organization scope,
 *       {@link RoleGrantPolicy}); this service delegates account creation to {@link UserManagementService}.</li>
 *   <li>Tokens are 256-bit random values. Only their SHA-256 hash is stored; the token is returned once, to the
 *       inviting administrator, and is never written to logs or audit records.</li>
 *   <li>A token is single-use and expires; acceptance takes a row lock so two concurrent uses cannot both succeed.</li>
 *   <li>The invitee chooses the password. Until then the account is disabled with an unusable password.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InvitationService {

    static final String INVALID_LINK = "This invitation link is invalid, has expired or has already been used.";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserInvitationRepository invitationRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final UserManagementService userManagementService;
    private final AccessControlService accessControlService;
    private final RoleGrantPolicy roleGrantPolicy;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;
    private final com.orelse.evmobility.security.ratelimit.RateLimiter rateLimiter;
    private final com.orelse.evmobility.security.ratelimit.RateLimitProperties rateLimitProperties;

    @Value("${app.invitations.ttl-hours:72}")
    private long ttlHours;

    // ---------------------------------------------------------------- administrator side

    @Transactional
    public InvitationResponse invite(CreateInvitation request) {
        enforceCreateLimit();
        CreateUserRequest create = CreateUserRequest.builder()
                .email(request.email())
                .password(randomToken()) // never revealed; replaced by the invitee's own password
                .fullName(request.fullName())
                .phoneNumber(request.phoneNumber())
                .organizationId(request.organizationId())
                .roles(new LinkedHashSet<>(request.roles()))
                .assignedSiteIds(request.assignedSiteIds() == null ? new LinkedHashSet<>() : new LinkedHashSet<>(request.assignedSiteIds()))
                .assignedFleetIds(request.assignedFleetIds() == null ? new LinkedHashSet<>() : new LinkedHashSet<>(request.assignedFleetIds()))
                .enabled(false)
                .build();
        // Performs every Phase 2/3 check: email uniqueness, organization scope, role grant policy, site/fleet scope.
        User user = userManagementService.createInvitedUser(create);
        return issue(user, "INVITATION_CREATED");
    }

    @Transactional(readOnly = true)
    public PageResponse<InvitationResponse> list(UUID organizationId, String status, Pageable pageable) {
        UUID scopedOrg = accessControlService.resolveOrganizationScope(organizationId);
        String cleanStatus = status == null || status.isBlank() ? null : status.trim().toUpperCase(Locale.ROOT);
        return PageResponse.from(invitationRepository.search(scopedOrg, cleanStatus, pageable).map(i -> toResponse(i, null)));
    }

    @Transactional
    public InvitationResponse revoke(UUID invitationId) {
        UserInvitation invitation = loadManaged(invitationId);
        if (!UserInvitation.PENDING.equals(invitation.getStatus())) {
            throw new ConflictException("Only a pending invitation can be revoked (current status: " + invitation.getStatus() + ").");
        }
        UserPrincipal actor = accessControlService.getCurrentPrincipal();
        invitation.setStatus(UserInvitation.REVOKED);
        invitation.setRevokedAt(Instant.now());
        invitation.setRevokedBy(actor.getId());
        invitationRepository.save(invitation);
        auditLogService.logCurrentActor("INVITATION_REVOKED", "USER_INVITATION", invitation.getId().toString(), "SUCCESS",
                "Invitation for " + invitation.getEmail() + " revoked");
        return toResponse(invitation, null);
    }

    /** Revokes any pending invitation for the same account and issues a new token. */
    @Transactional
    public InvitationResponse resend(UUID invitationId) {
        enforceCreateLimit();
        UserInvitation previous = loadManaged(invitationId);
        User user = userRepository.findById(previous.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", previous.getUserId()));
        if (!UserManagementServiceImpl.STATUS_INVITED.equalsIgnoreCase(user.getStatus())) {
            throw new ConflictException("This account is no longer awaiting activation.");
        }
        invitationRepository.findFirstByUserIdAndStatus(user.getId(), UserInvitation.PENDING).ifPresent(p -> {
            p.setStatus(UserInvitation.REVOKED);
            p.setRevokedAt(Instant.now());
            p.setRevokedBy(accessControlService.getCurrentPrincipal().getId());
            invitationRepository.saveAndFlush(p);
            auditLogService.logCurrentActor("INVITATION_REVOKED", "USER_INVITATION", p.getId().toString(), "SUCCESS",
                    "Invitation for " + p.getEmail() + " replaced by a new invitation");
        });
        return issue(user, "INVITATION_RESENT");
    }

    private void enforceCreateLimit() {
        if (!rateLimitProperties.isEnabled()) return;
        var limit = rateLimitProperties.getInvitationCreatePerUser();
        long retry = rateLimiter.hit("invite-create:" + accessControlService.getCurrentPrincipal().getId(), limit.getMax(), limit.getWindowSeconds());
        if (retry > 0) {
            auditLogService.logCurrentActor("INVITATION_RATE_LIMITED", "USER_INVITATION", null, "DENIED", "Invitation creation limit reached");
            throw new com.orelse.evmobility.exception.TooManyRequestsException("Too many invitations issued. Try again in " + retry + " seconds.", retry);
        }
    }

    // ---------------------------------------------------------------- invitee side (unauthenticated)

    @Transactional(noRollbackFor = BadRequestException.class)
    public InvitationResponse inspect(String token) {
        UserInvitation invitation = invitationRepository.findByTokenHash(hash(token))
                .orElseThrow(() -> new BadRequestException(INVALID_LINK));
        if (!invitation.isUsableAt(Instant.now())) {
            expireIfDue(invitation);
            throw new BadRequestException(INVALID_LINK);
        }
        return toResponse(invitation, null);
    }

    @Transactional(noRollbackFor = BadRequestException.class)
    public void accept(AcceptInvitation request) {
        String tokenHash = hash(request.token());
        Optional<UserInvitation> found = invitationRepository.lockByTokenHash(tokenHash);
        if (found.isEmpty()) {
            throw new BadRequestException(INVALID_LINK);
        }
        UserInvitation invitation = found.get();
        if (!invitation.isUsableAt(Instant.now())) {
            if (UserInvitation.ACCEPTED.equals(invitation.getStatus()) || UserInvitation.REVOKED.equals(invitation.getStatus())) {
                auditSystem(invitation, "INVITATION_REUSE_REJECTED", "DENIED",
                        "Attempt to use a " + invitation.getStatus().toLowerCase(Locale.ROOT) + " invitation");
            }
            expireIfDue(invitation);
            throw new BadRequestException(INVALID_LINK);
        }
        User user = userRepository.findById(invitation.getUserId()).orElseThrow(() -> new BadRequestException(INVALID_LINK));
        if (!UserManagementServiceImpl.STATUS_INVITED.equalsIgnoreCase(user.getStatus())) {
            // The administrator changed the account after inviting (e.g. deactivated it): the link no longer applies.
            invitation.setStatus(UserInvitation.REVOKED);
            invitation.setRevokedAt(Instant.now());
            invitationRepository.save(invitation);
            auditSystem(invitation, "INVITATION_REUSE_REJECTED", "DENIED", "Account is no longer awaiting activation");
            throw new BadRequestException(INVALID_LINK);
        }
        validatePassword(request.password(), user.getEmail());

        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setEnabled(true);
        user.setStatus("ACTIVE");
        userRepository.save(user);

        invitation.setStatus(UserInvitation.ACCEPTED);
        invitation.setAcceptedAt(Instant.now());
        invitationRepository.save(invitation);

        auditLogService.logEvent(user.getId(), user.getEmail(), invitation.getRoleNames(), invitation.getOrganizationId(),
                "INVITATION_ACCEPTED", "USER_INVITATION", invitation.getId().toString(), "SUCCESS",
                "Account activated by the invitee", null);
    }

    // ---------------------------------------------------------------- expiry

    @Scheduled(fixedDelayString = "${app.invitations.expiry-sweep-ms:900000}", initialDelayString = "${app.invitations.expiry-sweep-initial-ms:60000}")
    @Transactional
    public void expireOverdue() {
        for (UserInvitation invitation : invitationRepository.findByStatusAndExpiresAtBefore(UserInvitation.PENDING, Instant.now())) {
            expireIfDue(invitation);
        }
    }

    private void expireIfDue(UserInvitation invitation) {
        if (UserInvitation.PENDING.equals(invitation.getStatus()) && !invitation.getExpiresAt().isAfter(Instant.now())) {
            invitation.setStatus(UserInvitation.EXPIRED);
            invitationRepository.save(invitation);
            auditSystem(invitation, "INVITATION_EXPIRED", "SUCCESS", "Invitation for " + invitation.getEmail() + " expired");
        }
    }

    // ---------------------------------------------------------------- helpers

    private InvitationResponse issue(User user, String auditAction) {
        if (ttlHours < 1 || ttlHours > 336) {
            throw new IllegalStateException("app.invitations.ttl-hours must be between 1 and 336");
        }
        String token = randomToken();
        UserInvitation invitation = invitationRepository.save(UserInvitation.builder()
                .userId(user.getId())
                .email(user.getEmail())
                .organizationId(user.getOrganization() != null ? user.getOrganization().getId() : null)
                .roleNames(roleNames(user))
                .tokenHash(hash(token))
                .status(UserInvitation.PENDING)
                .expiresAt(Instant.now().plus(Duration.ofHours(ttlHours)))
                .invitedBy(accessControlService.getCurrentPrincipal().getId())
                .build());
        auditLogService.logCurrentActor(auditAction, "USER_INVITATION", invitation.getId().toString(), "SUCCESS",
                "Invited " + user.getEmail() + " as [" + invitation.getRoleNames() + "], expires " + invitation.getExpiresAt());
        return toResponse(invitation, token);
    }

    /** Same authority as managing the invited account: organization scope plus the role grant policy. */
    private UserInvitation loadManaged(UUID invitationId) {
        UserInvitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation", "id", invitationId));
        UserPrincipal actor = accessControlService.getCurrentPrincipal();
        if (!actor.isSuperAdmin()) {
            accessControlService.assertOrganizationAccess(invitation.getOrganizationId(), "USER_INVITATION", invitation.getId().toString());
            User user = userRepository.findById(invitation.getUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("Invitation", "id", invitationId));
            roleGrantPolicy.assertCanGrant(actor, user.getRoles());
        }
        return invitation;
    }

    private void auditSystem(UserInvitation invitation, String action, String outcome, String details) {
        auditLogService.logEvent(null, "SYSTEM", "SYSTEM", invitation.getOrganizationId(), action, "USER_INVITATION",
                invitation.getId().toString(), outcome, details, null);
    }

    /** Shared password policy (also used by driver self-registration). */
    public static void checkPassword(String password, String email) {
        validatePassword(password, email);
    }

    static void validatePassword(String password, String email) {
        if (password == null || password.length() < 10 || password.length() > 128) {
            throw new BadRequestException("Password must be 10 to 128 characters.");
        }
        boolean letter = password.chars().anyMatch(Character::isLetter);
        boolean digit = password.chars().anyMatch(Character::isDigit);
        if (!letter || !digit) {
            throw new BadRequestException("Password must contain at least one letter and one digit.");
        }
        String local = email == null ? "" : email.split("@")[0].toLowerCase(Locale.ROOT);
        if (local.length() >= 4 && password.toLowerCase(Locale.ROOT).contains(local)) {
            throw new BadRequestException("Password must not contain your email name.");
        }
    }

    private InvitationResponse toResponse(UserInvitation i, String token) {
        String fullName = userRepository.findById(i.getUserId()).map(User::getFullName).orElse(null);
        String orgName = i.getOrganizationId() == null ? null
                : organizationRepository.findById(i.getOrganizationId()).map(Organization::getName).orElse(null);
        String status = i.getStatus();
        if (UserInvitation.PENDING.equals(status) && !i.getExpiresAt().isAfter(Instant.now())) {
            status = UserInvitation.EXPIRED; // shown as expired even before the sweep runs
        }
        return new InvitationResponse(i.getId(), i.getUserId(), i.getEmail(), fullName, i.getOrganizationId(), orgName,
                i.getRoleNames(), status, i.getExpiresAt(), i.getCreatedAt(), i.getAcceptedAt(), i.getRevokedAt(),
                i.getInvitedBy(), token);
    }

    private static String roleNames(User user) {
        return user.getRoles() == null ? "" : user.getRoles().stream()
                .map(Role::getName).map(UserPrincipal::normalizeRoleName).sorted().collect(Collectors.joining(","));
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.trim().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
