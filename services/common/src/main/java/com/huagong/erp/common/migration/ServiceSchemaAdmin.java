package com.huagong.erp.common.migration;

import com.huagong.erp.common.tenant.TenantDataSourceFactory;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.List;

/**
 * DDL helpers for per-service tenant schemas. Only validated identifiers are
 * interpolated.
 */
public class ServiceSchemaAdmin {

    private static final String FLYWAY_HISTORY = "flyway_schema_history";

    private final TenantDataSourceFactory factory;
    private final JdbcTemplate jdbc;

    public ServiceSchemaAdmin(TenantDataSourceFactory factory) {
        this.factory = factory;
        DataSource server = factory.serverDataSource();
        this.jdbc = new JdbcTemplate(server);
    }

    public void createSchema(String schema) {
        requireIdentifier(schema);
        jdbc.execute("CREATE DATABASE `" + schema
                + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
    }

    public void dropSchema(String schema) {
        requireIdentifier(schema);
        jdbc.execute("DROP DATABASE IF EXISTS `" + schema + "`");
    }

    public boolean exists(String schema) {
        requireIdentifier(schema);
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name = ?",
                Integer.class, schema);
        return count != null && count > 0;
    }

    public List<String> schemas() {
        return jdbc.queryForList(
                "SELECT schema_name FROM information_schema.schemata", String.class);
    }

    public int tableCount(String schema) {
        requireIdentifier(schema);
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = ? AND table_type = 'BASE TABLE'
                """, Integer.class, schema);
        return count == null ? 0 : count;
    }

    public void copySchema(String source, String target) {
        requireIdentifier(source);
        requireIdentifier(target);
        if (exists(target)) {
            throw new IllegalStateException("target schema exists: " + target);
        }
        createSchema(target);
        try {
            copyTablesInto(source, target);
        } catch (RuntimeException ex) {
            dropSchema(target);
            throw ex;
        }
    }

    public void copyTablesInto(String source, String target) {
        requireIdentifier(source);
        requireIdentifier(target);
        for (String table : tables(source)) {
            requireIdentifier(table);
            String ddl = jdbc.queryForObject(
                    "SHOW CREATE TABLE `" + source + "`.`" + table + "`",
                    (rs, rowNum) -> rs.getString(2));
            String prefix = "CREATE TABLE `" + table + "`";
            if (ddl == null || !ddl.startsWith(prefix)) {
                throw new IllegalStateException("unexpected DDL for " + table);
            }
            jdbc.execute("CREATE TABLE `" + target + "`.`" + table + "`"
                    + ddl.substring(prefix.length()));
            jdbc.execute("INSERT INTO `" + target + "`.`" + table
                    + "` SELECT * FROM `" + source + "`.`" + table + "`");
        }
    }

    public void purgeData(String schema) {
        requireIdentifier(schema);
        for (String table : tables(schema)) {
            if (FLYWAY_HISTORY.equals(table)) {
                continue;
            }
            requireIdentifier(table);
            jdbc.execute("TRUNCATE TABLE `" + schema + "`.`" + table + "`");
        }
    }

    private List<String> tables(String schema) {
        requireIdentifier(schema);
        return jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = ? AND table_type = 'BASE TABLE'
                ORDER BY table_name
                """, String.class, schema);
    }

    private static void requireIdentifier(String value) {
        if (value == null || !value.matches("[A-Za-z0-9_]+")) {
            throw new IllegalStateException("invalid identifier: " + value);
        }
    }
}
