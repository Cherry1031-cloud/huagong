package com.huagong.erp.common.tenant;

import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.migration.ServiceMigrationProperties;
import com.huagong.erp.common.migration.ServiceMigrationService;
import com.huagong.erp.common.migration.ServiceSchemaAdmin;
import com.huagong.erp.common.migration.ServiceSchemaMigrator;
import com.huagong.erp.common.outbox.HttpOutboxSink;
import com.huagong.erp.common.outbox.LoggingOutboxSink;
import com.huagong.erp.common.outbox.OutboxProperties;
import com.huagong.erp.common.outbox.OutboxRelay;
import com.huagong.erp.common.outbox.OutboxSink;
import com.huagong.erp.common.outbox.OutboxWriter;
import com.huagong.erp.common.web.InternalTokenGuard;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;

/**
 * Wires the tenant-routed DataSource, per-service tenant migration and outbox.
 * Business services only need to scan `com.huagong.erp` and supply their
 * repositories/controllers.
 */
@Configuration
@EnableScheduling
@EnableConfigurationProperties({
        ServiceTenantProperties.class,
        ServiceMigrationProperties.class,
        OutboxProperties.class
})
public class CommonServiceConfiguration {

    @Bean
    public TenantDataSourceFactory tenantDataSourceFactory(ServiceTenantProperties properties) {
        return new TenantDataSourceFactory(properties);
    }

    @Bean
    @Primary
    public DataSource dataSource(TenantDataSourceFactory factory) {
        return new TenantRoutingDataSource(factory);
    }

    @Bean
    public JdbcTemplate jdbcTemplate(DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }

    @Bean
    public PlatformTransactionManager transactionManager(DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }

    @Bean
    public IdGenerator idGenerator(
            @Value("${SERVICE_NODE_ID:${HOSTNAME:0}}") String node) {
        return new IdGenerator(node);
    }

    @Bean
    public InternalTokenGuard internalTokenGuard(
            @Value("${service.internal-token:change-me-internal-token}") String token) {
        return new InternalTokenGuard(token);
    }

    @Bean
    public ServiceSchemaAdmin serviceSchemaAdmin(TenantDataSourceFactory factory) {
        return new ServiceSchemaAdmin(factory);
    }

    @Bean
    public ServiceSchemaMigrator serviceSchemaMigrator(TenantDataSourceFactory factory,
                                                       ServiceMigrationProperties properties) {
        return new ServiceSchemaMigrator(factory, properties);
    }

    @Bean
    public ServiceMigrationService serviceMigrationService(TenantDataSourceFactory factory,
                                                           ServiceSchemaAdmin admin,
                                                           ServiceSchemaMigrator migrator,
                                                           ServiceMigrationProperties properties) {
        return new ServiceMigrationService(factory, admin, migrator, properties);
    }

    @Bean
    public OutboxWriter outboxWriter(TenantDataSourceFactory factory, IdGenerator idGenerator,
                                     JdbcTemplate jdbcTemplate) {
        return new OutboxWriter(factory, idGenerator, jdbcTemplate);
    }

    @Bean
    @ConditionalOnMissingBean(OutboxSink.class)
    public OutboxSink outboxSink(OutboxProperties properties,
                                 ServiceTenantProperties tenantProperties,
                                 tools.jackson.databind.ObjectMapper json,
                                 @Value("${service.internal-token:change-me-internal-token}")
                                 String internalToken) {
        if (properties.hasRoutes()) {
            return new HttpOutboxSink(properties, tenantProperties, json, internalToken);
        }
        return new LoggingOutboxSink(properties);
    }

    @Bean
    @ConditionalOnProperty(prefix = "service.outbox", name = "enabled",
            havingValue = "true", matchIfMissing = true)
    public OutboxRelay outboxRelay(TenantDataSourceFactory factory, OutboxWriter writer,
                                   OutboxSink sink, OutboxProperties properties,
                                   ServiceSchemaAdmin admin) {
        return new OutboxRelay(factory, writer, sink, properties, admin);
    }

    @Bean
    public TenantDataSourceHealthIndicator tenantDataSourceHealthIndicator(
            TenantDataSourceFactory factory) {
        return new TenantDataSourceHealthIndicator(factory);
    }
}
