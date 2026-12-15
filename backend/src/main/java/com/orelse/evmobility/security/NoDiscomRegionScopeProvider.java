package com.orelse.evmobility.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

/** Fail-closed default until DISCOM region assignments exist (Phase 3). */
@Configuration
public class NoDiscomRegionScopeProvider {

    @Bean
    @ConditionalOnMissingBean(DiscomRegionScopeProvider.class)
    public DiscomRegionScopeProvider discomRegionScopeProvider() {
        return userId -> Set.of();
    }
}
