package com.orelse.evmobility.modules.documents.scan;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class NoScannerConfigured {
    @Bean
    @ConditionalOnMissingBean(MalwareScanPort.class)
    public MalwareScanPort noMalwareScanner() {
        return (content, type) -> MalwareScanPort.Result.NOT_SCANNED;
    }
}
