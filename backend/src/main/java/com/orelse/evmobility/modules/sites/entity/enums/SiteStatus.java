package com.orelse.evmobility.modules.sites.entity.enums;

public enum SiteStatus {
    ACTIVE,
    MAINTENANCE,
    DECOMMISSIONED,
    /** Host site being installed: not public, no charging until activated by the host lifecycle guard. */
    COMMISSIONING
}
