package com.huagong.erp.identity.tenant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * DDL helpers for tenant schemas. Only names produced by
 * {@link TenantSchemaNames} (or validated identifiers read from
 * information_schema) are interpolated into SQL.
 */
@Component
public class TenantSchemaAdmin {

    private static final Logger log = LoggerFactory.getLogger(TenantSchemaAdmin.class);
    private static final String FLYWAY_HISTORY = "flyway_schema_history";

    private final TenantServerJdbc serverJdbc;

    public TenantSchemaAdmin(TenantServerJdbc serverJdbc) {
        this.serverJdbc = serverJdbc;
    }

    private JdbcTemplate jdbc() {
        return serverJdbc.jdbc();
    }

    public void createSchema(String schemaName) {
        requireIdentifier(schemaName);
        jdbc().execute("CREATE DATABASE `" + schemaName
                + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        log.info("created tenant schema {}", schemaName);
    }

    public void dropSchema(String schemaName) {
        requireIdentifier(schemaName);
        jdbc().execute("DROP DATABASE IF EXISTS `" + schemaName + "`");
        log.info("dropped tenant schema {}", schemaName);
    }

    public boolean schemaExists(String schemaName) {
        requireIdentifier(schemaName);
        Integer count = jdbc().queryForObject("""
                SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name = ?
                """, Integer.class, schemaName);
        return count != null && count > 0;
    }

    public List<String> listSchemas() {
        return jdbc().queryForList("SELECT schema_name FROM information_schema.schemata", String.class);
    }

    public int tableCount(String schemaName) {
        requireIdentifier(schemaName);
        Integer count = jdbc().queryForObject("""
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = ? AND table_type = 'BASE TABLE'
                """, Integer.class, schemaName);
        return count == null ? 0 : count;
    }

    /**
     * Removes migration seed rows so provisioning can write tenant data from
     * the control plane instead. Keeps Flyway history intact.
     */
    public int purgeData(String schemaName) {
        List<String> tables = dataTables(schemaName);
        for (String table : tables) {
            requireIdentifier(table);
            if (FLYWAY_HISTORY.equals(table)) {
                continue;
            }
            jdbc().execute("TRUNCATE TABLE `" + schemaName + "`.`" + table + "`");
        }
        return tables.size();
    }

    /**
     * Copies every base table (including Flyway history) into a new schema.
     * The target must not exist. Used for backup and restore.
     */
    public void copySchema(String source, String target) {
        requireIdentifier(source);
        requireIdentifier(target);
        if (schemaExists(target)) {
            throw new IllegalStateException("target schema already exists: " + target);
        }
        createSchema(target);
        try {
            copyTablesInto(source, target);
        } catch (RuntimeException ex) {
            dropSchema(target);
            throw ex;
        }
    }

    /**
     * Copies every base table into an existing schema. Callers own failure
     * cleanup because they may be restoring in place.
     */
    public void copyTablesInto(String source, String target) {
        requireIdentifier(source);
        requireIdentifier(target);
        for (String table : dataTables(source)) {
            requireIdentifier(table);
            createTableWithDefinition(source, target, table);
            jdbc().execute("INSERT INTO `" + target + "`.`" + table
                    + "` SELECT * FROM `" + source + "`.`" + table + "`");
        }
    }

    /**
     * Replays SHOW CREATE TABLE instead of CREATE TABLE ... LIKE because LIKE
     * does not preserve partitioning (V84 partitions login/audit/stock tables).
     */
    private void createTableWithDefinition(String source, String target, String table) {
        String ddl = jdbc().queryForObject(
                "SHOW CREATE TABLE `" + source + "`.`" + table + "`",
                (rs, rowNum) -> rs.getString(2));
        String prefix = "CREATE TABLE `" + table + "`";
        if (ddl == null || !ddl.startsWith(prefix)) {
            throw new IllegalStateException("unexpected CREATE TABLE output for " + table);
        }
        jdbc().execute("CREATE TABLE `" + target + "`.`" + table + "`"
                + ddl.substring(prefix.length()));
    }

    private List<String> dataTables(String schemaName) {
        requireIdentifier(schemaName);
        return jdbc().queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = ? AND table_type = 'BASE TABLE'
                ORDER BY table_name
                """, String.class, schemaName);
    }

    private static void requireIdentifier(String value) {
        if (!TenantSchemaNames.isIdentifier(value)) {
            throw new IllegalArgumentException("invalid schema/table identifier: " + value);
        }
    }
}
