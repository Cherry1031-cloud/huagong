package com.huagong.erp.platform.performance;

import com.huagong.erp.platform.performance.payroll.service.IncomeTaxService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class IncomeTaxServiceTest {

    private final IncomeTaxService service = new IncomeTaxService();

    @Test
    void appliesAnnualCumulativeBrackets() {
        // First month: 10,000 taxable -> 3% annual bracket.
        assertThat(service.cumulativeTax(BigDecimal.ZERO, new BigDecimal("10000"), BigDecimal.ZERO))
                .isEqualByComparingTo("300.00");

        // 30,000 + 10,000 = 40,000 -> 10% - 2,520 = 1,480, minus 900 already paid.
        assertThat(service.cumulativeTax(new BigDecimal("30000"), new BigDecimal("10000"),
                new BigDecimal("900"))).isEqualByComparingTo("580.00");

        // 100,000 + 20,000 = 120,000 -> 9,480, minus 6,000 paid.
        assertThat(service.cumulativeTax(new BigDecimal("100000"), new BigDecimal("20000"),
                new BigDecimal("6000"))).isEqualByComparingTo("3480.00");
    }

    @Test
    void neverReturnsNegativeTax() {
        assertThat(service.cumulativeTax(new BigDecimal("50000"), BigDecimal.ZERO,
                new BigDecimal("99999"))).isEqualByComparingTo("0.00");
    }
}
