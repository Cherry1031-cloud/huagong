package com.huagong.erp.platform.inventory.location.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.inventory.location.dto.LocationRequest;
import com.huagong.erp.platform.inventory.location.dto.LocationView;
import com.huagong.erp.platform.inventory.location.entity.InvLocation;
import com.huagong.erp.platform.inventory.location.mapper.InvLocationMapper;
import com.huagong.erp.platform.inventory.warehouse.entity.InvWarehouse;
import com.huagong.erp.platform.inventory.warehouse.mapper.InvWarehouseMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class LocationService {

    private final InvLocationMapper locationMapper;
    private final InvWarehouseMapper warehouseMapper;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public PageResult<LocationView> page(PageParam query, Long warehouseId) {
        var wrapper = Wrappers.<InvLocation>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(InvLocation::getCode, keyword)
                    .or().like(InvLocation::getName, keyword));
        }
        if (warehouseId != null) {
            wrapper.eq(InvLocation::getWarehouseId, warehouseId);
        }
        wrapper.orderByAsc(InvLocation::getWarehouseId).orderByAsc(InvLocation::getCode);
        Page<InvLocation> page = locationMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public Long create(LocationRequest request) {
        requireWarehouse(request.warehouseId());
        ensureUnique(request.warehouseId(), request.code(), null);
        InvLocation location = new InvLocation();
        apply(location, request);
        locationMapper.insert(location);
        return location.getId();
    }

    @Transactional
    public void update(Long id, LocationRequest request) {
        InvLocation location = require(id);
        requireWarehouse(request.warehouseId());
        ensureUnique(request.warehouseId(), request.code(), id);
        apply(location, request);
        locationMapper.updateById(location);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        Long tenantId = com.huagong.erp.common.tenant.TenantContext.getOrDefault();
        java.math.BigDecimal stock = jdbc.queryForObject("""
                SELECT COALESCE(SUM(quantity), 0) FROM inv_location_stock
                WHERE tenant_id = ? AND location_id = ?
                """, java.math.BigDecimal.class, tenantId, id);
        if (stock != null && stock.signum() > 0) {
            throw BizException.conflict("库位仍有库存，不能删除");
        }
        Integer drafts = jdbc.queryForObject("""
                SELECT (SELECT COUNT(*) FROM inv_stock_in
                         WHERE tenant_id = ? AND location_id = ? AND status = 'DRAFT' AND deleted_at IS NULL)
                     + (SELECT COUNT(*) FROM inv_stock_out
                         WHERE tenant_id = ? AND location_id = ? AND status = 'DRAFT' AND deleted_at IS NULL)
                     + (SELECT COUNT(*) FROM inv_transfer
                         WHERE tenant_id = ? AND status = 'DRAFT' AND deleted_at IS NULL
                           AND (from_location_id = ? OR to_location_id = ?))
                     + (SELECT COUNT(*) FROM inv_stocktake
                         WHERE tenant_id = ? AND location_id = ? AND status = 'DRAFT' AND deleted_at IS NULL)
                """, Integer.class, tenantId, id, tenantId, id, tenantId, id, id,
                tenantId, id);
        if (drafts != null && drafts > 0) {
            throw BizException.conflict("库位仍被草稿单据引用，不能删除");
        }
        locationMapper.deleteById(id);
    }

    private InvLocation require(Long id) {
        InvLocation location = locationMapper.selectById(id);
        if (location == null) {
            throw BizException.notFound("库位不存在");
        }
        return location;
    }

    private void requireWarehouse(Long warehouseId) {
        InvWarehouse warehouse = warehouseMapper.selectById(warehouseId);
        if (warehouse == null) {
            throw BizException.notFound("仓库不存在");
        }
    }

    private void ensureUnique(Long warehouseId, String code, Long excludeId) {
        Long count = locationMapper.selectCount(Wrappers.<InvLocation>lambdaQuery()
                .eq(InvLocation::getWarehouseId, warehouseId)
                .eq(InvLocation::getCode, code.trim())
                .ne(excludeId != null, InvLocation::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("该仓库下库位编码已存在");
        }
    }

    private String normalizeZone(String value) {
        String zone = StringUtils.hasText(value) ? value.trim().toUpperCase() : "NORMAL";
        if (!java.util.Set.of("NORMAL", "COLD", "FROZEN", "CONTROLLED").contains(zone)) {
            throw BizException.badRequest("温区只能是 NORMAL/COLD/FROZEN/CONTROLLED");
        }
        return zone;
    }

    private String normalizeIsolation(String value) {
        String type = StringUtils.hasText(value) ? value.trim().toUpperCase() : "NONE";
        if (!java.util.Set.of("NONE", "HAZMAT", "QUARANTINE", "RECALL").contains(type)) {
            throw BizException.badRequest("隔离区只能是 NONE/HAZMAT/QUARANTINE/RECALL");
        }
        return type;
    }

    private void apply(InvLocation location, LocationRequest request) {
        location.setWarehouseId(request.warehouseId());
        location.setTemperatureZone(normalizeZone(request.temperatureZone()));
        location.setIsolationType(normalizeIsolation(request.isolationType()));
        location.setCode(request.code().trim());
        location.setName(request.name().trim());
        location.setStatus(request.status() == null ? 1 : request.status());
        location.setRemark(request.remark());
    }

    private List<LocationView> toViews(List<InvLocation> locations) {
        if (locations.isEmpty()) {
            return List.of();
        }
        Set<Long> warehouseIds = locations.stream().map(InvLocation::getWarehouseId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> names = warehouseIds.isEmpty() ? Map.of()
                : warehouseMapper.selectBatchIds(warehouseIds).stream()
                .collect(Collectors.toMap(InvWarehouse::getId, InvWarehouse::getName));
        return locations.stream().map(location -> new LocationView(
                location.getId(), location.getWarehouseId(),
                names.get(location.getWarehouseId()), location.getTemperatureZone(),
                location.getIsolationType(), location.getCode(), location.getName(),
                location.getStatus(), location.getRemark(), location.getCreatedAt())).toList();
    }
}
