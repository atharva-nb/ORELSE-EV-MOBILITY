package com.orelse.evmobility.modules.documents.storage;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.io.InputStream;

/** Used when no storage provider is configured (e.g. production before a provider is approved): every operation fails closed. */
@Configuration
public class UnconfiguredStorage {

    public static final String MESSAGE = "Document storage is not configured for this environment.";

    @Bean
    @ConditionalOnMissingBean(StoragePort.class)
    public StoragePort unconfiguredStoragePort() {
        return new StoragePort() {
            @Override public String providerName() { return "NONE"; }
            @Override public void put(String key, byte[] content) throws IOException { throw new IOException(MESSAGE); }
            @Override public InputStream open(String key) throws IOException { throw new IOException(MESSAGE); }
            @Override public void deleteQuietly(String key) { }
        };
    }
}
