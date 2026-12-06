package com.huagong.erp.sales;

import com.huagong.erp.common.recyclebin.RecycleBinRegistry;
import com.huagong.erp.common.recyclebin.SimpleRecycleBinEntity;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SalesRecycleBinConfiguration {

    public SalesRecycleBinConfiguration(RecycleBinRegistry registry) {
        registry.register(new SimpleRecycleBinEntity(
                "quotations", "sal_quotation", "code"));
        registry.register(new SimpleRecycleBinEntity(
                "contracts", "sal_contract", "code"));
        registry.register(new SimpleRecycleBinEntity(
                "deliveries", "sal_delivery", "code"));
        registry.register(new SimpleRecycleBinEntity("returns", "sal_return", "code"));
        registry.register(new SimpleRecycleBinEntity(
                "after-sales", "sal_after_sale", "ticket_no"));
        registry.register(new SimpleRecycleBinEntity(
                "price-policies", "sal_price_policy", "name"));
    }
}
