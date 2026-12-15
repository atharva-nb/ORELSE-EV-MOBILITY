package com.orelse.evmobility.config.guard;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Stops the application before any bean is created when the configuration is unsafe:
 * <ul>
 *   <li>no profile active (production must never fall back to development defaults silently);</li>
 *   <li>the dev profile combined with prod;</li>
 *   <li>the dev profile pointed at a non-local database (dev defaults include development-only secrets).</li>
 * </ul>
 * Local development: {@code mvn spring-boot:run} selects {@code dev} through the Maven plugin configuration only.
 */
public class ProfileSafetyGuard implements EnvironmentPostProcessor {

    static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "::1", "[::1]");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication application) {
        check(env);
    }

    static void check(ConfigurableEnvironment env) {
        List<String> active = Arrays.stream(env.getActiveProfiles()).map(p -> p.toLowerCase(Locale.ROOT)).toList();
        if (active.isEmpty()) {
            throw new IllegalStateException("No Spring profile is active. Set SPRING_PROFILES_ACTIVE=prod for deployments, "
                    + "or run locally with: mvn spring-boot:run (uses the dev profile). Refusing to start with implicit defaults.");
        }
        if (active.contains("dev") && active.contains("prod")) {
            throw new IllegalStateException("The dev and prod profiles must not be active together.");
        }
        if (active.contains("dev")) {
            String url = env.getProperty("spring.datasource.url", "");
            String host = jdbcHost(url);
            if (host != null && !LOCAL_HOSTS.contains(host.toLowerCase(Locale.ROOT))) {
                throw new IllegalStateException("The dev profile may only use a local database (found host '" + host
                        + "'). Use the prod profile with its own secrets for any shared or remote environment.");
            }
        }
    }

    /** Host of a jdbc:postgresql://host:port/db URL; null when not parseable (e.g. H2 in-memory). */
    static String jdbcHost(String jdbcUrl) {
        if (jdbcUrl == null || !jdbcUrl.startsWith("jdbc:") || !jdbcUrl.contains("://")) {
            return null;
        }
        try {
            return URI.create(jdbcUrl.substring(5)).getHost();
        } catch (IllegalArgumentException e) {
            return "unparseable";
        }
    }
}
