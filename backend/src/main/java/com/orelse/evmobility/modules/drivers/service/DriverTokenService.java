package com.orelse.evmobility.modules.drivers.service;

import com.orelse.evmobility.modules.drivers.entity.DriverAuthToken;
import com.orelse.evmobility.modules.drivers.repository.DriverAuthTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Optional;
import java.util.UUID;

/**
 * Issues the opaque identifier (OCPP idTag, max 20 chars) that ORELSE sends to the CMS for a user.
 * The internal user id is never sent to the CMS.
 */
@Service
@RequiredArgsConstructor
public class DriverTokenService {

    private static final char[] ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final DriverAuthTokenRepository repository;

    @Transactional
    public String appIdTag(UUID userId) {
        return repository.findFirstByUserIdAndTokenTypeAndStatus(userId, "APP", "ACTIVE")
                .map(DriverAuthToken::getCmsIdTag)
                .orElseGet(() -> repository.save(DriverAuthToken.builder()
                        .userId(userId).tokenType("APP").status("ACTIVE").cmsIdTag(newTag()).build()).getCmsIdTag());
    }

    @Transactional(readOnly = true)
    public Optional<UUID> resolveUser(String idTag) {
        if (idTag == null || idTag.isBlank()) return Optional.empty();
        return repository.findByCmsIdTag(idTag.trim()).filter(t -> "ACTIVE".equals(t.getStatus())).map(DriverAuthToken::getUserId);
    }

    static String newTag() {
        StringBuilder sb = new StringBuilder("OR");
        for (int i = 0; i < 18; i++) sb.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]);
        return sb.toString();
    }
}
