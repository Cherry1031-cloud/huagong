package com.huagong.erp.platform.tenant.service;

import com.huagong.erp.platform.tenant.entity.SysDunningMessage;
import com.huagong.erp.platform.tenant.entity.SysTenant;
import com.huagong.erp.platform.tenant.entity.SysTenantBill;
import com.huagong.erp.platform.tenant.mapper.SysDunningMessageMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DunningNotifierTest {

    private final SysDunningMessageMapper mapper = mock(SysDunningMessageMapper.class);
    private final DunningTransport transport = mock(DunningTransport.class);
    private final DunningNotifier notifier = new DunningNotifier(mapper, transport);

    @Test
    void rendersBrandedEmailAndEscapesTenantContent() {
        SysTenant tenant = new SysTenant();
        tenant.setName("Acme <script>");
        tenant.setThemeColor("#13a8a8");

        String html = notifier.html(tenant, bill(), false);

        assertThat(html).contains("Acme &lt;script&gt;");
        assertThat(html).doesNotContain("<script>");
        assertThat(html).contains("#13a8a8").contains("199.00").contains("待支付");
    }

    @Test
    void enqueuesBothChannelsWhenConfigured() {
        when(transport.emailEnabled()).thenReturn(true);
        when(transport.smsEnabled()).thenReturn(true);
        SysTenant tenant = tenant();

        notifier.enqueue(tenant, bill(), true);

        ArgumentCaptor<SysDunningMessage> captor = ArgumentCaptor.forClass(SysDunningMessage.class);
        verify(mapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        assertThat(captor.getAllValues()).extracting(SysDunningMessage::getChannel)
                .containsExactlyInAnyOrder(SysDunningMessage.CHANNEL_EMAIL, SysDunningMessage.CHANNEL_SMS);
        assertThat(captor.getAllValues()).allMatch(m -> m.getStatus().equals(SysDunningMessage.STATUS_PENDING));
    }

    @Test
    void dispatchMarksSentAndStoresProviderId() {
        SysDunningMessage message = new SysDunningMessage();
        message.setChannel(SysDunningMessage.CHANNEL_SMS);
        message.setRecipient("13800000000");
        message.setContent("content");
        message.setStatus(SysDunningMessage.STATUS_PENDING);
        message.setAttempts(0);
        when(mapper.selectList(any())).thenReturn(List.of(message));
        when(transport.sendSms(any(), any())).thenReturn("provider-1");

        int sent = notifier.dispatchDue();

        assertThat(sent).isEqualTo(1);
        assertThat(message.getStatus()).isEqualTo(SysDunningMessage.STATUS_SENT);
        assertThat(message.getProviderMessageId()).isEqualTo("provider-1");
    }

    @Test
    void receiptUpdatesDeliveryStatus() {
        SysDunningMessage message = new SysDunningMessage();
        message.setProviderMessageId("provider-1");
        message.setDeliveryStatus(SysDunningMessage.DELIVERY_PENDING);
        when(mapper.selectOne(any())).thenReturn(message);

        notifier.recordReceipt("provider-1", SysDunningMessage.DELIVERY_DELIVERED, LocalDateTime.now());

        assertThat(message.getDeliveryStatus()).isEqualTo(SysDunningMessage.DELIVERY_DELIVERED);
        verify(mapper).updateById(message);
    }

    private static SysTenant tenant() {
        SysTenant tenant = new SysTenant();
        tenant.setId(1L);
        tenant.setName("Acme");
        tenant.setBillingEmail("finance@example.com");
        tenant.setBillingPhone("13800000000");
        return tenant;
    }

    private static SysTenantBill bill() {
        SysTenantBill bill = new SysTenantBill();
        bill.setId(2L);
        bill.setBillNo("BL202612010001");
        bill.setPlan("STANDARD");
        bill.setSeats(50);
        bill.setPeriodStart(LocalDate.of(2026, 12, 1));
        bill.setPeriodEnd(LocalDate.of(2026, 12, 31));
        bill.setAmount(new BigDecimal("199.00"));
        return bill;
    }
}
