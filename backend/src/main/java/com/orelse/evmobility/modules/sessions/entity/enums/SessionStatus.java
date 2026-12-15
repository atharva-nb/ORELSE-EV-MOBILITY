package com.orelse.evmobility.modules.sessions.entity.enums;

public enum SessionStatus {
    REQUESTED,
    STARTING,
    IN_PROGRESS,
    STOPPING,
    COMPLETED,
    FAILED,
    CANCELLED,
    /** V3: command accepted by CMS, waiting for the CMS start event. */
    START_PENDING,
    /** V3: stop command accepted, waiting for the CMS stop event. */
    STOP_PENDING,
    /** V3: outcome unknown; an operator must reconcile with the CMS. No billing until resolved. */
    NEEDS_RECONCILIATION
}
