package com.huagong.erp.platform.file.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.file")
public class FileProperties {

    private String root = "./data/files";

    private long maxSize = 10L * 1024 * 1024;
}
