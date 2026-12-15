package com.orelse.evmobility.security;

import java.util.Set;
import java.util.UUID;

/**
 * Resolves the DISCOM regions a DISCOM officer is assigned to. Phase 3 supplies the
 * database-backed implementation; until then {@link NoDiscomRegionScopeProvider} grants none.
 */
public interface DiscomRegionScopeProvider {
    Set<UUID> assignedRegionIds(UUID userId);
}
