package com.huagong.erp.platform.file.storage;

import com.huagong.erp.platform.file.config.FileProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

@Slf4j
@Service
public class LocalFileStorage implements FileStorage {

    private final Path root;

    public LocalFileStorage(FileProperties properties) {
        this.root = Paths.get(properties.getRoot()).toAbsolutePath().normalize();
    }

    @Override
    public void store(String objectKey, InputStream inputStream) throws IOException {
        Path target = resolve(objectKey);
        Files.createDirectories(target.getParent());
        Files.copy(inputStream, target, StandardCopyOption.REPLACE_EXISTING);
    }

    @Override
    public Resource load(String objectKey) {
        Path target = resolve(objectKey);
        return new FileSystemResource(target);
    }

    @Override
    public void delete(String objectKey) throws IOException {
        Files.deleteIfExists(resolve(objectKey));
    }

    private Path resolve(String objectKey) {
        Path target = root.resolve(objectKey).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("invalid file key");
        }
        return target;
    }
}
