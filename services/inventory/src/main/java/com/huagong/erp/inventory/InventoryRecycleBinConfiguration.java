package com.huagong.erp.inventory;

import com.huagong.erp.common.recyclebin.RecycleBinRegistry;
import com.huagong.erp.common.recyclebin.SimpleRecycleBinEntity;
import org.springframework.context.annotation.Configuration;

@Configuration
public class InventoryRecycleBinConfiguration {

    public InventoryRecycleBinConfiguration(RecycleBinRegistry registry) {
        registry.register(new SimpleRecycleBinEntity(
                "products", "inv_product", "name"));
        registry.register(new SimpleRecycleBinEntity(
                "warehouses", "inv_warehouse", "name"));
        registry.register(new SimpleRecycleBinEntity(
                "locations", "inv_location", "name"));
        registry.register(new SimpleRecycleBinEntity(
                "stock-ins", "inv_stock_in", "code"));
        registry.register(new SimpleRecycleBinEntity(
                "stock-outs", "inv_stock_out", "code"));
        registry.register(new SimpleRecycleBinEntity(
                "transfers", "inv_transfer", "code"));
        registry.register(new SimpleRecycleBinEntity(
                "stocktakes", "inv_stocktake", "code"));
    }
}
