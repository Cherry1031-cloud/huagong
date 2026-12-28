package com.huagong.erp.platform.appversion;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.appversion.entity.SysAppRelease;
import com.huagong.erp.platform.appversion.service.AppReleaseService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * In-app update metadata for the native Android client.
 *
 * <p>Releases are uploaded and published from the admin console and served by
 * the backend itself; when no release has been published yet, the legacy
 * {@code app.mobile.android.*} configuration is used as a fallback.</p>
 */
@RestController
@RequestMapping("/api/v1/public/app-version")
@RequiredArgsConstructor
public class AppVersionController {

    private final AppReleaseService releaseService;

    @Value("${app.mobile.android.version-code:1}")
    private int versionCode;

    @Value("${app.mobile.android.version-name:1.0.0}")
    private String versionName;

    @Value("${app.mobile.android.download-url:}")
    private String downloadUrl;

    @Value("${app.mobile.android.notes:}")
    private String notes;

    @Value("${app.mobile.android.force:false}")
    private boolean force;

    @GetMapping("/android")
    public Result<AppVersionView> android(HttpServletRequest request) {
        SysAppRelease release = releaseService.latestPublished(AppReleaseService.PLATFORM_ANDROID);
        if (release != null) {
            return Result.success(new AppVersionView(
                    release.getVersionCode(),
                    release.getVersionName(),
                    resolveBaseUrl(request) + releaseService.publicDownloadUrl(release),
                    release.getNotes() == null ? "" : release.getNotes(),
                    Integer.valueOf(1).equals(release.getForceUpdate()),
                    release.getFileSize() == null ? 0L : release.getFileSize(),
                    release.getMd5() == null ? "" : release.getMd5(),
                    release.getCreatedAt()
            ));
        }
        return Result.success(new AppVersionView(versionCode, versionName,
                downloadUrl == null ? "" : downloadUrl.trim(),
                notes == null ? "" : notes.trim(), force, 0L, "", null));
    }

    /** Public origin as seen by the client, honouring reverse-proxy headers. */
    private static String resolveBaseUrl(HttpServletRequest request) {
        String proto = firstHeader(request, "X-Forwarded-Proto");
        if (!StringUtils.hasText(proto)) {
            proto = request.getScheme();
        }
        String host = firstHeader(request, "X-Forwarded-Host");
        if (!StringUtils.hasText(host)) {
            host = request.getHeader(HttpHeaders.HOST);
        }
        if (!StringUtils.hasText(host)) {
            host = request.getServerName() + ":" + request.getServerPort();
        }
        String prefix = firstHeader(request, "X-Forwarded-Prefix");
        String normalizedProto = proto.split(",")[0].trim();
        String normalizedHost = host.split(",")[0].trim();
        String normalizedPrefix = prefix == null ? "" : prefix.split(",")[0].trim();
        return normalizedProto + "://" + normalizedHost + normalizedPrefix;
    }

    private static String firstHeader(HttpServletRequest request, String name) {
        String value = request.getHeader(name);
        return StringUtils.hasText(value) ? value : null;
    }

    /** Streams the published APK; defaults to the latest published version. */
    @GetMapping("/android/download")
    public ResponseEntity<Resource> androidDownload(
            @RequestParam(value = "versionCode", required = false) Integer versionCode) {
        AppReleaseService.DownloadInfo info =
                releaseService.openDownload(AppReleaseService.PLATFORM_ANDROID, versionCode);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(info.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "no-cache")
                .contentType(MediaType.parseMediaType(info.contentType()))
                .contentLength(info.size())
                .body(info.resource());
    }

    public record AppVersionView(int versionCode, String versionName, String downloadUrl,
                                 String notes, boolean force, long fileSize, String md5,
                                 java.time.LocalDateTime publishedAt) {
    }
}
