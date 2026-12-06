package com.huagong.erp.hr;

import com.huagong.erp.common.recyclebin.RecycleBinRegistry;
import com.huagong.erp.common.recyclebin.SimpleRecycleBinEntity;
import org.springframework.context.annotation.Configuration;

@Configuration
public class HrRecycleBinConfiguration {

    public HrRecycleBinConfiguration(RecycleBinRegistry registry) {
        registry.register(new SimpleRecycleBinEntity(
                "employees", "hr_employee", "name"));
        registry.register(new SimpleRecycleBinEntity(
                "leave-types", "hr_leave_type", "name"));
        registry.register(new SimpleRecycleBinEntity(
                "leave-requests", "hr_leave_request", "code"));
        registry.register(new SimpleRecycleBinEntity(
                "payrolls", "hr_payroll", "period"));
    }
}
