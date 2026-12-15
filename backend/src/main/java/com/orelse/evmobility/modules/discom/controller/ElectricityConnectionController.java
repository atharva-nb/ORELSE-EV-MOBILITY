package com.orelse.evmobility.modules.discom.controller;

import com.orelse.evmobility.modules.discom.service.ElectricityService;
import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.discom.dto.DiscomDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@Tag(name = "Electricity connections & utility meters", description = "Grid connections, DISCOM meters, readings and consumption")
public class ElectricityConnectionController {

    private final ElectricityService service;

    @GetMapping("/api/v1/electricity-connections")
    @PreAuthorize("hasAuthority('ELEC_CONNECTION_VIEW')")
    public ResponseEntity<ApiResponse<PageResponse<ConnectionResponse>>> list(
            @RequestParam(required = false) UUID discomId, @RequestParam(required = false) String status,
            @RequestParam(required = false) String query, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(service.list(discomId, status, query, page, size)));
    }

    @GetMapping("/api/v1/electricity-connections/{id}")
    @PreAuthorize("hasAuthority('ELEC_CONNECTION_VIEW')")
    public ResponseEntity<ApiResponse<ConnectionResponse>> get(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(service.get(id)));
    }

    @PostMapping("/api/v1/electricity-connections")
    @PreAuthorize("hasAuthority('ELEC_CONNECTION_MANAGE')")
    public ResponseEntity<ApiResponse<ConnectionResponse>> create(@Valid @RequestBody ConnectionRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Electricity connection registered", service.create(body)));
    }

    @PutMapping("/api/v1/electricity-connections/{id}")
    @PreAuthorize("hasAuthority('ELEC_CONNECTION_MANAGE')")
    public ResponseEntity<ApiResponse<ConnectionResponse>> update(@PathVariable UUID id, @Valid @RequestBody ConnectionUpdateRequest body) {
        return ResponseEntity.ok(ApiResponse.success("Electricity connection updated", service.update(id, body)));
    }

    @GetMapping("/api/v1/electricity-connections/{id}/consumption")
    @PreAuthorize("hasAuthority('UTILITY_METER_VIEW')")
    public ResponseEntity<ApiResponse<ConsumptionResponse>> consumption(@PathVariable UUID id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return ResponseEntity.ok(ApiResponse.success(service.consumption(id, from, to)));
    }

    @GetMapping("/api/v1/electricity-connections/{id}/meters")
    @PreAuthorize("hasAuthority('UTILITY_METER_VIEW')")
    public ResponseEntity<ApiResponse<List<MeterResponse>>> meters(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(service.meters(id)));
    }

    @PostMapping("/api/v1/electricity-connections/{id}/meters")
    @PreAuthorize("hasAuthority('UTILITY_METER_MANAGE')")
    public ResponseEntity<ApiResponse<MeterResponse>> addMeter(@PathVariable UUID id, @Valid @RequestBody MeterRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Meter registered", service.addMeter(id, body)));
    }

    @PutMapping("/api/v1/utility-meters/{meterId}")
    @PreAuthorize("hasAuthority('UTILITY_METER_MANAGE')")
    public ResponseEntity<ApiResponse<MeterResponse>> updateMeter(@PathVariable UUID meterId, @Valid @RequestBody MeterRequest body) {
        return ResponseEntity.ok(ApiResponse.success("Meter updated", service.updateMeter(meterId, body)));
    }

    @GetMapping("/api/v1/utility-meters/{meterId}/readings")
    @PreAuthorize("hasAuthority('UTILITY_METER_VIEW')")
    public ResponseEntity<ApiResponse<List<ReadingResponse>>> readings(@PathVariable UUID meterId, @RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(ApiResponse.success(service.readings(meterId, limit)));
    }

    @PostMapping("/api/v1/utility-meters/{meterId}/readings")
    @PreAuthorize("hasAuthority('UTILITY_METER_MANAGE')")
    public ResponseEntity<ApiResponse<ReadingResponse>> addReading(@PathVariable UUID meterId, @Valid @RequestBody ReadingRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Reading recorded", service.addReading(meterId, body)));
    }

    @PostMapping(value = "/api/v1/utility-meters/{meterId}/readings/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('UTILITY_METER_MANAGE')")
    @Operation(summary = "Import readings from CSV (reading_at,kwh[,kvah,kvarh,max_demand_kva]); all-or-nothing")
    public ResponseEntity<ApiResponse<ImportResult>> importReadings(@PathVariable UUID meterId, @RequestParam("file") MultipartFile file)
            throws IOException {
        if (file.isEmpty() || file.getSize() > 2 * 1024 * 1024) {
            throw new com.orelse.evmobility.exception.BadRequestException("Upload a non-empty CSV file of at most 2 MB.");
        }
        return ResponseEntity.ok(ApiResponse.success("Readings imported", service.importReadings(meterId, file.getInputStream())));
    }
}
