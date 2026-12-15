package com.orelse.evmobility.modules.sites.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.common.AppConstants;
import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.sites.dto.request.CreateSiteRequest;
import com.orelse.evmobility.modules.sites.dto.request.UpdateSiteRequest;
import com.orelse.evmobility.modules.sites.dto.response.SiteResponse;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import com.orelse.evmobility.modules.sites.service.SiteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/sites")
@RequiredArgsConstructor
@Tag(name = "Sites & Locations", description = "Endpoints for managing EV charging premises, geographical locations, and electrical grid capacities")
public class SiteController {

    private final SiteService siteService;

    @PostMapping
    @PreAuthorize("hasAuthority('SITE_CREATE')")
    @Operation(summary = "Register a new EV charging site")
    public ResponseEntity<ApiResponse<SiteResponse>> createSite(@Valid @RequestBody CreateSiteRequest request) {
        SiteResponse response = siteService.createSite(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Charging site created successfully", response));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('SITE_VIEW')")
    @Operation(summary = "Retrieve site details by unique ID")
    public ResponseEntity<ApiResponse<SiteResponse>> getSiteById(@PathVariable UUID id) {
        SiteResponse response = siteService.getSiteById(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/code/{siteCode}")
    @PreAuthorize("hasAuthority('SITE_VIEW')")
    @Operation(summary = "Retrieve site details by unique site code")
    public ResponseEntity<ApiResponse<SiteResponse>> getSiteByCode(@PathVariable String siteCode) {
        SiteResponse response = siteService.getSiteByCode(siteCode);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('SITE_VIEW')")
    @Operation(summary = "Search and list charging sites with city, status filters and pagination")
    public ResponseEntity<ApiResponse<PageResponse<SiteResponse>>> searchSites(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) SiteStatus status,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_NUMBER) int page,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_SIZE) int size,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_BY) String sortBy,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_DIRECTION) String sortDir) {

        Sort sort = sortDir.equalsIgnoreCase("asc") ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        PageResponse<SiteResponse> response = siteService.searchSites(city, status, query, pageable);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('SITE_UPDATE')")
    @Operation(summary = "Update charging site details")
    public ResponseEntity<ApiResponse<SiteResponse>> updateSite(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateSiteRequest request) {
        SiteResponse response = siteService.updateSite(id, request);
        return ResponseEntity.ok(ApiResponse.success("Site updated successfully", response));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('SITE_DELETE')")
    @Operation(summary = "Decommission a charging site")
    public ResponseEntity<ApiResponse<Void>> deleteSite(@PathVariable UUID id) {
        siteService.deleteSite(id);
        return ResponseEntity.ok(ApiResponse.message("Charging site decommissioned successfully"));
    }
}
