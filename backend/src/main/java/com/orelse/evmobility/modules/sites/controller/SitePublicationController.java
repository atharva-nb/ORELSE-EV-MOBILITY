package com.orelse.evmobility.modules.sites.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.security.AccessControlService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/** Controls whether an ACTIVE site appears in public B2C discovery. Off by default for every site. */
@RestController
@RequestMapping("/api/v1/sites")
@RequiredArgsConstructor
public class SitePublicationController {

    private final SiteRepository siteRepository;
    private final AccessControlService accessControlService;
    private final AuditLogService auditLogService;

    public record PublicationRequest(Boolean isPublic, String openingHours, String amenities) { }

    @GetMapping("/{id}/publication")
    @PreAuthorize("hasAuthority('SITE_VIEW')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Map<String, Object>>> get(@PathVariable UUID id) {
        Site site = load(id);
        return ResponseEntity.ok(ApiResponse.success(view(site)));
    }

    @PutMapping("/{id}/publication")
    @PreAuthorize("hasAuthority('SITE_UPDATE')")
    @Operation(summary = "Publish/unpublish a site for drivers and set opening hours and amenities")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> update(@PathVariable UUID id, @RequestBody PublicationRequest r) {
        Site site = load(id);
        if (r.isPublic() != null) {
            if (r.isPublic() && (site.getStatus() != SiteStatus.ACTIVE || site.getLatitude() == null || site.getLongitude() == null)) {
                throw new BadRequestException("Only ACTIVE sites with map coordinates can be published.");
            }
            site.setIsPublic(r.isPublic());
        }
        if (r.openingHours() != null) site.setOpeningHours(trim(r.openingHours(), 200));
        if (r.amenities() != null) site.setAmenities(trim(r.amenities(), 500));
        siteRepository.save(site);
        auditLogService.logCurrentActor("SITE_PUBLICATION_UPDATED", "SITE", site.getId().toString(), "SUCCESS",
                "isPublic=" + site.getIsPublic());
        return ResponseEntity.ok(ApiResponse.success("Publication updated", view(site)));
    }

    private Site load(UUID id) {
        Site site = siteRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Site", "id", id));
        accessControlService.assertSiteAccess(site);
        return site;
    }

    private static Map<String, Object> view(Site s) {
        return Map.of("siteId", s.getId(), "isPublic", Boolean.TRUE.equals(s.getIsPublic()),
                "openingHours", s.getOpeningHours() == null ? "" : s.getOpeningHours(),
                "amenities", s.getAmenities() == null ? "" : s.getAmenities(), "status", s.getStatus().name());
    }

    private static String trim(String v, int max) {
        String t = v.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }
}
