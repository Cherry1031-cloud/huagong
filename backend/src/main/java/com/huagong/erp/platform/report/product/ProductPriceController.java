package com.huagong.erp.platform.report.product;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class ProductPriceController {

    private final JdbcTemplate jdbc;

    @GetMapping("/product-price-ledger")
    @RequiresPermission({"report:price:query", "report:query"})
    public Result<ProductPriceDtos.Ledger> ledger(
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Integer year) {
        int targetYear = year == null ? LocalDate.now().getYear() : year;
        boolean canViewPurchaseCost = com.huagong.erp.platform.auth.security.PermissionChecker.has("pur:order:query");
        List<ProductPriceDtos.Entry> entries = new ArrayList<>();
        if (canViewPurchaseCost) {
            entries.addAll(entries("PURCHASE", productId, targetYear));
        }
        entries.addAll(saleEntries(productId, targetYear));
        entries.sort((a, b) -> {
            int byDate = b.date().compareTo(a.date());
            return byDate != 0 ? byDate : b.code().compareTo(a.code());
        });

        BigDecimal purchaseQty = BigDecimal.ZERO;
        BigDecimal purchaseAmount = BigDecimal.ZERO;
        BigDecimal saleQty = BigDecimal.ZERO;
        BigDecimal saleAmount = BigDecimal.ZERO;
        String productName = productId == null ? "全部产品" : null;
        for (ProductPriceDtos.Entry entry : entries) {
            if (productName == null) {
                productName = entry.productName();
            }
            if ("PURCHASE".equals(entry.type())) {
                purchaseQty = purchaseQty.add(entry.quantity());
                purchaseAmount = purchaseAmount.add(entry.amount());
            } else {
                saleQty = saleQty.add(entry.quantity());
                saleAmount = saleAmount.add(entry.amount());
            }
        }
        return Result.success(new ProductPriceDtos.Ledger(
                new ProductPriceDtos.Summary(productId == null ? null : String.valueOf(productId),
                        productName, targetYear, purchaseQty, purchaseAmount,
                        average(purchaseAmount, purchaseQty), saleQty, saleAmount,
                        average(saleAmount, saleQty)),
                entries));
    }

    private List<ProductPriceDtos.Entry> entries(String type, Long productId, int year) {
        String table = "PURCHASE".equals(type) ? "inv_stock_in" : "inv_stock_out";
        String itemTable = table + "_item";
        String productFilter = productId == null ? "" : " AND i.product_id = ? ";
        Object[] args = productId == null
                ? new Object[]{TenantContext.getOrDefault(), year}
                : new Object[]{TenantContext.getOrDefault(), year, productId};
        String sql = """
                SELECT i.id, d.code, d.biz_date, i.batch_no, i.product_name,
                       i.quantity, i.unit_price, i.amount
                FROM %s i
                JOIN %s d ON d.id = i.%s_id AND d.tenant_id = i.tenant_id
                WHERE i.tenant_id = ? AND i.deleted_at IS NULL AND d.deleted_at IS NULL
                  AND YEAR(d.biz_date) = ?
                %s
                ORDER BY d.biz_date DESC, i.id DESC
                """.formatted(itemTable, table,
                "PURCHASE".equals(type) ? "stock_in" : "stock_out", productFilter);
        return jdbc.query(sql, (rs, rowNum) -> new ProductPriceDtos.Entry(
                String.valueOf(rs.getLong("id")), type,
                rs.getObject("biz_date", LocalDate.class), rs.getString("code"),
                rs.getString("batch_no"), rs.getString("product_name"),
                rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_price"),
                rs.getBigDecimal("amount")), args);
    }

    private List<ProductPriceDtos.Entry> saleEntries(Long productId, int year) {
        String productFilter = productId == null ? "" : " AND t.product_id = ? ";
        Object[] args = productId == null
                ? new Object[]{TenantContext.getOrDefault(), year}
                : new Object[]{TenantContext.getOrDefault(), year, productId};
        String sql = """
                SELECT t.id, t.biz_no, DATE(t.occurred_at) AS biz_date,
                       t.batch_no, p.name AS product_name,
                       t.quantity, t.unit_price,
                       ROUND(t.quantity * t.unit_price, 4) AS amount
                FROM inv_inventory_transaction t
                LEFT JOIN inv_product p ON p.id = t.product_id AND p.tenant_id = t.tenant_id
                WHERE t.tenant_id = ?
                  AND t.biz_type = 'SALES_DELIVERY'
                  AND t.direction = 'OUT'
                  AND YEAR(t.occurred_at) = ?
                %s
                ORDER BY t.occurred_at DESC, t.id DESC
                """.formatted(productFilter);
        return jdbc.query(sql, (rs, rowNum) -> new ProductPriceDtos.Entry(
                String.valueOf(rs.getLong("id")), "SALE",
                rs.getObject("biz_date", LocalDate.class), rs.getString("biz_no"),
                rs.getString("batch_no"), rs.getString("product_name"),
                rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_price"),
                rs.getBigDecimal("amount")), args);
    }

    private static BigDecimal average(BigDecimal amount, BigDecimal quantity) {
        if (amount == null || quantity == null || quantity.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return amount.divide(quantity, 4, RoundingMode.HALF_UP);
    }
}
