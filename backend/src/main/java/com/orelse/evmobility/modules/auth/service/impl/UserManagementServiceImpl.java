package com.orelse.evmobility.modules.auth.service.impl;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.auth.dto.request.AssignUserAccessRequest;
import com.orelse.evmobility.modules.auth.dto.request.CreateUserRequest;
import com.orelse.evmobility.modules.auth.dto.request.UpdateUserRequest;
import com.orelse.evmobility.modules.auth.dto.request.UpdateUserStatusRequest;
import com.orelse.evmobility.modules.auth.dto.response.UserResponse;
import com.orelse.evmobility.modules.auth.entity.*;
import com.orelse.evmobility.modules.auth.mapper.UserMapper;
import com.orelse.evmobility.modules.auth.repository.*;
import com.orelse.evmobility.modules.auth.service.UserManagementService;
import com.orelse.evmobility.modules.auth.service.RefreshTokenService;
import com.orelse.evmobility.modules.auth.service.RoleGrantPolicy;
import com.orelse.evmobility.modules.fleets.entity.Fleet;
import com.orelse.evmobility.modules.fleets.repository.FleetRepository;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserManagementServiceImpl implements UserManagementService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final OrganizationRepository organizationRepository;
    private final SiteRepository siteRepository;
    private final FleetRepository fleetRepository;
    private final UserSiteAccessRepository userSiteAccessRepository;
    private final UserFleetAccessRepository userFleetAccessRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;
    private final AccessControlService accessControlService;
    private final AuditLogService auditLogService;
    private final RoleGrantPolicy roleGrantPolicy;
    private final RefreshTokenService refreshTokenService;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<UserResponse> searchUsers(UUID organizationId, Boolean enabled, String roleName, String query, Pageable pageable) {
        UUID effectiveOrgId = accessControlService.resolveOrganizationScope(organizationId);
        String cleanRole = (roleName != null && !roleName.trim().isEmpty())
                ? UserPrincipal.normalizeRoleName(roleName)
                : null;
        String cleanQuery = (query != null && !query.trim().isEmpty())
                ? "%" + query.trim().toLowerCase() + "%"
                : null;

        Page<User> page = userRepository.filterUsers(effectiveOrgId, enabled, cleanRole, cleanQuery, pageable);
        return PageResponse.from(page.map(userMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserById(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
        accessControlService.assertOrganizationAccess(
                user.getOrganization() != null ? user.getOrganization().getId() : null,
                "USER",
                user.getEmail()
        );
        return userMapper.toResponse(user);
    }

    @Override
    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        UserPrincipal actor = accessControlService.getCurrentPrincipal();
        assertMaySetPasswordFor(actor, null);
        return userMapper.toResponse(doCreate(actor, request, false));
    }

    @Override
    @Transactional
    public User createInvitedUser(CreateUserRequest request) {
        return doCreate(accessControlService.getCurrentPrincipal(), request, true);
    }

    /**
     * Only SUPER_ADMIN may choose a password for another account (break-glass).
     * Every other administrator onboards people by invitation, so the invitee alone knows the password.
     */
    private void assertMaySetPasswordFor(UserPrincipal actor, UUID targetUserId) {
        if (actor.isSuperAdmin() || (targetUserId != null && targetUserId.equals(actor.getId()))) {
            return;
        }
        throw new AccessDeniedException("Only SUPER_ADMIN can set a password for another user. Send an invitation instead.");
    }

    private static void assertNotPendingActivation(User target, boolean enabling) {
        if (enabling && STATUS_INVITED.equalsIgnoreCase(target.getStatus())) {
            throw new BadRequestException("This account has not been activated yet. Send a new invitation instead of enabling it.");
        }
    }

    public static final String STATUS_INVITED = "INVITED";

    private User doCreate(UserPrincipal actor, CreateUserRequest request, boolean invited) {
        String cleanEmail = request.getEmail().toLowerCase().trim();
        if (userRepository.existsByEmail(cleanEmail)) {
            throw new ConflictException("User with email already exists: " + cleanEmail);
        }

        UUID targetOrgId = accessControlService.resolveOrganizationScope(request.getOrganizationId());
        Organization organization = resolveOrganization(targetOrgId);

        Set<Role> resolvedRoles = resolveAndValidateRoles(actor, request.getRoles());
        Role primaryRole = resolvedRoles.iterator().next();
        boolean isEnabled = !invited && (request.getEnabled() == null || request.getEnabled());
        String initialStatus = invited ? STATUS_INVITED : (isEnabled ? "ACTIVE" : "INACTIVE");

        User user = User.builder()
                .email(cleanEmail)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName().trim())
                .phoneNumber(request.getPhoneNumber() != null ? request.getPhoneNumber().trim() : null)
                .organization(organization)
                .role(primaryRole)
                .roles(resolvedRoles)
                .userType(RoleGrantPolicy.userTypeFor(resolvedRoles))
                .enabled(isEnabled)
                .status(initialStatus)
                .build();

        User savedUser = userRepository.save(user);

        if (request.getAssignedSiteIds() != null && !request.getAssignedSiteIds().isEmpty()) {
            replaceSiteAccess(savedUser, request.getAssignedSiteIds(), actor);
        }
        if (request.getAssignedFleetIds() != null && !request.getAssignedFleetIds().isEmpty()) {
            replaceFleetAccess(savedUser, request.getAssignedFleetIds(), actor);
        }

        auditLogService.logCurrentActor(
                "USER_CREATED",
                "USER",
                savedUser.getId().toString(),
                "SUCCESS",
                String.format("%s user %s with roles [%s] in org %s",
                        invited ? "Created (pending invitation)" : "Created",
                        savedUser.getEmail(),
                        resolvedRoles.stream().map(Role::getName).collect(Collectors.joining(",")),
                        organization != null ? organization.getOrgCode() : "NONE")
        );

        return savedUser;
    }

    @Override
    @Transactional
    public UserResponse updateUser(UUID id, UpdateUserRequest request) {
        UserPrincipal actor = accessControlService.getCurrentPrincipal();
        User target = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));

        assertCanManageTargetUser(actor, target);

        boolean changesAccess = request.getOrganizationId() != null
                || (request.getRoles() != null && !request.getRoles().isEmpty())
                || request.getEnabled() != null
                || (request.getStatus() != null && !request.getStatus().isBlank())
                || request.getAssignedSiteIds() != null
                || request.getAssignedFleetIds() != null;
        if (changesAccess) {
            roleGrantPolicy.assertNotSelf(actor, target.getId(), "roles, organization, access or account status");
        }
        String rolesBefore = roleNames(target);
        boolean wasEnabled = target.isAccountEnabled();

        if (request.getOrganizationId() != null) {
            UUID targetOrgId = accessControlService.resolveOrganizationScope(request.getOrganizationId());
            target.setOrganization(resolveOrganization(targetOrgId));
        }

        if (request.getFullName() != null && !request.getFullName().isBlank()) {
            target.setFullName(request.getFullName().trim());
        }
        if (request.getPhoneNumber() != null) {
            target.setPhoneNumber(request.getPhoneNumber().trim());
        }
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            assertMaySetPasswordFor(actor, target.getId());
            target.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        }
        if (request.getRoles() != null && !request.getRoles().isEmpty()) {
            Set<Role> resolvedRoles = resolveAndValidateRoles(actor, request.getRoles());
            target.setRoles(resolvedRoles);
            target.setRole(resolvedRoles.iterator().next());
            target.setUserType(RoleGrantPolicy.userTypeFor(resolvedRoles));
        }
        assertNotPendingActivation(target, Boolean.TRUE.equals(request.getEnabled())
                || "ACTIVE".equalsIgnoreCase(request.getStatus() == null ? "" : request.getStatus().trim()));
        if (request.getEnabled() != null) {
            target.setEnabled(request.getEnabled());
            target.setStatus(request.getEnabled() ? "ACTIVE" : "INACTIVE");
        } else if (request.getStatus() != null && !request.getStatus().isBlank()) {
            String normalizedStatus = request.getStatus().trim().toUpperCase();
            target.setStatus(normalizedStatus);
            target.setEnabled("ACTIVE".equals(normalizedStatus));
        }

        User updated = userRepository.save(target);

        if (request.getAssignedSiteIds() != null) {
            replaceSiteAccess(updated, request.getAssignedSiteIds(), actor);
        }
        if (request.getAssignedFleetIds() != null) {
            replaceFleetAccess(updated, request.getAssignedFleetIds(), actor);
        }

        auditLogService.logCurrentActor(
                "USER_UPDATED",
                "USER",
                updated.getId().toString(),
                "SUCCESS",
                "Updated user " + updated.getEmail()
                        + (request.getPassword() != null && !request.getPassword().isBlank() ? " (password reset)" : "")
        );
        auditAccessChanges(updated, rolesBefore, wasEnabled);

        return userMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public UserResponse updateUserStatus(UUID id, UpdateUserStatusRequest request) {
        UserPrincipal actor = accessControlService.getCurrentPrincipal();
        User target = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));

        assertCanManageTargetUser(actor, target);

        roleGrantPolicy.assertNotSelf(actor, target.getId(), "account status");

        boolean newEnabled = Boolean.TRUE.equals(request.getEnabled());
        assertNotPendingActivation(target, newEnabled);
        target.setEnabled(newEnabled);
        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            target.setStatus(request.getStatus().trim().toUpperCase());
        } else {
            target.setStatus(newEnabled ? "ACTIVE" : "INACTIVE");
        }

        User updated = userRepository.save(target);
        if (!updated.isAccountEnabled()) {
            refreshTokenService.revokeAll(updated.getId(), RefreshTokenService.REASON_ACCOUNT_DISABLED);
        }

        auditLogService.logCurrentActor(
                "USER_STATUS_CHANGED",
                "USER",
                updated.getId().toString(),
                "SUCCESS",
                "User " + updated.getEmail() + " set enabled=" + updated.isAccountEnabled() + " status=" + updated.getStatus()
        );

        return userMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public UserResponse assignUserAccess(UUID id, AssignUserAccessRequest request) {
        UserPrincipal actor = accessControlService.getCurrentPrincipal();
        User target = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));

        assertCanManageTargetUser(actor, target);
        roleGrantPolicy.assertNotSelf(actor, target.getId(), "roles, organization or access");
        String rolesBefore = roleNames(target);
        String orgBefore = target.getOrganization() != null ? target.getOrganization().getOrgCode() : "NONE";

        if (request.getOrganizationId() != null) {
            UUID targetOrgId = accessControlService.resolveOrganizationScope(request.getOrganizationId());
            target.setOrganization(resolveOrganization(targetOrgId));
        }

        if (request.getRoles() != null && !request.getRoles().isEmpty()) {
            Set<Role> resolvedRoles = resolveAndValidateRoles(actor, request.getRoles());
            target.setRoles(resolvedRoles);
            target.setRole(resolvedRoles.iterator().next());
            target.setUserType(RoleGrantPolicy.userTypeFor(resolvedRoles));
        }

        User saved = userRepository.save(target);

        if (request.getAssignedSiteIds() != null) {
            replaceSiteAccess(saved, request.getAssignedSiteIds(), actor);
        }
        if (request.getAssignedFleetIds() != null) {
            replaceFleetAccess(saved, request.getAssignedFleetIds(), actor);
        }

        auditLogService.logCurrentActor(
                "USER_ACCESS_ASSIGNED",
                "USER",
                saved.getId().toString(),
                "SUCCESS",
                String.format("Access for %s: roles [%s] -> [%s]; organization %s -> %s; sites %s; fleets %s",
                        saved.getEmail(), rolesBefore, roleNames(saved), orgBefore,
                        saved.getOrganization() != null ? saved.getOrganization().getOrgCode() : "NONE",
                        request.getAssignedSiteIds() != null ? request.getAssignedSiteIds() : "unchanged",
                        request.getAssignedFleetIds() != null ? request.getAssignedFleetIds() : "unchanged")
        );

        return userMapper.toResponse(saved);
    }

    private void assertCanManageTargetUser(UserPrincipal actor, User target) {
        if (actor.isSuperAdmin()) {
            return;
        }
        UUID targetOrgId = target.getOrganization() != null ? target.getOrganization().getId() : null;
        accessControlService.assertOrganizationAccess(targetOrgId, "USER", target.getEmail());

        boolean targetIsSuperAdmin = (target.getRole() != null && "SUPER_ADMIN".equalsIgnoreCase(UserPrincipal.normalizeRoleName(target.getRole().getName())))
                || (target.getRoles() != null && target.getRoles().stream()
                .anyMatch(r -> "SUPER_ADMIN".equalsIgnoreCase(UserPrincipal.normalizeRoleName(r.getName()))));
        if (targetIsSuperAdmin) {
            throw new AccessDeniedException("Only SUPER_ADMIN can manage SUPER_ADMIN accounts.");
        }
        // An administrator may only manage accounts whose roles they could grant themselves
        // (e.g. a CPO_ADMIN cannot deactivate or edit an ORGANIZATION_ADMIN).
        if (!actor.getId().equals(target.getId()) && target.getRoles() != null) {
            roleGrantPolicy.assertCanGrant(actor, target.getRoles());
        }
    }

    private static String roleNames(User user) {
        return user.getRoles() == null ? "" : user.getRoles().stream()
                .map(r -> UserPrincipal.normalizeRoleName(r.getName())).sorted().collect(Collectors.joining(","));
    }

    private void auditAccessChanges(User user, String rolesBefore, boolean wasEnabled) {
        String rolesAfter = roleNames(user);
        if (!rolesAfter.equals(rolesBefore)) {
            auditLogService.logCurrentActor("USER_ROLES_CHANGED", "USER", user.getId().toString(), "SUCCESS",
                    "Roles for " + user.getEmail() + ": [" + rolesBefore + "] -> [" + rolesAfter + "]");
        }
        if (wasEnabled != user.isAccountEnabled()) {
            if (!user.isAccountEnabled()) {
                refreshTokenService.revokeAll(user.getId(), RefreshTokenService.REASON_ACCOUNT_DISABLED);
            }
            auditLogService.logCurrentActor("USER_STATUS_CHANGED", "USER", user.getId().toString(), "SUCCESS",
                    "User " + user.getEmail() + " set enabled=" + user.isAccountEnabled() + " status=" + user.getStatus());
        }
    }

    private Organization resolveOrganization(UUID orgId) {
        if (orgId != null) {
            return organizationRepository.findById(orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Organization", "id", orgId));
        }
        return organizationRepository.findAllByOrderByNameAsc().stream().findFirst()
                .orElseThrow(() -> new BadRequestException("Organization ID is required because no default organization exists."));
    }

    private Set<Role> resolveAndValidateRoles(UserPrincipal actor, Set<String> rawRoles) {
        if (rawRoles == null || rawRoles.isEmpty()) {
            throw new BadRequestException("At least one role must be specified.");
        }
        Set<Role> resolved = new LinkedHashSet<>();
        for (String raw : rawRoles) {
            String normalized = UserPrincipal.normalizeRoleName(raw);
            if (!actor.isSuperAdmin() && "SUPER_ADMIN".equals(normalized)) {
                throw new AccessDeniedException("Only SUPER_ADMIN may assign the SUPER_ADMIN role.");
            }
            Role role = roleRepository.findByName(normalized)
                    .orElseThrow(() -> new ResourceNotFoundException("Role", "name", normalized));
            resolved.add(role);
        }
        roleGrantPolicy.assertCanGrant(actor, resolved);
        return resolved;
    }

    private void replaceSiteAccess(User user, Set<UUID> siteIds, UserPrincipal actor) {
        userSiteAccessRepository.deleteByUserId(user.getId());
        userSiteAccessRepository.flush();

        UUID targetOrgId = user.getOrganization() != null ? user.getOrganization().getId() : null;
        for (UUID siteId : siteIds) {
            Site site = siteRepository.findById(siteId)
                    .orElseThrow(() -> new ResourceNotFoundException("Site", "id", siteId));
            UUID siteOrgId = site.getOrganization() != null ? site.getOrganization().getId() : null;
            if (!actor.isSuperAdmin()) {
                accessControlService.assertOrganizationAccess(siteOrgId, "SITE", site.getSiteCode());
            } else if (targetOrgId != null && siteOrgId != null && !targetOrgId.equals(siteOrgId)) {
                throw new BadRequestException("Site " + site.getSiteCode() + " belongs to a different organization than the user.");
            }
            userSiteAccessRepository.save(UserSiteAccess.builder()
                    .user(user)
                    .site(site)
                    .assignedBy(actor.getId())
                    .build());
        }
    }

    private void replaceFleetAccess(User user, Set<UUID> fleetIds, UserPrincipal actor) {
        userFleetAccessRepository.deleteByUserId(user.getId());
        userFleetAccessRepository.flush();

        UUID targetOrgId = user.getOrganization() != null ? user.getOrganization().getId() : null;
        for (UUID fleetId : fleetIds) {
            Fleet fleet = fleetRepository.findById(fleetId)
                    .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", fleetId));
            UUID fleetOrgId = fleet.getOrganization() != null ? fleet.getOrganization().getId() : null;
            if (!actor.isSuperAdmin()) {
                accessControlService.assertOrganizationAccess(fleetOrgId, "FLEET", fleet.getFleetCode());
            } else if (targetOrgId != null && fleetOrgId != null && !targetOrgId.equals(fleetOrgId)) {
                throw new BadRequestException("Fleet " + fleet.getFleetCode() + " belongs to a different organization than the user.");
            }
            userFleetAccessRepository.save(UserFleetAccess.builder()
                    .user(user)
                    .fleet(fleet)
                    .assignedBy(actor.getId())
                    .build());
        }
    }
}
