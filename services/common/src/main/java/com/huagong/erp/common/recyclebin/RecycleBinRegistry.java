package com.huagong.erp.common.recyclebin;

import com.huagong.erp.common.api.BizException;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Per-service registry of entities exposed in the recycle bin. */
@Component
public class RecycleBinRegistry {

    private final Map<String, RecycleBinEntity> entities = new ConcurrentHashMap<>();

    public void register(RecycleBinEntity entity) {
        if (!entity.key().matches("[a-z][a-z0-9-]{0,40}")) {
            throw new IllegalArgumentException("invalid recycle bin key: " + entity.key());
        }
        if (!entity.table().matches("[a-z][a-z0-9_]{0,60}")) {
            throw new IllegalArgumentException("invalid recycle bin table: " + entity.table());
        }
        if (!entity.nameColumn().matches("[a-z][a-z0-9_]{0,60}")) {
            throw new IllegalArgumentException(
                    "invalid recycle bin name column: " + entity.nameColumn());
        }
        entities.put(entity.key(), entity);
    }

    public java.util.Collection<RecycleBinEntity> all() {
        return java.util.List.copyOf(entities.values());
    }

    public RecycleBinEntity require(String key) {
        RecycleBinEntity entity = entities.get(key);
        if (entity == null) {
            throw BizException.notFound("回收站实体未注册: " + key);
        }
        return entity;
    }
}
