package com.orelse.evmobility.modules.notifications.service.impl;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.auth.repository.OrganizationRepository;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.entity.enums.ChargerStatus;
import com.orelse.evmobility.modules.chargers.repository.ChargerRepository;
import com.orelse.evmobility.modules.notifications.dto.request.NotificationEmitRequest;
import com.orelse.evmobility.modules.notifications.dto.request.UpdateNotificationPreferenceRequest;
import com.orelse.evmobility.modules.notifications.dto.response.NotificationPreferenceResponse;
import com.orelse.evmobility.modules.notifications.dto.response.NotificationResponse;
import com.orelse.evmobility.modules.notifications.entity.Notification;
import com.orelse.evmobility.modules.notifications.entity.NotificationPreference;
import com.orelse.evmobility.modules.notifications.entity.NotificationUserState;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationCategory;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationSeverity;
import com.orelse.evmobility.modules.notifications.repository.NotificationPreferenceRepository;
import com.orelse.evmobility.modules.notifications.repository.NotificationRepository;
import com.orelse.evmobility.modules.notifications.repository.NotificationUserStateRepository;
import com.orelse.evmobility.modules.notifications.service.NotificationService;
import com.orelse.evmobility.modules.notifications.service.NotificationSseService;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationServiceImpl implements NotificationService {

    private static final UUID DUMMY_UUID = UUID.fromString("00000000-0000-0000-0000-000000000000");
    private static final int DEFAULT_OFFLINE_THRESHOLD_SECONDS = 180;
    private static final List<NotificationCategory> CONFIGURABLE_CATEGORIES = List.of(
            NotificationCategory.CHARGER_OFFLINE,
            NotificationCategory.CHARGER_FAULT,
            NotificationCategory.SESSION_COMPLETED,
            NotificationCategory.INTEGRATION_FAILURE
    );

    private final NotificationRepository notificationRepository;
    private final NotificationUserStateRepository userStateRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final OrganizationRepository organizationRepository;
    private final ChargerRepository chargerRepository;
    private final AccessControlService accessControlService;
    private final NotificationSseService sseService;
    private final AuditLogService auditLogService;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> getNotifications(
            NotificationCategory category,
            NotificationSeverity severity,
            Boolean unreadOnly,
            UUID requestedOrganizationId,
            Pageable pageable) {
        ScopeContext ctx = buildScopeContext(requestedOrganizationId);
        if (ctx.isEmpty()) {
            return PageResponse.from(new PageImpl<>(Collections.emptyList(), pageable, 0));
        }

        Page<Notification> page = notificationRepository.findScopedNotifications(
                ctx.organizationId(),
                ctx.userId(),
                ctx.allowedPermissions(),
                ctx.driverOnly(),
                ctx.useSiteFilter(),
                ctx.siteFilterParam(),
                ctx.useFleetFilter(),
                ctx.fleetFilterParam(),
                category,
                severity,
                Boolean.TRUE.equals(unreadOnly),
                pageable
        );

        Map<UUID, NotificationUserState> stateMap = loadStateMap(ctx.userId(), page.getContent());
        Page<NotificationResponse> mapped = page.map(n -> mapToResponse(n, stateMap.get(n.getId())));
        return PageResponse.from(mapped);
    }

    @Override
    @Transactional(readOnly = true)
    public long getUnreadCount() {
        ScopeContext ctx = buildScopeContext(null);
        if (ctx.isEmpty()) {
            return 0L;
        }
        return notificationRepository.countUnreadScopedNotifications(
                ctx.organizationId(),
                ctx.userId(),
                ctx.allowedPermissions(),
                ctx.driverOnly(),
                ctx.useSiteFilter(),
                ctx.siteFilterParam(),
                ctx.useFleetFilter(),
                ctx.fleetFilterParam()
        );
    }

    @Override
    @Transactional
    public NotificationResponse markAsRead(UUID notificationId) {
        return updateReadStatus(notificationId, true);
    }

    @Override
    @Transactional
    public NotificationResponse markAsUnread(UUID notificationId) {
        return updateReadStatus(notificationId, false);
    }

    @Override
    @Transactional
    public int markAllAsRead() {
        ScopeContext ctx = buildScopeContext(null);
        if (ctx.isEmpty()) {
            return 0;
        }
        List<Notification> unread = notificationRepository.findAllUnreadScopedNotifications(
                ctx.organizationId(),
                ctx.userId(),
                ctx.allowedPermissions(),
                ctx.driverOnly(),
                ctx.useSiteFilter(),
                ctx.siteFilterParam(),
                ctx.useFleetFilter(),
                ctx.fleetFilterParam()
        );
        if (unread.isEmpty()) {
            return 0;
        }

        Map<UUID, NotificationUserState> existing = loadStateMap(ctx.userId(), unread);
        Instant now = Instant.now();
        List<NotificationUserState> toSave = new ArrayList<>();

        for (Notification n : unread) {
            NotificationUserState state = existing.get(n.getId());
            if (state == null) {
                state = NotificationUserState.builder()
                        .notification(n)
                        .userId(ctx.userId())
                        .build();
            }
            state.setIsRead(true);
            state.setReadAt(now);
            toSave.add(state);
        }
        userStateRepository.saveAll(toSave);
        return toSave.size();
    }

    @Override
    @Transactional
    public List<NotificationPreferenceResponse> getPreferences(UUID requestedOrganizationId) {
        UUID orgId = resolvePreferenceOrgId(requestedOrganizationId);
        ensureOrganizationExists(orgId);

        List<NotificationPreference> existing = preferenceRepository.findByOrganizationIdOrderByCategoryAsc(orgId);
        Map<NotificationCategory, NotificationPreference> byCategory = new EnumMap<>(NotificationCategory.class);
        for (NotificationPreference pref : existing) {
            byCategory.put(pref.getCategory(), pref);
        }

        List<NotificationPreference> missing = new ArrayList<>();
        for (NotificationCategory category : CONFIGURABLE_CATEGORIES) {
            if (!byCategory.containsKey(category)) {
                missing.add(NotificationPreference.builder()
                        .organizationId(orgId)
                        .category(category)
                        .enabled(true)
                        .minSeverity(NotificationSeverity.INFO)
                        .offlineThresholdSeconds(DEFAULT_OFFLINE_THRESHOLD_SECONDS)
                        .build());
            }
        }
        if (!missing.isEmpty()) {
            for (NotificationPreference saved : preferenceRepository.saveAll(missing)) {
                byCategory.put(saved.getCategory(), saved);
            }
        }

        return CONFIGURABLE_CATEGORIES.stream()
                .map(byCategory::get)
                .filter(Objects::nonNull)
                .map(this::mapPreference)
                .toList();
    }

    @Override
    @Transactional
    public NotificationPreferenceResponse updatePreference(UpdateNotificationPreferenceRequest request) {
        UserPrincipal principal = accessControlService.getCurrentPrincipal();
        UUID orgId = resolvePreferenceOrgId(request.getOrganizationId());
        ensureOrganizationExists(orgId);

        NotificationPreference preference = preferenceRepository
                .findByOrganizationIdAndCategory(orgId, request.getCategory())
                .orElseGet(() -> NotificationPreference.builder()
                        .organizationId(orgId)
                        .category(request.getCategory())
                        .build());

        preference.setEnabled(request.getEnabled());
        preference.setMinSeverity(request.getMinSeverity());
        preference.setOfflineThresholdSeconds(request.getOfflineThresholdSeconds());
        preference.setUpdatedBy(principal.getId());

        NotificationPreference saved = preferenceRepository.save(preference);

        auditLogService.logCurrentActor(
                "NOTIFICATION_PREFERENCE_UPDATED",
                "NOTIFICATION_PREFERENCE",
                saved.getId().toString(),
                "SUCCESS",
                String.format("Updated %s preference for org %s (enabled=%s, minSeverity=%s, offlineThreshold=%ds)",
                        saved.getCategory(), orgId, saved.getEnabled(), saved.getMinSeverity(), saved.getOfflineThresholdSeconds())
        );

        return mapPreference(saved);
    }

    @Override
    @Transactional
    public Notification emit(NotificationEmitRequest request) {
        if (request == null || request.getCategory() == null || request.getRequiredPermission() == null) {
            return null;
        }

        NotificationSeverity effectiveSeverity = request.getSeverity() != null ? request.getSeverity() : NotificationSeverity.INFO;
        if (!isAllowedByPreferences(request.getOrganizationId(), request.getCategory(), effectiveSeverity)) {
            return null;
        }

        Notification notification = Notification.builder()
                .organizationId(request.getOrganizationId())
                .siteId(request.getSiteId())
                .fleetId(request.getFleetId())
                .targetUserId(request.getTargetUserId())
                .category(request.getCategory())
                .severity(effectiveSeverity)
                .title(truncate(request.getTitle(), 200))
                .message(request.getMessage() != null ? request.getMessage() : "")
                .referenceType(request.getReferenceType())
                .referenceId(request.getReferenceId())
                .requiredPermission(request.getRequiredPermission())
                .build();

        Notification saved = notificationRepository.save(notification);
        publishAfterCommit(saved);
        return saved;
    }

    @Override
    @Transactional
    public void notifyChargerOffline(Charger charger, String reason) {
        if (charger == null) return;
        Site site = charger.getStation() != null ? charger.getStation().getSite() : null;
        UUID orgId = (site != null && site.getOrganization() != null) ? site.getOrganization().getId() : null;
        UUID siteId = site != null ? site.getId() : null;
        String siteLabel = site != null ? site.getName() : "Unknown Hub";

        emit(NotificationEmitRequest.builder()
                .organizationId(orgId)
                .siteId(siteId)
                .category(NotificationCategory.CHARGER_OFFLINE)
                .severity(NotificationSeverity.WARNING)
                .title("Charger Offline: " + charger.getCmsChargerId())
                .message(String.format("Charger %s at %s went OFFLINE. %s",
                        charger.getCmsChargerId(), siteLabel, reason != null ? reason : ""))
                .referenceType("CHARGER")
                .referenceId(charger.getId().toString())
                .requiredPermission("CHARGER_VIEW")
                .build());
    }

    @Override
    @Transactional
    public void notifyChargerFault(Charger charger, String reason) {
        if (charger == null) return;
        Site site = charger.getStation() != null ? charger.getStation().getSite() : null;
        UUID orgId = (site != null && site.getOrganization() != null) ? site.getOrganization().getId() : null;
        UUID siteId = site != null ? site.getId() : null;
        String siteLabel = site != null ? site.getName() : "Unknown Hub";

        emit(NotificationEmitRequest.builder()
                .organizationId(orgId)
                .siteId(siteId)
                .category(NotificationCategory.CHARGER_FAULT)
                .severity(NotificationSeverity.CRITICAL)
                .title("Charger Fault Alert: " + charger.getCmsChargerId())
                .message(String.format("Charger %s at %s entered FAULTED state. %s",
                        charger.getCmsChargerId(), siteLabel, reason != null ? reason : ""))
                .referenceType("CHARGER")
                .referenceId(charger.getId().toString())
                .requiredPermission("CHARGER_VIEW")
                .build());
    }

    @Override
    @Transactional
    public void notifyConnectorFault(Connector connector, String reason) {
        if (connector == null || connector.getCharger() == null) return;
        Charger charger = connector.getCharger();
        Site site = charger.getStation() != null ? charger.getStation().getSite() : null;
        UUID orgId = (site != null && site.getOrganization() != null) ? site.getOrganization().getId() : null;
        UUID siteId = site != null ? site.getId() : null;
        String siteLabel = site != null ? site.getName() : "Unknown Hub";

        emit(NotificationEmitRequest.builder()
                .organizationId(orgId)
                .siteId(siteId)
                .category(NotificationCategory.CHARGER_FAULT)
                .severity(NotificationSeverity.CRITICAL)
                .title(String.format("Connector Fault: %s #%d", charger.getCmsChargerId(), connector.getConnectorIndex()))
                .message(String.format("Connector #%d (%s) on charger %s at %s reported FAULTED. %s",
                        connector.getConnectorIndex(), connector.getType(), charger.getCmsChargerId(),
                        siteLabel, reason != null ? reason : ""))
                .referenceType("CONNECTOR")
                .referenceId(connector.getId().toString())
                .requiredPermission("CHARGER_VIEW")
                .build());
    }

    @Override
    @Transactional
    public void notifySessionCompleted(ChargingSession session) {
        if (session == null) return;
        Charger charger = session.getCharger();
        Site site = (charger != null && charger.getStation() != null) ? charger.getStation().getSite() : null;
        UUID orgId = (site != null && site.getOrganization() != null) ? site.getOrganization().getId() : null;
        UUID siteId = site != null ? site.getId() : null;
        UUID fleetId = session.getFleet() != null ? session.getFleet().getId() : null;
        UUID driverUserId = (fleetId == null && session.getUser() != null) ? session.getUser().getId() : null;
        BigDecimal energy = session.getTotalEnergyKwh() != null ? session.getTotalEnergyKwh() : BigDecimal.ZERO;

        emit(NotificationEmitRequest.builder()
                .organizationId(orgId)
                .siteId(siteId)
                .fleetId(fleetId)
                .targetUserId(driverUserId)
                .category(NotificationCategory.SESSION_COMPLETED)
                .severity(NotificationSeverity.INFO)
                .title("Charging Session Completed: " + session.getSessionCode())
                .message(String.format("Session %s completed on %s (%s kWh dispensed).",
                        session.getSessionCode(),
                        charger != null ? charger.getCmsChargerId() : "EVSE",
                        energy))
                .referenceType("CHARGING_SESSION")
                .referenceId(session.getId().toString())
                .requiredPermission("SESSION_VIEW")
                .build());
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyIntegrationFailure(
            UUID organizationId,
            UUID siteId,
            UUID fleetId,
            UUID targetUserId,
            String requiredPermission,
            String referenceType,
            String referenceId,
            String title,
            String message) {
        try {
            emit(NotificationEmitRequest.builder()
                    .organizationId(organizationId)
                    .siteId(siteId)
                    .fleetId(fleetId)
                    .targetUserId(targetUserId)
                    .category(NotificationCategory.INTEGRATION_FAILURE)
                    .severity(NotificationSeverity.CRITICAL)
                    .title(title)
                    .message(message)
                    .referenceType(referenceType)
                    .referenceId(referenceId)
                    .requiredPermission(requiredPermission != null ? requiredPermission : "FINANCE_VIEW")
                    .build());
        } catch (Exception ex) {
            log.warn("Unable to emit integration failure notification [{}]: {}", title, ex.getMessage());
        }
    }

    @Override
    @Transactional
    public void scanOfflineChargers() {
        List<Charger> onlineChargers = chargerRepository.findByConnectivityStatus(ChargerStatus.ONLINE);
        if (onlineChargers.isEmpty()) {
            return;
        }

        Instant now = Instant.now();
        Instant dedupeSince = now.minus(10, ChronoUnit.MINUTES);

        for (Charger charger : onlineChargers) {
            Instant lastHeartbeat = charger.getLastHeartbeatAt();
            if (lastHeartbeat == null) {
                continue;
            }
            Site site = charger.getStation() != null ? charger.getStation().getSite() : null;
            UUID orgId = (site != null && site.getOrganization() != null) ? site.getOrganization().getId() : null;
            int thresholdSeconds = resolveOfflineThresholdSeconds(orgId);

            if (lastHeartbeat.isBefore(now.minusSeconds(thresholdSeconds))) {
                charger.setConnectivityStatus(ChargerStatus.OFFLINE);
                chargerRepository.save(charger);

                boolean recentlyNotified = notificationRepository.existsByCategoryAndReferenceTypeAndReferenceIdAndCreatedAtAfter(
                        NotificationCategory.CHARGER_OFFLINE,
                        "CHARGER",
                        charger.getId().toString(),
                        dedupeSince
                );
                if (!recentlyNotified) {
                    notifyChargerOffline(charger, "Heartbeat exceeded " + thresholdSeconds + "s timeout threshold.");
                }
            }
        }
    }

    private NotificationResponse updateReadStatus(UUID notificationId, boolean read) {
        UserPrincipal principal = accessControlService.getCurrentPrincipal();
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", "id", notificationId));

        if (!sseService.canReceive(principal, notification)) {
            throw new AccessDeniedException("You are not authorized to access this notification.");
        }

        NotificationUserState state = userStateRepository.findByNotificationIdAndUserId(notificationId, principal.getId())
                .orElseGet(() -> NotificationUserState.builder()
                        .notification(notification)
                        .userId(principal.getId())
                        .build());

        state.setIsRead(read);
        state.setReadAt(read ? Instant.now() : null);
        NotificationUserState saved = userStateRepository.save(state);
        return mapToResponse(notification, saved);
    }

    private boolean isAllowedByPreferences(UUID organizationId, NotificationCategory category, NotificationSeverity severity) {
        if (organizationId == null || category == NotificationCategory.SYSTEM) {
            return true;
        }
        return preferenceRepository.findByOrganizationIdAndCategory(organizationId, category)
                .map(pref -> Boolean.TRUE.equals(pref.getEnabled()) && severity.meetsMinimum(pref.getMinSeverity()))
                .orElse(true);
    }

    private int resolveOfflineThresholdSeconds(UUID orgId) {
        if (orgId == null) {
            return DEFAULT_OFFLINE_THRESHOLD_SECONDS;
        }
        return preferenceRepository.findByOrganizationIdAndCategory(orgId, NotificationCategory.CHARGER_OFFLINE)
                .map(NotificationPreference::getOfflineThresholdSeconds)
                .orElse(DEFAULT_OFFLINE_THRESHOLD_SECONDS);
    }

    private UUID resolvePreferenceOrgId(UUID requestedOrganizationId) {
        UserPrincipal principal = accessControlService.getCurrentPrincipal();
        if (principal.isSuperAdmin()) {
            UUID target = requestedOrganizationId != null ? requestedOrganizationId : principal.getOrganizationId();
            if (target == null) {
                return organizationRepository.findAll().stream()
                        .findFirst()
                        .orElseThrow(() -> new ResourceNotFoundException("Organization", "default", "none"))
                        .getId();
            }
            return target;
        }
        return accessControlService.resolveOrganizationScope(requestedOrganizationId);
    }

    private void ensureOrganizationExists(UUID orgId) {
        if (!organizationRepository.existsById(orgId)) {
            throw new ResourceNotFoundException("Organization", "id", orgId);
        }
    }

    private void publishAfterCommit(Notification saved) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sseService.publish(saved);
                }
            });
        } else {
            sseService.publish(saved);
        }
    }

    private Map<UUID, NotificationUserState> loadStateMap(UUID userId, List<Notification> notifications) {
        if (notifications.isEmpty()) {
            return Collections.emptyMap();
        }
        List<UUID> ids = notifications.stream().map(Notification::getId).toList();
        Map<UUID, NotificationUserState> map = new HashMap<>();
        for (NotificationUserState state : userStateRepository.findByUserIdAndNotificationIdIn(userId, ids)) {
            map.put(state.getNotification().getId(), state);
        }
        return map;
    }

    private ScopeContext buildScopeContext(UUID requestedOrgId) {
        UserPrincipal principal = accessControlService.getCurrentPrincipal();
        UUID orgId = accessControlService.resolveOrganizationScope(requestedOrgId);
        boolean useSiteFilter = accessControlService.isSiteScoped(principal);
        boolean useFleetFilter = accessControlService.isFleetScoped(principal);
        boolean driverOnly = principal.isDriverOnly();

        return new ScopeContext(
                principal.getId(),
                orgId,
                principal.getPermissionNames(),
                driverOnly,
                useSiteFilter,
                principal.getAssignedSiteIds(),
                useFleetFilter,
                principal.getAssignedFleetIds()
        );
    }

    private NotificationResponse mapToResponse(Notification n, NotificationUserState state) {
        boolean isRead = state != null && Boolean.TRUE.equals(state.getIsRead());
        return NotificationResponse.builder()
                .id(n.getId())
                .organizationId(n.getOrganizationId())
                .siteId(n.getSiteId())
                .fleetId(n.getFleetId())
                .targetUserId(n.getTargetUserId())
                .category(n.getCategory())
                .severity(n.getSeverity())
                .title(n.getTitle())
                .message(n.getMessage())
                .referenceType(n.getReferenceType())
                .referenceId(n.getReferenceId())
                .requiredPermission(n.getRequiredPermission())
                .read(isRead)
                .readAt(state != null ? state.getReadAt() : null)
                .createdAt(n.getCreatedAt())
                .build();
    }

    private NotificationPreferenceResponse mapPreference(NotificationPreference p) {
        return NotificationPreferenceResponse.builder()
                .id(p.getId())
                .organizationId(p.getOrganizationId())
                .category(p.getCategory())
                .enabled(Boolean.TRUE.equals(p.getEnabled()))
                .minSeverity(p.getMinSeverity())
                .offlineThresholdSeconds(p.getOfflineThresholdSeconds())
                .updatedAt(p.getUpdatedAt())
                .build();
    }

    private String truncate(String value, int maxLen) {
        if (value == null) return "";
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }

    private record ScopeContext(
            UUID userId,
            UUID organizationId,
            Set<String> allowedPermissions,
            boolean driverOnly,
            boolean useSiteFilter,
            Set<UUID> allowedSiteIds,
            boolean useFleetFilter,
            Set<UUID> allowedFleetIds
    ) {
        boolean isEmpty() {
            return allowedPermissions.isEmpty()
                    || (useSiteFilter && allowedSiteIds.isEmpty())
                    || (useFleetFilter && allowedFleetIds.isEmpty());
        }

        Collection<UUID> siteFilterParam() {
            return (useSiteFilter && !allowedSiteIds.isEmpty()) ? allowedSiteIds : List.of(DUMMY_UUID);
        }

        Collection<UUID> fleetFilterParam() {
            return (useFleetFilter && !allowedFleetIds.isEmpty()) ? allowedFleetIds : List.of(DUMMY_UUID);
        }
    }
}
