package com.orelse.evmobility.modules.auth.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.auth.dto.request.CreateOrganizationRequest;
import com.orelse.evmobility.modules.auth.dto.response.OrganizationResponse;
import com.orelse.evmobility.modules.auth.entity.Organization;
import com.orelse.evmobility.modules.auth.repository.OrganizationRepository;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;

@RestController
@RequestMapping("/api/v1/organizations")
@RequiredArgsConstructor
@Tag(name = "Organizations", description = "Multi-tenant organization directory and provisioning")
public class OrganizationController {

    private final OrganizationRepository organizationRepository;
    private final AccessControlService accessControlService;
    private final AuditLogService auditLogService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ORGANIZATION_VIEW', 'USER_VIEW', 'SITE_VIEW', 'DASHBOARD_VIEW')")
    @Operation(summary = "List organizations accessible to the current user")
    public ResponseEntity<ApiResponse<List<OrganizationResponse>>> listOrganizations() {
        UserPrincipal principal = accessControlService.getCurrentPrincipal();
        List<Organization> orgs;
        if (principal.isSuperAdmin()) {
            orgs = organizationRepository.findAllByOrderByNameAsc();
        } else if (principal.getOrganizationId() != null) {
            orgs = List.of(organizationRepository.findById(principal.getOrganizationId())
                    .orElseThrow(() -> new ResourceNotFoundException("Organization", "id", principal.getOrganizationId())));
        } else {
            orgs = Collections.emptyList();
        }
        return ResponseEntity.ok(ApiResponse.success(orgs.stream().map(this::toResponse).toList()));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ORGANIZATION_MANAGE')")
    @Operation(summary = "Create a new tenant organization (Restricted to SUPER_ADMIN)")
    public ResponseEntity<ApiResponse<OrganizationResponse>> createOrganization(@Valid @RequestBody CreateOrganizationRequest request) {
        String cleanCode = request.getOrgCode().toUpperCase().trim();
        if (organizationRepository.existsByOrgCode(cleanCode)) {
            throw new ConflictException("Organization code already exists: " + cleanCode);
        }

        Organization org = organizationRepository.save(Organization.builder()
                .orgCode(cleanCode)
                .name(request.getName().trim())
                .description(request.getDescription())
                .status("ACTIVE")
                .orgType(request.getOrgType() != null ? request.getOrgType() : "CPO")
                .build());

        auditLogService.logCurrentActor(
                "ORGANIZATION_CREATED",
                "ORGANIZATION",
                org.getId().toString(),
                "SUCCESS",
                "Created organization " + org.getOrgCode() + " (" + org.getName() + ")"
        );

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Organization created successfully", toResponse(org)));
    }

    private OrganizationResponse toResponse(Organization org) {
        return OrganizationResponse.builder()
                .id(org.getId())
                .orgCode(org.getOrgCode())
                .name(org.getName())
                .description(org.getDescription())
                .status(org.getStatus())
                .orgType(org.getOrgType())
                .createdAt(org.getCreatedAt())
                .build();
    }
}
