package com.huagong.erp.platform.tenant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.tenant.entity.SysTenant;
import com.huagong.erp.platform.tenant.entity.SysTenantBill;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
    @SuppressWarnings("unchecked")
    void sendsEmailWhenSmtpAndRecipientAreConfigured() {
        JavaMailSender sender = mock(JavaMailSender.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(message);
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);

        DunningNotifier configured = new DunningNotifier(provider, new ObjectMapper());
        ReflectionTestUtils.setField(configured, "mailHost", "smtp.example.com");
        ReflectionTestUtils.setField(configured, "mailFrom", "billing@example.com");

        SysTenant tenant = new SysTenant();
        tenant.setName("Acme");
        tenant.setBillingEmail("finance@example.com");

        configured.billDue(tenant, bill(), false);

        verify(sender).send(message);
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
