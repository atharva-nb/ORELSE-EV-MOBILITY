package com.orelse.evmobility.modules.sessions.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "session_commands")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SessionCommand extends com.orelse.evmobility.common.BaseEntity {
    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "command_type", nullable = false, length = 20)
    private String commandType;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "cms_command_id", length = 100)
    private String cmsCommandId;

    @Column(name = "requested_by")
    private UUID requestedBy;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    @Column(name = "response_at")
    private Instant responseAt;

    @Column(name = "response_message", length = 500)
    private String responseMessage;
}
