package com.huagong.erp.common.recyclebin;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Registration of a soft-deleted table exposed in the recycle bin. Table and
 * column names are code constants, never user input.
 */
public interface RecycleBinEntity {

    /** URL-safe key, e.g. "customers". */
    String key();

    String table();

    /** Display column, e.g. "name" or "content". */
    String nameColumn();

    /**
     * Optional cleanup of dependent rows before the entity row is purged.
     */
    default void purge(JdbcTemplate jdbc, long tenantId, long id) {
    }
}
