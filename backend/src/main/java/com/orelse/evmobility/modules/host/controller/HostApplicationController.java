package com.orelse.evmobility.modules.host.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.modules.host.dto.HostDtos.*;
import com.orelse.evmobility.modules.host.entity.HostApplication;
import com.orelse.evmobility.modules.host.service.HostLifecycleService;
import com.orelse.evmobility.modules.host.service.HostQueryService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Host applications. Controllers never set a status: every action goes through {@link HostLifecycleService},
 * which applies the transition table, the role/ownership checks and the activation guard.
 */
@RestController
@RequestMapping("/api/v1/host-applications")
@RequiredArgsConstructor
@Tag(name = "Host applications", description = "Independent ORELSE and DISCOM approvals, milestones, CMS registration and activation")
public class HostApplicationController {

    private static final String VIEW = "hasAnyAuthority('HOST_APPLICATION_VIEW','ROLE_SUPER_ADMIN')";
    private static final String HOST = "hasAuthority('HOST_APPLICATION_SUBMIT')";
    private static final String REVIEW = "hasAnyAuthority('HOST_APPLICATION_REVIEW','ROLE_SUPER_ADMIN')";

    private final HostLifecycleService lifecycle;
    private final HostQueryService query;

    @GetMapping
    @PreAuthorize(VIEW)
    public ApiResponse<List<ApplicationSummary>> list(@RequestParam(required = false) String status, @RequestParam(required = false) UUID propertyId) {
        return ApiResponse.success(query.list(status, propertyId));
    }

    @GetMapping("/{id}")
    @PreAuthorize(VIEW)
    public ApiResponse<ApplicationDetail> get(@PathVariable UUID id) {
        return ApiResponse.success(query.detail(id));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize(VIEW)
    public ApiResponse<List<HistoryResponse>> history(@PathVariable UUID id) {
        return ApiResponse.success(query.history(id));
    }

    @GetMapping("/{id}/activation-check")
    @PreAuthorize(VIEW)
    public ApiResponse<ActivationReport> activationCheck(@PathVariable UUID id) {
        return ApiResponse.success(lifecycle.activationCheck(id));
    }

    // host
    @PostMapping("/{id}/submit")
    @PreAuthorize(HOST)
    public ApiResponse<ApplicationDetail> submit(@PathVariable UUID id) {
        return done("Application submitted", lifecycle.submit(id));
    }

    @PostMapping("/{id}/respond")
    @PreAuthorize(HOST)
    public ApiResponse<ApplicationDetail> respond(@PathVariable UUID id, @Valid @RequestBody CommentRequest body) {
        return done("Response sent", lifecycle.respond(id, body.comment().trim()));
    }

    @PostMapping("/{id}/withdraw")
    @PreAuthorize(HOST)
    public ApiResponse<ApplicationDetail> withdraw(@PathVariable UUID id, @Valid @RequestBody(required = false) OptionalCommentRequest body) {
        return done("Application withdrawn", lifecycle.withdraw(id, body == null ? null : body.comment()));
    }

    // ORELSE review track
    @PostMapping("/{id}/start-review")
    @PreAuthorize(REVIEW)
    public ApiResponse<ApplicationDetail> startReview(@PathVariable UUID id) {
        return done("Review started", lifecycle.startReview(id));
    }

    @PostMapping("/{id}/request-info")
    @PreAuthorize(REVIEW)
    public ApiResponse<ApplicationDetail> requestInfo(@PathVariable UUID id, @Valid @RequestBody CommentRequest body) {
        return done("Information requested", lifecycle.requestInfo(id, body.comment().trim()));
    }

    @PostMapping("/{id}/orelse-decision")
    @PreAuthorize(REVIEW)
    public ApiResponse<ApplicationDetail> decide(@PathVariable UUID id, @Valid @RequestBody DecisionRequest body) {
        return done("ORELSE decision recorded", lifecycle.decideOrelse(id, body));
    }

    // DISCOM track
    @PostMapping("/{id}/discom/link")
    @PreAuthorize(REVIEW)
    public ApiResponse<ApplicationDetail> link(@PathVariable UUID id, @Valid @RequestBody LinkDiscomRequest body) {
        return done("DISCOM request linked", lifecycle.linkDiscomRequest(id, body.discomRequestId()));
    }

    @PostMapping("/{id}/discom/not-required")
    @PreAuthorize(REVIEW)
    public ApiResponse<ApplicationDetail> notRequired(@PathVariable UUID id, @Valid @RequestBody NotRequiredRequest body) {
        return done("DISCOM approval marked not required", lifecycle.discomNotRequired(id, body));
    }

    // milestones, installation, CMS registration, activation
    @PutMapping("/{id}/milestones/{type}")
    @PreAuthorize("hasAnyAuthority('HOST_MILESTONE_MANAGE','HOST_APPLICATION_REVIEW','ROLE_SUPER_ADMIN')")
    public ApiResponse<ApplicationDetail> milestone(@PathVariable UUID id, @PathVariable String type, @Valid @RequestBody MilestoneUpdate body) {
        return done("Milestone updated", lifecycle.updateMilestone(id, type, body));
    }

    @PostMapping("/{id}/start-installation")
    @PreAuthorize("hasAnyAuthority('HOST_MILESTONE_MANAGE','ROLE_SUPER_ADMIN')")
    public ApiResponse<ApplicationDetail> startInstallation(@PathVariable UUID id) {
        return done("Installation started", lifecycle.startInstallation(id));
    }

    @PostMapping("/{id}/commissioning-site")
    @PreAuthorize("hasAnyAuthority('SITE_ACTIVATE','ROLE_SUPER_ADMIN')")
    public ApiResponse<ApplicationDetail> commissioningSite(@PathVariable UUID id) {
        return done("Commissioning site created (not operational)", lifecycle.createCommissioningSite(id));
    }

    @PostMapping("/{id}/cms-registrations")
    @PreAuthorize("hasAnyAuthority('CMS_REGISTRATION_MANAGE','ROLE_SUPER_ADMIN')")
    public ApiResponse<ApplicationDetail> addCms(@PathVariable UUID id, @Valid @RequestBody CmsRegistrationCreate body) {
        return done("CMS registration recorded", lifecycle.addCmsRegistration(id, body));
    }

    @PutMapping("/{id}/cms-registrations/{registrationId}")
    @PreAuthorize("hasAnyAuthority('CMS_REGISTRATION_MANAGE','ROLE_SUPER_ADMIN')")
    public ApiResponse<ApplicationDetail> updateCms(@PathVariable UUID id, @PathVariable UUID registrationId, @Valid @RequestBody CmsRegistrationUpdate body) {
        return done("CMS registration updated", lifecycle.updateCmsRegistration(id, registrationId, body));
    }

    @PostMapping("/{id}/ready-for-activation")
    @PreAuthorize("hasAnyAuthority('HOST_MILESTONE_MANAGE','ROLE_SUPER_ADMIN')")
    public ApiResponse<ApplicationDetail> ready(@PathVariable UUID id) {
        return done("Ready for activation", lifecycle.readyForActivation(id));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAnyAuthority('SITE_ACTIVATE','ROLE_SUPER_ADMIN')")
    public ApiResponse<ApplicationDetail> activate(@PathVariable UUID id) {
        return done("Site activated", lifecycle.activate(id));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize(REVIEW)
    public ApiResponse<ApplicationDetail> cancel(@PathVariable UUID id, @Valid @RequestBody CommentRequest body) {
        return done("Application cancelled", lifecycle.cancel(id, body.comment().trim()));
    }

    private ApiResponse<ApplicationDetail> done(String message, HostApplication a) {
        return ApiResponse.success(message, query.detail(a.getId()));
    }
}
