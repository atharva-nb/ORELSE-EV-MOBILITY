package com.orelse.evmobility.modules.auth.dto.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssignUserAccessRequest {

    private UUID organizationId;
    private Set<String> roles;
    private Set<UUID> assignedSiteIds;
    private Set<UUID> assignedFleetIds;
}
