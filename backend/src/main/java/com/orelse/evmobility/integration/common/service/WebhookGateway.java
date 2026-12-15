package com.orelse.evmobility.integration.common.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.orelse.evmobility.exception.BadRequestException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Set;

/** Shared verify → parse → validate steps for inbound webhooks. */
@Component
@RequiredArgsConstructor
public class WebhookGateway {

    private final ObjectMapper objectMapper;
    private final Validator validator;

    public <T> T verifyAndParse(String secret, String timestamp, String signature, String rawBody, Duration window, Class<T> type) {
        WebhookVerifier.verify(secret, timestamp, signature, rawBody, window);
        T payload;
        try {
            payload = objectMapper.readValue(rawBody, type);
        } catch (Exception e) {
            throw new BadRequestException("Malformed webhook payload.");
        }
        Set<ConstraintViolation<T>> violations = validator.validate(payload);
        if (!violations.isEmpty()) {
            ConstraintViolation<T> v = violations.iterator().next();
            throw new BadRequestException(v.getPropertyPath() + ": " + v.getMessage());
        }
        return payload;
    }
}
