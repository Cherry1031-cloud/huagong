package com.huagong.erp.platform.appversion;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.appversion.dto.AppReleaseView;
import com.huagong.erp.platform.appversion.service.AppReleaseService;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/system/app-releases")
@RequiredArgsConstructor
public class AppReleaseAdminController {

    private final AppReleaseService releaseService;

    @GetMapping
    @RequiresPermission("system:app:query")
    public Result<List<AppReleaseView>> list(
            @RequestParam(value = "platform", defaultValue = AppReleaseService.PLATFORM_ANDROID) String platform) {
        return Result.success(releaseService.list(platform));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @AuditLog(module = "app-release", action = "upload")
    @RequiresPermission("system:app:upload")
    public Result<AppReleaseView> upload(
            @RequestPart("file") MultipartFile file,
            @RequestParam("versionCode") int versionCode,
            @RequestParam("versionName") String versionName,
            @RequestParam(value = "notes", required = false) String notes,
            @RequestParam(value = "force", required = false, defaultValue = "false") boolean force,
            @RequestParam(value = "publish", required = false, defaultValue = "false") boolean publish) {
        LoginUser user = CurrentUser.get();
        return Result.success(releaseService.upload(file, versionCode, versionName, notes,
                force, publish, user == null ? null : user.username()));
    }

    @PostMapping("/{id}/publish")
    @AuditLog(module = "app-release", action = "publish")
    @RequiresPermission("system:app:publish")
    public Result<Void> publish(@PathVariable Long id) {
        releaseService.publish(id);
        return Result.success();
    }

    @PostMapping("/{id}/unpublish")
    @AuditLog(module = "app-release", action = "unpublish")
    @RequiresPermission("system:app:publish")
    public Result<Void> unpublish(@PathVariable Long id) {
        releaseService.unpublish(id);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "app-release", action = "delete")
    @RequiresPermission("system:app:delete")
    public Result<Void> delete(@PathVariable Long id) {
        releaseService.delete(id);
        return Result.success();
    }
}
