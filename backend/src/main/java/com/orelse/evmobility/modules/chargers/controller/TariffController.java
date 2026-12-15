package com.orelse.evmobility.modules.chargers.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.modules.chargers.dto.request.CreateTariffRequest;
import com.orelse.evmobility.modules.chargers.dto.response.TariffPlanResponse;
import com.orelse.evmobility.modules.chargers.service.TariffService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tariffs")
@RequiredArgsConstructor
@Tag(name = "Tariff Plans", description = "Endpoints for configuring energy consumption rates, idle fees, and billing grace periods")
public class TariffController {

    private final TariffService tariffService;

    @PostMapping
    @PreAuthorize("hasAuthority('TARIFF_MANAGE')")
    @Operation(summary = "Create a new tariff plan")
    public ResponseEntity<ApiResponse<TariffPlanResponse>> createTariff(@Valid @RequestBody CreateTariffRequest request) {
        TariffPlanResponse response = tariffService.createTariff(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Tariff plan created successfully", response));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('TARIFF_VIEW')")
    @Operation(summary = "Get tariff plan details by ID")
    public ResponseEntity<ApiResponse<TariffPlanResponse>> getTariffById(@PathVariable UUID id) {
        TariffPlanResponse response = tariffService.getTariffById(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('TARIFF_VIEW')")
    @Operation(summary = "List all active tariff plans")
    public ResponseEntity<ApiResponse<List<TariffPlanResponse>>> getActiveTariffs() {
        List<TariffPlanResponse> response = tariffService.getActiveTariffs();
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
