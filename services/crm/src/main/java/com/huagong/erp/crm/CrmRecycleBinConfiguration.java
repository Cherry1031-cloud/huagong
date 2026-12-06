package com.huagong.erp.crm;

import com.huagong.erp.common.recyclebin.RecycleBinEntity;
import com.huagong.erp.common.recyclebin.RecycleBinRegistry;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Registers CRM soft-deleted tables in the generic recycle bin. Customer
 * purge also removes its contacts and follow-ups.
 */
@Configuration
public class CrmRecycleBinConfiguration {

    public CrmRecycleBinConfiguration(RecycleBinRegistry registry) {
        registry.register(new CustomerEntity());
        registry.register(new SimpleEntity("leads", "crm_lead", "name"));
        registry.register(new SimpleEntity("contacts", "crm_contact", "name"));
        registry.register(new SimpleEntity("follow-ups", "crm_follow_up", "content"));
    }

    private record SimpleEntity(String key, String table, String nameColumn)
            implements RecycleBinEntity {
    }

    private static final class CustomerEntity implements RecycleBinEntity {

        @Override
        public String key() {
            return "customers";
        }

        @Override
        public String table() {
            return "crm_customer";
        }

        @Override
        public String nameColumn() {
            return "name";
        }

        @Override
        public void purge(JdbcTemplate jdbc, long tenantId, long id) {
            jdbc.update("DELETE FROM crm_contact WHERE tenant_id = ? AND customer_id = ?",
                    tenantId, id);
            jdbc.update("DELETE FROM crm_follow_up WHERE tenant_id = ? AND customer_id = ?",
                    tenantId, id);
        }
    }
}
