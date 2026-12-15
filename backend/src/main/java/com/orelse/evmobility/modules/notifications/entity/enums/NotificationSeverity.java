package com.orelse.evmobility.modules.notifications.entity.enums;

public enum NotificationSeverity {
    INFO(1),
    WARNING(2),
    CRITICAL(3);

    private final int level;

    NotificationSeverity(int level) {
        this.level = level;
    }

    public int getLevel() {
        return level;
    }

    public boolean meetsMinimum(NotificationSeverity minimum) {
        if (minimum == null) return true;
        return this.level >= minimum.level;
    }
}
