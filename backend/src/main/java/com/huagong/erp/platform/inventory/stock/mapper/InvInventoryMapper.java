package com.huagong.erp.platform.inventory.stock.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.inventory.stock.entity.InvInventory;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;

@Mapper
public interface InvInventoryMapper extends BaseMapper<InvInventory> {

    @Insert("""
            insert into inv_inventory(id, tenant_id, product_id, warehouse_id, quantity, avg_cost)
            values(#{id}, 1, #{productId}, #{warehouseId}, #{quantity}, #{cost})
            on duplicate key update
                avg_cost = (quantity * avg_cost + #{quantity} * #{cost}) / (quantity + #{quantity}),
                quantity = quantity + #{quantity}
            """)
    int increase(@Param("id") Long id,
                 @Param("productId") Long productId,
                 @Param("warehouseId") Long warehouseId,
                 @Param("quantity") BigDecimal quantity,
                 @Param("cost") BigDecimal cost);

    @Update("""
            update inv_inventory
            set quantity = quantity - #{quantity}
            where tenant_id = 1
              and product_id = #{productId}
              and warehouse_id = #{warehouseId}
              and quantity >= #{quantity}
            """)
    int decrease(@Param("productId") Long productId,
                 @Param("warehouseId") Long warehouseId,
                 @Param("quantity") BigDecimal quantity);

    @Update("""
            update inv_inventory
            set quantity = quantity + #{delta}
            where tenant_id = 1
              and product_id = #{productId}
              and warehouse_id = #{warehouseId}
              and quantity = #{bookQty}
            """)
    int adjust(@Param("productId") Long productId,
               @Param("warehouseId") Long warehouseId,
               @Param("delta") BigDecimal delta,
               @Param("bookQty") BigDecimal bookQty);

    @Select("""
            select * from inv_inventory
            where tenant_id = 1 and product_id = #{productId} and warehouse_id = #{warehouseId}
            limit 1
            """)
    InvInventory selectByProductWarehouse(@Param("productId") Long productId,
                                          @Param("warehouseId") Long warehouseId);

    @Select("""
            select * from inv_inventory
            where tenant_id = 1 and product_id = #{productId} and warehouse_id = #{warehouseId}
            limit 1
            for update
            """)
    InvInventory selectForUpdate(@Param("productId") Long productId,
                                 @Param("warehouseId") Long warehouseId);
}
