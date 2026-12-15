package com.orelse.evmobility.modules.discom.service;

import com.orelse.evmobility.modules.discom.entity.DiscomOfficer;
import com.orelse.evmobility.modules.discom.entity.DiscomOfficerRegion;
import com.orelse.evmobility.modules.discom.entity.DiscomRegion;
import com.orelse.evmobility.modules.discom.repository.DiscomOfficerRegionRepository;
import com.orelse.evmobility.modules.discom.repository.DiscomOfficerRepository;
import com.orelse.evmobility.modules.discom.repository.DiscomRegionRepository;
import com.orelse.evmobility.security.DiscomRegionScopeProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Database-backed DISCOM region scope (Phase 3): the regions assigned to the user's active officer
 * records, plus every descendant region. Replaces the fail-closed placeholder.
 */
@Component
@Primary
@RequiredArgsConstructor
public class DbDiscomRegionScopeProvider implements DiscomRegionScopeProvider {

    private final DiscomOfficerRepository officerRepository;
    private final DiscomOfficerRegionRepository officerRegionRepository;
    private final DiscomRegionRepository regionRepository;

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> assignedRegionIds(UUID userId) {
        List<DiscomOfficer> officers = officerRepository.findByUserIdAndActiveTrue(userId);
        if (officers.isEmpty()) {
            return Set.of();
        }
        Set<UUID> roots = new HashSet<>();
        for (DiscomOfficerRegion r : officerRegionRepository.findByOfficerIdIn(officers.stream().map(DiscomOfficer::getId).toList())) {
            roots.add(r.getRegionId());
        }
        List<DiscomRegion> regions = regionRepository.findByDiscomIdIn(officers.stream().map(DiscomOfficer::getDiscomId).toList());
        Map<UUID, List<UUID>> children = new HashMap<>();
        Set<UUID> known = new HashSet<>();
        for (DiscomRegion region : regions) {
            known.add(region.getId());
            if (region.getParentId() != null) {
                children.computeIfAbsent(region.getParentId(), k -> new ArrayList<>()).add(region.getId());
            }
        }
        Set<UUID> result = new HashSet<>();
        Deque<UUID> queue = new ArrayDeque<>();
        roots.stream().filter(known::contains).forEach(queue::add);
        while (!queue.isEmpty()) {
            UUID id = queue.poll();
            if (result.add(id)) {
                queue.addAll(children.getOrDefault(id, List.of()));
            }
        }
        return result;
    }

    /** DISCOMs the user is an active officer of. */
    @Transactional(readOnly = true)
    public Set<UUID> officerDiscomIds(UUID userId) {
        Set<UUID> ids = new HashSet<>();
        officerRepository.findByUserIdAndActiveTrue(userId).forEach(o -> ids.add(o.getDiscomId()));
        return ids;
    }
}
