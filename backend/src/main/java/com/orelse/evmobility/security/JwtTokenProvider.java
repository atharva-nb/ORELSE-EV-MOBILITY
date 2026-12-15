package com.orelse.evmobility.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SecurityException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

/**
 * Issues and validates JWTs.
 *
 * <p>Access and refresh tokens are distinguished by the {@code typ} claim so a refresh token
 * can never be used as a bearer access token. Refresh tokens also carry a {@code jti}
 * tracked in {@code refresh_tokens} for rotation and revocation.
 *
 * <p>Tokens issued before this change have no {@code typ}. To avoid logging everyone out,
 * they are classified by lifetime until they expire: a lifetime up to the configured access
 * expiry is an access token, a longer lifetime is a refresh token.
 */
@Component
@Slf4j
public class JwtTokenProvider {

    public static final String CLAIM_TOKEN_TYPE = "typ";
    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";

    private final SecretKey key;
    private final long jwtExpirationMs;
    private final long refreshExpirationMs;

    public JwtTokenProvider(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-ms:86400000}") long jwtExpirationMs,
            @Value("${app.jwt.refresh-expiration-ms:604800000}") long refreshExpirationMs) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("app.jwt.secret is not configured (set the JWT_SECRET environment variable).");
        }
        byte[] keyBytes = Decoders.BASE64.decode(secret);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("app.jwt.secret must decode to at least 256 bits.");
        }
        this.key = Keys.hmacShaKeyFor(keyBytes);
        this.jwtExpirationMs = jwtExpirationMs;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    /** A newly issued refresh token and the identifier stored for revocation. */
    public record IssuedRefreshToken(String token, String tokenId, Instant expiresAt) {
    }

    public String generateAccessToken(Authentication authentication) {
        UserPrincipal userPrincipal = (UserPrincipal) authentication.getPrincipal();
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + jwtExpirationMs);

        JwtBuilder builder = Jwts.builder()
                .subject(userPrincipal.getId().toString())
                .claim(CLAIM_TOKEN_TYPE, TYPE_ACCESS)
                .claim("email", userPrincipal.getEmail())
                .claim("fullName", userPrincipal.getFullName())
                .claim("roles", String.join(",", userPrincipal.getRoleNames()))
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(key);

        if (userPrincipal.getOrganizationId() != null) {
            builder.claim("organizationId", userPrincipal.getOrganizationId().toString());
        }
        return builder.compact();
    }

    public IssuedRefreshToken issueRefreshToken(UserPrincipal userPrincipal) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + refreshExpirationMs);
        String tokenId = UUID.randomUUID().toString();
        String token = Jwts.builder()
                .subject(userPrincipal.getId().toString())
                .id(tokenId)
                .claim(CLAIM_TOKEN_TYPE, TYPE_REFRESH)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(key)
                .compact();
        return new IssuedRefreshToken(token, tokenId, expiryDate.toInstant());
    }

    /** Parses and verifies a token; empty when the signature, format or expiry is invalid. */
    public Optional<Claims> parseClaims(String token) {
        try {
            return Optional.of(Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload());
        } catch (SecurityException | MalformedJwtException ex) {
            log.warn("Invalid JWT signature or format");
        } catch (ExpiredJwtException ex) {
            log.debug("Expired JWT token");
        } catch (UnsupportedJwtException ex) {
            log.warn("Unsupported JWT token");
        } catch (IllegalArgumentException ex) {
            log.warn("Empty JWT claims string");
        }
        return Optional.empty();
    }

    public boolean isAccessToken(Claims claims) {
        Object type = claims.get(CLAIM_TOKEN_TYPE);
        if (type != null) {
            return TYPE_ACCESS.equals(type);
        }
        return lifetimeMs(claims) <= jwtExpirationMs; // legacy token without typ
    }

    public boolean isRefreshToken(Claims claims) {
        Object type = claims.get(CLAIM_TOKEN_TYPE);
        if (type != null) {
            return TYPE_REFRESH.equals(type);
        }
        return lifetimeMs(claims) > jwtExpirationMs; // legacy token without typ
    }

    public String getUserIdFromToken(String token) {
        return parseClaims(token).map(Claims::getSubject)
                .orElseThrow(() -> new JwtException("Invalid token"));
    }

    public boolean validateToken(String token) {
        return parseClaims(token).isPresent();
    }

    private static long lifetimeMs(Claims claims) {
        if (claims.getIssuedAt() == null || claims.getExpiration() == null) {
            return Long.MAX_VALUE;
        }
        return claims.getExpiration().getTime() - claims.getIssuedAt().getTime();
    }
}
