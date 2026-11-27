package com.huagong.erp.platform;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class PlatformSchemaTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void seedsTheAdminUser() {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from sys_user where tenant_id = 1 and username = 'admin' and deleted_at is null",
                Integer.class);

        assertThat(count).isEqualTo(1);
    }

    @Test
    void seedsTheMenuTreeAndRoleMappings() {
        Integer menus = jdbcTemplate.queryForObject("select count(*) from sys_menu where tenant_id = 1", Integer.class);
        Integer mappings = jdbcTemplate.queryForObject("select count(*) from sys_role_menu where tenant_id = 1", Integer.class);

        assertThat(menus).isGreaterThanOrEqualTo(16);
        assertThat(mappings).isGreaterThanOrEqualTo(16);
    }

    @Test
    void seedsNumberRulesForCustomerAndContract() {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from sys_number_rule where tenant_id = 1 and code in ('CUSTOMER', 'CONTRACT')",
                Integer.class);

        assertThat(count).isEqualTo(2);
    }
}
