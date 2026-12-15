package com.orelse.evmobility.modules.sites.service;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.sites.dto.request.CreateSiteRequest;
import com.orelse.evmobility.modules.sites.dto.request.UpdateSiteRequest;
import com.orelse.evmobility.modules.sites.dto.response.SiteResponse;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface SiteService {

    SiteResponse createSite(CreateSiteRequest request);

    SiteResponse getSiteById(UUID id);

    SiteResponse getSiteByCode(String siteCode);

    PageResponse<SiteResponse> searchSites(String city, SiteStatus status, String query, Pageable pageable);

    SiteResponse updateSite(UUID id, UpdateSiteRequest request);

    void deleteSite(UUID id);
}
