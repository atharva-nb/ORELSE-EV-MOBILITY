package com.orelse.evmobility.modules.drivers.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorType;
import com.orelse.evmobility.modules.drivers.service.DriverAccountService;
import com.orelse.evmobility.modules.drivers.service.StationDiscoveryService;
import com.orelse.evmobility.modules.vehicles.entity.Vehicle;
import com.orelse.evmobility.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.*;

/** Anonymous, rate-limited endpoints: station discovery and driver self-registration. */
@RestController
@RequestMapping("/api/v1/public")
@RequiredArgsConstructor
@Tag(name = "Public (B2C)", description = "Station discovery and driver sign-up")
public class PublicDriverController {

    private final StationDiscoveryService discovery;
    private final DriverAccountService accounts;

    @GetMapping("/stations")
    @Operation(summary = "Nearby or text search of public ORELSE stations (straight-line distance; availability from the CMS)")
    public ResponseEntity<ApiResponse<StationDiscoveryService.SearchResult>> search(
            @RequestParam(required = false) Double lat, @RequestParam(required = false) Double lng,
            @RequestParam(required = false) Double radiusKm, @RequestParam(required = false) String q,
            @RequestParam(required = false) String connectorTypes,
            @RequestParam(required = false) BigDecimal minPowerKw, @RequestParam(required = false) BigDecimal maxPowerKw,
            @RequestParam(defaultValue = "false") boolean availableOnly,
            @RequestParam(required = false) BigDecimal maxPricePerKwh,
            @RequestParam(required = false) UUID vehicleId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        Set<ConnectorType> types = new LinkedHashSet<>();
        if (connectorTypes != null && !connectorTypes.isBlank()) {
            for (String t : connectorTypes.split(",")) {
                try {
                    types.add(ConnectorType.valueOf(t.trim().toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException e) {
                    throw new com.orelse.evmobility.exception.BadRequestException("Unknown connector type: " + t);
                }
            }
        }
        return ResponseEntity.ok(ApiResponse.success(discovery.search(new StationDiscoveryService.Query(lat, lng, radiusKm, q, types,
                minPowerKw, maxPowerKw, availableOnly, maxPricePerKwh, ownVehicle(vehicleId), page, size))));
    }

    @GetMapping("/stations/{siteId}")
    @Operation(summary = "Public station details with per-connector live state and tariff")
    public ResponseEntity<ApiResponse<StationDiscoveryService.StationDetail>> detail(@PathVariable UUID siteId,
                                                                                    @RequestParam(required = false) UUID vehicleId) {
        return ResponseEntity.ok(ApiResponse.success(discovery.detail(siteId, ownVehicle(vehicleId))));
    }

    @PostMapping("/drivers/register")
    @Operation(summary = "Driver self-registration (DRIVER role only; disabled unless configured)")
    public ResponseEntity<ApiResponse<DriverAccountService.Profile>> register(@RequestBody DriverAccountService.RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Account created. You can now sign in.", accounts.register(request)));
    }

    /** Compatibility flags only for the signed-in driver's own vehicle; anything else is ignored. */
    private Vehicle ownVehicle(UUID vehicleId) {
        if (vehicleId == null) return null;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UserPrincipal p)) return null;
        try {
            return accounts.ownVehicle(p.getId(), vehicleId);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
