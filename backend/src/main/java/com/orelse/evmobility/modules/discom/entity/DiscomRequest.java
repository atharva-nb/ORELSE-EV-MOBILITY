package com.orelse.evmobility.modules.discom.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "discom_requests")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiscomRequest extends BaseEntity {

    @Column(name = "request_number", nullable = false, length = 40)
    private String requestNumber;
    @Column(name = "discom_id", nullable = false)
    private UUID discomId;
    @Column(name = "region_id", nullable = false)
    private UUID regionId;
    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;
    @Column(name = "site_id")
    private UUID siteId;
    @Column(name = "connection_id")
    private UUID connectionId;
    @Column(name = "request_type_code", nullable = false, length = 50)
    private String requestTypeCode;
    @Column(name = "title", nullable = false, length = 200)
    private String title;
    @Column(name = "description", length = 4000)
    private String description;
    @Column(name = "requested_load_kw", precision = 12, scale = 3)
    private BigDecimal requestedLoadKw;
    @Builder.Default
    @Column(name = "status", nullable = false, length = 20)
    private String status = "DRAFT";
    @Column(name = "external_reference", length = 100)
    private String externalReference;
    @Column(name = "submitted_at")
    private Instant submittedAt;
    @Column(name = "decided_at")
    private Instant decidedAt;
    @Column(name = "decided_by")
    private UUID decidedBy;
    @Column(name = "decision_comment", length = 2000)
    private String decisionComment;
    @Column(name = "created_by", nullable = false)
    private UUID createdBy;
}
