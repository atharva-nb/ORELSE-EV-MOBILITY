package com.orelse.evmobility.modules.discom.service;

import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.UUID;

/**
 * Resource scope for DISCOM-module records that belong to a tenant and a DISCOM region
 * (electricity connections, meters through their connection, DISCOM requests).
 *
 * <ul>
 *   <li>SUPER_ADMIN: everything.</li>
 *   <li>DISCOM_OFFICER: records whose region is in the officer's assigned regions (with descendants).
 *       Officer scope takes precedence over any organization the account may have.</li>
 *   <li>SITE_MANAGER / EV_OPERATOR (site-scoped): records attached to an assigned site.</li>
 *   <li>Other staff with an organization: records of their organization.</li>
 *   <li>Anyone else (HOST, DRIVER, no organization): nothing.</li>
 * </ul>
 * Out-of-scope single records are reported as not found (V3 §9.3: do not leak existence).
 */
@Service
@RequiredArgsConstructor
public class DiscomScope {

    public enum Mode { ALL, REGIONS, SITES, ORGANIZATION, NONE }

    public record Scope(Mode mode, UUID organizationId, Set<UUID> ids) { }

    private final AccessControlService accessControlService;
    private final DbDiscomRegionScopeProvider regionScopeProvider;

    public UserPrincipal principal() {
        return accessControlService.getCurrentPrincipal();
    }

    public Scope current() {
        UserPrincipal p = principal();
        if (p.isSuperAdmin()) {
            return new Scope(Mode.ALL, null, Set.of());
        }
        if (p.isDiscomOfficer()) {
            return new Scope(Mode.REGIONS, null, regionScopeProvider.assignedRegionIds(p.getId()));
        }
        if (p.isDriverOnly() || p.isHost() && p.getRoleNames().size() == 1 || p.getOrganizationId() == null) {
            return new Scope(Mode.NONE, null, Set.of());
        }
        if (accessControlService.isSiteScoped(p)) {
            return new Scope(Mode.SITES, p.getOrganizationId(), p.getAssignedSiteIds());
        }
        return new Scope(Mode.ORGANIZATION, p.getOrganizationId(), Set.of());
    }

    public boolean allows(Scope scope, UUID organizationId, UUID siteId, UUID regionId) {
        return switch (scope.mode()) {
            case ALL -> true;
            case REGIONS -> regionId != null && scope.ids().contains(regionId);
            case SITES -> siteId != null && scope.ids().contains(siteId) && scope.organizationId().equals(organizationId);
            case ORGANIZATION -> scope.organizationId().equals(organizationId);
            case NONE -> false;
        };
    }

    public void require(UUID organizationId, UUID siteId, UUID regionId, String resource, Object id) {
        if (!allows(current(), organizationId, siteId, regionId)) {
            throw new ResourceNotFoundException(resource, "id", id);
        }
    }

    /** Tenant-side write scope: SUPER_ADMIN, or staff of the owning organization (site-scoped staff: assigned site only). */
    public void requireTenantWrite(UUID organizationId, UUID siteId) {
        Scope scope = current();
        if (scope.mode() == Mode.REGIONS || scope.mode() == Mode.NONE || !allows(scope, organizationId, siteId, null)) {
            throw new AccessDeniedException("This action is limited to your own organization's records.");
        }
    }

    public <T> Specification<T> filter(Scope scope) {
        return (root, query, cb) -> {
            Path<UUID> org = root.get("organizationId");
            return switch (scope.mode()) {
                case ALL -> cb.conjunction();
                case NONE -> cb.disjunction();
                case ORGANIZATION -> cb.equal(org, scope.organizationId());
                case SITES -> scope.ids().isEmpty() ? cb.disjunction()
                        : cb.and(cb.equal(org, scope.organizationId()), root.get("siteId").in(scope.ids()));
                case REGIONS -> scope.ids().isEmpty() ? cb.disjunction() : root.get("regionId").in(scope.ids());
            };
        };
    }

    public static Predicate[] none() {
        return new Predicate[0];
    }
}
