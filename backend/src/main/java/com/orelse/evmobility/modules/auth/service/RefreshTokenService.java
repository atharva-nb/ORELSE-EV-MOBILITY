package com.orelse.evmobility.modules.auth.service;

import com.orelse.evmobility.modules.auth.entity.RefreshToken;
import com.orelse.evmobility.modules.auth.repository.RefreshTokenRepository;
import com.orelse.evmobility.security.JwtTokenProvider;
import com.orelse.evmobility.security.UserPrincipal;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Issues, rotates and revokes refresh tokens. Only the token id (jti) is persisted.
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    public static final String REASON_ROTATED = "ROTATED";
    public static final String REASON_LOGOUT = "LOGOUT";
    public static final String REASON_REUSE = "REUSE_DETECTED";
    public static final String REASON_ACCOUNT_DISABLED = "ACCOUNT_DISABLED";

    private final RefreshTokenRepository repository;
    private final JwtTokenProvider tokenProvider;

    /** Outcome of checking a presented refresh token. */
    public enum Check { VALID, LEGACY_UNTRACKED, REVOKED_OR_UNKNOWN }

    @Transactional
    public String issue(UserPrincipal principal) {
        JwtTokenProvider.IssuedRefreshToken issued = tokenProvider.issueRefreshToken(principal);
        repository.save(RefreshToken.builder()
                .tokenId(issued.tokenId())
                .userId(principal.getId())
                .issuedAt(Instant.now())
                .expiresAt(issued.expiresAt())
                .build());
        return issued.token();
    }

    /**
     * Checks a verified refresh-token claim set. A revoked token being presented again is
     * treated as possible theft: every refresh token of that user is revoked.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Check check(Claims claims) {
        String tokenId = claims.getId();
        if (tokenId == null) {
            // Issued before V11 (no jti). Accepted once: its fingerprint is recorded as rotated or
            // revoked afterwards, so presenting it again is treated like reuse of a rotated token.
            Optional<RefreshToken> seen = repository.findByTokenId(legacyFingerprint(claims));
            if (seen.isEmpty()) {
                return Check.LEGACY_UNTRACKED;
            }
            repository.revokeAllForUser(seen.get().getUserId(), Instant.now(), REASON_REUSE);
            return Check.REVOKED_OR_UNKNOWN;
        }
        Optional<RefreshToken> stored = repository.findByTokenId(tokenId);
        if (stored.isEmpty()) {
            return Check.REVOKED_OR_UNKNOWN;
        }
        RefreshToken token = stored.get();
        if (!token.isActive(Instant.now())) {
            if (token.getRevokedAt() != null) {
                repository.revokeAllForUser(token.getUserId(), Instant.now(), REASON_REUSE);
            }
            return Check.REVOKED_OR_UNKNOWN;
        }
        return Check.VALID;
    }

    @Transactional
    public void markRotated(Claims claims, String newToken) {
        String newId = tokenProvider.parseClaims(newToken).map(Claims::getId).orElse(null);
        if (claims.getId() == null) {
            recordLegacy(claims, REASON_ROTATED, newId);
            return;
        }
        repository.findByTokenId(claims.getId()).ifPresent(t -> {
            t.setRevokedAt(Instant.now());
            t.setRevokedReason(REASON_ROTATED);
            t.setReplacedByTokenId(newId);
            repository.save(t);
        });
    }

    /** Revokes one refresh token if it belongs to the given user. */
    @Transactional
    public void revoke(String rawRefreshToken, UUID userId, String reason) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        Optional<Claims> parsed = tokenProvider.parseClaims(rawRefreshToken)
                .filter(c -> userId.toString().equals(c.getSubject()) && tokenProvider.isRefreshToken(c));
        if (parsed.isPresent() && parsed.get().getId() == null) {
            if (repository.findByTokenId(legacyFingerprint(parsed.get())).isEmpty()) {
                recordLegacy(parsed.get(), reason, null);
            }
            return;
        }
        parsed.filter(c -> c.getId() != null)
                .flatMap(c -> repository.findByTokenId(c.getId()))
                .filter(t -> t.getRevokedAt() == null)
                .ifPresent(t -> {
                    t.setRevokedAt(Instant.now());
                    t.setRevokedReason(reason);
                    repository.save(t);
                });
    }

    /**
     * Identifier for a pre-V11 refresh token: a SHA-256 digest of its subject, issue and expiry
     * times (never the token itself), truncated to fit token_id.
     */
    static String legacyFingerprint(Claims claims) {
        String material = claims.getSubject() + "|" + claims.getIssuedAt().getTime() + "|" + claims.getExpiration().getTime();
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(material.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return "legacy-" + java.util.HexFormat.of().formatHex(digest).substring(0, 56);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void recordLegacy(Claims claims, String reason, String replacedBy) {
        repository.save(RefreshToken.builder()
                .tokenId(legacyFingerprint(claims))
                .userId(UUID.fromString(claims.getSubject()))
                .issuedAt(claims.getIssuedAt().toInstant())
                .expiresAt(claims.getExpiration().toInstant())
                .revokedAt(Instant.now())
                .revokedReason(reason)
                .replacedByTokenId(replacedBy)
                .build());
    }

    @Transactional
    public int revokeAll(UUID userId, String reason) {
        return repository.revokeAllForUser(userId, Instant.now(), reason);
    }
}
