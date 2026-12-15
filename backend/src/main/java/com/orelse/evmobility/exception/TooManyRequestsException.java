package com.orelse.evmobility.exception;

import lombok.Getter;

/** 429: a rate limit was exceeded. Carries the number of seconds until a retry may succeed. */
@Getter
public class TooManyRequestsException extends RuntimeException {
    private final long retryAfterSeconds;

    public TooManyRequestsException(String message, long retryAfterSeconds) {
        super(message);
        this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
    }
}
