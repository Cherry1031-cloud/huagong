package com.huagong.erp.finance;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Invoice verification seam. Real tax-bureau/third-party verification is a
 * deployment blocker; MANUAL records a manual-review state, while
 * STUB_VERIFIED exists for test environments.
 */
@Component
public class InvoiceVerifier {

    private final String mode;

    public InvoiceVerifier(@Value("${finance.invoice-verify.mode:MANUAL}") String mode) {
        this.mode = mode;
    }

    public VerificationResult verify(long invoiceId, String invoiceNo) {
        if ("STUB_VERIFIED".equalsIgnoreCase(mode)) {
            return new VerificationResult("VERIFIED", "STUB-" + invoiceNo,
                    "测试环境自动查验通过");
        }
        return new VerificationResult("MANUAL", null, "未配置税务查验接口，请人工核验");
    }

    public record VerificationResult(String status, String ref, String message) {
    }
}
