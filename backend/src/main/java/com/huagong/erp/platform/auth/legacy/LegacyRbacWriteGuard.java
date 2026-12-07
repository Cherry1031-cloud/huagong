package com.huagong.erp.platform.auth.legacy;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cutover guard for legacy role/menu write endpoints. Defaults to enabled so
 * existing deployments keep working; production sets
 * LEGACY_RBAC_WRITE_ENABLED=false once permission templates own writes.
 */
@Component
public class LegacyRbacWriteGuard {

    private final boolean enabled;

    public LegacyRbacWriteGuard(
            @Value("${legacy.rbac-write-enabled:true}") boolean enabled) {
        this.enabled = enabled;
    }

    public boolean enabled() {
        return enabled;
    }

    public void requireWritable() {
        if (!enabled) {
            throw new BizException(ErrorCode.FORBIDDEN,
                    "旧版角色/菜单写接口已停用，请使用权限模板");
        }
    }
}
