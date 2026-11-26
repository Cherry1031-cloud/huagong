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
import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class StockLedgerService {

    private final InvInventoryMapper inventoryMapper;
    private final InvInventoryTransactionMapper transactionMapper;

    public void increase(Long productId, Long warehouseId, BigDecimal quantity, BigDecimal unitPrice,
                         String bizType, Long bizId, String bizNo) {
        increase(productId, warehouseId, quantity, unitPrice, bizType, bizId, bizNo, null, null);
    }

    public void increase(Long productId, Long warehouseId, BigDecimal quantity, BigDecimal unitPrice,
                         String bizType, Long bizId, String bizNo, String batchNo, LocalDate expiryDate) {
        inventoryMapper.increase(IdWorker.getId(), productId, warehouseId, quantity);
        InvInventory inventory = inventoryMapper.selectByProductWarehouse(productId, warehouseId);
        BigDecimal after = inventory == null ? quantity : inventory.getQuantity();
        BigDecimal before = after.subtract(quantity);
        record(productId, warehouseId, bizType, bizId, bizNo, "IN", quantity, before, after,
                unitPrice, batchNo, expiryDate);
    }

    public void decrease(Long productId, Long warehouseId, BigDecimal quantity, BigDecimal unitPrice,
                         String bizType, Long bizId, String bizNo) {
        decrease(productId, warehouseId, quantity, unitPrice, bizType, bizId, bizNo, null, null);
    }

    public void decrease(Long productId, Long warehouseId, BigDecimal quantity, BigDecimal unitPrice,
                         String bizType, Long bizId, String bizNo, String batchNo, LocalDate expiryDate) {
        int updated = inventoryMapper.decrease(productId, warehouseId, quantity);
        if (updated == 0) {
            throw BizException.conflict("库存不足，无法出库");
        }
        InvInventory inventory = inventoryMapper.selectByProductWarehouse(productId, warehouseId);
        BigDecimal after = inventory == null ? BigDecimal.ZERO : inventory.getQuantity();
        BigDecimal before = after.add(quantity);
        record(productId, warehouseId, bizType, bizId, bizNo, "OUT", quantity, before, after,
                unitPrice, batchNo, expiryDate);
    }

    /**
     * 盘点调整：仅当当前库存仍等于账面数量时生效，否则视为库存已变化。
     */
    public void adjust(Long productId, Long warehouseId, BigDecimal delta, BigDecimal unitPrice,
                       String bizType, Long bizId, String bizNo, BigDecimal bookQty) {
        if (delta == null || delta.signum() == 0) {
            return;
        }
        int updated = inventoryMapper.adjust(productId, warehouseId, delta, bookQty);
        if (updated == 0) {
            InvInventory existing = inventoryMapper.selectByProductWarehouse(productId, warehouseId);
            if (existing == null && bookQty.signum() == 0 && delta.signum() > 0) {
                inventoryMapper.increase(IdWorker.getId(), productId, warehouseId, delta);
            } else {
                throw BizException.conflict("库存已发生变化，请重新盘点");
            }
        }
        BigDecimal after = bookQty.add(delta);
        record(productId, warehouseId, bizType, bizId, bizNo,
                delta.signum() > 0 ? "IN" : "OUT", delta.abs(), bookQty, after, unitPrice, null, null);
    }

    private void record(Long productId, Long warehouseId, String bizType, Long bizId, String bizNo,
                        String direction, BigDecimal quantity, BigDecimal before, BigDecimal after,
                        BigDecimal unitPrice, String batchNo, LocalDate expiryDate) {
        InvInventoryTransaction transaction = new InvInventoryTransaction();
        transaction.setTenantId(1L);
        transaction.setProductId(productId);
        transaction.setWarehouseId(warehouseId);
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
        transaction.setOccurredAt(LocalDateTime.now());
        transaction.setCreatedAt(LocalDateTime.now());
        transactionMapper.insert(transaction);
    }
}
