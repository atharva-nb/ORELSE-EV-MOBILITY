package com.orelse.evmobility.security.ratelimit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;

/** Per-IP limits on the unauthenticated authentication endpoints. Runs before Spring Security. */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiter limiter;
    private final RateLimitProperties props;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !props.isEnabled() || bucketFor(request.getMethod(), request.getRequestURI()) == null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String bucket = bucketFor(request.getMethod(), request.getRequestURI());
        RateLimitProperties.Limit limit = switch (bucket) {
            case "login" -> props.getLoginPerIp();
            case "refresh" -> props.getRefreshPerIp();
            case "stations" -> props.getPublicStationsPerIp();
            case "driver-register" -> props.getDriverRegisterPerIp();
            default -> props.getInvitationPublicPerIp();
        };
        String ip = clientIp(request);
        long retry = limiter.hit("ip:" + bucket + ":" + ip, limit.getMax(), limit.getWindowSeconds());
        if (retry > 0) {
            log.warn("Rate limit exceeded on {} from {}", request.getRequestURI(), ip);
            writeTooMany(response, request.getRequestURI(), retry);
            return;
        }
        chain.doFilter(request, response);
    }

    static String bucketFor(String method, String uri) {
        if (uri == null) return null;
        if ("GET".equalsIgnoreCase(method)) {
            return uri.contains("/api/v1/public/stations") ? "stations" : null;
        }
        if (!"POST".equalsIgnoreCase(method)) return null;
        if (uri.endsWith("/api/v1/public/drivers/register")) return "driver-register";
        return bucketFor(uri);
    }

    static String bucketFor(String uri) {
        if (uri == null) return null;
        if (uri.endsWith("/api/v1/auth/login")) return "login";
        if (uri.endsWith("/api/v1/auth/refresh")) return "refresh";
        if (uri.endsWith("/api/v1/auth/invitations/inspect") || uri.endsWith("/api/v1/auth/invitations/accept")) return "invitation";
        return null;
    }

    private String clientIp(HttpServletRequest request) {
        if (props.isTrustForwardedFor()) {
            String fwd = request.getHeader("X-Forwarded-For");
            if (fwd != null && !fwd.isBlank()) {
                return fwd.split(",")[0].trim();
            }
        }
        return request.getRemoteAddr();
    }

    public static void writeTooMany(HttpServletResponse response, String path, long retryAfterSeconds) throws IOException {
        response.setStatus(429);
        response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
        response.setContentType("application/json");
        response.getWriter().write("{\"success\":false,\"timestamp\":\"" + Instant.now() + "\",\"status\":429,\"error\":\"Too Many Requests\","
                + "\"message\":\"Too many attempts. Try again in " + retryAfterSeconds + " seconds.\",\"path\":\""
                + path.replace("\"", "") + "\"}");
    }
}
