package com.orelse.evmobility.modules.sessions.dto.request;

import com.orelse.evmobility.modules.sessions.entity.enums.StopReason;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StopSessionRequest {

    @Builder.Default
    private StopReason reason = StopReason.USER_STOP;
}
