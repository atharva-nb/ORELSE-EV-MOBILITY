package com.orelse.evmobility.modules.host.service;

import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.discom.repository.DiscomRequestRepository;
import com.orelse.evmobility.modules.discom.service.DiscomScope;
import com.orelse.evmobility.modules.host.entity.HostApplication;
import com.orelse.evmobility.modules.host.entity.HostProfile;
import com.orelse.evmobility.modules.host.entity.HostProperty;
import com.orelse.evmobility.modules.host.repository.HostApplicationRepository;
import com.orelse.evmobility.modules.host.repository.HostApprovalStepRepository;
import com.orelse.evmobility.modules.host.repository.HostProfileRepository;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.UUID;

/**
 * Resource-level access for Host records (V3 §9).
 * <ul>
 *   <li>HOST: only the profile whose user_id is the caller, and that profile's properties/applications.</li>
 *   <li>Staff with HOST_APPLICATION_VIEW: own organization; site-scoped staff only once the property has an assigned site.</li>
 *   <li>DISCOM_OFFICER: properties routed to an assigned region, or with an application linked to a request in that region
 *       (read-only, DISCOM-relevant fields only).</li>
 *   <li>SUPER_ADMIN: everything.</li>
 * </ul>
 * Invisible records answer 404; visible-but-forbidden actions answer 403.
 */
@Component
@RequiredArgsConstructor
public class HostAccess {

    public enum Viewer { SUPER, HOST, STAFF, DISCOM }

    private final DiscomScope discomScope;
    private final HostProfileRepository profileRepository;
    private final HostApplicationRepository applicationRepository;
    private final HostApprovalStepRepository stepRepository;
    private final DiscomRequestRepository discomRequestRepository;

    public UserPrincipal principal() {
        return discomScope.principal();
    }

    /** How the current user sees this property, or 404. */
    public Viewer viewerOf(HostProperty property) {
        Viewer v = viewerOrNull(property);
        if (v == null) {
            throw new ResourceNotFoundException("Host property", "id", property.getId());
        }
        return v;
    }

    public Viewer viewerOrNull(HostProperty property) {
        UserPrincipal p = principal();
        if (p.isSuperAdmin()) {
            return Viewer.SUPER;
        }
        if (p.isHost() && isOwner(property.getHostProfileId(), p)) {
            return Viewer.HOST;
        }
        if (!p.hasAuthority("HOST_APPLICATION_VIEW")) {
            return null;
        }
        DiscomScope.Scope scope = discomScope.current();
        switch (scope.mode()) {
            case REGIONS -> {
                if (property.getDiscomRegionId() != null && scope.ids().contains(property.getDiscomRegionId())) {
                    return Viewer.DISCOM;
                }
                boolean linked = applicationRepository.findByPropertyIdOrderByCreatedAtDesc(property.getId()).stream()
                        .flatMap(a -> stepRepository.findByApplicationId(a.getId()).stream())
                        .map(s -> s.getDiscomRequestId()).filter(Objects::nonNull)
                        .anyMatch(rid -> discomRequestRepository.findById(rid).map(r -> scope.ids().contains(r.getRegionId())).orElse(false));
                return linked ? Viewer.DISCOM : null;
            }
            case ORGANIZATION -> {
                return scope.organizationId().equals(property.getOrganizationId()) ? Viewer.STAFF : null;
            }
            case SITES -> {
                return scope.organizationId().equals(property.getOrganizationId()) && property.getSiteId() != null
                        && scope.ids().contains(property.getSiteId()) ? Viewer.STAFF : null;
            }
            default -> {
                return null;
            }
        }
    }

    public boolean isOwner(UUID hostProfileId, UserPrincipal p) {
        return profileRepository.findById(hostProfileId).map(hp -> hp.getUserId().equals(p.getId())).orElse(false);
    }

    /** The caller's own host profile (HOST role), or 404 when it does not exist yet. */
    public HostProfile ownProfile() {
        UserPrincipal p = principal();
        if (!p.isHost()) {
            throw new AccessDeniedException("Only Host accounts have a host profile.");
        }
        return profileRepository.findByUserId(p.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Create your host profile first."));
    }

    /** 403 unless the caller is the owning Host with the given permission. */
    public void requireHostOwner(HostProperty property, String permission) {
        UserPrincipal p = principal();
        if (!p.isHost() || !p.hasAuthority(permission) || !isOwner(property.getHostProfileId(), p)) {
            throw new AccessDeniedException("Only the property's host can perform this action.");
        }
    }

    /**
     * 403 unless the caller holds the permission and may act for the owning organization (SUPER_ADMIN, or staff of
     * that organization; site-scoped staff only for the property's own site). Never satisfied by HOST or DISCOM roles.
     */
    public void requireStaff(HostProperty property, String permission) {
        UserPrincipal p = principal();
        if (!p.isSuperAdmin() && !p.hasAuthority(permission)) {
            throw new AccessDeniedException("You are not allowed to perform this action.");
        }
        discomScope.requireTenantWrite(property.getOrganizationId(), property.getSiteId());
    }

    public boolean staffAllowed(HostProperty property, String permission) {
        try {
            requireStaff(property, permission);
            return true;
        } catch (AccessDeniedException e) {
            return false;
        }
    }

    public boolean hostAllowed(HostProperty property, String permission) {
        try {
            requireHostOwner(property, permission);
            return true;
        } catch (AccessDeniedException e) {
            return false;
        }
    }

    /** Separation of duties: the host user can never decide their own application, even with extra roles. */
    public void requireNotApplicant(HostApplication application) {
        UserPrincipal p = principal();
        if (isOwner(application.getHostProfileId(), p)) {
            throw new AccessDeniedException("You cannot review or decide your own host application.");
        }
    }
}
