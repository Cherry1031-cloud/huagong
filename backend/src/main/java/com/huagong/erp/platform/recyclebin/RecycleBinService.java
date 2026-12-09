package com.huagong.erp.platform.recyclebin;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Monolith recycle bin over a fixed table whitelist. */
@Service
@RequiredArgsConstructor
public class RecycleBinService {

    private static final Map<String, Entity> ENTITIES = entities();

    private final JdbcTemplate jdbc;

    public PageResult<Row> items(String entityKey, int page, int size, String keyword) {
        Entity entity = require(entityKey);
        int safeSize = Math.min(Math.max(size, 1), 200);
        int offset = (Math.max(page, 1) - 1) * safeSize;
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(
                " WHERE tenant_id = ? AND deleted_at IS NOT NULL");
        args.add(TenantContext.getOrDefault());
        if (StringUtils.hasText(keyword)) {
            where.append(" AND `").append(entity.nameColumn()).append("` LIKE ?");
            args.add("%" + keyword.trim() + "%");
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM `" + entity.table() + "`" + where,
                Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(safeSize);
        pageArgs.add(offset);
        List<Row> rows = jdbc.query("SELECT id, `" + entity.nameColumn() + "` AS name, deleted_at FROM `"
                        + entity.table() + "`" + where + " ORDER BY deleted_at DESC LIMIT ? OFFSET ?",
                (rs, index) -> new Row(String.valueOf(rs.getLong("id")), rs.getString("name"),
                        rs.getObject("deleted_at", LocalDateTime.class)), pageArgs.toArray());
        return new PageResult<>(rows, total == null ? 0 : total, Math.max(page, 1), safeSize);
    }

    @Transactional
    public void restore(String entityKey, long id) {
        Entity entity = require(entityKey);
        int updated = jdbc.update("UPDATE `" + entity.table()
                + "` SET deleted_at = NULL, updated_at = NOW(3)"
                + " WHERE id = ? AND tenant_id = ? AND deleted_at IS NOT NULL",
                id, TenantContext.getOrDefault());
        if (updated == 0) {
            throw BizException.notFound("回收站记录不存在");
        }
    }

    @Transactional
    public void purge(String entityKey, long id) {
        Entity entity = require(entityKey);
        int deleted = jdbc.update("DELETE FROM `" + entity.table()
                        + "` WHERE id = ? AND tenant_id = ? AND deleted_at IS NOT NULL",
                id, TenantContext.getOrDefault());
        if (deleted == 0) {
            throw BizException.notFound("回收站记录不存在");
        }
    }

    /** Optional retention cleanup across tenants; disabled by callers when days <= 0. */
    @Transactional
    public int cleanupExpired(int retentionDays, int batchSize) {
        if (retentionDays <= 0) {
            return 0;
        }
        LocalDateTime cutoff = LocalDateTime.now().minusDays(retentionDays);
        int limit = Math.min(Math.max(batchSize, 1), 1000);
        int deleted = 0;
        for (Entity entity : ENTITIES.values()) {
            deleted += jdbc.update("DELETE FROM `" + entity.table()
                            + "` WHERE deleted_at IS NOT NULL AND deleted_at < ? LIMIT ?",
                    cutoff, limit);
        }
        return deleted;
    }

    @Transactional
    public int restoreBatch(String entityKey, List<Long> ids) {
        return batch(entityKey, ids, true);
    }

    @Transactional
    public int purgeBatch(String entityKey, List<Long> ids) {
        return batch(entityKey, ids, false);
    }

    private int batch(String entityKey, List<Long> ids, boolean restore) {
        if (ids == null || ids.isEmpty()) {
            throw BizException.badRequest("请选择记录");
        }
        if (ids.size() > 200) {
            throw BizException.badRequest("单次最多处理 200 条");
        }
        int count = 0;
        for (Long id : ids) {
            if (id == null) {
                continue;
            }
            if (restore) {
                restore(entityKey, id);
            } else {
                purge(entityKey, id);
            }
            count++;
        }
        return count;
    }

    private Entity require(String key) {
        Entity entity = ENTITIES.get(key);
        if (entity == null) {
            throw BizException.badRequest("不支持的回收站实体：" + key);
        }
        return entity;
    }

    private static Map<String, Entity> entities() {
        Map<String, Entity> map = new LinkedHashMap<>();
        map.put("customers", new Entity("crm_customer", "name"));
        map.put("contacts", new Entity("crm_contact", "name"));
        map.put("leads", new Entity("crm_lead", "name"));
        map.put("follow-ups", new Entity("crm_follow_up", "content"));
        map.put("contracts", new Entity("sal_contract", "title"));
        map.put("quotations", new Entity("sal_quotation", "title"));
        map.put("suppliers", new Entity("pur_supplier", "name"));
        map.put("purchase-orders", new Entity("pur_order", "code"));
        map.put("products", new Entity("inv_product", "name"));
        map.put("warehouses", new Entity("inv_warehouse", "name"));
        return Map.copyOf(map);
    }

    public record Entity(String table, String nameColumn) {
    }

    public record Row(String id, String name, LocalDateTime deletedAt) {
    }
}
