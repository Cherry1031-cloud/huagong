package com.huagong.erp.common.web;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public class InternalTokenGuard {

    private final byte[] expected;

    public InternalTokenGuard(String internalToken) {
        this.expected = internalToken.getBytes(StandardCharsets.UTF_8);
    }

    public boolean isValid(String provided) {
        return provided != null
                && MessageDigest.isEqual(expected, provided.getBytes(StandardCharsets.UTF_8));
    }
}
