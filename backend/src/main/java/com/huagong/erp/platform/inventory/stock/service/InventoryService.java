package com.huagong.erp.platform.inventory.stock.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.inventory.stock.dto.InventoryQuery;
import com.huagong.erp.platform.inventory.stock.dto.InventoryTransactionView;
import com.huagong.erp.platform.inventory.stock.dto.InventoryView;
import com.huagong.erp.platform.inventory.stock.entity.InvInventory;
import com.huagong.erp.platform.inventory.stock.entity.InvInventoryTransaction;
import com.huagong.erp.platform.inventory.stock.mapper.InvInventoryMapper;
import com.huagong.erp.platform.inventory.stock.mapper.InvInventoryTransactionMapper;
import com.huagong.erp.platform.inventory.warehouse.entity.InvWarehouse;
import com.huagong.erp.platform.inventory.warehouse.mapper.InvWarehouseMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InventoryService {

    private final InvInventoryMapper inventoryMapper;
    private final InvInventoryTransactionMapper transactionMapper;
    private final InvProductMapper productMapper;
    private final InvWarehouseMapper warehouseMapper;

    public PageResult<InventoryView> page(InventoryQuery query) {
        var wrapper = Wrappers.<InvInventory>lambdaQuery();
        if (query.getProductId() != null) {
            wrapper.eq(InvInventory::getProductId, query.getProductId());
        }
        if (query.getWarehouseId() != null) {
            wrapper.eq(InvInventory::getWarehouseId, query.getWarehouseId());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            Set<Long> productIds = productMapper.selectList(Wrappers.<InvProduct>lambdaQuery()
                            .and(w -> w.like(InvProduct::getName, keyword)
                                    .or().like(InvProduct::getCode, keyword)
                                    .or().like(InvProduct::getSpec, keyword)))
                    .stream().map(InvProduct::getId).collect(Collectors.toSet());
            if (productIds.isEmpty()) {
                return new PageResult<>(List.of(), 0, query.getCurrent(), query.getSize());
            }
            wrapper.in(InvInventory::getProductId, productIds);
        }
        wrapper.orderByDesc(InvInventory::getQuantity).orderByDesc(InvInventory::getId);

        Page<InvInventory> page = inventoryMapper.selectPage(query.toPage(), wrapper);
        List<InventoryView> views = toViews(page.getRecords());
        return new PageResult<>(views, page.getTotal(), page.getCurrent(), page.getSize());
    }

    public PageResult<InventoryTransactionView> transactions(InventoryQuery query) {
        var wrapper = Wrappers.<InvInventoryTransaction>lambdaQuery();
        if (query.getProductId() != null) {
            wrapper.eq(InvInventoryTransaction::getProductId, query.getProductId());
        }
        if (query.getWarehouseId() != null) {
            wrapper.eq(InvInventoryTransaction::getWarehouseId, query.getWarehouseId());
        }
        wrapper.orderByDesc(InvInventoryTransaction::getOccurredAt)
                .orderByDesc(InvInventoryTransaction::getId);

        Page<InvInventoryTransaction> page = transactionMapper.selectPage(query.toPage(), wrapper);
        List<InvInventoryTransaction> records = page.getRecords();
        Set<Long> productIds = records.stream().map(InvInventoryTransaction::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> warehouseIds = records.stream().map(InvInventoryTransaction::getWarehouseId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, InvProduct> products = productIds.isEmpty()
                ? Map.of()
                : productMapper.selectBatchIds(productIds).stream()
                        .collect(Collectors.toMap(InvProduct::getId, product -> product));
        Map<Long, InvWarehouse> warehouses = warehouseIds.isEmpty()
                ? Map.of()
                : warehouseMapper.selectBatchIds(warehouseIds).stream()
                        .collect(Collectors.toMap(InvWarehouse::getId, warehouse -> warehouse));

        List<InventoryTransactionView> views = records.stream().map(record -> {
            InvProduct product = products.get(record.getProductId());
            InvWarehouse warehouse = warehouses.get(record.getWarehouseId());
            return new InventoryTransactionView(
                    record.getId(), record.getBizType(), record.getBizNo(),
                    record.getBatchNo(), record.getExpiryDate(), record.getDirection(),
                    record.getProductId(), product == null ? null : product.getName(),
                    record.getWarehouseId(), warehouse == null ? null : warehouse.getName(),
                    record.getQuantity(), record.getBeforeQty(), record.getAfterQty(),
                    record.getUnitPrice(), record.getOccurredAt());
        }).toList();
        return new PageResult<>(views, page.getTotal(), page.getCurrent(), page.getSize());
    }

    private List<InventoryView> toViews(List<InvInventory> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Set<Long> productIds = records.stream().map(InvInventory::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> warehouseIds = records.stream().map(InvInventory::getWarehouseId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, InvProduct> products = productIds.isEmpty()
                ? Map.of()
                : productMapper.selectBatchIds(productIds).stream()
                        .collect(Collectors.toMap(InvProduct::getId, product -> product));
        Map<Long, InvWarehouse> warehouses = warehouseIds.isEmpty()
                ? Map.of()
                : warehouseMapper.selectBatchIds(warehouseIds).stream()
                        .collect(Collectors.toMap(InvWarehouse::getId, warehouse -> warehouse));

        return records.stream().map(record -> {
            InvProduct product = products.get(record.getProductId());
            InvWarehouse warehouse = warehouses.get(record.getWarehouseId());
            return new InventoryView(
                    record.getId(), record.getProductId(),
                    product == null ? null : product.getCode(),
                    product == null ? null : product.getName(),
                    product == null ? null : product.getSpec(),
                    product == null ? null : product.getUnit(),
                    record.getWarehouseId(),
                    warehouse == null ? null : warehouse.getName(),
                    record.getQuantity(), record.getUpdatedAt());
        }).toList();
    }
}
