package com.huagong.erp.manufacturing;

import com.huagong.erp.common.recyclebin.RecycleBinRegistry;
import com.huagong.erp.common.recyclebin.SimpleRecycleBinEntity;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ManufacturingRecycleBinConfiguration {

    public ManufacturingRecycleBinConfiguration(RecycleBinRegistry registry) {
        registry.register(new SimpleRecycleBinEntity("boms", "mfg_bom", "code"));
        registry.register(new SimpleRecycleBinEntity(
                "work-orders", "mfg_work_order", "code"));
    }
}
