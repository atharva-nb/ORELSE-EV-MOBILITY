package com.orelse.evmobility.modules.host.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.modules.host.dto.HostDtos.*;
import com.orelse.evmobility.modules.host.service.HostLifecycleService;
import com.orelse.evmobility.modules.host.service.HostPortalService;
import com.orelse.evmobility.modules.host.service.HostQueryService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Host self-service (HOST role) plus staff routes for host profiles and property electricity details. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Host portal", description = "Host profile and properties")
public class HostPortalController {

    private final HostPortalService portalService;
    private final HostLifecycleService lifecycleService;
    private final HostQueryService queryService;

    @GetMapping("/host/profile")
    @PreAuthorize("hasAuthority('HOST_PROFILE_MANAGE_OWN')")
    public ApiResponse<ProfileResponse> profile() {
        return ApiResponse.success(portalService.ownProfile().orElse(null));
    }

    @PutMapping("/host/profile")
    @PreAuthorize("hasAuthority('HOST_PROFILE_MANAGE_OWN')")
    public ApiResponse<ProfileResponse> saveProfile(@Valid @RequestBody ProfileRequest body) {
        return ApiResponse.success("Profile saved", portalService.saveOwnProfile(body));
    }

    @GetMapping("/host/properties")
    @PreAuthorize("hasAuthority('PROPERTY_MANAGE_OWN')")
    public ApiResponse<List<PropertyResponse>> ownProperties() {
        return ApiResponse.success(portalService.ownProperties());
    }

    @PostMapping("/host/properties")
    @PreAuthorize("hasAuthority('PROPERTY_MANAGE_OWN')")
    public ResponseEntity<ApiResponse<PropertyResponse>> createProperty(@Valid @RequestBody PropertyRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Property registered", portalService.createProperty(body)));
    }

    @PutMapping("/host/properties/{id}")
    @PreAuthorize("hasAuthority('PROPERTY_MANAGE_OWN')")
    public ApiResponse<PropertyResponse> updateProperty(@PathVariable UUID id, @Valid @RequestBody PropertyRequest body) {
        return ApiResponse.success("Property updated", portalService.updateProperty(id, body));
    }

    @PostMapping("/host/properties/{id}/applications")
    @PreAuthorize("hasAuthority('HOST_APPLICATION_SUBMIT')")
    public ResponseEntity<ApiResponse<ApplicationDetail>> createApplication(@PathVariable UUID id, @RequestBody(required = false) ApplicationCreate body) {
        var a = lifecycleService.create(id, body);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Application created", queryService.detail(a.getId())));
    }

    /** Property detail for the owning host, organization staff or the region's DISCOM officer. */
    @GetMapping("/host-properties/{id}")
    @PreAuthorize("hasAnyAuthority('PROPERTY_MANAGE_OWN','HOST_APPLICATION_VIEW','ROLE_SUPER_ADMIN')")
    public ApiResponse<PropertyResponse> property(@PathVariable UUID id) {
        return ApiResponse.success(portalService.getProperty(id));
    }

    @PutMapping("/host-properties/{id}/electricity")
    @PreAuthorize("hasAnyAuthority('ELEC_CONNECTION_MANAGE','ROLE_SUPER_ADMIN')")
    public ApiResponse<PropertyResponse> setElectricity(@PathVariable UUID id, @RequestBody PropertyElectricityRequest body) {
        return ApiResponse.success("Electricity details updated", portalService.setElectricity(id, body));
    }

    @GetMapping("/host-profiles")
    @PreAuthorize("hasAnyAuthority('HOST_APPLICATION_VIEW','ROLE_SUPER_ADMIN')")
    public ApiResponse<List<ProfileResponse>> profiles() {
        return ApiResponse.success(portalService.listProfiles());
    }
}
