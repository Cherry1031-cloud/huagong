package com.huagong.erp.platform.appversion;

import com.huagong.erp.common.api.Result;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * In-app update metadata for the native Android client.
 * The APK download URL is intentionally configuration-driven: release
 * artifacts must be hosted by the operator (HTTPS object storage or CDN).
 */
@RestController
@RequestMapping("/api/v1/public/app-version")
public class AppVersionController {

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
    public Result<AppVersionView> android() {
        return Result.success(new AppVersionView(versionCode, versionName,
                downloadUrl == null ? "" : downloadUrl.trim(), notes == null ? "" : notes.trim(),
                force));
    }

    public record AppVersionView(int versionCode, String versionName, String downloadUrl,
                                 String notes, boolean force) {
    }
}
