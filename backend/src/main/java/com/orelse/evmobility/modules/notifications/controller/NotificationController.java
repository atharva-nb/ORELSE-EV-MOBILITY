package com.orelse.evmobility.modules.notifications.controller;

import com.orelse.evmobility.common.ApiResponse;
import com.orelse.evmobility.common.AppConstants;
import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.modules.notifications.dto.request.UpdateNotificationPreferenceRequest;
import com.orelse.evmobility.modules.notifications.dto.response.NotificationPreferenceResponse;
import com.orelse.evmobility.modules.notifications.dto.response.NotificationResponse;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationCategory;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationSeverity;
import com.orelse.evmobility.modules.notifications.service.NotificationService;
import com.orelse.evmobility.modules.notifications.service.NotificationSseService;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "Notification Center", description = "Scoped alert inbox, real-time SSE stream, read/unread management, and notification preferences")
public class NotificationController {

    private final NotificationService notificationService;
    private final NotificationSseService sseService;
    private final AccessControlService accessControlService;

    @GetMapping
    @PreAuthorize("hasAuthority('NOTIFICATION_VIEW')")
    @Operation(summary = "List notifications visible within the authenticated user's permissions and scope")
    public ResponseEntity<ApiResponse<PageResponse<NotificationResponse>>> getNotifications(
            @RequestParam(required = false) NotificationCategory category,
            @RequestParam(required = false) NotificationSeverity severity,
            @RequestParam(required = false, defaultValue = "false") Boolean unreadOnly,
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(defaultValue = AppConstants.DEFAULT_PAGE_NUMBER) int page,
            @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(ApiResponse.success(
                notificationService.getNotifications(category, severity, unreadOnly, organizationId, pageable)
        ));
    }

    @GetMapping("/unread-count")
    @PreAuthorize("hasAuthority('NOTIFICATION_VIEW')")
    @Operation(summary = "Get unread notification badge count for the authenticated user")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getUnreadCount() {
        long count = notificationService.getUnreadCount();
        return ResponseEntity.ok(ApiResponse.success(Map.of("unreadCount", count)));
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAuthority('NOTIFICATION_VIEW')")
    @Operation(summary = "Subscribe to real-time notification events via Server-Sent Events")
    public SseEmitter streamNotifications() {
        UserPrincipal principal = accessControlService.getCurrentPrincipal();
        return sseService.subscribe(principal);
    }

    @PatchMapping("/{id}/read")
    @PreAuthorize("hasAuthority('NOTIFICATION_VIEW')")
    @Operation(summary = "Mark a notification as read for the authenticated user")
    public ResponseEntity<ApiResponse<NotificationResponse>> markAsRead(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Notification marked as read", notificationService.markAsRead(id)));
    }

    @PatchMapping("/{id}/unread")
    @PreAuthorize("hasAuthority('NOTIFICATION_VIEW')")
    @Operation(summary = "Mark a notification as unread for the authenticated user")
    public ResponseEntity<ApiResponse<NotificationResponse>> markAsUnread(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Notification marked as unread", notificationService.markAsUnread(id)));
    }

    @PostMapping("/mark-all-read")
    @PreAuthorize("hasAuthority('NOTIFICATION_VIEW')")
    @Operation(summary = "Mark all visible notifications as read for the authenticated user")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> markAllAsRead() {
        int marked = notificationService.markAllAsRead();
        return ResponseEntity.ok(ApiResponse.success("Notifications marked as read", Map.of("markedCount", marked)));
    }

    @GetMapping("/preferences")
    @PreAuthorize("hasAnyAuthority('NOTIFICATION_VIEW', 'NOTIFICATION_PREFERENCE_MANAGE')")
    @Operation(summary = "List notification preferences for an organization")
    public ResponseEntity<ApiResponse<List<NotificationPreferenceResponse>>> getPreferences(
            @RequestParam(required = false) UUID organizationId) {
        return ResponseEntity.ok(ApiResponse.success(notificationService.getPreferences(organizationId)));
    }

    @PutMapping("/preferences")
    @PreAuthorize("hasAuthority('NOTIFICATION_PREFERENCE_MANAGE')")
    @Operation(summary = "Update notification category preference and offline threshold")
    public ResponseEntity<ApiResponse<NotificationPreferenceResponse>> updatePreference(
            @Valid @RequestBody UpdateNotificationPreferenceRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Notification preference updated",
                notificationService.updatePreference(request)
        ));
    }
}
