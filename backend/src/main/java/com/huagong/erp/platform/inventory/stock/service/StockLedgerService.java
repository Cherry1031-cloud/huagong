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
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class StockLedgerService {

    private final InvInventoryMapper inventoryMapper;
    private final InvInventoryTransactionMapper transactionMapper;

    public void increase(Long productId, Long warehouseId, BigDecimal quantity, BigDecimal unitPrice,
                         String bizType, Long bizId, String bizNo) {
        inventoryMapper.increase(IdWorker.getId(), productId, warehouseId, quantity);
        InvInventory inventory = inventoryMapper.selectByProductWarehouse(productId, warehouseId);
        BigDecimal after = inventory == null ? quantity : inventory.getQuantity();
        BigDecimal before = after.subtract(quantity);
        record(productId, warehouseId, bizType, bizId, bizNo, "IN", quantity, before, after, unitPrice);
    }

    public void decrease(Long productId, Long warehouseId, BigDecimal quantity, BigDecimal unitPrice,
                         String bizType, Long bizId, String bizNo) {
        int updated = inventoryMapper.decrease(productId, warehouseId, quantity);
        if (updated == 0) {
            throw BizException.conflict("库存不足，无法出库");
        }
        InvInventory inventory = inventoryMapper.selectByProductWarehouse(productId, warehouseId);
        BigDecimal after = inventory == null ? BigDecimal.ZERO : inventory.getQuantity();
        BigDecimal before = after.add(quantity);
        record(productId, warehouseId, bizType, bizId, bizNo, "OUT", quantity, before, after, unitPrice);
    }

    private void record(Long productId, Long warehouseId, String bizType, Long bizId, String bizNo,
                        String direction, BigDecimal quantity, BigDecimal before, BigDecimal after,
                        BigDecimal unitPrice) {
        InvInventoryTransaction transaction = new InvInventoryTransaction();
        transaction.setTenantId(1L);
        transaction.setProductId(productId);
        transaction.setWarehouseId(warehouseId);
        transaction.setBizType(bizType);
        transaction.setBizId(bizId);
        transaction.setBizNo(bizNo);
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
