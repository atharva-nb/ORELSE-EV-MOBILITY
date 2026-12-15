package com.orelse.evmobility.modules.sessions.dto.request;

import com.orelse.evmobility.modules.sessions.entity.enums.AuthMethod;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StartSessionRequest {

    @NotNull(message = "Connector ID is required")
    private UUID connectorId;

    private UUID vehicleId;

    private UUID fleetId;

    @Builder.Default
    private AuthMethod authMethod = AuthMethod.APP_REMOTE;
}
