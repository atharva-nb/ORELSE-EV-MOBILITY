package com.orelse.evmobility.modules.finance.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.common.AppConstants;
import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.finance.dto.request.ProcessRefundRequest;
import com.orelse.evmobility.modules.finance.dto.response.SessionBillingResponse;
import com.orelse.evmobility.modules.finance.entity.enums.BillingStatus;
import com.orelse.evmobility.modules.finance.service.FinanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/finance")
@RequiredArgsConstructor
@Tag(name = "Finance & Invoicing", description = "Endpoints for inspecting generated invoices, billing statuses, and initiating customer refunds")
public class FinanceController {

    private final com.orelse.evmobility.modules.finance.service.FinanceOverviewService financeOverviewService;

    private final FinanceService financeService;

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    @Operation(summary = "Get session billing record by ID")
    public ResponseEntity<ApiResponse<SessionBillingResponse>> getBillingById(@PathVariable UUID id) {
        SessionBillingResponse response = financeService.getBillingRecordById(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/session/{sessionId}")
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    @Operation(summary = "Get billing record associated with a specific charging session")
    public ResponseEntity<ApiResponse<SessionBillingResponse>> getBillingBySession(@PathVariable UUID sessionId) {
        SessionBillingResponse response = financeService.getBillingRecordBySessionId(sessionId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    @Operation(summary = "List billing records filtered by billing status with pagination")
    public ResponseEntity<ApiResponse<PageResponse<SessionBillingResponse>>> getBillingRecords(
            @RequestParam(required = false) BillingStatus status,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_NUMBER) int page,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_SIZE) int size,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_BY) String sortBy,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_DIRECTION) String sortDir) {

        Sort sort = sortDir.equalsIgnoreCase("asc") ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        PageResponse<SessionBillingResponse> response = financeService.getBillingRecords(status, pageable);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/{id}/refund")
    @PreAuthorize("hasAuthority('FINANCE_REFUND')")
    @Operation(summary = "Initiate a financial refund via Southbound Finance engine")
    public ResponseEntity<ApiResponse<SessionBillingResponse>> processRefund(
            @PathVariable UUID id,
            @Valid @RequestBody ProcessRefundRequest request) {
        SessionBillingResponse response = financeService.processRefund(id, request);
        return ResponseEntity.ok(ApiResponse.success("Refund processed successfully", response));
    }

    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    @Operation(summary = "Finance sync overview: counts by status and amounts kept apart by owner (submitted / invoiced / collected)")
    public ResponseEntity<ApiResponse<java.util.Map<String, Object>>> overview() {
        return ResponseEntity.ok(ApiResponse.success(financeOverviewService.overview()));
    }

    @PostMapping("/{id}/retry")
    @PreAuthorize("hasAuthority('FINANCE_SYNC_TRIGGER')")
    @Operation(summary = "Re-queue a FAILED/DEAD usage delivery with the same idempotency key")
    public ResponseEntity<ApiResponse<SessionBillingResponse>> retry(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Re-queued for delivery to Finance", financeOverviewService.retry(id)));
    }
}
