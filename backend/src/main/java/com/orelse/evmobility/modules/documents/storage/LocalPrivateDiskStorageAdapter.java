package com.orelse.evmobility.modules.documents.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.regex.Pattern;

/**
 * Development storage: files on a private local directory outside the web root and outside the project.
 * Not for production (no replication, no backup); enabled only with app.storage.provider=local.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "local")
public class LocalPrivateDiskStorageAdapter implements StoragePort {

    private static final Pattern KEY = Pattern.compile("^[0-9]{4}/[0-9]{2}/[0-9a-f-]{36}$");
    private final Path baseDir;

    public LocalPrivateDiskStorageAdapter(@Value("${app.storage.local.base-dir}") String baseDir) throws IOException {
        this.baseDir = Paths.get(baseDir).toAbsolutePath().normalize();
        Files.createDirectories(this.baseDir);
        log.info("Private document storage: local disk (development only)");
    }

    @Override
    public String providerName() {
        return "LOCAL_PRIVATE_DISK";
    }

    @Override
    public void put(String key, byte[] content) throws IOException {
        Path target = resolve(key);
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".part");
        Files.write(tmp, content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
    }

    @Override
    public InputStream open(String key) throws IOException {
        return Files.newInputStream(resolve(key), StandardOpenOption.READ);
    }

    @Override
    public void deleteQuietly(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException | IllegalArgumentException e) {
            log.warn("Could not remove orphaned stored object");
        }
    }

    private Path resolve(String key) {
        if (key == null || !KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        Path p = baseDir.resolve(key).normalize();
        if (!p.startsWith(baseDir)) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        return p;
    }
}
