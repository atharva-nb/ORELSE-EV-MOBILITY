package com.orelse.evmobility.modules.documents.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.modules.documents.dto.DocumentDtos.*;
import com.orelse.evmobility.modules.documents.service.DocumentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Private documents. Endpoint permissions are coarse; the owner policy behind DocumentService decides per record.
 * Content is streamed through the API only: there are no public or pre-signed URLs.
 */
@RestController
@RequestMapping("/api/v1/documents")
@RequiredArgsConstructor
@Tag(name = "Documents", description = "Private document upload, download, verification and history")
public class DocumentController {

    private static final String READ = "hasAnyAuthority('DOCUMENT_VIEW','DOCUMENT_UPLOAD_OWN','DOCUMENT_VERIFY','ROLE_SUPER_ADMIN')";
    private static final String WRITE = "hasAnyAuthority('DOCUMENT_UPLOAD_OWN','ELEC_CONNECTION_MANAGE','HOST_APPLICATION_REVIEW','HOST_MILESTONE_MANAGE','ROLE_SUPER_ADMIN')";

    private final DocumentService documentService;

    @GetMapping("/types")
    @PreAuthorize(READ)
    public ApiResponse<List<DocumentTypeInfo>> types(@RequestParam String ownerType) {
        return ApiResponse.success(documentService.documentTypes(ownerType));
    }

    @GetMapping
    @PreAuthorize(READ)
    public ApiResponse<List<DocumentResponse>> list(@RequestParam String ownerType, @RequestParam UUID ownerId,
                                                    @RequestParam(defaultValue = "false") boolean includeSuperseded) {
        return ApiResponse.success(documentService.list(ownerType, ownerId, includeSuperseded));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(WRITE)
    public ResponseEntity<ApiResponse<DocumentResponse>> upload(@RequestParam String ownerType, @RequestParam UUID ownerId,
                                                                @RequestParam String documentTypeCode,
                                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiryDate,
                                                                @RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Document uploaded", documentService.upload(ownerType, ownerId, documentTypeCode, expiryDate, file)));
    }

    @GetMapping("/{id}")
    @PreAuthorize(READ)
    public ApiResponse<DocumentResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(documentService.get(id));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize(READ)
    public ApiResponse<List<HistoryEntry>> history(@PathVariable UUID id) {
        return ApiResponse.success(documentService.history(id));
    }

    @GetMapping("/{id}/content")
    @PreAuthorize(READ)
    public ResponseEntity<InputStreamResource> content(@PathVariable UUID id) {
        DocumentService.Download dl = documentService.download(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(dl.document().getContentType()));
        headers.setContentLength(dl.document().getSizeBytes());
        headers.setContentDisposition(ContentDisposition.attachment().filename(dl.document().getOriginalFilename()).build());
        headers.setCacheControl(CacheControl.noStore());
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Content-Security-Policy", "sandbox; default-src 'none'");
        return new ResponseEntity<>(new InputStreamResource(dl.stream()), headers, HttpStatus.OK);
    }

    @PostMapping(value = "/{id}/replace", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(WRITE)
    public ApiResponse<DocumentResponse> replace(@PathVariable UUID id,
                                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiryDate,
                                                 @RequestPart("file") MultipartFile file) {
        return ApiResponse.success("Document replaced", documentService.replace(id, expiryDate, file));
    }

    @PostMapping("/{id}/verify")
    @PreAuthorize("hasAuthority('DOCUMENT_VERIFY')")
    public ApiResponse<DocumentResponse> verify(@PathVariable UUID id) {
        return ApiResponse.success("Document verified", documentService.verify(id));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('DOCUMENT_VERIFY')")
    public ApiResponse<DocumentResponse> reject(@PathVariable UUID id, @Valid @RequestBody RejectRequest body) {
        return ApiResponse.success("Document rejected", documentService.reject(id, body.reason()));
    }
}
