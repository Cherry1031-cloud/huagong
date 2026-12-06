package com.huagong.erp.sales.quotation;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.sales.DocumentQuery;
import com.huagong.erp.sales.SalesDtos;
import com.huagong.erp.sales.SalesEvents;
import com.huagong.erp.sales.contract.ContractService;
import com.huagong.erp.sales.document.DocumentTotals;
import com.huagong.erp.sales.document.ItemMath;
import com.huagong.erp.sales.document.LineItemRequest;
import com.huagong.erp.sales.document.LineItemView;
import com.huagong.erp.sales.document.SalesItemRepository;
import org.springframework.jdbc.core.JdbcTemplate;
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
public class QuotationService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final SalesItemRepository items;
    private final SalesEvents events;
    private final ContractService contracts;

    public QuotationService(JdbcTemplate jdbc, IdGenerator ids, SalesItemRepository items,
                            SalesEvents events, ContractService contracts) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.items = items;
        this.events = events;
        this.contracts = contracts;
    }

    public PageResult<SalesDtos.QuotationView> page(DocumentQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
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
        Long total = named.queryForObject("SELECT COUNT(*) FROM sal_quotation" + where,
                params, Long.class);
        List<SalesDtos.QuotationView> records = named.query(
                "SELECT * FROM sal_quotation" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> view(rs.getLong("id"), map(rs)));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public SalesDtos.QuotationView view(long id) {
        return view(id, require(id));
    }

    @Transactional
    public long create(SalesDtos.QuotationRequest request, Long companyId) {
        DocumentTotals totals = totals(request);
        long id = ids.next();
        Long ownerId = TenantContext.userId() > 0 ? TenantContext.userId() : null;
        jdbc.update("""
                INSERT INTO sal_quotation
                    (id, tenant_id, company_id, code, customer_id, title, status, valid_until,
                     owner_id, currency, tax_rate, amount_excl_tax, tax_amount, amount_incl_tax,
                     discount_amount, freight_amount, total_amount, cost_amount, gross_profit,
                     payment_terms, delivery_address, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), companyId, "BJ" + id, request.customerId(),
                request.title(), defaultText(request.status(), "DRAFT"), request.validUntil(),
                ownerId, defaultText(request.currency(), "CNY"), ItemMath.nz(request.taxRate()),
                totals.amountExclTax(), totals.taxAmount(), totals.amountInclTax(),
                ItemMath.nz(request.discountAmount()), ItemMath.nz(request.freightAmount()),
                totals.totalAmount(), totals.costAmount(), totals.grossProfit(),
                request.paymentTerms(), request.deliveryAddress(), request.remark());
        items.writeQuotationItems(TenantContext.tenantId(), id, request.items());
        events.emit("QUOTATION", id, "quotation.created", Map.of(
                "id", String.valueOf(id), "code", "BJ" + id,
                "customerId", String.valueOf(request.customerId()),
                "totalAmount", totals.totalAmount()));
        return id;
    }

    @Transactional
    public void update(long id, SalesDtos.QuotationRequest request) {
        QuotationRecord record = require(id);
        if (!"DRAFT".equals(record.status())) {
            throw BizException.conflict("只有草稿报价可以修改");
        }
        DocumentTotals totals = totals(request);
        jdbc.update("""
                UPDATE sal_quotation SET
                    customer_id = ?, title = ?, status = ?, valid_until = ?, currency = ?,
                    tax_rate = ?, amount_excl_tax = ?, tax_amount = ?, amount_incl_tax = ?,
                    discount_amount = ?, freight_amount = ?, total_amount = ?, cost_amount = ?,
                    gross_profit = ?, payment_terms = ?, delivery_address = ?, remark = ?,
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.customerId(), request.title(),
                defaultText(request.status(), "DRAFT"), request.validUntil(),
                defaultText(request.currency(), "CNY"), ItemMath.nz(request.taxRate()),
                totals.amountExclTax(), totals.taxAmount(), totals.amountInclTax(),
                ItemMath.nz(request.discountAmount()), ItemMath.nz(request.freightAmount()),
                totals.totalAmount(), totals.costAmount(), totals.grossProfit(),
                request.paymentTerms(), request.deliveryAddress(), request.remark(), id,
                TenantContext.tenantId());
        items.deleteQuotationItems(TenantContext.tenantId(), id);
        items.writeQuotationItems(TenantContext.tenantId(), id, request.items());
        events.emit("QUOTATION", id, "quotation.updated", Map.of(
                "id", String.valueOf(id), "totalAmount", totals.totalAmount()));
    }

    @Transactional
    public void delete(long id) {
        require(id);
        jdbc.update("""
                UPDATE sal_quotation SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
        items.deleteQuotationItems(TenantContext.tenantId(), id);
        events.emit("QUOTATION", id, "quotation.deleted", Map.of("id", String.valueOf(id)));
    }

    @Transactional
    public long convert(long id) {
        QuotationRecord record = require(id);
        if (record.contractId() != null) {
            throw BizException.conflict("报价已转合同");
        }
        List<LineItemView> lines = items.quotationItems(TenantContext.tenantId(), id);
        List<LineItemRequest> requests = lines.stream()
                .map(line -> new LineItemRequest(line.lineNo(),
                        line.productId() == null ? null : Long.valueOf(line.productId()),
                        null, line.productName(), line.spec(), line.unit(), line.quantity(),
                        line.unitPrice(), line.taxRate(), line.discountRate(),
                        line.costPrice(), line.remark()))
                .toList();
        SalesDtos.ContractRequest contract = new SalesDtos.ContractRequest(
                record.customerId(), record.title(), "PRODUCT", "DRAFT", null, null, null,
                record.currency(), record.taxRate(), record.discountAmount(),
                record.freightAmount(), record.paymentTerms(), record.deliveryAddress(),
                null, record.remark(), requests);
        long contractId = contracts.create(contract, record.companyId());
        jdbc.update("""
                UPDATE sal_quotation SET status = 'CONVERTED', contract_id = ?,
                    converted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, contractId, id, TenantContext.tenantId());
        events.emit("QUOTATION", id, "quotation.converted", Map.of(
                "id", String.valueOf(id), "contractId", String.valueOf(contractId)));
        return contractId;
    }

    private DocumentTotals totals(SalesDtos.QuotationRequest request) {
        return DocumentTotals.of(SalesItemRepository.amounts(request.items()),
                request.freightAmount(), request.discountAmount());
    }

    private SalesDtos.QuotationView view(long id, QuotationRecord r) {
        return new SalesDtos.QuotationView(
                String.valueOf(id), nullableId(r.companyId()), r.code(),
                String.valueOf(r.customerId()), r.title(), r.status(), r.validUntil(),
                nullableId(r.ownerId()), r.currency(), r.taxRate(), r.amountExclTax(),
                r.taxAmount(), r.amountInclTax(), r.discountAmount(), r.freightAmount(),
                r.totalAmount(), r.costAmount(), r.grossProfit(), r.paymentTerms(),
                r.deliveryAddress(), r.remark(), nullableId(r.contractId()), r.convertedAt(),
                r.createdAt(), items.quotationItems(TenantContext.tenantId(), id));
    }

    private QuotationRecord require(long id) {
        List<QuotationRecord> rows = jdbc.query("""
                SELECT * FROM sal_quotation
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> map(rs), id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("报价不存在");
        }
        return rows.get(0);
    }

    private static QuotationRecord map(java.sql.ResultSet rs) {
        try {
            return new QuotationRecord(
                    rs.getLong("id"), rs.getObject("company_id", Long.class),
                    rs.getString("code"), rs.getLong("customer_id"), rs.getString("title"),
                    rs.getString("status"), rs.getObject("valid_until", LocalDate.class),
                    rs.getObject("owner_id", Long.class), rs.getString("currency"),
                    rs.getBigDecimal("tax_rate"), rs.getBigDecimal("amount_excl_tax"),
                    rs.getBigDecimal("tax_amount"), rs.getBigDecimal("amount_incl_tax"),
                    rs.getBigDecimal("discount_amount"), rs.getBigDecimal("freight_amount"),
                    rs.getBigDecimal("total_amount"), rs.getBigDecimal("cost_amount"),
                    rs.getBigDecimal("gross_profit"), rs.getString("payment_terms"),
                    rs.getString("delivery_address"), rs.getString("remark"),
                    rs.getObject("contract_id", Long.class),
                    rs.getObject("converted_at", LocalDateTime.class),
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

    private record QuotationRecord(
            long id, Long companyId, String code, long customerId, String title, String status,
            LocalDate validUntil, Long ownerId, String currency, BigDecimal taxRate,
            BigDecimal amountExclTax, BigDecimal taxAmount, BigDecimal amountInclTax,
            BigDecimal discountAmount, BigDecimal freightAmount, BigDecimal totalAmount,
            BigDecimal costAmount, BigDecimal grossProfit, String paymentTerms,
            String deliveryAddress, String remark, Long contractId,
            LocalDateTime convertedAt, LocalDateTime createdAt
    ) {
    }
}
