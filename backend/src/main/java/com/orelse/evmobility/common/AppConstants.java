package com.orelse.evmobility.common;

public final class AppConstants {

    private AppConstants() {}

    public static final String DEFAULT_PAGE_NUMBER = "0";
    public static final String DEFAULT_PAGE_SIZE = "20";
    public static final String DEFAULT_SORT_BY = "createdAt";
    public static final String DEFAULT_SORT_DIRECTION = "desc";

    // Security Roles
    public static final String ROLE_SUPER_ADMIN = "SUPER_ADMIN";
    public static final String ROLE_FLEET_MANAGER = "FLEET_MANAGER";
    public static final String ROLE_OPERATOR = "OPERATOR";
    public static final String ROLE_DRIVER = "DRIVER";

    // Authority Prefixes
    public static final String AUTH_SUPER_ADMIN = "ROLE_SUPER_ADMIN";
    public static final String AUTH_FLEET_MANAGER = "ROLE_FLEET_MANAGER";
    public static final String AUTH_OPERATOR = "ROLE_OPERATOR";
    public static final String AUTH_DRIVER = "ROLE_DRIVER";

    // Integration Headers
    public static final String HEADER_IDEMPOTENCY_KEY = "Idempotency-Key";
    public static final String HEADER_WEBHOOK_SIGNATURE = "X-Webhook-Signature";
    public static final String HEADER_API_KEY = "X-API-Key";
}
