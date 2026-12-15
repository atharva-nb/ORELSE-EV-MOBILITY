package com.orelse.evmobility.modules.workflow.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

/** Append-only status history shared by workflow entities (V14; UPDATE/DELETE blocked by trigger). */
@Entity
@Table(name = "workflow_history")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WorkflowHistory extends BaseEntity {
    @Column(name = "entity_type", nullable = false, length = 40)
    private String entityType;
    @Column(name = "entity_id", nullable = false)
    private UUID entityId;
    @Column(name = "from_status", length = 30)
    private String fromStatus;
    @Column(name = "to_status", nullable = false, length = 30)
    private String toStatus;
    @Column(name = "actor_user_id")
    private UUID actorUserId;
    @Column(name = "actor_type", nullable = false, length = 30)
    private String actorType;
    @Column(name = "comment", length = 2000)
    private String comment;
}
