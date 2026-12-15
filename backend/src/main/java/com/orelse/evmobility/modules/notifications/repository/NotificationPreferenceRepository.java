package com.orelse.evmobility.modules.notifications.repository;

import com.orelse.evmobility.modules.notifications.entity.NotificationPreference;
import com.orelse.evmobility.modules.notifications.entity.enums.NotificationCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, UUID> {

    List<NotificationPreference> findByOrganizationIdOrderByCategoryAsc(UUID organizationId);

    Optional<NotificationPreference> findByOrganizationIdAndCategory(UUID organizationId, NotificationCategory category);
}
