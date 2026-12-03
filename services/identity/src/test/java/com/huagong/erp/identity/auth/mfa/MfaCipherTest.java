package com.huagong.erp.identity.auth.mfa;

import com.huagong.erp.identity.auth.IdentityProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MfaCipherTest {

    @Test
    void roundTripsSecretWithFreshIv() {
        MfaCipher cipher = new MfaCipher(properties("key-one", "legacy"));

        String first = cipher.encrypt("JBSWY3DPEHPK3PXP");
        String second = cipher.encrypt("JBSWY3DPEHPK3PXP");

        assertThat(first).isNotEqualTo(second);
        assertThat(cipher.decrypt(first)).isEqualTo("JBSWY3DPEHPK3PXP");
        assertThat(cipher.decrypt(second)).isEqualTo("JBSWY3DPEHPK3PXP");
    }

    @Test
    void decryptsWithPreviousKeyDuringRotation() {
        MfaCipher before = new MfaCipher(properties("old-key", "legacy"));
        String cipherText = before.encrypt("SECRET");

        MfaCipher after = new MfaCipher(properties("new-key,old-key", "legacy"));

        assertThat(after.decrypt(cipherText)).isEqualTo("SECRET");
    }

    @Test
    void rejectsTamperedPayload() {
        MfaCipher cipher = new MfaCipher(properties("key", "legacy"));
        String tampered = cipher.encrypt("SECRET");
        char replacement = tampered.charAt(0) == 'A' ? 'B' : 'A';
        String broken = replacement + tampered.substring(1);

        assertThatThrownBy(() -> cipher.decrypt(broken))
                .isInstanceOf(IllegalStateException.class);
    }

    private static IdentityProperties properties(String keys, String legacy) {
        return new IdentityProperties(false, false, null,
                new IdentityProperties.Mfa(keys, legacy, null), null);
    }
}
