package com.huagong.erp.identity.tenant;

/**
 * A provisioning/backup failure with the phase that failed. The message is
 * safe to return to internal callers; the cause is logged, never serialized.
 */
public class TenantProvisioningException extends RuntimeException {

    private final String phase;

    public TenantProvisioningException(String phase, String message, Throwable cause) {
        super(message, cause);
        this.phase = phase;
    }

    public String phase() {
        return phase;
    }
}
