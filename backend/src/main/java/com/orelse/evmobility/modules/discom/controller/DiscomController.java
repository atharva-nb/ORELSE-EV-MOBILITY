package com.orelse.evmobility.modules.discom.controller;

import com.orelse.evmobility.modules.discom.service.DiscomMasterService;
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

/** DISCOM master data. Reference data is readable by DISCOM_VIEW, DISCOM_REQUEST_CREATE or ELEC_CONNECTION_VIEW holders. */
@RestController
@RequestMapping("/api/v1/discoms")
@RequiredArgsConstructor
@Tag(name = "DISCOMs", description = "Electricity distribution companies, regions, officers, codes, integration and tariff reference profiles")
public class DiscomController {

    private static final String READ = "hasAnyAuthority('DISCOM_VIEW', 'DISCOM_REQUEST_CREATE', 'ELEC_CONNECTION_VIEW')";

    private final DiscomMasterService service;

    @GetMapping
    @PreAuthorize(READ)
    @Operation(summary = "List DISCOMs (DISCOM officers: their own DISCOMs only)")
    public ResponseEntity<ApiResponse<List<DiscomResponse>>> list() {
        return ResponseEntity.ok(ApiResponse.success(service.list()));
    }

    @GetMapping("/{id}")
    @PreAuthorize(READ)
    public ResponseEntity<ApiResponse<DiscomResponse>> get(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(service.get(id)));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('DISCOM_MANAGE')")
    public ResponseEntity<ApiResponse<DiscomResponse>> create(@Valid @RequestBody DiscomRequestBody body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("DISCOM created", service.create(body)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('DISCOM_MANAGE')")
    public ResponseEntity<ApiResponse<DiscomResponse>> update(@PathVariable UUID id, @Valid @RequestBody DiscomRequestBody body) {
        return ResponseEntity.ok(ApiResponse.success("DISCOM updated", service.update(id, body)));
    }

    @GetMapping("/{id}/regions")
    @PreAuthorize(READ)
    public ResponseEntity<ApiResponse<List<RegionResponse>>> regions(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(service.regions(id)));
    }

    @PostMapping("/{id}/regions")
    @PreAuthorize("hasAuthority('DISCOM_MANAGE')")
    public ResponseEntity<ApiResponse<RegionResponse>> createRegion(@PathVariable UUID id, @Valid @RequestBody RegionRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Region created", service.createRegion(id, body)));
    }

    @PutMapping("/{id}/regions/{regionId}")
    @PreAuthorize("hasAuthority('DISCOM_MANAGE')")
    public ResponseEntity<ApiResponse<RegionResponse>> updateRegion(@PathVariable UUID id, @PathVariable UUID regionId,
                                                                    @Valid @RequestBody RegionRequest body) {
        return ResponseEntity.ok(ApiResponse.success("Region updated", service.updateRegion(id, regionId, body)));
    }

    @GetMapping("/{id}/regions/{regionId}/pincodes")
    @PreAuthorize(READ)
    public ResponseEntity<ApiResponse<List<PincodeResponse>>> pincodes(@PathVariable UUID id, @PathVariable UUID regionId) {
        return ResponseEntity.ok(ApiResponse.success(service.pincodes(id, regionId)));
    }

    @PostMapping("/{id}/regions/{regionId}/pincodes")
    @PreAuthorize("hasAuthority('DISCOM_MANAGE')")
    public ResponseEntity<ApiResponse<PincodeResponse>> addPincode(@PathVariable UUID id, @PathVariable UUID regionId,
                                                                   @Valid @RequestBody PincodeRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("PIN code mapped", service.addPincode(id, regionId, body)));
    }

    @DeleteMapping("/{id}/regions/{regionId}/pincodes/{pincodeId}")
    @PreAuthorize("hasAuthority('DISCOM_MANAGE')")
    public ResponseEntity<ApiResponse<Void>> removePincode(@PathVariable UUID id, @PathVariable UUID regionId, @PathVariable UUID pincodeId) {
        service.removePincode(id, regionId, pincodeId);
        return ResponseEntity.ok(ApiResponse.message("PIN code mapping removed"));
    }

    @GetMapping("/{id}/officers")
    @PreAuthorize("hasAuthority('DISCOM_VIEW')")
    public ResponseEntity<ApiResponse<List<OfficerResponse>>> officers(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(service.officers(id)));
    }

    @PostMapping("/{id}/officers")
    @PreAuthorize("hasAuthority('DISCOM_MANAGE')")
    public ResponseEntity<ApiResponse<OfficerResponse>> assignOfficer(@PathVariable UUID id, @Valid @RequestBody OfficerRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Officer assigned", service.assignOfficer(id, body)));
    }

    @PutMapping("/{id}/officers/{officerId}")
    @PreAuthorize("hasAuthority('DISCOM_MANAGE')")
    public ResponseEntity<ApiResponse<OfficerResponse>> updateOfficer(@PathVariable UUID id, @PathVariable UUID officerId,
                                                                      @Valid @RequestBody OfficerRequest body) {
        return ResponseEntity.ok(ApiResponse.success("Officer updated", service.updateOfficer(id, officerId, body)));
    }

    @GetMapping("/{id}/config-codes")
    @PreAuthorize(READ)
    public ResponseEntity<ApiResponse<List<ConfigCodeResponse>>> configCodes(@PathVariable UUID id, @RequestParam(required = false) String codeType) {
        return ResponseEntity.ok(ApiResponse.success(service.configCodes(id, codeType)));
    }

    @PostMapping("/{id}/config-codes")
    @PreAuthorize("hasAuthority('DISCOM_MANAGE')")
    public ResponseEntity<ApiResponse<ConfigCodeResponse>> createConfigCode(@PathVariable UUID id, @Valid @RequestBody ConfigCodeRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Code created", service.createConfigCode(id, body)));
    }

    @PutMapping("/{id}/config-codes/{codeId}")
    @PreAuthorize("hasAuthority('DISCOM_MANAGE')")
    public ResponseEntity<ApiResponse<ConfigCodeResponse>> updateConfigCode(@PathVariable UUID id, @PathVariable UUID codeId,
                                                                            @Valid @RequestBody ConfigCodeRequest body) {
        return ResponseEntity.ok(ApiResponse.success("Code updated", service.updateConfigCode(id, codeId, body)));
    }

    @GetMapping("/{id}/integration")
    @PreAuthorize("hasAuthority('DISCOM_VIEW')")
    @Operation(summary = "Integration adapter, capabilities and open integration errors")
    public ResponseEntity<ApiResponse<IntegrationConfigResponse>> integration(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(service.integration(id)));
    }

    @PutMapping("/{id}/integration")
    @PreAuthorize("hasAuthority('DISCOM_MANAGE')")
    public ResponseEntity<ApiResponse<IntegrationConfigResponse>> updateIntegration(@PathVariable UUID id,
                                                                                    @Valid @RequestBody IntegrationConfigRequest body) {
        return ResponseEntity.ok(ApiResponse.success("Integration configuration updated", service.updateIntegration(id, body)));
    }

    @GetMapping("/{id}/tariff-profiles")
    @PreAuthorize("hasAuthority('DISCOM_VIEW')")
    @Operation(summary = "Tariff reference profiles (cost reporting only; never used for driver pricing)")
    public ResponseEntity<ApiResponse<List<TariffProfileResponse>>> tariffs(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(service.tariffs(id)));
    }

    @PostMapping("/{id}/tariff-profiles")
    @PreAuthorize("hasAuthority('DISCOM_TARIFF_MANAGE')")
    public ResponseEntity<ApiResponse<TariffProfileResponse>> createTariff(@PathVariable UUID id, @Valid @RequestBody TariffProfileRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Tariff profile created", service.createTariff(id, body)));
    }

    @PostMapping("/{id}/tariff-profiles/{tariffId}/close")
    @PreAuthorize("hasAuthority('DISCOM_TARIFF_MANAGE')")
    public ResponseEntity<ApiResponse<TariffProfileResponse>> closeTariff(@PathVariable UUID id, @PathVariable UUID tariffId,
                                                                          @RequestBody Map<String, String> body) {
        LocalDate to;
        try {
            to = body.get("effectiveTo") == null ? null : LocalDate.parse(body.get("effectiveTo"));
        } catch (java.time.format.DateTimeParseException e) {
            throw new com.orelse.evmobility.exception.BadRequestException("effectiveTo must be a date (YYYY-MM-DD).");
        }
        return ResponseEntity.ok(ApiResponse.success("Tariff profile closed", service.closeTariff(id, tariffId, to)));
    }
}
