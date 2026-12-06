package com.huagong.erp.purchase;

import com.huagong.erp.common.recyclebin.RecycleBinRegistry;
import com.huagong.erp.common.recyclebin.SimpleRecycleBinEntity;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PurchaseRecycleBinConfiguration {

    public PurchaseRecycleBinConfiguration(RecycleBinRegistry registry) {
        registry.register(new SimpleRecycleBinEntity(
                "suppliers", "pur_supplier", "name"));
        registry.register(new SimpleRecycleBinEntity("orders", "pur_order", "code"));
        registry.register(new SimpleRecycleBinEntity("returns", "pur_return", "code"));
    }
}
