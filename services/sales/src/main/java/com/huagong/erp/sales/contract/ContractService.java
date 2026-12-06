package com.huagong.erp.sales.contract;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.sales.DocumentQuery;
import com.huagong.erp.sales.SalesDtos;
import com.huagong.erp.sales.SalesEvents;
import com.huagong.erp.sales.document.DocumentTotals;
import com.huagong.erp.sales.document.ItemMath;
import com.huagong.erp.sales.document.SalesItemRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class ContractService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final SalesItemRepository items;
    private final SalesEvents events;

    public ContractService(JdbcTemplate jdbc, IdGenerator ids, SalesItemRepository items,
                           SalesEvents events) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.items = items;
        this.events = events;
    }

    public PageResult<SalesDtos.ContractView> page(DocumentQuery query) {
        long tenantId = TenantContext.tenantId();
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (title LIKE :keyword OR code LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        if (query.getCustomerId() != null) {
            where.append(" AND customer_id = :customerId");
            params.addValue("customerId", query.getCustomerId());
        }
        if (query.getCompanyId() != null) {
            where.append(" AND company_id = :companyId");
            params.addValue("companyId", query.getCompanyId());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM sal_contract" + where,
                params, Long.class);
        List<SalesDtos.ContractView> records = named.query("SELECT * FROM sal_contract" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> view(rs.getLong("id"), rs));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public SalesDtos.ContractView view(long id) {
        ContractRecord record = require(id);
        return view(record.id(), record);
    }

    @Transactional
    public long create(SalesDtos.ContractRequest request, Long companyId) {
        DocumentTotals totals = totals(request.items(), request.freightAmount(),
                request.discountAmount());
        long id = ids.next();
        Long ownerId = TenantContext.userId() > 0 ? TenantContext.userId() : null;
        jdbc.update("""
                INSERT INTO sal_contract
                    (id, tenant_id, company_id, code, customer_id, title, type, status,
                     sign_date, start_date, end_date, owner_id, currency, tax_rate,
                     amount_excl_tax, tax_amount, amount_incl_tax, discount_amount,
                     freight_amount, total_amount, cost_amount, gross_profit, payment_terms,
                     delivery_address, delivery_date, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), companyId, "HT" + id, request.customerId(),
                request.title(), defaultText(request.type(), "PRODUCT"),
                defaultText(request.status(), "DRAFT"), request.signDate(), request.startDate(),
                request.endDate(), ownerId, defaultText(request.currency(), "CNY"),
                ItemMath.nz(request.taxRate()), totals.amountExclTax(), totals.taxAmount(),
                totals.amountInclTax(), ItemMath.nz(request.discountAmount()),
                ItemMath.nz(request.freightAmount()), totals.totalAmount(),
                totals.costAmount(), totals.grossProfit(), request.paymentTerms(),
                request.deliveryAddress(), request.deliveryDate(), request.remark());
        items.writeContractItems(TenantContext.tenantId(), id, request.items());
        events.emit("CONTRACT", id, "contract.created", Map.of(
                "id", String.valueOf(id), "code", "HT" + id,
                "customerId", String.valueOf(request.customerId()),
                "totalAmount", totals.totalAmount()));
        return id;
    }

    @Transactional
    public void update(long id, SalesDtos.ContractRequest request) {
        ContractRecord record = require(id);
        if (!"DRAFT".equals(record.status())) {
            throw BizException.conflict("只有草稿合同可以修改");
        }
        DocumentTotals totals = totals(request.items(), request.freightAmount(),
                request.discountAmount());
        jdbc.update("""
                UPDATE sal_contract SET
                    customer_id = ?, title = ?, type = ?, status = ?, sign_date = ?,
                    start_date = ?, end_date = ?, currency = ?, tax_rate = ?,
                    amount_excl_tax = ?, tax_amount = ?, amount_incl_tax = ?, discount_amount = ?,
                    freight_amount = ?, total_amount = ?, cost_amount = ?, gross_profit = ?,
                    payment_terms = ?, delivery_address = ?, delivery_date = ?, remark = ?,
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.customerId(), request.title(), defaultText(request.type(), "PRODUCT"),
                defaultText(request.status(), "DRAFT"), request.signDate(), request.startDate(),
                request.endDate(), defaultText(request.currency(), "CNY"),
                ItemMath.nz(request.taxRate()), totals.amountExclTax(), totals.taxAmount(),
                totals.amountInclTax(), ItemMath.nz(request.discountAmount()),
                ItemMath.nz(request.freightAmount()), totals.totalAmount(),
                totals.costAmount(), totals.grossProfit(), request.paymentTerms(),
                request.deliveryAddress(), request.deliveryDate(), request.remark(), id,
                TenantContext.tenantId());
        items.deleteContractItems(TenantContext.tenantId(), id);
        items.writeContractItems(TenantContext.tenantId(), id, request.items());
        events.emit("CONTRACT", id, "contract.updated", Map.of(
                "id", String.valueOf(id), "totalAmount", totals.totalAmount()));
    }

    @Transactional
    public void delete(long id) {
        ContractRecord record = require(id);
        if (!"DRAFT".equals(record.status())) {
            throw BizException.conflict("只有草稿合同可以删除");
        }
        jdbc.update("""
                UPDATE sal_contract SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
        items.deleteContractItems(TenantContext.tenantId(), id);
        events.emit("CONTRACT", id, "contract.deleted", Map.of("id", String.valueOf(id)));
    }

    /**
     * Commit point for finance: emit the confirmed amount; finance-service
     * owns receivables and must consume this event.
     */
    @Transactional
    public void confirm(long id) {
        ContractRecord record = require(id);
        if (!"DRAFT".equals(record.status())) {
            throw BizException.conflict("只有草稿合同可以确认");
        }
        LocalDate signDate = record.signDate() == null ? LocalDate.now() : record.signDate();
        jdbc.update("""
                UPDATE sal_contract SET status = 'CONFIRMED', sign_date = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, signDate, id, TenantContext.tenantId());
        events.emit("CONTRACT", id, "contract.confirmed", Map.of(
                "id", String.valueOf(id), "code", record.code(),
                "customerId", String.valueOf(record.customerId()),
                "currency", record.currency(),
                "totalAmount", record.totalAmount(),
                "amountExclTax", record.amountExclTax(),
                "taxAmount", record.taxAmount(),
                "signDate", signDate.toString()));
    }

    public List<SalesDtos.PaymentPlanView> paymentPlans(long contractId) {
        require(contractId);
        return jdbc.query("""
                SELECT * FROM sal_payment_plan
                WHERE tenant_id = ? AND contract_id = ? AND deleted_at IS NULL
                ORDER BY seq, id
                """, (rs, rowNum) -> new SalesDtos.PaymentPlanView(
                String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("contract_id")),
                rs.getInt("seq"), rs.getObject("plan_date", LocalDate.class),
                rs.getBigDecimal("ratio"), rs.getBigDecimal("amount"),
                rs.getBigDecimal("received_amount"), rs.getString("status"),
                rs.getString("remark")), TenantContext.tenantId(), contractId);
    }

    @Transactional
    public long addPaymentPlan(long contractId, SalesDtos.PaymentPlanRequest request) {
        ContractRecord contract = require(contractId);
        long id = ids.next();
        int seq = request.seq() == null ? paymentPlans(contractId).size() + 1 : request.seq();
        BigDecimal ratio = ItemMath.nz(request.ratio());
        BigDecimal amount = request.amount() == null
                ? ItemMath.nz(contract.totalAmount()).multiply(ratio).setScale(4, java.math.RoundingMode.HALF_UP)
                : request.amount();
        jdbc.update("""
                INSERT INTO sal_payment_plan
                    (id, tenant_id, contract_id, seq, plan_date, ratio, amount, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', ?)
                """, id, TenantContext.tenantId(), contractId, seq, request.planDate(),
                ratio, amount, request.remark());
        events.emit("PAYMENT_PLAN", id, "payment_plan.created", Map.of(
                "id", String.valueOf(id), "contractId", String.valueOf(contractId),
                "amount", amount, "planDate", request.planDate().toString()));
        return id;
    }

    @Transactional
    public void updatePaymentPlan(long contractId, long planId,
                                  SalesDtos.PaymentPlanRequest request) {
        require(contractId);
        int updated = jdbc.update("""
                UPDATE sal_payment_plan SET seq = ?, plan_date = ?, ratio = ?, amount = ?,
                    remark = ?, updated_at = NOW(3)
                WHERE id = ? AND contract_id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.seq() == null ? 1 : request.seq(), request.planDate(),
                ItemMath.nz(request.ratio()), ItemMath.nz(request.amount()), request.remark(),
                planId, contractId, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("收款计划不存在");
        }
    }

    @Transactional
    public void deletePaymentPlan(long contractId, long planId) {
        require(contractId);
        jdbc.update("""
                UPDATE sal_payment_plan SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND contract_id = ? AND tenant_id = ?
                """, planId, contractId, TenantContext.tenantId());
    }

    private DocumentTotals totals(List<com.huagong.erp.sales.document.LineItemRequest> lines,
                                   BigDecimal freight, BigDecimal discount) {
        return DocumentTotals.of(SalesItemRepository.amounts(lines), freight, discount);
    }

    private SalesDtos.ContractView view(long id, ContractRecord r) {
        return new SalesDtos.ContractView(
                String.valueOf(id), nullableId(r.companyId()), r.code(),
                String.valueOf(r.customerId()), r.title(), r.type(), r.status(), r.signDate(),
                r.startDate(), r.endDate(), nullableId(r.ownerId()), r.currency(), r.taxRate(),
                r.amountExclTax(), r.taxAmount(), r.amountInclTax(), r.discountAmount(),
                r.freightAmount(), r.totalAmount(), r.costAmount(), r.deliveredCostAmount(),
                r.grossProfit(), r.paymentTerms(), r.deliveryAddress(), r.deliveryDate(),
                r.remark(), r.createdAt(), items.contractItems(TenantContext.tenantId(), id));
    }

    private SalesDtos.ContractView view(long id, java.sql.ResultSet rs) {
        return view(id, map(rs));
    }

    private ContractRecord require(long id) {
        List<ContractRecord> rows = jdbc.query("""
                SELECT * FROM sal_contract
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> map(rs), id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("合同不存在");
        }
        return rows.get(0);
    }

    private static ContractRecord map(java.sql.ResultSet rs) {
        try {
            return new ContractRecord(
                    rs.getLong("id"),
                    rs.getObject("company_id", Long.class),
                    rs.getString("code"),
                    rs.getLong("customer_id"),
                    rs.getString("title"),
                    rs.getString("type"),
                    rs.getString("status"),
                    rs.getObject("sign_date", LocalDate.class),
                    rs.getObject("start_date", LocalDate.class),
                    rs.getObject("end_date", LocalDate.class),
                    rs.getObject("owner_id", Long.class),
                    rs.getString("currency"),
                    rs.getBigDecimal("tax_rate"),
                    rs.getBigDecimal("amount_excl_tax"),
                    rs.getBigDecimal("tax_amount"),
                    rs.getBigDecimal("amount_incl_tax"),
                    rs.getBigDecimal("discount_amount"),
                    rs.getBigDecimal("freight_amount"),
                    rs.getBigDecimal("total_amount"),
                    rs.getBigDecimal("cost_amount"),
                    rs.getBigDecimal("delivered_cost_amount"),
                    rs.getBigDecimal("gross_profit"),
                    rs.getString("payment_terms"),
                    rs.getString("delivery_address"),
                    rs.getObject("delivery_date", LocalDate.class),
                    rs.getString("remark"),
                    rs.getObject("created_at", LocalDateTime.class));
        } catch (java.sql.SQLException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String nullableId(Long value) {
        return value == null ? null : String.valueOf(value);
    }

    private static String defaultText(String value, String fallback) {
        return StringUtils.hasText(value) ? value : fallback;
    }

    private record ContractRecord(
            long id, Long companyId, String code, long customerId, String title, String type,
            String status, LocalDate signDate, LocalDate startDate, LocalDate endDate,
            Long ownerId, String currency, BigDecimal taxRate, BigDecimal amountExclTax,
            BigDecimal taxAmount, BigDecimal amountInclTax, BigDecimal discountAmount,
            BigDecimal freightAmount, BigDecimal totalAmount, BigDecimal costAmount,
            BigDecimal deliveredCostAmount, BigDecimal grossProfit, String paymentTerms,
            String deliveryAddress, LocalDate deliveryDate, String remark,
            LocalDateTime createdAt
    ) {
    }
}
