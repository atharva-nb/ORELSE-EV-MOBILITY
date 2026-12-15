package com.orelse.evmobility.integration.common.service;

import com.orelse.evmobility.integration.common.entity.InboundEvent;
import com.orelse.evmobility.integration.common.repository.InboundEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/** Records every inbound event once. A duplicate (same source + event id) is detected and not processed again. */
@Service
@RequiredArgsConstructor
public class InboundEventService {

    private final InboundEventRepository repository;

    /** Event id from the provider, or a hash of the payload when the provider sends none. */
    public static String eventKey(String providedId, String eventType, String rawBody) {
        return providedId != null && !providedId.isBlank() ? providedId.trim() : eventType + ":" + WebhookVerifier.sha256(rawBody);
    }

    /** @return true when this is the first time the event is seen (caller should process it). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean register(String source, String eventKey, String eventType, String rawBody) {
        java.util.Optional<InboundEvent> existing = repository.findBySourceAndExternalEventId(source, eventKey);
        if (existing.isPresent()) {
            InboundEvent e = existing.get();
            if (!"FAILED".equals(e.getStatus())) return false;
            // A redelivery of an event that failed processing is allowed to run again.
            e.setStatus("PROCESSED");
            e.setError(null);
            repository.save(e);
            return true;
        }
        try {
            repository.saveAndFlush(InboundEvent.builder()
                    .source(source).externalEventId(eventKey).eventType(eventType)
                    .payloadHash(WebhookVerifier.sha256(rawBody)).receivedAt(Instant.now()).status("PROCESSED").build());
            return true;
        } catch (DataIntegrityViolationException race) {
            return false;
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(String source, String eventKey, String error) {
        repository.findBySourceAndExternalEventId(source, eventKey)
                .ifPresent(e -> {
                    e.setStatus("FAILED");
                    e.setError(error == null ? null : error.substring(0, Math.min(500, error.length())));
                    repository.save(e);
                });
    }
}
