package com.huagong.erp.platform.inventory.batch.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.inventory.batch.entity.InvStockBatch;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDate;

@Mapper
public interface InvStockBatchMapper extends BaseMapper<InvStockBatch> {

    @Insert("""
            insert into inv_stock_batch(id, tenant_id, product_id, warehouse_id, batch_no,
                                        production_date, expiry_date, quantity, unit_cost)
            values(#{id}, 1, #{productId}, #{warehouseId}, #{batchNo},
                   #{productionDate}, #{expiryDate}, #{quantity}, #{unitCost})
            on duplicate key update
                unit_cost = case when quantity + #{quantity} = 0 then 0
                    else (unit_cost * quantity + #{unitCost} * #{quantity})
                         / (quantity + #{quantity}) end,
                quantity = quantity + #{quantity},
                production_date = coalesce(#{productionDate}, production_date),
                expiry_date = coalesce(#{expiryDate}, expiry_date)
            """)
    int increase(@Param("id") Long id,
                 @Param("productId") Long productId,
                 @Param("warehouseId") Long warehouseId,
                 @Param("batchNo") String batchNo,
                 @Param("productionDate") LocalDate productionDate,
                 @Param("expiryDate") LocalDate expiryDate,
                 @Param("quantity") BigDecimal quantity,
                 @Param("unitCost") BigDecimal unitCost);

    @Update("""
            update inv_stock_batch
            set quantity = quantity - #{quantity}
            where tenant_id = 1
              and product_id = #{productId}
              and warehouse_id = #{warehouseId}
              and batch_no = #{batchNo}
              and quantity >= #{quantity}
            """)
    int decrease(@Param("productId") Long productId,
                 @Param("warehouseId") Long warehouseId,
                 @Param("batchNo") String batchNo,
                 @Param("quantity") BigDecimal quantity);
}
