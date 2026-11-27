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

    /** Comma-separated extension whitelist. */
    private String allowedExtensions = "jpg,jpeg,png,gif,webp,pdf,doc,docx,xls,xlsx,csv,txt";

    /** ClamAV host; when empty, virus scanning is skipped. */
    private String clamavHost = "";

    private int clamavPort = 3310;

    private int clamavTimeoutMillis = 3000;
}
