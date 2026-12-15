package com.orelse.evmobility.modules.discom.controller;

import com.orelse.evmobility.modules.discom.service.DiscomRequestService;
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
@RequestMapping("/api/v1/discom-requests")
@RequiredArgsConstructor
@Tag(name = "DISCOM requests", description = "New connection, load enhancement and other DISCOM requests with their approval workflow")
public class DiscomRequestController {

    private static final String READ = "hasAnyAuthority('DISCOM_REQUEST_CREATE', 'DISCOM_REQUEST_DECIDE', 'DISCOM_VIEW')";

    private final DiscomRequestService service;

    @GetMapping
    @PreAuthorize(READ)
    public ResponseEntity<ApiResponse<PageResponse<DiscomRequestResponse>>> list(
            @RequestParam(required = false) UUID discomId, @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(service.list(discomId, status, page, size)));
    }

    @GetMapping("/{id}")
    @PreAuthorize(READ)
    public ResponseEntity<ApiResponse<DiscomRequestResponse>> get(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(service.get(id)));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('DISCOM_REQUEST_CREATE')")
    public ResponseEntity<ApiResponse<DiscomRequestResponse>> create(@Valid @RequestBody DiscomRequestCreate body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("DISCOM request created as draft", service.create(body)));
    }

    @PostMapping("/{id}/actions")
    @PreAuthorize("hasAnyAuthority('DISCOM_REQUEST_CREATE', 'DISCOM_REQUEST_DECIDE')")
    @Operation(summary = "Move the request through its workflow (SUBMIT, ACKNOWLEDGE, START_REVIEW, REQUEST_INFO, RESPOND, APPROVE, REJECT, CLOSE, CANCEL)")
    public ResponseEntity<ApiResponse<DiscomRequestResponse>> act(@PathVariable UUID id, @Valid @RequestBody DiscomRequestAction body) {
        return ResponseEntity.ok(ApiResponse.success("Request updated", service.act(id, body)));
    }
}
