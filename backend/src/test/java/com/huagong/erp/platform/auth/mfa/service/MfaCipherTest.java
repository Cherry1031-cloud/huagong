package com.huagong.erp.platform.auth.mfa.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MfaCipherTest {

    @Test
    void rotatedKeysDecryptOldSecretsAndEncryptWithNewKey() {
        MfaCipher oldCipher = new MfaCipher("", "old-mfa-key-0123456789");
        String oldCipherText = oldCipher.encrypt("OLDSECRET");

        MfaCipher rotated = new MfaCipher("new-mfa-key-0123456789, old-mfa-key-0123456789", "old-mfa-key-0123456789");
        assertThat(rotated.decrypt(oldCipherText)).isEqualTo("OLDSECRET");

        String newCipherText = rotated.encrypt("NEWSECRET");
        MfaCipher newOnly = new MfaCipher("new-mfa-key-0123456789", "old-mfa-key-0123456789");
        assertThat(newOnly.decrypt(newCipherText)).isEqualTo("NEWSECRET");
        assertThatThrownBy(() -> newOnly.decrypt(oldCipherText))
                .isInstanceOf(IllegalStateException.class);
    }
}
