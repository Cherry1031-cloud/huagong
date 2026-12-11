package com.huagong.erp.platform.inventory.stock.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.inventory.stock.entity.InvInventory;
import com.huagong.erp.platform.inventory.stock.entity.InvInventoryTransaction;
import com.huagong.erp.platform.inventory.stock.mapper.InvInventoryMapper;
import com.huagong.erp.platform.inventory.stock.mapper.InvInventoryTransactionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class StockLedgerService {

    private final InvInventoryMapper inventoryMapper;
    private final InvInventoryTransactionMapper transactionMapper;

    public void increase(Long productId, Long warehouseId, BigDecimal quantity, BigDecimal unitPrice,
                         String bizType, Long bizId, String bizNo) {
        increase(productId, warehouseId, quantity, unitPrice, unitPrice, bizType, bizId, bizNo, null, null);
    }

    public void increase(Long productId, Long warehouseId, BigDecimal quantity, BigDecimal unitPrice,
                         String bizType, Long bizId, String bizNo, String batchNo, LocalDate expiryDate) {
        increase(productId, warehouseId, quantity, unitPrice, unitPrice, bizType, bizId, bizNo, batchNo, expiryDate);
    }

    /**
     * 入库：按成本增加移动加权平均成本。
     *
     * @param unitPrice 单据单价
     * @param cost      入库单位成本
     */
    public void increase(Long productId, Long warehouseId, BigDecimal quantity, BigDecimal unitPrice,
                         String bizType, Long bizId, String bizNo,
                         String batchNo, LocalDate expiryDate, Long locationId) {
        increase(productId, warehouseId, quantity, unitPrice, unitPrice, bizType, bizId, bizNo,
                batchNo, expiryDate, locationId);
    }

    public void increase(Long productId, Long warehouseId, BigDecimal quantity, BigDecimal unitPrice,
                         BigDecimal cost, String bizType, Long bizId, String bizNo,
                         String batchNo, LocalDate expiryDate) {
        increase(productId, warehouseId, quantity, unitPrice, cost, bizType, bizId, bizNo,
                batchNo, expiryDate, null);
    }

    public void increase(Long productId, Long warehouseId, BigDecimal quantity, BigDecimal unitPrice,
                         BigDecimal cost, String bizType, Long bizId, String bizNo,
                         String batchNo, LocalDate expiryDate, Long locationId) {
        BigDecimal unitCost = cost == null ? BigDecimal.ZERO : cost;
        inventoryMapper.increase(IdWorker.getId(), productId, warehouseId, quantity, unitCost);
        InvInventory inventory = inventoryMapper.selectByProductWarehouse(productId, warehouseId);
        BigDecimal after = inventory == null ? quantity : inventory.getQuantity();
        BigDecimal before = after.subtract(quantity);
        record(productId, warehouseId, bizType, bizId, bizNo, "IN", quantity, before, after,
                unitPrice, unitCost, unitCost.multiply(quantity), batchNo, expiryDate, locationId);
    }

    public BigDecimal decrease(Long productId, Long warehouseId, BigDecimal quantity, BigDecimal unitPrice,
                               String bizType, Long bizId, String bizNo) {
        return decrease(productId, warehouseId, quantity, unitPrice, bizType, bizId, bizNo, null, null);
    }

    /**
     * 出库：按当前移动加权平均成本结转，返回本次出库单位成本。
     */
    public BigDecimal decrease(Long productId, Long warehouseId, BigDecimal quantity, BigDecimal unitPrice,
                               String bizType, Long bizId, String bizNo,
                               String batchNo, LocalDate expiryDate) {
        return decrease(productId, warehouseId, quantity, unitPrice, bizType, bizId, bizNo,
                batchNo, expiryDate, null);
    }

    public BigDecimal decrease(Long productId, Long warehouseId, BigDecimal quantity, BigDecimal unitPrice,
                               String bizType, Long bizId, String bizNo,
                               String batchNo, LocalDate expiryDate, Long locationId) {
        InvInventory inventory = inventoryMapper.selectForUpdate(productId, warehouseId);
        if (inventory == null || inventory.getQuantity() == null
                || inventory.getQuantity().compareTo(quantity) < 0) {
            throw BizException.conflict("库存不足，无法出库");
        }
        BigDecimal before = inventory.getQuantity();
        BigDecimal unitCost = inventory.getAvgCost() == null ? BigDecimal.ZERO : inventory.getAvgCost();
        int updated = inventoryMapper.decrease(productId, warehouseId, quantity);
        if (updated == 0) {
            throw BizException.conflict("库存不足，无法出库");
        }
        BigDecimal after = before.subtract(quantity);
        record(productId, warehouseId, bizType, bizId, bizNo, "OUT", quantity, before, after,
                unitPrice, unitCost, unitCost.multiply(quantity), batchNo, expiryDate, locationId);
        return unitCost;
    }

    /**
     * 盘点调整：仅当当前库存仍等于账面数量时生效。
     */
    public void adjust(Long productId, Long warehouseId, BigDecimal delta, BigDecimal unitPrice,
                       String bizType, Long bizId, String bizNo, BigDecimal bookQty) {
        if (delta == null || delta.signum() == 0) {
            return;
        }
        InvInventory existing = inventoryMapper.selectByProductWarehouse(productId, warehouseId);
        BigDecimal unitCost = existing == null || existing.getAvgCost() == null
                ? (unitPrice == null ? BigDecimal.ZERO : unitPrice)
                : existing.getAvgCost();
        int updated = inventoryMapper.adjust(productId, warehouseId, delta, bookQty);
        if (updated == 0) {
            InvInventory current = inventoryMapper.selectByProductWarehouse(productId, warehouseId);
            if (current == null && bookQty.signum() == 0 && delta.signum() > 0) {
                inventoryMapper.increase(IdWorker.getId(), productId, warehouseId, delta, unitCost);
            } else {
                throw BizException.conflict("库存已发生变化，请重新盘点");
            }
        }
        BigDecimal after = bookQty.add(delta);
        record(productId, warehouseId, bizType, bizId, bizNo,
                delta.signum() > 0 ? "IN" : "OUT", delta.abs(), bookQty, after,
                unitPrice, unitCost, unitCost.multiply(delta.abs()), null, null, null);
    }

    private void record(Long productId, Long warehouseId, String bizType, Long bizId, String bizNo,
                        String direction, BigDecimal quantity, BigDecimal before, BigDecimal after,
                        BigDecimal unitPrice, BigDecimal unitCost, BigDecimal costAmount,
                        String batchNo, LocalDate expiryDate, Long locationId) {
        InvInventoryTransaction transaction = new InvInventoryTransaction();
        transaction.setTenantId(com.huagong.erp.common.tenant.TenantContext.getOrDefault());
        transaction.setProductId(productId);
        transaction.setWarehouseId(warehouseId);
        transaction.setLocationId(locationId);
        transaction.setBizType(bizType);
        transaction.setBizId(bizId);
        transaction.setBizNo(bizNo);
        transaction.setBatchNo(batchNo);
        transaction.setExpiryDate(expiryDate);
        transaction.setDirection(direction);
        transaction.setQuantity(quantity);
        transaction.setBeforeQty(before);
        transaction.setAfterQty(after);
        transaction.setUnitPrice(unitPrice == null ? BigDecimal.ZERO : unitPrice);
        transaction.setUnitCost(scale(unitCost));
        transaction.setCostAmount(scale(costAmount));
        transaction.setOccurredAt(LocalDateTime.now());
        transaction.setCreatedAt(LocalDateTime.now());
        transactionMapper.insert(transaction);
    }

    private BigDecimal scale(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }
}
