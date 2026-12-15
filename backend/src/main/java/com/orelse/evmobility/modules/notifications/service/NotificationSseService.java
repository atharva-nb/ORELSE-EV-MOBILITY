package com.orelse.evmobility.modules.notifications.service;

import com.orelse.evmobility.modules.notifications.dto.response.NotificationResponse;
import com.orelse.evmobility.modules.notifications.entity.Notification;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationSseService {

    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L;

    private final AccessControlService accessControlService;
    private final Map<UUID, CopyOnWriteArrayList<ClientSubscription>> subscriptions = new ConcurrentHashMap<>();

    public SseEmitter subscribe(UserPrincipal principal) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        ClientSubscription sub = new ClientSubscription(principal, emitter);

        subscriptions.computeIfAbsent(principal.getId(), ignored -> new CopyOnWriteArrayList<>()).add(sub);

        Runnable cleanup = () -> removeSubscription(principal.getId(), sub);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());

        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data(Map.of("status", "SUBSCRIBED", "userId", principal.getId().toString())));
        } catch (IOException e) {
            cleanup.run();
        }

        return emitter;
    }

    public void publish(Notification notification) {
        if (notification == null || subscriptions.isEmpty()) {
            return;
        }

        NotificationResponse payload = NotificationResponse.builder()
                .id(notification.getId())
                .organizationId(notification.getOrganizationId())
                .siteId(notification.getSiteId())
                .fleetId(notification.getFleetId())
                .targetUserId(notification.getTargetUserId())
                .category(notification.getCategory())
                .severity(notification.getSeverity())
                .title(notification.getTitle())
                .message(notification.getMessage())
                .referenceType(notification.getReferenceType())
                .referenceId(notification.getReferenceId())
                .requiredPermission(notification.getRequiredPermission())
                .read(false)
                .createdAt(notification.getCreatedAt())
                .build();

        for (Map.Entry<UUID, CopyOnWriteArrayList<ClientSubscription>> entry : subscriptions.entrySet()) {
            for (ClientSubscription sub : entry.getValue()) {
                if (!canReceive(sub.principal(), notification)) {
                    continue;
                }
                try {
                    sub.emitter().send(SseEmitter.event()
                            .id(notification.getId().toString())
                            .name("notification")
                            .data(payload));
                } catch (IOException | IllegalStateException ex) {
                    log.debug("Removing closed SSE notification stream for user {}", entry.getKey());
                    removeSubscription(entry.getKey(), sub);
                }
            }
        }
    }

    public boolean canReceive(UserPrincipal principal, Notification notification) {
        if (principal == null || !principal.isEnabled()) {
            return false;
        }
        if (!principal.getPermissionNames().contains("NOTIFICATION_VIEW")
                || !principal.getPermissionNames().contains(notification.getRequiredPermission())) {
            return false;
        }
        if (!principal.isSuperAdmin()) {
            UUID userOrgId = principal.getOrganizationId();
            if (userOrgId == null || !userOrgId.equals(notification.getOrganizationId())) {
                return false;
            }
        }
        if (notification.getTargetUserId() != null && !notification.getTargetUserId().equals(principal.getId())) {
            return false;
        }
        boolean isPureDriver = principal.isDriverOnly();
        if (isPureDriver && !principal.getId().equals(notification.getTargetUserId())) {
            return false;
        }
        if (accessControlService.isSiteScoped(principal)) {
            if (notification.getSiteId() == null || !principal.getAssignedSiteIds().contains(notification.getSiteId())) {
                return false;
            }
        }
        if (accessControlService.isFleetScoped(principal)) {
            if (notification.getFleetId() == null || !principal.getAssignedFleetIds().contains(notification.getFleetId())) {
                return false;
            }
        }
        return true;
    }

    private void removeSubscription(UUID userId, ClientSubscription sub) {
        CopyOnWriteArrayList<ClientSubscription> list = subscriptions.get(userId);
        if (list != null) {
            list.remove(sub);
            if (list.isEmpty()) {
                subscriptions.remove(userId, list);
            }
        }
    }

    private record ClientSubscription(UserPrincipal principal, SseEmitter emitter) {}
}
