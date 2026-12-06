package com.huagong.erp.common.recyclebin;

/** Recycle bin entity without dependent-row cleanup. */
public record SimpleRecycleBinEntity(String key, String table, String nameColumn)
        implements RecycleBinEntity {
}
