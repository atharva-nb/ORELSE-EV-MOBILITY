package com.orelse.evmobility.security;

import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.fleets.entity.Fleet;
import com.orelse.evmobility.modules.fleets.entity.FleetVehicle;
import com.orelse.evmobility.modules.fleets.repository.FleetVehicleRepository;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.vehicles.entity.Vehicle;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccessControlService {

    private final FleetVehicleRepository fleetVehicleRepository;
    private final DiscomRegionScopeProvider discomRegionScopeProvider;

    public UserPrincipal getCurrentPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof UserPrincipal principal) {
            return principal;
        }
        throw new AccessDeniedException("Authenticated security principal is required.");
    }

    public boolean isAuthenticatedUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof UserPrincipal;
    }

    public UUID resolveOrganizationScope(UUID requestedOrgId) {
        UserPrincipal principal = getCurrentPrincipal();
        if (principal.isSuperAdmin()) {
            return requestedOrgId;
        }
        UUID userOrgId = principal.getOrganizationId();
        if (userOrgId == null) {
            throw new AccessDeniedException("Your account is not associated with an organization.");
        }
        if (requestedOrgId != null && !requestedOrgId.equals(userOrgId)) {
            throw new AccessDeniedException("Cross-organization access is denied.");
        }
        return userOrgId;
    }

    public void assertOrganizationAccess(UUID targetOrgId, String resourceType, String resourceId) {
        UserPrincipal principal = getCurrentPrincipal();
        if (principal.isSuperAdmin()) {
            return;
        }
        UUID userOrgId = principal.getOrganizationId();
        if (userOrgId == null || targetOrgId == null || !userOrgId.equals(targetOrgId)) {
            throw new AccessDeniedException("Access denied to " + resourceType + " outside your organization.");
        }
    }

    /**
     * Whether site-level data must be limited to the principal's assigned sites.
     * <ul>
     *   <li>SUPER_ADMIN, ORGANIZATION_ADMIN, CPO_ADMIN, AUDITOR, FINANCE_VIEWER: organization-wide.</li>
     *   <li>SITE_MANAGER and EV_OPERATOR: only assigned sites. An operator with no assignment sees
     *       no sites (previously it fell back to the whole organization).</li>
     *   <li>FLEET_MANAGER: restricted by fleet instead (see {@link #isFleetScoped}).</li>
     *   <li>DRIVER-only accounts: restricted to their own records by driver filters.</li>
     *   <li>Anything else (HOST, DISCOM_OFFICER, no role): fails closed to assigned sites.</li>
     * </ul>
     */
    public boolean isSiteScoped(UserPrincipal principal) {
        if (principal.hasOrganizationWideOperationalScope()) {
            return false;
        }
        if (principal.isSiteManager() || principal.isEvOperator()) {
            return true;
        }
        if (principal.isFleetManager() || principal.isDriverOnly()) {
            return false;
        }
        return true;
    }

    public boolean isFleetScoped(UserPrincipal principal) {
        if (principal.hasOrganizationWideOperationalScope()) {
            return false;
        }
        return principal.isFleetManager();
    }

    /**
     * Ownership check for self-owned resources (host properties, driver vehicles, etc.).
     * Platform administrators may access any record; everyone else only their own.
     */
    public void assertOwnedByCurrentUser(UUID ownerUserId, String resourceType, String resourceId) {
        UserPrincipal principal = getCurrentPrincipal();
        if (principal.isSuperAdmin()) {
            return;
        }
        if (ownerUserId == null || !ownerUserId.equals(principal.getId())) {
            throw new AccessDeniedException("Access denied to " + resourceType + " owned by another user.");
        }
    }

    /**
     * DISCOM region check. SUPER_ADMIN passes; a DISCOM_OFFICER passes only for regions assigned
     * to them (resolved by {@link DiscomRegionScopeProvider}); everyone else is denied.
     */
    public void assertDiscomRegionAccess(UUID regionId, String resourceType, String resourceId) {
        UserPrincipal principal = getCurrentPrincipal();
        if (principal.isSuperAdmin()) {
            return;
        }
        if (!principal.isDiscomOfficer() || regionId == null
                || !discomRegionScopeProvider.assignedRegionIds(principal.getId()).contains(regionId)) {
            throw new AccessDeniedException("Access denied to " + resourceType + " outside your assigned DISCOM regions.");
        }
    }

    public Set<UUID> resolveAllowedSiteFilter(UUID requestedSiteId) {
        UserPrincipal principal = getCurrentPrincipal();
        if (requestedSiteId != null) {
            if (isSiteScoped(principal) && !principal.getAssignedSiteIds().contains(requestedSiteId)) {
                throw new AccessDeniedException("Access denied to unassigned site: " + requestedSiteId);
            }
            return Set.of(requestedSiteId);
        }
        if (isSiteScoped(principal)) {
            return principal.getAssignedSiteIds();
        }
        return null;
    }

    public void assertSiteAccess(Site site) {
        UserPrincipal principal = getCurrentPrincipal();
        if (principal.isSuperAdmin()) {
            return;
        }
        UUID siteOrgId = site.getOrganization() != null ? site.getOrganization().getId() : null;
        assertOrganizationAccess(siteOrgId, "SITE", site.getSiteCode());

        if (isSiteScoped(principal) && !principal.getAssignedSiteIds().contains(site.getId())) {
            throw new AccessDeniedException("Access denied to unassigned site: " + site.getSiteCode());
        }
    }

    public void assertChargerAccess(Charger charger) {
        UserPrincipal principal = getCurrentPrincipal();
        if (principal.isSuperAdmin()) {
            return;
        }
        Site site = charger.getStation() != null ? charger.getStation().getSite() : null;
        if (site == null) {
            throw new AccessDeniedException("Charger is not mapped to an authorized site.");
        }
        assertSiteAccess(site);
    }

    public Set<UUID> resolveAllowedFleetFilter(UUID requestedFleetId) {
        UserPrincipal principal = getCurrentPrincipal();
        if (requestedFleetId != null) {
            if (isFleetScoped(principal) && !principal.getAssignedFleetIds().contains(requestedFleetId)) {
                throw new AccessDeniedException("Access denied to unassigned fleet: " + requestedFleetId);
            }
            return Set.of(requestedFleetId);
        }
        if (isFleetScoped(principal)) {
            return principal.getAssignedFleetIds();
        }
        return null;
    }

    public void assertFleetAccess(Fleet fleet) {
        UserPrincipal principal = getCurrentPrincipal();
        if (principal.isSuperAdmin()) {
            return;
        }
        UUID fleetOrgId = fleet.getOrganization() != null ? fleet.getOrganization().getId() : null;
        assertOrganizationAccess(fleetOrgId, "FLEET", fleet.getFleetCode());

        if (isFleetScoped(principal) && !principal.getAssignedFleetIds().contains(fleet.getId())) {
            throw new AccessDeniedException("Access denied to unassigned fleet: " + fleet.getFleetCode());
        }
    }

    public void assertVehicleAccess(Vehicle vehicle) {
        UserPrincipal principal = getCurrentPrincipal();
        if (principal.isSuperAdmin()) {
            return;
        }
        // B2C driver-owned vehicles: owner only (not visible to operators through vehicle APIs).
        if (vehicle.getOwnerUserId() != null) {
            if (!vehicle.getOwnerUserId().equals(principal.getId())) {
                throw new AccessDeniedException("Access denied to a vehicle owned by another driver.");
            }
            return;
        }
        if (principal.isDriverOnly()) {
            throw new AccessDeniedException("Drivers can only use their own vehicles.");
        }
        List<FleetVehicle> assignments = vehicle.getFleetVehicles() != null && !vehicle.getFleetVehicles().isEmpty()
                ? vehicle.getFleetVehicles().stream().filter(fv -> Boolean.TRUE.equals(fv.getIsActive())).toList()
                : fleetVehicleRepository.findByVehicleIdAndIsActiveTrue(vehicle.getId()).map(List::of).orElse(Collections.emptyList());

        if (isFleetScoped(principal)) {
            boolean matchesAssignedFleet = assignments.stream()
                    .anyMatch(fv -> fv.getFleet() != null && principal.getAssignedFleetIds().contains(fv.getFleet().getId()));
            if (!matchesAssignedFleet) {
                throw new AccessDeniedException("Access denied to vehicle belonging to an unassigned fleet: " + vehicle.getLicensePlate());
            }
        }

        for (FleetVehicle fv : assignments) {
            if (fv.getFleet() != null && fv.getFleet().getOrganization() != null) {
                assertOrganizationAccess(fv.getFleet().getOrganization().getId(), "VEHICLE", vehicle.getLicensePlate());
            }
        }
    }

    public void assertSessionAccess(ChargingSession session) {
        UserPrincipal principal = getCurrentPrincipal();
        if (principal.isSuperAdmin()) {
            return;
        }
        // Drivers: own sessions only, checked first so drivers without an organization still
        // reach their own records.
        if (principal.isDriverOnly()) {
            if (session.getUser() == null || !session.getUser().getId().equals(principal.getId())) {
                throw new AccessDeniedException("Drivers can only inspect their own charging sessions.");
            }
            return;
        }
        Site site = (session.getCharger() != null && session.getCharger().getStation() != null)
                ? session.getCharger().getStation().getSite()
                : null;
        if (site != null) {
            assertOrganizationAccess(
                    site.getOrganization() != null ? site.getOrganization().getId() : null,
                    "CHARGING_SESSION",
                    session.getSessionCode()
            );
            if (isSiteScoped(principal) && !principal.getAssignedSiteIds().contains(site.getId())) {
                throw new AccessDeniedException("Session belongs to an unassigned site.");
            }
        }
        if (isFleetScoped(principal)) {
            if (session.getFleet() == null || !principal.getAssignedFleetIds().contains(session.getFleet().getId())) {
                throw new AccessDeniedException("Session does not belong to your assigned fleet.");
            }
        }
    }
}
