package com.huagong.erp.platform.auth.legacy;

import com.huagong.erp.common.exception.BizException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LegacyRbacWriteGuardTest {

    @Test
    void enabledKeepsLegacyWriteEndpointsWorking() {
        LegacyRbacWriteGuard guard = new LegacyRbacWriteGuard(true);

        assertThat(guard.enabled()).isTrue();
        assertThatCode(guard::requireWritable).doesNotThrowAnyException();
    }

    @Test
    void disabledRejectsLegacyWrites() {
        LegacyRbacWriteGuard guard = new LegacyRbacWriteGuard(false);

        assertThat(guard.enabled()).isFalse();
        assertThatThrownBy(guard::requireWritable)
                .isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("code", "A0403")
                .hasMessageContaining("权限模板");
    }
}
