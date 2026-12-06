package com.huagong.erp.sales.document;

import com.huagong.erp.common.id.IdGenerator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public class SalesItemRepository {

    private final JdbcTemplate jdbc;
    private final IdGenerator ids;

    public SalesItemRepository(JdbcTemplate jdbc, IdGenerator ids) {
        this.jdbc = jdbc;
        this.ids = ids;
    }

    public void writeQuotationItems(long tenantId, long documentId, List<LineItemRequest> items) {
        for (int i = 0; i < items.size(); i++) {
            LineItemRequest item = items.get(i);
            ItemMath.Amounts a = ItemMath.compute(item);
            jdbc.update("""
                    INSERT INTO sal_quotation_item
                        (id, tenant_id, quotation_id, line_no, product_id, product_name, spec, unit,
                         quantity, unit_price, tax_rate, discount_rate, amount_incl_tax,
                         amount_excl_tax, tax_amount, cost_price, cost_amount, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), tenantId, documentId, lineNo(item, i), item.productId(),
                    item.productName(), item.spec(), item.unit(), ItemMath.nz(item.quantity()),
                    ItemMath.nz(item.unitPrice()), ItemMath.nz(item.taxRate()),
                    ItemMath.nz(item.discountRate()), a.incl(), a.excl(), a.tax(),
                    ItemMath.nz(item.costPrice()), a.cost(), item.remark());
        }
    }

    public void writeContractItems(long tenantId, long documentId, List<LineItemRequest> items) {
        for (int i = 0; i < items.size(); i++) {
            LineItemRequest item = items.get(i);
            ItemMath.Amounts a = ItemMath.compute(item);
            jdbc.update("""
                    INSERT INTO sal_contract_item
                        (id, tenant_id, contract_id, line_no, product_id, product_name, spec, unit,
                         quantity, delivered_quantity, unit_price, tax_rate, discount_rate,
                         amount_incl_tax, amount_excl_tax, tax_amount, cost_price, cost_amount, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), tenantId, documentId, lineNo(item, i), item.productId(),
                    item.productName(), item.spec(), item.unit(), ItemMath.nz(item.quantity()),
                    ItemMath.nz(item.unitPrice()), ItemMath.nz(item.taxRate()),
                    ItemMath.nz(item.discountRate()), a.incl(), a.excl(), a.tax(),
                    ItemMath.nz(item.costPrice()), a.cost(), item.remark());
        }
    }

    public void writeDeliveryItems(long tenantId, long documentId, List<LineItemRequest> items) {
        for (int i = 0; i < items.size(); i++) {
            LineItemRequest item = items.get(i);
            if (item.contractItemId() == null) {
                throw new IllegalArgumentException("出库明细缺少合同行: " + item.productName());
            }
            BigDecimal amount = ItemMath.nz(item.quantity()).multiply(ItemMath.nz(item.unitPrice()));
            BigDecimal cost = ItemMath.nz(item.quantity()).multiply(ItemMath.nz(item.costPrice()));
            jdbc.update("""
                    INSERT INTO sal_delivery_item
                        (id, tenant_id, delivery_id, contract_item_id, product_id, product_name,
                         unit, quantity, unit_price, amount, unit_cost, cost_amount, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), tenantId, documentId, item.contractItemId(), item.productId(),
                    item.productName(), item.unit(), ItemMath.nz(item.quantity()),
                    ItemMath.nz(item.unitPrice()), amount, ItemMath.nz(item.costPrice()),
                    cost, item.remark());
        }
    }

    public void writeReturnItems(long tenantId, long documentId, List<LineItemRequest> items) {
        for (int i = 0; i < items.size(); i++) {
            LineItemRequest item = items.get(i);
            if (item.productId() == null) {
                throw new IllegalArgumentException("退货明细缺少商品: " + item.productName());
            }
            BigDecimal amount = ItemMath.nz(item.quantity()).multiply(ItemMath.nz(item.unitPrice()));
            jdbc.update("""
                    INSERT INTO sal_return_item
                        (id, tenant_id, return_id, product_id, product_name, spec, unit,
                         quantity, unit_price, amount, cost_price, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), tenantId, documentId, item.productId(), item.productName(),
                    item.spec(), item.unit(), ItemMath.nz(item.quantity()),
                    ItemMath.nz(item.unitPrice()), amount, ItemMath.nz(item.costPrice()),
                    item.remark());
        }
    }

    public List<LineItemView> quotationItems(long tenantId, long documentId) {
        return jdbc.query("""
                SELECT * FROM sal_quotation_item
                WHERE tenant_id = ? AND quotation_id = ? AND deleted_at IS NULL
                ORDER BY line_no, id
                """, documentItemMapper(), tenantId, documentId);
    }

    public List<LineItemView> contractItems(long tenantId, long documentId) {
        return jdbc.query("""
                SELECT * FROM sal_contract_item
                WHERE tenant_id = ? AND contract_id = ? AND deleted_at IS NULL
                ORDER BY line_no, id
                """, documentItemMapper(), tenantId, documentId);
    }

    public List<LineItemView> deliveryItems(long tenantId, long documentId) {
        return jdbc.query("""
                SELECT * FROM sal_delivery_item
                WHERE tenant_id = ? AND delivery_id = ? AND deleted_at IS NULL
                ORDER BY id
                """, (rs, rowNum) -> new LineItemView(
                String.valueOf(rs.getLong("id")), rowNum + 1,
                nullableId(rs.getObject("product_id")),
                nullableId(rs.getObject("contract_item_id")),
                rs.getString("product_name"), null, rs.getString("unit"),
                rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_price"),
                null, null, rs.getBigDecimal("amount"), rs.getBigDecimal("amount"),
                BigDecimal.ZERO, rs.getBigDecimal("unit_cost"), rs.getBigDecimal("cost_amount"),
                rs.getString("remark")), tenantId, documentId);
    }

    public List<LineItemView> returnItems(long tenantId, long documentId) {
        return jdbc.query("""
                SELECT * FROM sal_return_item
                WHERE tenant_id = ? AND return_id = ? AND deleted_at IS NULL
                ORDER BY id
                """, (rs, rowNum) -> new LineItemView(
                String.valueOf(rs.getLong("id")), rowNum + 1,
                nullableId(rs.getObject("product_id")), null,
                rs.getString("product_name"), rs.getString("spec"), rs.getString("unit"),
                rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_price"),
                null, null, rs.getBigDecimal("amount"), rs.getBigDecimal("amount"),
                BigDecimal.ZERO, rs.getBigDecimal("cost_price"), BigDecimal.ZERO,
                rs.getString("remark")), tenantId, documentId);
    }

    public void deleteQuotationItems(long tenantId, long documentId) {
        jdbc.update("DELETE FROM sal_quotation_item WHERE tenant_id = ? AND quotation_id = ?",
                tenantId, documentId);
    }

    public void deleteContractItems(long tenantId, long documentId) {
        jdbc.update("DELETE FROM sal_contract_item WHERE tenant_id = ? AND contract_id = ?",
                tenantId, documentId);
    }

    public void deleteDeliveryItems(long tenantId, long documentId) {
        jdbc.update("DELETE FROM sal_delivery_item WHERE tenant_id = ? AND delivery_id = ?",
                tenantId, documentId);
    }

    public void deleteReturnItems(long tenantId, long documentId) {
        jdbc.update("DELETE FROM sal_return_item WHERE tenant_id = ? AND return_id = ?",
                tenantId, documentId);
    }

    public static List<ItemMath.Amounts> amounts(List<LineItemRequest> items) {
        return items.stream().map(ItemMath::compute).toList();
    }

    private static RowMapper<LineItemView> documentItemMapper() {
        return (rs, rowNum) -> new LineItemView(
                String.valueOf(rs.getLong("id")), rs.getInt("line_no"),
                nullableId(rs.getObject("product_id")), null,
                rs.getString("product_name"), rs.getString("spec"), rs.getString("unit"),
                rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_price"),
                rs.getBigDecimal("tax_rate"), rs.getBigDecimal("discount_rate"),
                rs.getBigDecimal("amount_incl_tax"), rs.getBigDecimal("amount_excl_tax"),
                rs.getBigDecimal("tax_amount"), rs.getBigDecimal("cost_price"),
                rs.getBigDecimal("cost_amount"), rs.getString("remark"));
    }

    private static int lineNo(LineItemRequest item, int index) {
        return item.lineNo() == null ? index + 1 : item.lineNo();
    }

    private static String nullableId(Object value) {
        return value instanceof Number number ? String.valueOf(number.longValue()) : null;
    }
}
