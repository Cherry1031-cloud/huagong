package com.huagong.erp.platform.file.storage;

import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;

public interface FileStorage {

    void store(String objectKey, InputStream inputStream) throws IOException;

    Resource load(String objectKey);

    void delete(String objectKey) throws IOException;
}
