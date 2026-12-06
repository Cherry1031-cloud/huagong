package com.huagong.erp.finance;

import com.huagong.erp.common.recyclebin.RecycleBinRegistry;
import com.huagong.erp.common.recyclebin.SimpleRecycleBinEntity;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FinanceRecycleBinConfiguration {

    public FinanceRecycleBinConfiguration(RecycleBinRegistry registry) {
        registry.register(new SimpleRecycleBinEntity(
                "invoices", "fin_invoice", "invoice_no"));
        registry.register(new SimpleRecycleBinEntity(
                "expenses", "fin_expense", "title"));
        registry.register(new SimpleRecycleBinEntity(
                "vouchers", "fin_voucher", "code"));
        registry.register(new SimpleRecycleBinEntity(
                "prepayments", "fin_prepayment", "partner_name"));
        registry.register(new SimpleRecycleBinEntity(
                "refunds", "fin_refund_request", "code"));
        registry.register(new SimpleRecycleBinEntity(
                "estimated-payables", "fin_estimated_payable", "order_code"));
    }
}
