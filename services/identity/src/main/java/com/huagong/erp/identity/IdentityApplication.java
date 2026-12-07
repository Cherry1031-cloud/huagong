package com.huagong.erp.identity;

import com.huagong.erp.identity.auth.IdentityProperties;
import com.huagong.erp.identity.tenant.TenantDbProperties;
import com.huagong.erp.identity.tenant.TenantMigrationProperties;
import com.huagong.erp.identity.tenant.TenantProvisioningProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({
        IdentityProperties.class,
        TenantDbProperties.class,
        TenantProvisioningProperties.class,
        TenantMigrationProperties.class
})
public class IdentityApplication {

    public static void main(String[] args) {
        SpringApplication.run(IdentityApplication.class, args);
    }
}
