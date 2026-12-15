package com.orelse.evmobility.modules.drivers.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.charging.service.SessionLifecycleService;
import com.orelse.evmobility.modules.drivers.service.DriverAccountService;
import com.orelse.evmobility.modules.drivers.service.DriverSessionView;
import com.orelse.evmobility.modules.finance.repository.FinanceSyncRepository;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.modules.sessions.entity.enums.AuthMethod;
import com.orelse.evmobility.modules.sessions.entity.enums.StopReason;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The signed-in driver's own data (V3 §10.4). Every call is scoped to the caller: ids belonging to other
 * users answer 404, never someone else's data. Same API for the web app and a future mobile app.
 */
@RestController
@RequestMapping("/api/v1/driver")
@RequiredArgsConstructor
@Tag(name = "Driver (B2C)", description = "Profile, vehicles, favourites and charging for the signed-in driver")
public class DriverController {

    private final DriverAccountService accounts;
    private final SessionLifecycleService lifecycle;
    private final ChargingSessionRepository sessionRepository;
    private final FinanceSyncRepository financeSyncRepository;
    private final AccessControlService accessControlService;

    public record StartRequest(UUID connectorId, UUID vehicleId) { }
    public record StopRequest(StopReason reason) { }

    @GetMapping("/me")
    @PreAuthorize("hasAuthority('DRIVER_PROFILE_MANAGE_OWN')")
    public ResponseEntity<ApiResponse<DriverAccountService.Profile>> me() {
        return ResponseEntity.ok(ApiResponse.success(accounts.profile(me_().getId())));
    }

    @PutMapping("/me")
    @PreAuthorize("hasAuthority('DRIVER_PROFILE_MANAGE_OWN')")
    public ResponseEntity<ApiResponse<DriverAccountService.Profile>> updateMe(@RequestBody DriverAccountService.ProfileUpdate update) {
        return ResponseEntity.ok(ApiResponse.success("Profile updated", accounts.updateProfile(me_().getId(), update)));
    }

    @GetMapping("/vehicles")
    @PreAuthorize("hasAuthority('DRIVER_VEHICLE_MANAGE_OWN')")
    public ResponseEntity<ApiResponse<List<DriverAccountService.VehicleView>>> vehicles() {
        return ResponseEntity.ok(ApiResponse.success(accounts.vehicles(me_().getId())));
    }

    @PostMapping("/vehicles")
    @PreAuthorize("hasAuthority('DRIVER_VEHICLE_MANAGE_OWN')")
    public ResponseEntity<ApiResponse<DriverAccountService.VehicleView>> addVehicle(@RequestBody DriverAccountService.VehicleRequest r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Vehicle added", accounts.addVehicle(me_().getId(), r)));
    }

    @PutMapping("/vehicles/{id}")
    @PreAuthorize("hasAuthority('DRIVER_VEHICLE_MANAGE_OWN')")
    public ResponseEntity<ApiResponse<DriverAccountService.VehicleView>> updateVehicle(@PathVariable UUID id, @RequestBody DriverAccountService.VehicleRequest r) {
        return ResponseEntity.ok(ApiResponse.success("Vehicle updated", accounts.updateVehicle(me_().getId(), id, r)));
    }

    @DeleteMapping("/vehicles/{id}")
    @PreAuthorize("hasAuthority('DRIVER_VEHICLE_MANAGE_OWN')")
    public ResponseEntity<ApiResponse<Void>> removeVehicle(@PathVariable UUID id) {
        accounts.removeVehicle(me_().getId(), id);
        return ResponseEntity.ok(ApiResponse.message("Vehicle removed"));
    }

    @GetMapping("/favourites")
    @PreAuthorize("hasAuthority('DRIVER_PROFILE_MANAGE_OWN')")
    public ResponseEntity<ApiResponse<List<DriverAccountService.FavouriteView>>> favourites() {
        return ResponseEntity.ok(ApiResponse.success(accounts.favourites(me_().getId())));
    }

    @PutMapping("/favourites/{siteId}")
    @PreAuthorize("hasAuthority('DRIVER_PROFILE_MANAGE_OWN')")
    public ResponseEntity<ApiResponse<Void>> addFavourite(@PathVariable UUID siteId) {
        accounts.addFavourite(me_().getId(), siteId);
        return ResponseEntity.ok(ApiResponse.message("Saved to favourites"));
    }

    @DeleteMapping("/favourites/{siteId}")
    @PreAuthorize("hasAuthority('DRIVER_PROFILE_MANAGE_OWN')")
    public ResponseEntity<ApiResponse<Void>> removeFavourite(@PathVariable UUID siteId) {
        accounts.removeFavourite(me_().getId(), siteId);
        return ResponseEntity.ok(ApiResponse.message("Removed from favourites"));
    }

    @PostMapping("/sessions")
    @PreAuthorize("hasAuthority('SESSION_START') and hasAuthority('DRIVER_SESSION_VIEW_OWN')")
    @Operation(summary = "Request charging. Answers 202 START_PENDING; charging is confirmed only by the CMS start event")
    @Transactional
    public ResponseEntity<ApiResponse<DriverSessionView>> start(@RequestBody StartRequest r,
                                                                @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        if (r == null || r.connectorId() == null) throw new com.orelse.evmobility.exception.BadRequestException("Choose a connector.");
        UserPrincipal me = me_();
        if (r.vehicleId() != null) accounts.ownVehicle(me.getId(), r.vehicleId());
        ChargingSession s = lifecycle.requestStart(new SessionLifecycleService.StartCommand(r.connectorId(), r.vehicleId(), null,
                AuthMethod.APP_REMOTE, key, true), me);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.success(view(s)));
    }

    @PostMapping("/sessions/{id}/stop")
    @PreAuthorize("hasAuthority('SESSION_STOP') and hasAuthority('DRIVER_SESSION_VIEW_OWN')")
    @Operation(summary = "Request stop. Answers 202 STOP_PENDING; completion is confirmed only by the CMS stop event")
    @Transactional
    public ResponseEntity<ApiResponse<DriverSessionView>> stop(@PathVariable UUID id, @RequestBody(required = false) StopRequest r,
                                                               @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        ChargingSession s = lifecycle.requestStop(id, r != null && r.reason() != null ? r.reason() : StopReason.USER_STOP, key, me_(), true);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.success(view(s)));
    }

    @GetMapping("/sessions")
    @PreAuthorize("hasAuthority('DRIVER_SESSION_VIEW_OWN')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Map<String, Object>>> sessions(@RequestParam(defaultValue = "0") int page,
                                                                     @RequestParam(defaultValue = "20") int size) {
        var p = sessionRepository.findDriverSessions(me_().getId(), PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50)));
        return ResponseEntity.ok(ApiResponse.success(Map.of("content", p.getContent().stream().map(this::view).toList(),
                "totalElements", p.getTotalElements(), "page", p.getNumber(), "size", p.getSize())));
    }

    @GetMapping("/sessions/active")
    @PreAuthorize("hasAuthority('DRIVER_SESSION_VIEW_OWN')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<DriverSessionView>>> active() {
        UUID me = me_().getId();
        return ResponseEntity.ok(ApiResponse.success(sessionRepository.findOpen(SessionLifecycleService.OPEN).stream()
                .filter(s -> s.getUser() != null && me.equals(s.getUser().getId())).map(this::view).toList()));
    }

    @GetMapping("/sessions/{id}")
    @PreAuthorize("hasAuthority('DRIVER_SESSION_VIEW_OWN')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<DriverSessionView>> session(@PathVariable UUID id) {
        ChargingSession s = sessionRepository.findById(id)
                .filter(x -> x.getUser() != null && x.getUser().getId().equals(me_().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("ChargingSession", "id", id));
        return ResponseEntity.ok(ApiResponse.success(view(s)));
    }

    private DriverSessionView view(ChargingSession s) {
        return DriverSessionView.of(s, financeSyncRepository.findBySessionId(s.getId()).orElse(null));
    }

    private UserPrincipal me_() {
        return accessControlService.getCurrentPrincipal();
    }
}
