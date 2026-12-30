package com.huagong.erp.platform.inventory.batch.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.inventory.batch.dto.BatchQuery;
import com.huagong.erp.platform.inventory.batch.dto.BatchView;
import com.huagong.erp.platform.inventory.batch.entity.InvStockBatch;
import com.huagong.erp.platform.inventory.batch.mapper.InvStockBatchMapper;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.inventory.warehouse.entity.InvWarehouse;
import com.huagong.erp.platform.inventory.warehouse.mapper.InvWarehouseMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StockBatchService {

    public static final String ADJUSTMENT_BATCH = "盘点调整";
    public static final int EXPIRING_DAYS = 30;

    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final InvStockBatchMapper batchMapper;
    private final InvProductMapper productMapper;
    private final InvWarehouseMapper warehouseMapper;

    @Transactional
    public void increase(Long productId, Long warehouseId, String batchNo, LocalDate productionDate,
                         LocalDate expiryDate, BigDecimal quantity) {
        increase(productId, warehouseId, batchNo, productionDate, expiryDate, quantity,
                BigDecimal.ZERO);
    }

    @Transactional
    public void increase(Long productId, Long warehouseId, String batchNo, LocalDate productionDate,
                         LocalDate expiryDate, BigDecimal quantity, BigDecimal unitCost) {
        batchMapper.increase(IdWorker.getId(), productId, warehouseId, batchNo,
                productionDate, expiryDate, quantity,
                unitCost == null ? BigDecimal.ZERO : unitCost);
    }

    @Transactional
    public void decrease(Long productId, Long warehouseId, String batchNo, BigDecimal quantity) {
        int updated = batchMapper.decrease(productId, warehouseId, batchNo, quantity);
        if (updated == 0) {
            throw BizException.conflict("批次库存不足，无法出库");
        }
    }

    public boolean hasStock(Long productId, Long warehouseId) {
        Long count = batchMapper.selectCount(Wrappers.<InvStockBatch>query()
                .eq("product_id", productId)
                .eq("warehouse_id", warehouseId)
                .gt("quantity", BigDecimal.ZERO));
        return count != null && count > 0;
    }

    public boolean hasAnyBatch(Long productId, Long warehouseId) {
        Long count = batchMapper.selectCount(Wrappers.<InvStockBatch>query()
                .eq("product_id", productId)
                .eq("warehouse_id", warehouseId));
        return count != null && count > 0;
    }

    public List<InvStockBatch> available(Long productId, Long warehouseId) {
        return batchMapper.selectList(Wrappers.<InvStockBatch>query()
                .eq("product_id", productId)
                .eq("warehouse_id", warehouseId)
                .eq("quality_status", "RELEASED")
                .gt("quantity", BigDecimal.ZERO)
                .last("order by (expiry_date is null) asc, expiry_date asc, id asc"));
    }

    public BigDecimal frozenQuantity(Long productId, Long warehouseId) {
        BigDecimal val = jdbc.queryForObject("""
                SELECT COALESCE(SUM(quantity), 0) FROM inv_stock_batch
                WHERE tenant_id = ? AND product_id = ? AND warehouse_id = ?
                  AND quality_status <> 'RELEASED' AND deleted_at IS NULL
                """, BigDecimal.class, com.huagong.erp.common.tenant.TenantContext.getOrDefault(), productId, warehouseId);
        return val == null ? BigDecimal.ZERO : val;
    }

    /** When quarantined batches exist, ensure outbound quantity stays within released+unbatched stock. */
    public void assertOutboundAllowed(Long productId, Long warehouseId, BigDecimal quantity) {
        if (productId == null || warehouseId == null || quantity == null) {
            return;
        }
        BigDecimal frozen = frozenQuantity(productId, warehouseId);
        if (frozen.signum() <= 0) {
            return;
        }
        BigDecimal total = jdbc.queryForObject("""
                SELECT COALESCE(SUM(quantity), 0) FROM inv_inventory
                WHERE tenant_id = ? AND product_id = ? AND warehouse_id = ?
                """, BigDecimal.class, com.huagong.erp.common.tenant.TenantContext.getOrDefault(), productId, warehouseId);
        BigDecimal usable = (total == null ? BigDecimal.ZERO : total).subtract(frozen).max(BigDecimal.ZERO);
        if (quantity.compareTo(usable) > 0) {
            throw BizException.conflict("批次库存质检冻结中，当前可用库存仅 "
                    + usable.stripTrailingZeros().toPlainString() + "，请先通过质检或调整出库数量");
        }
    }

    public void updateQualityStatus(Long productId, String batchNo, String qualityStatus) {
        if (productId == null || batchNo == null || batchNo.isBlank()) {
            return;
        }
        jdbc.update("""
                UPDATE inv_stock_batch SET quality_status = ?, updated_at = NOW(3)
                WHERE tenant_id = ? AND product_id = ? AND batch_no = ? AND deleted_at IS NULL
                """, qualityStatus, com.huagong.erp.common.tenant.TenantContext.getOrDefault(), productId, batchNo.trim());
    }


    public InvStockBatch find(Long productId, Long warehouseId, String batchNo) {
        return batchMapper.selectOne(Wrappers.<InvStockBatch>query()
                .eq("product_id", productId)
                .eq("warehouse_id", warehouseId)
                .eq("batch_no", batchNo)
                .last("limit 1"));
    }

    /**
     * 按到期日优先消耗批次，返回实际从批次中扣减的数量；不足部分视为未分批库存。
     */
    @Transactional
    public BigDecimal consumeFefo(Long productId, Long warehouseId, BigDecimal quantity) {
        BigDecimal remaining = quantity;
        BigDecimal consumed = BigDecimal.ZERO;
        for (InvStockBatch batch : available(productId, warehouseId)) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal take = batch.getQuantity().min(remaining);
            if (take.signum() <= 0) {
                continue;
            }
            int updated = batchMapper.decrease(productId, warehouseId, batch.getBatchNo(), take);
            if (updated == 0) {
                throw BizException.conflict("库存已发生变化，请重新盘点");
            }
            remaining = remaining.subtract(take);
            consumed = consumed.add(take);
        }
        return consumed;
    }

    @Transactional
    public void addAdjustment(Long productId, Long warehouseId, BigDecimal quantity) {
        if (quantity.signum() <= 0) {
            return;
        }
        increase(productId, warehouseId, ADJUSTMENT_BATCH, null, null, quantity);
    }

    public PageResult<BatchView> page(BatchQuery query) {
        var wrapper = Wrappers.<InvStockBatch>query();
        if (query.getProductId() != null) {
            wrapper.eq("product_id", query.getProductId());
        }
        if (query.getWarehouseId() != null) {
            wrapper.eq("warehouse_id", query.getWarehouseId());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            Set<Long> productIds = productMapper.selectList(Wrappers.<InvProduct>lambdaQuery()
                            .and(w -> w.like(InvProduct::getName, keyword)
                                    .or().like(InvProduct::getCode, keyword)))
                    .stream().map(InvProduct::getId).collect(Collectors.toSet());
            wrapper.and(w -> {
                w.like("batch_no", keyword);
                if (!productIds.isEmpty()) {
                    w.or().in("product_id", productIds);
                }
            });
        }
        LocalDate today = LocalDate.now();
        LocalDate expiringBefore = today.plusDays(EXPIRING_DAYS);
        if ("EXPIRED".equals(query.getExpiryStatus())) {
            wrapper.isNotNull("expiry_date").lt("expiry_date", today);
        } else if ("EXPIRING".equals(query.getExpiryStatus())) {
            wrapper.isNotNull("expiry_date").ge("expiry_date", today).le("expiry_date", expiringBefore);
        } else if ("NORMAL".equals(query.getExpiryStatus())) {
            wrapper.and(w -> w.isNull("expiry_date").or().gt("expiry_date", expiringBefore));
        }
        wrapper.last("order by (expiry_date is null) asc, expiry_date asc, id desc");

        Page<InvStockBatch> page = batchMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    private List<BatchView> toViews(List<InvStockBatch> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Set<Long> productIds = records.stream().map(InvStockBatch::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> warehouseIds = records.stream().map(InvStockBatch::getWarehouseId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, InvProduct> products = productIds.isEmpty()
                ? Map.of()
                : productMapper.selectBatchIds(productIds).stream()
                        .collect(Collectors.toMap(InvProduct::getId, product -> product));
        Map<Long, InvWarehouse> warehouses = warehouseIds.isEmpty()
                ? Map.of()
                : warehouseMapper.selectBatchIds(warehouseIds).stream()
                        .collect(Collectors.toMap(InvWarehouse::getId, warehouse -> warehouse));

        LocalDate today = LocalDate.now();
        return records.stream().map(batch -> {
            InvProduct product = products.get(batch.getProductId());
            InvWarehouse warehouse = warehouses.get(batch.getWarehouseId());
            Long days = batch.getExpiryDate() == null
                    ? null
                    : ChronoUnit.DAYS.between(today, batch.getExpiryDate());
            String status;
            if (batch.getExpiryDate() == null) {
                status = "NORMAL";
            } else if (batch.getExpiryDate().isBefore(today)) {
                status = "EXPIRED";
            } else if (!batch.getExpiryDate().isAfter(today.plusDays(EXPIRING_DAYS))) {
                status = "EXPIRING";
            } else {
                status = "NORMAL";
            }
            return new BatchView(
                    batch.getId(), batch.getProductId(),
                    product == null ? null : product.getCode(),
                    product == null ? null : product.getName(),
                    batch.getWarehouseId(),
                    warehouse == null ? null : warehouse.getName(),
                    batch.getBatchNo(), batch.getProductionDate(), batch.getExpiryDate(),
                    batch.getQuantity(), batch.getUnitCost(),
                    (batch.getUnitCost() == null ? BigDecimal.ZERO : batch.getUnitCost())
                            .multiply(batch.getQuantity() == null ? BigDecimal.ZERO : batch.getQuantity()),
                    days, status, batch.getQualityStatus());
        }).toList();
    }
}
