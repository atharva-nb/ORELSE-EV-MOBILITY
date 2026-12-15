package com.orelse.evmobility.security.ratelimit;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Limits for abuse-prone endpoints. Each pair is (max requests, window seconds). */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.rate-limit")
public class RateLimitProperties {
    private boolean enabled = true;
    /** Only honour X-Forwarded-For when the app runs behind a trusted proxy that sets it. */
    private boolean trustForwardedFor = false;
    private Limit loginPerIp = new Limit(20, 60);
    /** Failed logins per account; when exceeded, further attempts are refused without checking the password. */
    private Limit loginFailuresPerAccount = new Limit(10, 900);
    private Limit refreshPerIp = new Limit(60, 60);
    private Limit invitationPublicPerIp = new Limit(20, 60);
    private Limit invitationCreatePerUser = new Limit(50, 3600);
    /** Anonymous station search/detail (V3 section 5.3: public endpoints are rate-limited). */
    private Limit publicStationsPerIp = new Limit(120, 60);
    /** Public driver self-registration. */
    private Limit driverRegisterPerIp = new Limit(5, 3600);

    @Getter
    @Setter
    public static class Limit {
        private int max;
        private long windowSeconds;

        public Limit() {}

        public Limit(int max, long windowSeconds) {
            this.max = max;
            this.windowSeconds = windowSeconds;
        }
    }
}
