package com.orelse.evmobility.exception;

public class IntegrationException extends RuntimeException {
    private final String systemName;

    public IntegrationException(String systemName, String message) {
        super(String.format("[%s Integration Error] %s", systemName, message));
        this.systemName = systemName;
    }

    public IntegrationException(String systemName, String message, Throwable cause) {
        super(String.format("[%s Integration Error] %s", systemName, message), cause);
        this.systemName = systemName;
    }

    public String getSystemName() {
        return systemName;
    }
}
