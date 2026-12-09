package com.huagong.erp.platform.report.custom;

import com.huagong.erp.platform.report.dto.CustomReportDtos;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Whitelisted data sources for user-defined reports. Every SQL fragment here is
 * static; user input only selects columns and supplies bound filter values.
 */
@Component
public class CustomReportSourceRegistry {

    public record Column(String key, String label, String type, String expression,
                         boolean filterable) {
    }

    public record Join(String key, String label, String from, Map<String, Column> columns) {
    }

    public record Source(String key, String label, String from, String tenantColumn,
                         String extraWhere, String orderBy, Map<String, Column> columns,
                         Map<String, Join> joins) {
    }

    private final Map<String, Source> sources = new LinkedHashMap<>();

    public CustomReportSourceRegistry() {
        register(new Source("SALES_CONTRACT", "销售合同",
                """
                sal_contract c
                LEFT JOIN crm_customer cu
                  ON cu.id = c.customer_id AND cu.tenant_id = c.tenant_id
                 AND cu.deleted_at IS NULL
                """,
                "c.tenant_id", "c.deleted_at IS NULL", "c.created_at DESC, c.id DESC",
                columns(
                        column("code", "合同编号", "STRING", "c.code", true),
                        column("title", "合同标题", "STRING", "c.title", true),
                        column("customerName", "客户", "STRING", "COALESCE(cu.name, '')", true),
                        column("status", "状态", "STRING", "c.status", true),
                        column("signDate", "签约日期", "DATE", "c.sign_date", true),
                        column("totalAmount", "合同金额", "NUMBER", "c.total_amount", true),
                        column("createdAt", "创建时间", "DATE", "c.created_at", true)),
                joins(
                        new Join("RECEIVABLE", "收款计划",
                                """
                                LEFT JOIN sal_payment_plan r
                                  ON r.contract_id = c.id AND r.tenant_id = c.tenant_id
                                 AND r.deleted_at IS NULL
                                """,
                                columns(
                                        column("planDate", "计划日期", "DATE", "r.plan_date", true),
                                        column("planAmount", "计划金额", "NUMBER", "r.amount", true),
                                        column("receivedAmount", "已收金额", "NUMBER", "r.received_amount", true),
                                        column("outstandingAmount", "未收金额", "NUMBER",
                                                "GREATEST(r.amount - r.received_amount, 0)", true),
                                        column("planStatus", "收款状态", "STRING", "r.status", true))),
                        new Join("ITEMS", "合同明细",
                                """
                                LEFT JOIN sal_contract_item ci
                                  ON ci.contract_id = c.id AND ci.tenant_id = c.tenant_id
                                 AND ci.deleted_at IS NULL
                                """,
                                columns(
                                        column("lineNo", "行号", "NUMBER", "ci.line_no", true),
                                        column("itemProductName", "产品", "STRING", "ci.product_name", true),
                                        column("itemQuantity", "数量", "NUMBER", "ci.quantity", true),
                                        column("itemUnitPrice", "单价", "NUMBER", "ci.unit_price", true),
                                        column("itemAmount", "行金额", "NUMBER", "ci.amount_incl_tax", true),
                                        column("itemDeliveryDate", "交付日期", "DATE", "ci.delivery_date", true))))));

        register(new Source("PURCHASE_ORDER", "采购订单",
                """
                pur_order o
                LEFT JOIN pur_supplier s
                  ON s.id = o.supplier_id AND s.tenant_id = o.tenant_id
                 AND s.deleted_at IS NULL
                """,
                "o.tenant_id", "o.deleted_at IS NULL", "o.created_at DESC, o.id DESC",
                columns(
                        column("code", "采购单号", "STRING", "o.code", true),
                        column("supplierName", "供应商", "STRING", "COALESCE(s.name, '')", true),
                        column("orderDate", "下单日期", "DATE", "o.order_date", true),
                        column("status", "状态", "STRING", "o.status", true),
                        column("totalQuantity", "数量", "NUMBER", "o.total_quantity", true),
                        column("totalAmount", "金额", "NUMBER", "o.total_amount", true),
                        column("createdAt", "创建时间", "DATE", "o.created_at", true)),
                joins(
                        new Join("RETURN", "采购退货",
                                """
                                LEFT JOIN pur_return pr
                                  ON pr.purchase_order_id = o.id AND pr.tenant_id = o.tenant_id
                                 AND pr.deleted_at IS NULL
                                """,
                                columns(
                                        column("returnCode", "退货单号", "STRING", "pr.code", true),
                                        column("returnDate", "退货日期", "DATE", "pr.return_date", true),
                                        column("returnStatus", "退货状态", "STRING", "pr.status", true),
                                        column("returnQuantity", "退货数量", "NUMBER", "pr.total_quantity", true),
                                        column("returnAmount", "退货金额", "NUMBER", "pr.total_amount", true))))));

        register(new Source("INVENTORY_STOCK", "库存余额",
                """
                inv_inventory i
                JOIN inv_product p ON p.id = i.product_id AND p.tenant_id = i.tenant_id
                JOIN inv_warehouse w ON w.id = i.warehouse_id AND w.tenant_id = i.tenant_id
                """,
                "i.tenant_id",
                "i.deleted_at IS NULL AND p.deleted_at IS NULL AND w.deleted_at IS NULL",
                "p.code, w.name",
                columns(
                        column("productCode", "产品编码", "STRING", "p.code", true),
                        column("productName", "产品", "STRING", "p.name", true),
                        column("warehouseName", "仓库", "STRING", "w.name", true),
                        column("quantity", "库存数量", "NUMBER", "i.quantity", true),
                        column("updatedAt", "更新时间", "DATE", "i.updated_at", true)),
                Map.of()));

        register(new Source("CRM_CUSTOMER", "客户",
                "crm_customer c",
                "c.tenant_id", "c.deleted_at IS NULL", "c.created_at DESC, c.id DESC",
                columns(
                        column("code", "客户编码", "STRING", "c.code", true),
                        column("name", "客户名称", "STRING", "c.name", true),
                        column("status", "状态", "NUMBER", "c.status", true),
                        column("phone", "电话", "STRING", "COALESCE(c.phone, '')", true),
                        column("creditLimit", "信用额度", "NUMBER", "c.credit_limit", true),
                        column("createdAt", "创建时间", "DATE", "c.created_at", true)),
                joins(
                        new Join("CONTRACTS", "合同",
                                """
                                LEFT JOIN sal_contract sc
                                  ON sc.customer_id = c.id AND sc.tenant_id = c.tenant_id
                                 AND sc.deleted_at IS NULL
                                """,
                                columns(
                                        column("contractCode", "合同编号", "STRING", "sc.code", true),
                                        column("contractTitle", "合同标题", "STRING", "sc.title", true),
                                        column("contractStatus", "合同状态", "STRING", "sc.status", true),
                                        column("contractSignDate", "签约日期", "DATE", "sc.sign_date", true),
                                        column("contractAmount", "合同金额", "NUMBER", "sc.total_amount", true))))));
    }

    public List<CustomReportDtos.SourceView> views() {
        return sources.values().stream()
                .map(source -> new CustomReportDtos.SourceView(source.key(), source.label(),
                        columnViews(source.columns()),
                        source.joins().values().stream()
                                .map(join -> new CustomReportDtos.JoinView(
                                        join.key(), join.label(), columnViews(join.columns())))
                                .toList()))
                .toList();
    }

    public Source get(String key) {
        return sources.get(key);
    }

    public Join join(String sourceKey, String joinKey) {
        Source source = sources.get(sourceKey);
        if (source == null || joinKey == null || joinKey.isBlank()) {
            return null;
        }
        return source.joins().get(joinKey);
    }

    public Map<String, Column> columns(String sourceKey, String joinKey) {
        Source source = sources.get(sourceKey);
        if (source == null) {
            return Map.of();
        }
        Map<String, Column> result = new LinkedHashMap<>(source.columns());
        for (Join join : joins(sourceKey, joinKey)) {
            result.putAll(join.columns());
        }
        return result;
    }

    /** Multiple joins are stored as a comma-separated key list. */
    public List<Join> joins(String sourceKey, String joinKeys) {
        Source source = sources.get(sourceKey);
        if (source == null || joinKeys == null || joinKeys.isBlank()) {
            return List.of();
        }
        List<Join> result = new java.util.ArrayList<>();
        for (String raw : joinKeys.split(",")) {
            String key = raw.trim();
            if (key.isEmpty()) {
                continue;
            }
            Join join = source.joins().get(key);
            if (join == null) {
                throw new IllegalArgumentException("未知的关联数据源：" + key);
            }
            result.add(join);
        }
        return result;
    }

    private static List<CustomReportDtos.SourceColumnView> columnViews(
            Map<String, Column> columns) {
        return columns.values().stream()
                .map(column -> new CustomReportDtos.SourceColumnView(
                        column.key(), column.label(), column.type(), operators(column.type())))
                .toList();
    }

    public static List<String> operators(String type) {
        return switch (type) {
            case "NUMBER", "DATE" -> List.of("EQ", "GTE", "LTE");
            default -> List.of("EQ", "CONTAINS");
        };
    }

    private void register(Source source) {
        sources.put(source.key(), source);
    }

    private static Map<String, Column> columns(Column... columns) {
        Map<String, Column> result = new LinkedHashMap<>();
        for (Column column : columns) {
            result.put(column.key(), column);
        }
        return result;
    }

    private static Map<String, Join> joins(Join... joins) {
        Map<String, Join> result = new LinkedHashMap<>();
        for (Join join : joins) {
            result.put(join.key(), join);
        }
        return result;
    }

    private static Column column(String key, String label, String type, String expression,
                                 boolean filterable) {
        return new Column(key, label, type, expression, filterable);
    }
}
