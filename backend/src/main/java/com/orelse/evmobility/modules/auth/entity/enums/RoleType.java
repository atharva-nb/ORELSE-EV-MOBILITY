package com.orelse.evmobility.modules.auth.entity.enums;

public enum RoleType {
    SUPER_ADMIN,
    ORGANIZATION_ADMIN,
    CPO_ADMIN,
    SITE_MANAGER,
    EV_OPERATOR,
    FLEET_MANAGER,
    FINANCE_VIEWER,
    AUDITOR,
    /** Legacy alias of EV_OPERATOR, normalized by UserPrincipal.normalizeRoleName. */
    OPERATOR,
    HOST,
    DISCOM_OFFICER,
    DRIVER
}
