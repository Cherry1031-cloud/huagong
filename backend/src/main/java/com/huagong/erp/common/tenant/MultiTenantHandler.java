package com.huagong.erp.common.tenant;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;

public class MultiTenantHandler implements TenantLineHandler {

    @Override
    public Expression getTenantId() {
        return new LongValue(TenantContext.getOrDefault());
    }

    @Override
    public String getTenantIdColumn() {
        return "tenant_id";
    }

    @Override
    public boolean ignoreTable(String tableName) {
        return "sys_tenant".equalsIgnoreCase(tableName)
                || "sys_tenant_bill".equalsIgnoreCase(tableName)
                || "sys_app_release".equalsIgnoreCase(tableName)
                || "sys_dunning_message".equalsIgnoreCase(tableName)
                || "sys_tenant_payment_order".equalsIgnoreCase(tableName)
                || tableName.toLowerCase().startsWith("flyway_");
    }
}
