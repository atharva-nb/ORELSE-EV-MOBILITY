package com.orelse.evmobility.config.guard;

import org.springframework.core.env.ConfigurableEnvironment;

/** Test bridge to the package-private guard check. */
public final class ProfileSafetyGuardAccess {
    private ProfileSafetyGuardAccess() {}

    public static void check(ConfigurableEnvironment env) {
        ProfileSafetyGuard.check(env);
    }
}
