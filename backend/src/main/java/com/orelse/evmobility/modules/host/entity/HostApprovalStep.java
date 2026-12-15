package com.orelse.evmobility.modules.host.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "host_approval_steps")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HostApprovalStep extends BaseEntity {
    @Column(name = "application_id", nullable = false)
    private UUID applicationId;
    @Column(name = "track", nullable = false)
    private String track;
    @Column(name = "status", nullable = false)
    private String status;
    @Column(name = "discom_request_id")
    private UUID discomRequestId;
    @Column(name = "evidence_document_id")
    private UUID evidenceDocumentId;
    @Column(name = "decided_by")
    private UUID decidedBy;
    @Column(name = "decided_at")
    private Instant decidedAt;
    @Column(name = "comment")
    private String comment;
}
