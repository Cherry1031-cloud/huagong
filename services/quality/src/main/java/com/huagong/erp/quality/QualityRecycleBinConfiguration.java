package com.huagong.erp.quality;

import com.huagong.erp.common.recyclebin.RecycleBinRegistry;
import com.huagong.erp.common.recyclebin.SimpleRecycleBinEntity;
import org.springframework.context.annotation.Configuration;

@Configuration
public class QualityRecycleBinConfiguration {

    public QualityRecycleBinConfiguration(RecycleBinRegistry registry) {
        registry.register(new SimpleRecycleBinEntity(
                "inspections", "qc_inspection_lot", "code"));
        registry.register(new SimpleRecycleBinEntity("coas", "qc_coa", "code"));
        registry.register(new SimpleRecycleBinEntity(
                "msds", "qc_msds", "product_name"));
        registry.register(new SimpleRecycleBinEntity(
                "hazard-credentials", "qc_hazard_credential", "holder_name"));
    }
}
