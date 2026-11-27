package com.huagong.erp.platform.tenant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.tenant.entity.SysTenant;
import com.huagong.erp.platform.tenant.entity.SysTenantBill;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class DunningNotifierTest {

    private final DunningNotifier notifier = new DunningNotifier(null, new ObjectMapper());

    @Test
    void rendersBrandedEmailAndEscapesTenantContent() {
        SysTenant tenant = new SysTenant();
        tenant.setName("Acme <script>");
        tenant.setThemeColor("#13a8a8");
        SysTenantBill bill = bill();

        String html = notifier.html(tenant, bill, false);

        assertThat(html).contains("Acme &lt;script&gt;");
        assertThat(html).doesNotContain("<script>");
        assertThat(html).contains("#13a8a8");
        assertThat(html).contains("199.00");
        assertThat(html).contains("待支付");
    }

    @Test
    void overdueSmsTextMentionsDeadline() {
        SysTenant tenant = new SysTenant();
        tenant.setName("Acme");
        String text = notifier.text(tenant, bill(), true);
        assertThat(text).contains("已逾期").contains("199.00");
    }

    private static SysTenantBill bill() {
        SysTenantBill bill = new SysTenantBill();
        bill.setBillNo("BL202612010001");
        bill.setPlan("STANDARD");
        bill.setSeats(50);
        bill.setPeriodStart(LocalDate.of(2026, 12, 1));
        bill.setPeriodEnd(LocalDate.of(2026, 12, 31));
        bill.setAmount(new BigDecimal("199.00"));
        return bill;
    }
}
