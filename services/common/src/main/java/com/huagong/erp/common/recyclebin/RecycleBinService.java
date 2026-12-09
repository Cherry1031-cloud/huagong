package com.huagong.erp.common.recyclebin;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

/** Tenant-scoped list/restore/purge over soft-deleted rows. */
@Service
public class RecycleBinService {

    private final JdbcTemplate jdbc;
    private final RecycleBinRegistry registry;

    public RecycleBinService(JdbcTemplate jdbc, RecycleBinRegistry registry) {
        this.jdbc = jdbc;
        this.registry = registry;
    }

    public PageResult<RecycleBinDtos.RecycleItem> items(String entityKey, int page, int size,
                                                        String keyword) {
        RecycleBinEntity entity = registry.require(entityKey);
        int safeSize = Math.min(Math.max(size, 1), 200);
        int offset = (Math.max(page, 1) - 1) * safeSize;
        String table = "`" + entity.table() + "`";
        StringBuilder where = new StringBuilder(
                " WHERE tenant_id = ? AND deleted_at IS NOT NULL");
        List<Object> filter = new java.util.ArrayList<>();
        filter.add(TenantContext.tenantId());
        if (StringUtils.hasText(keyword)) {
            where.append(" AND `").append(entity.nameColumn()).append("` LIKE ?");
            filter.add("%" + keyword.trim() + "%");
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + where,
                Long.class, filter.toArray());
        List<Object> pageArgs = new java.util.ArrayList<>(filter);
        pageArgs.add(safeSize);
        pageArgs.add(offset);
        List<RecycleBinDtos.RecycleItem> records = jdbc.query(
                "SELECT id, `" + entity.nameColumn() + "` AS name, deleted_at FROM " + table
                        + where + " ORDER BY deleted_at DESC, id DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> new RecycleBinDtos.RecycleItem(
                        String.valueOf(rs.getLong("id")), rs.getString("name"),
                        rs.getObject("deleted_at", LocalDateTime.class)),
                pageArgs.toArray());
        return new PageResult<>(records, total == null ? 0 : total,
                Math.max(page, 1), safeSize);
    }

    @Transactional
    public void restore(String entityKey, long id) {
        RecycleBinEntity entity = registry.require(entityKey);
        int updated = jdbc.update("UPDATE `" + entity.table() + "`"
                        + " SET deleted_at = NULL, updated_at = NOW(3)"
                        + " WHERE id = ? AND tenant_id = ? AND deleted_at IS NOT NULL",
                id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("回收站记录不存在");
        }
    }

    @Transactional
    public int restoreBatch(String entityKey, java.util.List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw BizException.badRequest("请选择要恢复的记录");
        }
        if (ids.size() > 200) {
            throw BizException.badRequest("单次最多恢复 200 条");
        }
        int restored = 0;
        for (Long id : ids) {
            if (id != null) {
                restore(entityKey, id);
                restored++;
            }
        }
        return restored;
    }

    @Transactional
    public int purgeBatch(String entityKey, java.util.List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw BizException.badRequest("请选择要彻底删除的记录");
        }
        if (ids.size() > 200) {
            throw BizException.badRequest("单次最多彻底删除 200 条");
        }
        int purged = 0;
        for (Long id : ids) {
            if (id != null) {
                purge(entityKey, id);
                purged++;
            }
        }
        return purged;
    }

    @Transactional
    public void purge(String entityKey, long id) {
        RecycleBinEntity entity = registry.require(entityKey);
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM `" + entity.table() + "`"
                        + " WHERE id = ? AND tenant_id = ? AND deleted_at IS NOT NULL",
                Integer.class, id, TenantContext.tenantId());
        if (existing == null || existing == 0) {
            throw BizException.notFound("回收站记录不存在");
        }
        entity.purge(jdbc, TenantContext.tenantId(), id);
        jdbc.update("DELETE FROM `" + entity.table() + "`"
                + " WHERE id = ? AND tenant_id = ? AND deleted_at IS NOT NULL",
                id, TenantContext.tenantId());
    }
}
