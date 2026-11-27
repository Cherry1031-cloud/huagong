package com.huagong.erp.platform.tenant.dto;

public record TenantSyncResult(
        int menusAdded,
        int roleMenusAdded,
        int accountsAdded,
        int dictTypesAdded,
        int dictItemsAdded,
        int configsAdded,
        int numberRulesAdded
) {
    public TenantSyncResult plus(TenantSyncResult other) {
        return new TenantSyncResult(
                menusAdded + other.menusAdded,
                roleMenusAdded + other.roleMenusAdded,
                accountsAdded + other.accountsAdded,
                dictTypesAdded + other.dictTypesAdded,
                dictItemsAdded + other.dictItemsAdded,
                configsAdded + other.configsAdded,
                numberRulesAdded + other.numberRulesAdded);
    }
}
