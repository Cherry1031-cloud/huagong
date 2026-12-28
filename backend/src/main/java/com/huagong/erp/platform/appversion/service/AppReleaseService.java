package com.huagong.erp.platform.appversion.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.appversion.dto.AppReleaseView;
import com.huagong.erp.platform.appversion.entity.SysAppRelease;
import com.huagong.erp.platform.appversion.mapper.SysAppReleaseMapper;
import com.huagong.erp.platform.file.storage.FileStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AppReleaseService {

    public static final String PLATFORM_ANDROID = "android";
    private static final String APK_MIME = "application/vnd.android.package-archive";

    private final SysAppReleaseMapper releaseMapper;
    private final FileStorage fileStorage;

    @Value("${app.mobile.android.max-apk-size:209715200}")
    private long maxApkSize;

    public List<AppReleaseView> list(String platform) {
        String target = normalizePlatform(platform);
        return releaseMapper.selectList(Wrappers.<SysAppRelease>lambdaQuery()
                        .eq(SysAppRelease::getPlatform, target)
                        .orderByDesc(SysAppRelease::getVersionCode)
                        .orderByDesc(SysAppRelease::getCreatedAt))
                .stream().map(this::toView).toList();
    }

    @Transactional
    public AppReleaseView upload(MultipartFile file, int versionCode, String versionName,
                                 String notes, boolean force, boolean publish, String operator) {
        if (file == null || file.isEmpty()) {
            throw BizException.badRequest("请选择 APK 安装包");
        }
        if (file.getSize() > maxApkSize) {
            throw BizException.badRequest("安装包超过大小限制");
        }
        String originalName = safeFileName(file.getOriginalFilename());
        if (!originalName.toLowerCase(Locale.ROOT).endsWith(".apk")) {
            throw BizException.badRequest("仅支持上传 .apk 安装包");
        }
        if (versionCode <= 0) {
            throw BizException.badRequest("版本号（versionCode）必须大于 0");
        }
        if (!StringUtils.hasText(versionName)) {
            throw BizException.badRequest("请填写版本名称");
        }
        String platform = PLATFORM_ANDROID;
        Long exists = releaseMapper.selectCount(Wrappers.<SysAppRelease>lambdaQuery()
                .eq(SysAppRelease::getPlatform, platform)
                .eq(SysAppRelease::getVersionCode, versionCode));
        if (exists != null && exists > 0) {
            throw BizException.badRequest("版本号 " + versionCode + " 已存在，请先删除旧包或使用新的版本号");
        }

        String objectKey = "app/" + platform + "/" + versionCode + "-"
                + UUID.randomUUID().toString().replace("-", "") + ".apk";
        String md5;
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            try (InputStream in = new DigestInputStream(file.getInputStream(), digest)) {
                fileStorage.store(objectKey, in);
            }
            md5 = HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException ex) {
            log.error("failed to store apk release", ex);
            throw new BizException(com.huagong.erp.common.exception.ErrorCode.INTERNAL_ERROR, "保存安装包失败");
        }

        if (publish) {
            unpublishAll(platform);
        }
        SysAppRelease release = new SysAppRelease();
        release.setPlatform(platform);
        release.setVersionCode(versionCode);
        release.setVersionName(versionName.trim());
        release.setFileName(originalName);
        release.setObjectKey(objectKey);
        release.setFileSize(file.getSize());
        release.setMd5(md5);
        release.setNotes(notes == null ? "" : notes.trim());
        release.setForceUpdate(force ? 1 : 0);
        release.setPublished(publish ? 1 : 0);
        release.setDownloadCount(0);
        release.setCreatedBy(operator);
        releaseMapper.insert(release);
        return toView(release);
    }

    @Transactional
    public void publish(Long id) {
        SysAppRelease release = require(id);
        unpublishAll(release.getPlatform());
        releaseMapper.update(null, Wrappers.<SysAppRelease>lambdaUpdate()
                .eq(SysAppRelease::getId, id)
                .set(SysAppRelease::getPublished, 1));
    }

    @Transactional
    public void unpublish(Long id) {
        require(id);
        releaseMapper.update(null, Wrappers.<SysAppRelease>lambdaUpdate()
                .eq(SysAppRelease::getId, id)
                .set(SysAppRelease::getPublished, 0));
    }

    @Transactional
    public void delete(Long id) {
        SysAppRelease release = require(id);
        try {
            fileStorage.delete(release.getObjectKey());
        } catch (IOException ex) {
            log.warn("failed to delete apk file {}: {}", release.getObjectKey(), ex.getMessage());
        }
        releaseMapper.deleteById(id);
    }

    /** Latest published release for a platform, or {@code null} when none exists. */
    public SysAppRelease latestPublished(String platform) {
        return releaseMapper.selectOne(Wrappers.<SysAppRelease>lambdaQuery()
                .eq(SysAppRelease::getPlatform, normalizePlatform(platform))
                .eq(SysAppRelease::getPublished, 1)
                .orderByDesc(SysAppRelease::getVersionCode)
                .last("limit 1"));
    }

    public DownloadInfo openDownload(String platform, Integer versionCode) {
        String target = normalizePlatform(platform);
        SysAppRelease release;
        if (versionCode == null) {
            release = latestPublished(target);
        } else {
            release = releaseMapper.selectOne(Wrappers.<SysAppRelease>lambdaQuery()
                    .eq(SysAppRelease::getPlatform, target)
                    .eq(SysAppRelease::getVersionCode, versionCode)
                    .eq(SysAppRelease::getPublished, 1)
                    .orderByDesc(SysAppRelease::getVersionCode)
                    .last("limit 1"));
        }
        if (release == null) {
            throw BizException.notFound("暂无可下载的版本");
        }
        Resource resource = fileStorage.load(release.getObjectKey());
        if (!resource.exists()) {
            throw BizException.notFound("安装包文件不存在，请联系管理员重新上传");
        }
        try {
            releaseMapper.update(null, Wrappers.<SysAppRelease>lambdaUpdate()
                    .eq(SysAppRelease::getId, release.getId())
                    .setSql("download_count = download_count + 1"));
        } catch (Exception ex) {
            log.warn("failed to bump download count for release {}: {}", release.getId(), ex.getMessage());
        }
        return new DownloadInfo(resource, release.getFileName(), release.getFileSize(),
                release.getMd5(), APK_MIME);
    }

    public String publicDownloadUrl(SysAppRelease release) {
        return "/api/v1/public/app-version/" + release.getPlatform()
                + "/download?versionCode=" + release.getVersionCode();
    }

    private void unpublishAll(String platform) {
        releaseMapper.update(null, Wrappers.<SysAppRelease>lambdaUpdate()
                .eq(SysAppRelease::getPlatform, platform)
                .eq(SysAppRelease::getPublished, 1)
                .set(SysAppRelease::getPublished, 0));
    }

    private SysAppRelease require(Long id) {
        SysAppRelease release = releaseMapper.selectById(id);
        if (release == null) {
            throw BizException.notFound("版本记录不存在");
        }
        return release;
    }

    private AppReleaseView toView(SysAppRelease release) {
        return new AppReleaseView(
                release.getId(),
                release.getPlatform(),
                release.getVersionCode() == null ? 0 : release.getVersionCode(),
                release.getVersionName(),
                release.getFileName(),
                release.getFileSize() == null ? 0L : release.getFileSize(),
                release.getMd5() == null ? "" : release.getMd5(),
                release.getNotes() == null ? "" : release.getNotes(),
                Integer.valueOf(1).equals(release.getForceUpdate()),
                Integer.valueOf(1).equals(release.getPublished()),
                release.getDownloadCount() == null ? 0 : release.getDownloadCount(),
                release.getCreatedBy(),
                release.getCreatedAt(),
                release.getUpdatedAt(),
                publicDownloadUrl(release)
        );
    }

    private static String normalizePlatform(String platform) {
        return StringUtils.hasText(platform) ? platform.trim().toLowerCase(Locale.ROOT) : PLATFORM_ANDROID;
    }

    private static String safeFileName(String original) {
        String name = original == null ? "" : original.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.trim();
        if (name.isEmpty()) {
            return "app.apk";
        }
        return name.length() > 180 ? name.substring(name.length() - 180) : name;
    }

    public record DownloadInfo(Resource resource, String fileName, long size, String md5, String contentType) {
    }
}
