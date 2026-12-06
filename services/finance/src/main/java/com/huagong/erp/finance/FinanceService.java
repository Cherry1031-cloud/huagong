package com.huagong.erp.finance;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.outbox.OutboxWriter;
import com.huagong.erp.common.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class FinanceService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final OutboxWriter outbox;
    private final ObjectMapper json;
    private final InvoiceVerifier invoiceVerifier;

    public FinanceService(JdbcTemplate jdbc, IdGenerator ids, OutboxWriter outbox,
                          ObjectMapper json, InvoiceVerifier invoiceVerifier) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.outbox = outbox;
        this.json = json;
        this.invoiceVerifier = invoiceVerifier;
    }

    // ---------------------------------------------------------------- accounts

    public synchronized List<FinanceDtos.AccountView> accounts() {
        ensureDefaultAccounts();
        return jdbc.query("""
                SELECT * FROM fin_account WHERE tenant_id = ? AND deleted_at IS NULL
                ORDER BY code
                """, (rs, rowNum) -> new FinanceDtos.AccountView(
                String.valueOf(rs.getLong("id")), rs.getString("code"), rs.getString("name"),
                rs.getString("category"), rs.getString("direction"),
                rs.getObject("parent_id") == null ? null
                        : String.valueOf(rs.getLong("parent_id")),
                rs.getInt("level"), rs.getInt("status"), rs.getString("remark")),
                TenantContext.tenantId());
    }

    @Transactional
    public long createAccount(FinanceDtos.AccountRequest request) {
        long id = ids.next();
        jdbc.update("""
                INSERT INTO fin_account
                    (id, tenant_id, code, name, category, direction, parent_id, level, status,
                     remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), request.code(), request.name(),
                request.category(), request.direction(), request.parentId(),
                request.level() == null ? 1 : request.level(),
                request.status() == null ? 1 : request.status(), request.remark());
        return id;
    }

    @Transactional
    public void updateAccount(long id, FinanceDtos.AccountRequest request) {
        int updated = jdbc.update("""
                UPDATE fin_account SET code = ?, name = ?, category = ?, direction = ?,
                    parent_id = ?, level = ?, status = ?, remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.code(), request.name(), request.category(), request.direction(),
                request.parentId(), request.level() == null ? 1 : request.level(),
                request.status() == null ? 1 : request.status(), request.remark(), id,
                TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("会计科目不存在");
        }
    }

    @Transactional
    public void deleteAccount(long id) {
        jdbc.update("""
                UPDATE fin_account SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
    }

    private synchronized void ensureDefaultAccounts() {
        String[][] chart = {
                {"1001", "库存现金", "ASSET", "DEBIT"},
                {"1002", "银行存款", "ASSET", "DEBIT"},
                {"1122", "应收账款", "ASSET", "DEBIT"},
                {"1405", "库存商品", "ASSET", "DEBIT"},
                {"2202", "应付账款", "LIABILITY", "CREDIT"},
                {"2203", "暂估应付账款", "LIABILITY", "CREDIT"},
                {"2221", "应交税费", "LIABILITY", "CREDIT"},
                {"4001", "实收资本", "EQUITY", "CREDIT"},
                {"4103", "本年利润", "EQUITY", "CREDIT"},
                {"6001", "主营业务收入", "INCOME", "CREDIT"},
                {"6401", "主营业务成本", "EXPENSE", "DEBIT"},
                {"6601", "销售费用", "EXPENSE", "DEBIT"},
                {"6602", "管理费用", "EXPENSE", "DEBIT"},
                {"6603", "财务费用", "EXPENSE", "DEBIT"}};
        for (String[] account : chart) {
            Integer existing = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM fin_account
                    WHERE tenant_id = ? AND code = ? AND deleted_at IS NULL
                    """, Integer.class, TenantContext.tenantId(), account[0]);
            if (existing != null && existing > 0) {
                continue;
            }
            jdbc.update("""
                    INSERT INTO fin_account
                        (id, tenant_id, code, name, category, direction, level, status)
                    VALUES (?, ?, ?, ?, ?, ?, 1, 1)
                    """, ids.next(), TenantContext.tenantId(), account[0], account[1],
                    account[2], account[3]);
        }
    }

    /**
     * Idempotent consumer entry for `contract.confirmed`.
     */
    @Transactional
    public void createContractReceivable(long contractId, String contractCode,
                                        long customerId, BigDecimal totalAmount) {
        Integer existing = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_receivable
                WHERE tenant_id = ? AND source_type = 'CONTRACT' AND source_id = ?
                  AND deleted_at IS NULL
                """, Integer.class, TenantContext.tenantId(), contractId);
        if (existing != null && existing > 0) {
            return;
        }
        createReceivable(new FinanceDtos.ReceivableRequest(
                customerId, totalAmount, null, "CONTRACT", contractId, contractCode,
                "合同生效自动生成"));
    }

    /**
     * Revenue and cost recognition when a delivery is confirmed (the chosen
     * revenue recognition point). AR is posted to the GL; the contract
     * receivable remains the business subledger entry.
     */
    @Transactional
    public void postDeliveryRevenue(long deliveryId, String deliveryCode, long customerId,
                                    BigDecimal totalAmount, BigDecimal totalCost) {
        List<FinanceDtos.VoucherEntryRequest> entries = new ArrayList<>();
        if (totalAmount.signum() > 0) {
            entries.add(new FinanceDtos.VoucherEntryRequest(
                    accountId("1122"), "销售发货确认收入", totalAmount, null));
            entries.add(new FinanceDtos.VoucherEntryRequest(
                    accountId("6001"), "销售发货确认收入", null, totalAmount));
        }
        if (totalCost.signum() > 0) {
            entries.add(new FinanceDtos.VoucherEntryRequest(
                    accountId("6401"), "结转销售成本", totalCost, null));
            entries.add(new FinanceDtos.VoucherEntryRequest(
                    accountId("1405"), "结转销售成本", null, totalCost));
        }
        if (entries.isEmpty()) {
            return;
        }
        autoVoucher("DELIVERY", deliveryId, deliveryCode, LocalDate.now(), entries,
                "销售发货自动凭证 customer=" + customerId);
    }

    /**
     * Idempotent consumer entry for `purchase_order.received`: one estimated
     * payable per receipt event, keyed by the source event id.
     */
    @Transactional
    public void createEstimatedFromReceipt(long receiptEventId, long purchaseOrderId,
                                           String orderCode, long supplierId,
                                           String supplierName, BigDecimal amount) {
        createEstimatedPayable(new FinanceDtos.EstimatedPayableRequest(
                "PURCHASE_RECEIPT", receiptEventId, purchaseOrderId, orderCode,
                supplierId, supplierName, amount, "采购到货自动暂估"));
    }

    private void applyInvoiceToEstimated(long invoiceId, long purchaseOrderId,
                                         BigDecimal invoiceAmount) {
        if (invoiceAmount.signum() <= 0) {
            return;
        }
        List<EstimatedRecord> rows = jdbc.query("""
                SELECT id, amount, offset_amount, status FROM fin_estimated_payable
                WHERE tenant_id = ? AND purchase_order_id = ? AND status <> 'CLOSED'
                  AND deleted_at IS NULL
                ORDER BY created_at, id
                """, (rs, rowNum) -> new EstimatedRecord(rs.getLong("id"),
                rs.getBigDecimal("amount"), rs.getBigDecimal("offset_amount"),
                rs.getString("status")),
                TenantContext.tenantId(), purchaseOrderId);
        BigDecimal remaining = invoiceAmount;
        for (EstimatedRecord row : rows) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal balance = row.amount().subtract(row.offsetAmount());
            if (balance.signum() <= 0) {
                continue;
            }
            BigDecimal offset = balance.min(remaining);
            offsetEstimatedPayable(row.id(), new FinanceDtos.EstimatedOffsetRequest(
                    invoiceId, offset, "发票自动冲暂估"));
            remaining = remaining.subtract(offset);
        }
    }

    // ------------------------------------------------------------ receivables

    public PageResult<FinanceDtos.ReceivableView> receivables(FinanceQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (source_no LIKE :keyword OR CAST(customer_id AS CHAR)"
                    + " LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        if (query.getPartnerId() != null) {
            where.append(" AND customer_id = :partnerId");
            params.addValue("partnerId", query.getPartnerId());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM fin_receivable" + where,
                params, Long.class);
        List<FinanceDtos.ReceivableView> records = named.query(
                "SELECT * FROM fin_receivable" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new FinanceDtos.ReceivableView(
                        String.valueOf(rs.getLong("id")), rs.getString("source_type"),
                        rs.getObject("source_id") == null ? null
                                : String.valueOf(rs.getLong("source_id")),
                        rs.getString("source_no"), String.valueOf(rs.getLong("customer_id")),
                        rs.getBigDecimal("total_amount"), rs.getBigDecimal("received_amount"),
                        rs.getObject("due_date", LocalDate.class), rs.getString("status"),
                        rs.getString("remark"),
                        rs.getObject("created_at", LocalDateTime.class)));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public long createReceivable(FinanceDtos.ReceivableRequest request) {
        long id = ids.next();
        jdbc.update("""
                INSERT INTO fin_receivable
                    (id, tenant_id, source_type, source_id, source_no, customer_id,
                     total_amount, received_amount, due_date, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?, 'UNPAID', ?)
                """, id, TenantContext.tenantId(),
                StringUtils.hasText(request.sourceType()) ? request.sourceType() : "MANUAL",
                request.sourceId(), request.sourceNo(), request.customerId(),
                request.totalAmount(), request.dueDate(), request.remark());
        event("RECEIVABLE", id, "receivable.created", Map.of(
                "id", String.valueOf(id), "customerId", String.valueOf(request.customerId()),
                "totalAmount", request.totalAmount()));
        return id;
    }

    @Transactional
    public void receipt(long receivableId, FinanceDtos.ReceiptRequest request) {
        ReceivableRecord receivable = requireReceivable(receivableId);
        BigDecimal remaining = receivable.totalAmount().subtract(receivable.receivedAmount());
        if (request.amount().signum() <= 0 || request.amount().compareTo(remaining) > 0) {
            throw BizException.conflict("收款金额超出未收金额");
        }
        long id = ids.next();
        jdbc.update("""
                INSERT INTO fin_receipt_record
                    (id, tenant_id, receivable_id, amount, receipt_date, method, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), receivableId, request.amount(),
                request.receiptDate() == null ? LocalDate.now() : request.receiptDate(),
                request.method(), request.remark());
        BigDecimal received = receivable.receivedAmount().add(request.amount());
        String status = received.compareTo(receivable.totalAmount()) >= 0 ? "PAID" : "PARTIAL";
        jdbc.update("""
                UPDATE fin_receivable SET received_amount = ?, status = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, received, status, receivableId, TenantContext.tenantId());
        event("RECEIVABLE", receivableId, "receivable.receipted", Map.of(
                "id", String.valueOf(receivableId), "amount", request.amount(),
                "status", status));
    }

    private ReceivableRecord requireReceivable(long id) {
        List<ReceivableRecord> rows = jdbc.query("""
                SELECT * FROM fin_receivable
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new ReceivableRecord(rs.getLong("id"),
                rs.getLong("customer_id"), rs.getBigDecimal("total_amount"),
                rs.getBigDecimal("received_amount"), rs.getString("status")),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("应收单不存在");
        }
        return rows.get(0);
    }

    // --------------------------------------------------------------- payables

    public PageResult<FinanceDtos.PayableView> payables(FinanceQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND order_code LIKE :keyword");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        if (query.getPartnerId() != null) {
            where.append(" AND supplier_id = :partnerId");
            params.addValue("partnerId", query.getPartnerId());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM fin_payable" + where,
                params, Long.class);
        List<FinanceDtos.PayableView> records = named.query("SELECT * FROM fin_payable" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new FinanceDtos.PayableView(
                        String.valueOf(rs.getLong("id")),
                        String.valueOf(rs.getLong("purchase_order_id")),
                        rs.getString("order_code"), String.valueOf(rs.getLong("supplier_id")),
                        rs.getBigDecimal("total_amount"), rs.getBigDecimal("paid_amount"),
                        rs.getObject("due_date", LocalDate.class), rs.getString("status"),
                        rs.getString("remark"),
                        rs.getObject("created_at", LocalDateTime.class)));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public long createPayable(FinanceDtos.PayableRequest request) {
        Integer exists = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_payable
                WHERE tenant_id = ? AND purchase_order_id = ? AND deleted_at IS NULL
                """, Integer.class, TenantContext.tenantId(), request.purchaseOrderId());
        if (exists != null && exists > 0) {
            throw BizException.conflict("该采购订单已生成应付");
        }
        long id = ids.next();
        jdbc.update("""
                INSERT INTO fin_payable
                    (id, tenant_id, purchase_order_id, order_code, supplier_id, total_amount,
                     paid_amount, due_date, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, 0, ?, 'UNPAID', ?)
                """, id, TenantContext.tenantId(), request.purchaseOrderId(),
                request.orderCode(), request.supplierId(), request.totalAmount(),
                request.dueDate(), request.remark());
        event("PAYABLE", id, "payable.created", Map.of(
                "id", String.valueOf(id), "supplierId", String.valueOf(request.supplierId()),
                "totalAmount", request.totalAmount()));
        return id;
    }

    @Transactional
    public void payment(long payableId, FinanceDtos.PaymentRequest request) {
        PayableRecord payable = requirePayable(payableId);
        BigDecimal remaining = payable.totalAmount().subtract(payable.paidAmount());
        if (request.amount().signum() <= 0 || request.amount().compareTo(remaining) > 0) {
            throw BizException.conflict("付款金额超出未付金额");
        }
        long id = ids.next();
        jdbc.update("""
                INSERT INTO fin_payment_record
                    (id, tenant_id, payable_id, amount, pay_date, method, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), payableId, request.amount(),
                request.payDate() == null ? LocalDate.now() : request.payDate(),
                request.method(), request.remark());
        BigDecimal paid = payable.paidAmount().add(request.amount());
        String status = paid.compareTo(payable.totalAmount()) >= 0 ? "PAID" : "PARTIAL";
        jdbc.update("""
                UPDATE fin_payable SET paid_amount = ?, status = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, paid, status, payableId, TenantContext.tenantId());
        event("PAYABLE", payableId, "payable.paid", Map.of(
                "id", String.valueOf(payableId), "amount", request.amount(), "status", status));
    }

    private PayableRecord requirePayable(long id) {
        List<PayableRecord> rows = jdbc.query("""
                SELECT * FROM fin_payable
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new PayableRecord(rs.getLong("id"),
                rs.getLong("supplier_id"), rs.getBigDecimal("total_amount"),
                rs.getBigDecimal("paid_amount"), rs.getString("status")),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("应付单不存在");
        }
        return rows.get(0);
    }

    // ---------------------------------------------------------------- invoices

    public PageResult<FinanceDtos.InvoiceView> invoices(FinanceQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (invoice_no LIKE :keyword OR partner_name LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        if (query.getPartnerId() != null) {
            where.append(" AND partner_id = :partnerId");
            params.addValue("partnerId", query.getPartnerId());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM fin_invoice" + where,
                params, Long.class);
        List<FinanceDtos.InvoiceView> records = named.query("SELECT * FROM fin_invoice" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new FinanceDtos.InvoiceView(
                        String.valueOf(rs.getLong("id")), rs.getString("direction"),
                        rs.getString("invoice_type"), rs.getString("invoice_code"),
                        rs.getString("invoice_no"), String.valueOf(rs.getLong("partner_id")),
                        rs.getString("partner_name"),
                        rs.getObject("invoice_date", LocalDate.class),
                        rs.getBigDecimal("amount_excl_tax"), rs.getBigDecimal("tax_rate"),
                        rs.getBigDecimal("tax_amount"), rs.getBigDecimal("total_amount"),
                        rs.getObject("contract_id") == null ? null
                                : String.valueOf(rs.getLong("contract_id")),
                        rs.getObject("purchase_order_id") == null ? null
                                : String.valueOf(rs.getLong("purchase_order_id")),
                        rs.getString("status"), rs.getString("remark"),
                        rs.getObject("created_at", LocalDateTime.class)));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public long createInvoice(FinanceDtos.InvoiceRequest request) {
        long id = ids.next();
        jdbc.update("""
                INSERT INTO fin_invoice
                    (id, tenant_id, direction, invoice_type, invoice_code, invoice_no,
                     partner_id, partner_name, invoice_date, amount_excl_tax, tax_rate,
                     tax_amount, total_amount, contract_id, purchase_order_id, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), request.direction(),
                StringUtils.hasText(request.invoiceType()) ? request.invoiceType() : "NORMAL",
                request.invoiceCode(), request.invoiceNo(), request.partnerId(),
                request.partnerName(), request.invoiceDate(), nz(request.amountExclTax()),
                nz(request.taxRate()), nz(request.taxAmount()), nz(request.totalAmount()),
                request.contractId(), request.purchaseOrderId(),
                StringUtils.hasText(request.status()) ? request.status() : "NORMAL",
                request.remark());
        event("INVOICE", id, "invoice.created", Map.of(
                "id", String.valueOf(id), "direction", request.direction(),
                "totalAmount", nz(request.totalAmount())));
        if ("IN".equalsIgnoreCase(request.direction()) && request.purchaseOrderId() != null
                && nz(request.totalAmount()).signum() > 0) {
            autoVoucher("INVOICE", id, request.invoiceNo(), LocalDate.now(),
                    List.of(new FinanceDtos.VoucherEntryRequest(accountId("1405"),
                                    "采购发票入账", nz(request.totalAmount()), null),
                            new FinanceDtos.VoucherEntryRequest(accountId("2202"),
                                    "采购发票入账", null, nz(request.totalAmount()))),
                    "采购发票自动凭证");
            applyInvoiceToEstimated(id, request.purchaseOrderId(), nz(request.totalAmount()));
        }
        return id;
    }

    @Transactional
    public void updateInvoice(long id, FinanceDtos.InvoiceRequest request) {
        int updated = jdbc.update("""
                UPDATE fin_invoice SET direction = ?, invoice_type = ?, invoice_code = ?,
                    invoice_no = ?, partner_id = ?, partner_name = ?, invoice_date = ?,
                    amount_excl_tax = ?, tax_rate = ?, tax_amount = ?, total_amount = ?,
                    contract_id = ?, purchase_order_id = ?, status = ?, remark = ?,
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.direction(),
                StringUtils.hasText(request.invoiceType()) ? request.invoiceType() : "NORMAL",
                request.invoiceCode(), request.invoiceNo(), request.partnerId(),
                request.partnerName(), request.invoiceDate(), nz(request.amountExclTax()),
                nz(request.taxRate()), nz(request.taxAmount()), nz(request.totalAmount()),
                request.contractId(), request.purchaseOrderId(),
                StringUtils.hasText(request.status()) ? request.status() : "NORMAL",
                request.remark(), id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("发票不存在");
        }
    }

    @Transactional
    public void deleteInvoice(long id) {
        jdbc.update("""
                UPDATE fin_invoice SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
    }

    // ---------------------------------------------------------------- expenses

    public PageResult<FinanceDtos.ExpenseView> expenses(FinanceQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (title LIKE :keyword OR code LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM fin_expense" + where,
                params, Long.class);
        List<FinanceDtos.ExpenseView> records = named.query("SELECT id FROM fin_expense" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> viewExpense(rs.getLong("id")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public FinanceDtos.ExpenseView expense(long id) {
        return viewExpense(id);
    }

    @Transactional
    public long createExpense(FinanceDtos.ExpenseRequest request) {
        long id = ids.next();
        BigDecimal total = request.items().stream().map(FinanceDtos.ExpenseItemRequest::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        jdbc.update("""
                INSERT INTO fin_expense
                    (id, tenant_id, code, applicant_id, title, expense_date, total_amount,
                     status, payee, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?)
                """, id, TenantContext.tenantId(), "BX" + id,
                TenantContext.userId(), request.title(), request.expenseDate(), total,
                request.payee(), request.remark());
        writeExpenseItems(id, request.items());
        event("EXPENSE", id, "expense.created", Map.of(
                "id", String.valueOf(id), "totalAmount", total));
        return id;
    }

    @Transactional
    public void updateExpense(long id, FinanceDtos.ExpenseRequest request) {
        ExpenseRecord record = requireExpense(id);
        if (!"DRAFT".equals(record.status())) {
            throw BizException.conflict("只有草稿报销单可以修改");
        }
        BigDecimal total = request.items().stream().map(FinanceDtos.ExpenseItemRequest::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        jdbc.update("""
                UPDATE fin_expense SET title = ?, expense_date = ?, total_amount = ?,
                    payee = ?, remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.title(), request.expenseDate(), total, request.payee(),
                request.remark(), id, TenantContext.tenantId());
        jdbc.update("DELETE FROM fin_expense_item WHERE tenant_id = ? AND expense_id = ?",
                TenantContext.tenantId(), id);
        writeExpenseItems(id, request.items());
    }

    @Transactional
    public void deleteExpense(long id) {
        if (!"DRAFT".equals(requireExpense(id).status())) {
            throw BizException.conflict("只有草稿报销单可以删除");
        }
        jdbc.update("""
                UPDATE fin_expense SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
        jdbc.update("DELETE FROM fin_expense_item WHERE tenant_id = ? AND expense_id = ?",
                TenantContext.tenantId(), id);
    }

    @Transactional
    public void submitExpense(long id) {
        transitionExpense(id, "DRAFT", "SUBMITTED", "submitted_at");
        event("EXPENSE", id, "expense.submitted", Map.of("id", String.valueOf(id)));
    }

    @Transactional
    public void approveExpense(long id) {
        transitionExpense(id, "SUBMITTED", "APPROVED", "approved_at");
        event("EXPENSE", id, "expense.approved", Map.of("id", String.valueOf(id)));
    }

    @Transactional
    public void payExpense(long id) {
        transitionExpense(id, "APPROVED", "PAID", "paid_at");
        event("EXPENSE", id, "expense.paid", Map.of("id", String.valueOf(id)));
    }

    private void transitionExpense(long id, String from, String to, String timestampColumn) {
        int updated = jdbc.update("UPDATE fin_expense SET status = ?, " + timestampColumn
                        + " = NOW(3), updated_at = NOW(3)"
                        + " WHERE id = ? AND tenant_id = ? AND status = ? AND deleted_at IS NULL",
                to, id, TenantContext.tenantId(), from);
        if (updated == 0) {
            throw BizException.conflict("报销单状态不允许该操作");
        }
    }

    private void writeExpenseItems(long expenseId,
                                   List<FinanceDtos.ExpenseItemRequest> items) {
        for (var item : items) {
            jdbc.update("""
                    INSERT INTO fin_expense_item
                        (id, tenant_id, expense_id, expense_date, category, amount, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), expenseId, item.expenseDate(),
                    item.category(), item.amount(), item.remark());
        }
    }

    private FinanceDtos.ExpenseView viewExpense(long id) {
        ExpenseRecord r = requireExpense(id);
        List<FinanceDtos.ExpenseItemView> items = jdbc.query("""
                SELECT * FROM fin_expense_item
                WHERE tenant_id = ? AND expense_id = ? AND deleted_at IS NULL ORDER BY id
                """, (rs, rowNum) -> new FinanceDtos.ExpenseItemView(
                String.valueOf(rs.getLong("id")),
                rs.getObject("expense_date", LocalDate.class), rs.getString("category"),
                rs.getBigDecimal("amount"), rs.getString("remark")),
                TenantContext.tenantId(), id);
        return new FinanceDtos.ExpenseView(String.valueOf(id), r.code(),
                String.valueOf(r.applicantId()), r.title(), r.expenseDate(), r.totalAmount(),
                r.status(), r.payee(), r.remark(), r.submittedAt(), r.approvedAt(), r.paidAt(),
                items);
    }

    private ExpenseRecord requireExpense(long id) {
        List<ExpenseRecord> rows = jdbc.query("""
                SELECT * FROM fin_expense
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new ExpenseRecord(rs.getLong("id"), rs.getString("code"),
                rs.getLong("applicant_id"), rs.getString("title"),
                rs.getObject("expense_date", LocalDate.class),
                rs.getBigDecimal("total_amount"), rs.getString("status"),
                rs.getString("payee"), rs.getString("remark"),
                rs.getObject("submitted_at", LocalDateTime.class),
                rs.getObject("approved_at", LocalDateTime.class),
                rs.getObject("paid_at", LocalDateTime.class)),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("报销单不存在");
        }
        return rows.get(0);
    }

    // ---------------------------------------------------------------- vouchers

    public PageResult<FinanceDtos.VoucherView> vouchers(FinanceQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND code LIKE :keyword");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        if (StringUtils.hasText(query.getPeriod())) {
            where.append(" AND period = :period");
            params.addValue("period", query.getPeriod());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM fin_voucher" + where,
                params, Long.class);
        List<FinanceDtos.VoucherView> records = named.query("SELECT id FROM fin_voucher" + where
                        + " ORDER BY voucher_date DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> viewVoucher(rs.getLong("id")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public FinanceDtos.VoucherView voucher(long id) {
        return viewVoucher(id);
    }

    @Transactional
    public long createVoucher(FinanceDtos.VoucherRequest request) {
        ensureDefaultAccounts();
        String period = YearMonth.from(request.voucherDate()).toString();
        assertPeriodOpen(period);
        EntryTotals totals = entryTotals(request.entries());
        long id = ids.next();
        jdbc.update("""
                INSERT INTO fin_voucher
                    (id, tenant_id, code, voucher_date, period, status, source_type, source_id,
                     source_no, total_debit, total_credit, remark)
                VALUES (?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), "PZ" + id, request.voucherDate(), period,
                request.sourceType(), request.sourceId(), request.sourceNo(),
                totals.debit(), totals.credit(), request.remark());
        writeEntries(id, request.entries());
        event("VOUCHER", id, "voucher.created", Map.of(
                "id", String.valueOf(id), "code", "PZ" + id, "period", period));
        return id;
    }

    @Transactional
    public void updateVoucher(long id, FinanceDtos.VoucherRequest request) {
        VoucherRecord r = requireVoucher(id);
        if (!"DRAFT".equals(r.status())) {
            throw BizException.conflict("只有草稿凭证可以修改");
        }
        String period = YearMonth.from(request.voucherDate()).toString();
        assertPeriodOpen(period);
        EntryTotals totals = entryTotals(request.entries());
        jdbc.update("""
                UPDATE fin_voucher SET voucher_date = ?, period = ?, source_type = ?,
                    source_id = ?, source_no = ?, total_debit = ?, total_credit = ?, remark = ?,
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.voucherDate(), period, request.sourceType(), request.sourceId(),
                request.sourceNo(), totals.debit(), totals.credit(), request.remark(), id,
                TenantContext.tenantId());
        jdbc.update("DELETE FROM fin_voucher_entry WHERE tenant_id = ? AND voucher_id = ?",
                TenantContext.tenantId(), id);
        writeEntries(id, request.entries());
    }

    @Transactional
    public void deleteVoucher(long id) {
        if (!"DRAFT".equals(requireVoucher(id).status())) {
            throw BizException.conflict("只有草稿凭证可以删除");
        }
        jdbc.update("""
                UPDATE fin_voucher SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
        jdbc.update("DELETE FROM fin_voucher_entry WHERE tenant_id = ? AND voucher_id = ?",
                TenantContext.tenantId(), id);
    }

    @Transactional
    public void postVoucher(long id) {
        VoucherRecord r = requireVoucher(id);
        if (!"DRAFT".equals(r.status())) {
            throw BizException.conflict("只有草稿凭证可以过账");
        }
        assertPeriodOpen(r.period());
        int updated = jdbc.update("""
                UPDATE fin_voucher SET status = 'POSTED', posted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = 'DRAFT' AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.conflict("凭证状态已变化，请刷新");
        }
        event("VOUCHER", id, "voucher.posted", Map.of(
                "id", String.valueOf(id), "period", r.period()));
    }

    private void autoVoucher(String sourceType, long sourceId, String sourceNo,
                             LocalDate voucherDate,
                             List<FinanceDtos.VoucherEntryRequest> entries, String remark) {
        Integer existing = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_voucher
                WHERE tenant_id = ? AND source_type = ? AND source_id = ?
                  AND deleted_at IS NULL
                """, Integer.class, TenantContext.tenantId(), sourceType, sourceId);
        if (existing != null && existing > 0) {
            return;
        }
        long voucherId = createVoucher(new FinanceDtos.VoucherRequest(
                voucherDate, sourceType, sourceId, sourceNo, remark, entries));
        postVoucher(voucherId);
    }

    private long accountId(String code) {
        ensureDefaultAccounts();
        Long id = jdbc.queryForObject("""
                SELECT id FROM fin_account
                WHERE tenant_id = ? AND code = ? AND deleted_at IS NULL
                """, Long.class, TenantContext.tenantId(), code);
        if (id == null) {
            throw BizException.notFound("会计科目不存在: " + code);
        }
        return id;
    }

    private EntryTotals entryTotals(List<FinanceDtos.VoucherEntryRequest> entries) {
        BigDecimal debit = BigDecimal.ZERO;
        BigDecimal credit = BigDecimal.ZERO;
        for (var entry : entries) {
            debit = debit.add(nz(entry.debit()));
            credit = credit.add(nz(entry.credit()));
        }
        if (debit.signum() == 0 && credit.signum() == 0) {
            throw BizException.badRequest("凭证金额不能为 0");
        }
        if (debit.compareTo(credit) != 0) {
            throw BizException.badRequest("借贷不平衡");
        }
        return new EntryTotals(debit, credit);
    }

    private void writeEntries(long voucherId, List<FinanceDtos.VoucherEntryRequest> entries) {
        int lineNo = 1;
        for (var entry : entries) {
            AccountRecord account = requireAccount(entry.accountId());
            jdbc.update("""
                    INSERT INTO fin_voucher_entry
                        (id, tenant_id, voucher_id, line_no, account_id, account_code,
                         account_name, summary, debit, credit)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), voucherId, lineNo++,
                    account.id(), account.code(), account.name(), entry.summary(),
                    nz(entry.debit()), nz(entry.credit()));
        }
    }

    private AccountRecord requireAccount(long id) {
        List<AccountRecord> rows = jdbc.query("""
                SELECT id, code, name FROM fin_account
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new AccountRecord(rs.getLong("id"), rs.getString("code"),
                rs.getString("name")), id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("会计科目不存在");
        }
        return rows.get(0);
    }

    private FinanceDtos.VoucherView viewVoucher(long id) {
        VoucherRecord r = requireVoucher(id);
        List<FinanceDtos.VoucherEntryView> entries = jdbc.query("""
                SELECT * FROM fin_voucher_entry
                WHERE tenant_id = ? AND voucher_id = ? AND deleted_at IS NULL ORDER BY line_no
                """, (rs, rowNum) -> new FinanceDtos.VoucherEntryView(
                String.valueOf(rs.getLong("id")), rs.getInt("line_no"),
                String.valueOf(rs.getLong("account_id")), rs.getString("account_code"),
                rs.getString("account_name"), rs.getString("summary"),
                rs.getBigDecimal("debit"), rs.getBigDecimal("credit")),
                TenantContext.tenantId(), id);
        return new FinanceDtos.VoucherView(String.valueOf(id), r.code(), r.voucherDate(),
                r.period(), r.status(), r.sourceType(),
                r.sourceId() == null ? null : String.valueOf(r.sourceId()),
                r.sourceNo(), r.totalDebit(), r.totalCredit(), r.remark(), r.postedAt(),
                r.createdAt(), entries);
    }

    private VoucherRecord requireVoucher(long id) {
        List<VoucherRecord> rows = jdbc.query("""
                SELECT * FROM fin_voucher
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new VoucherRecord(rs.getLong("id"), rs.getString("code"),
                rs.getObject("voucher_date", LocalDate.class), rs.getString("period"),
                rs.getString("status"), rs.getString("source_type"),
                rs.getObject("source_id", Long.class), rs.getString("source_no"),
                rs.getBigDecimal("total_debit"), rs.getBigDecimal("total_credit"),
                rs.getString("remark"), rs.getObject("posted_at", LocalDateTime.class),
                rs.getObject("created_at", LocalDateTime.class)),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("凭证不存在");
        }
        return rows.get(0);
    }

    // --------------------------------------------------------------- reporting

    public List<FinanceDtos.TrialBalanceRow> trialBalance(String period) {
        Object[] args = StringUtils.hasText(period)
                ? new Object[]{TenantContext.tenantId(), period}
                : new Object[]{TenantContext.tenantId()};
        return jdbc.query("""
                SELECT a.id, a.code, a.name, a.category, a.direction,
                       COALESCE(SUM(e.debit), 0) AS debit,
                       COALESCE(SUM(e.credit), 0) AS credit
                FROM fin_account a
                LEFT JOIN fin_voucher_entry e
                       ON e.account_id = a.id AND e.tenant_id = a.tenant_id
                       AND e.deleted_at IS NULL
                LEFT JOIN fin_voucher v
                       ON v.id = e.voucher_id AND v.tenant_id = e.tenant_id
                       AND v.status = 'POSTED' AND v.deleted_at IS NULL
                WHERE a.tenant_id = ? AND a.deleted_at IS NULL
                """ + (StringUtils.hasText(period) ? " AND v.period = ?" : "")
                        + " GROUP BY a.id, a.code, a.name, a.category, a.direction"
                        + " ORDER BY a.code", (rs, rowNum) -> {
            BigDecimal debit = rs.getBigDecimal("debit");
            BigDecimal credit = rs.getBigDecimal("credit");
            return new FinanceDtos.TrialBalanceRow(
                    String.valueOf(rs.getLong("id")), rs.getString("code"),
                    rs.getString("name"), rs.getString("category"), rs.getString("direction"),
                    debit, credit, debit.subtract(credit));
        }, args);
    }

    // ----------------------------------------------------------------- periods

    public List<FinanceDtos.PeriodView> periods() {
        return jdbc.query("""
                SELECT * FROM fin_period WHERE tenant_id = ? AND deleted_at IS NULL
                ORDER BY period DESC
                """, (rs, rowNum) -> new FinanceDtos.PeriodView(
                String.valueOf(rs.getLong("id")), rs.getString("period"),
                rs.getString("status"), rs.getObject("closed_at", LocalDateTime.class)),
                TenantContext.tenantId());
    }

    @Transactional
    public void closePeriod(String period) {
        Integer drafts = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_voucher
                WHERE tenant_id = ? AND period = ? AND status = 'DRAFT' AND deleted_at IS NULL
                """, Integer.class, TenantContext.tenantId(), period);
        if (drafts != null && drafts > 0) {
            throw BizException.conflict("该期间仍有草稿凭证，不能月结");
        }
        upsertPeriod(period, "CLOSED");
        event("PERIOD", Math.abs(period.hashCode()), "period.closed",
                Map.of("period", period));
    }

    @Transactional
    public void reopenPeriod(String period) {
        upsertPeriod(period, "OPEN");
        event("PERIOD", Math.abs(period.hashCode()), "period.reopened",
                Map.of("period", period));
    }

    private void upsertPeriod(String period, String status) {
        List<Long> ids = jdbc.queryForList("""
                SELECT id FROM fin_period WHERE tenant_id = ? AND period = ?
                """, Long.class, TenantContext.tenantId(), period);
        if (ids.isEmpty()) {
            jdbc.update("""
                    INSERT INTO fin_period
                        (id, tenant_id, period, status, closed_at, closed_by)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, this.ids.next(),
                    TenantContext.tenantId(), period, status,
                    "CLOSED".equals(status) ? LocalDateTime.now() : null,
                    "CLOSED".equals(status) ? TenantContext.userId() : null);
        } else {
            jdbc.update("""
                    UPDATE fin_period SET status = ?, closed_at = ?, closed_by = ?,
                        updated_at = NOW(3)
                    WHERE id = ? AND tenant_id = ?
                    """, status, "CLOSED".equals(status) ? LocalDateTime.now() : null,
                    "CLOSED".equals(status) ? TenantContext.userId() : null,
                    ids.get(0), TenantContext.tenantId());
        }
    }

    private void assertPeriodOpen(String period) {
        List<String> statuses = jdbc.queryForList("""
                SELECT status FROM fin_period WHERE tenant_id = ? AND period = ?
                """, String.class, TenantContext.tenantId(), period);
        if (!statuses.isEmpty() && "CLOSED".equals(statuses.get(0))) {
            throw BizException.conflict("期间已月结: " + period);
        }
    }

    // -------------------------------------------------------------- prepayments

    public PageResult<FinanceDtos.PrepaymentView> prepayments(FinanceQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (partner_name LIKE :keyword OR CAST(partner_id AS CHAR)"
                    + " LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM fin_prepayment" + where,
                params, Long.class);
        List<FinanceDtos.PrepaymentView> records = named.query(
                "SELECT * FROM fin_prepayment" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> {
            BigDecimal totalAmount = rs.getBigDecimal("total_amount");
            BigDecimal used = rs.getBigDecimal("used_amount");
            BigDecimal refunded = rs.getBigDecimal("refunded_amount");
            return new FinanceDtos.PrepaymentView(
                    String.valueOf(rs.getLong("id")), rs.getString("direction"),
                    String.valueOf(rs.getLong("partner_id")), rs.getString("partner_name"),
                    totalAmount, used, refunded,
                    totalAmount.subtract(used).subtract(refunded), rs.getString("status"),
                    rs.getString("remark"), rs.getObject("created_at", LocalDateTime.class));
        });
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public long createPrepayment(FinanceDtos.PrepaymentRequest request) {
        if (!"IN".equalsIgnoreCase(request.direction())
                && !"OUT".equalsIgnoreCase(request.direction())) {
            throw BizException.badRequest("预收预付方向必须为 IN/OUT");
        }
        long id = ids.next();
        jdbc.update("""
                INSERT INTO fin_prepayment
                    (id, tenant_id, direction, partner_id, partner_name, total_amount,
                     used_amount, refunded_amount, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, 0, 0, 'OPEN', ?)
                """, id, TenantContext.tenantId(), request.direction().toUpperCase(),
                request.partnerId(), request.partnerName(), request.totalAmount(),
                request.remark());
        event("PREPAYMENT", id, "prepayment.created", Map.of(
                "id", String.valueOf(id), "direction", request.direction().toUpperCase(),
                "totalAmount", request.totalAmount()));
        return id;
    }

    @Transactional
    public void usePrepayment(long id, FinanceDtos.PrepaymentUsageRequest request) {
        PrepaymentRecord record = requirePrepayment(id);
        BigDecimal balance = record.totalAmount().subtract(record.usedAmount())
                .subtract(record.refundedAmount());
        if (request.amount().signum() <= 0 || request.amount().compareTo(balance) > 0) {
            throw BizException.conflict("使用金额超出预收预付余额");
        }
        long usageId = ids.next();
        jdbc.update("""
                INSERT INTO fin_prepayment_usage
                    (id, tenant_id, prepayment_id, biz_type, biz_id, amount, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, usageId, TenantContext.tenantId(), id, request.bizType(),
                request.bizId(), request.amount(), request.remark());
        BigDecimal used = record.usedAmount().add(request.amount());
        String status = used.add(record.refundedAmount()).compareTo(record.totalAmount()) >= 0
                ? "CLOSED" : "PARTIAL";
        jdbc.update("""
                UPDATE fin_prepayment SET used_amount = ?, status = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, used, status, id, TenantContext.tenantId());
        event("PREPAYMENT", id, "prepayment.used", Map.of(
                "id", String.valueOf(id), "amount", request.amount(), "status", status));
    }

    private PrepaymentRecord requirePrepayment(long id) {
        List<PrepaymentRecord> rows = jdbc.query("""
                SELECT * FROM fin_prepayment
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new PrepaymentRecord(rs.getLong("id"),
                rs.getBigDecimal("total_amount"), rs.getBigDecimal("used_amount"),
                rs.getBigDecimal("refunded_amount"), rs.getString("status")),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("预收预付单不存在");
        }
        return rows.get(0);
    }

    // ------------------------------------------------------------------ refunds

    public PageResult<FinanceDtos.RefundView> refunds(FinanceQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (code LIKE :keyword OR partner_name LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM fin_refund_request" + where,
                params, Long.class);
        List<FinanceDtos.RefundView> records = named.query(
                "SELECT * FROM fin_refund_request" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new FinanceDtos.RefundView(
                        String.valueOf(rs.getLong("id")), rs.getString("code"),
                        rs.getString("source_type"),
                        rs.getObject("source_id") == null ? null
                                : String.valueOf(rs.getLong("source_id")),
                        String.valueOf(rs.getLong("partner_id")), rs.getString("partner_name"),
                        rs.getBigDecimal("amount"), rs.getString("reason"),
                        rs.getString("status"),
                        rs.getObject("approval_instance_id") == null ? null
                                : String.valueOf(rs.getLong("approval_instance_id")),
                        rs.getString("remark"),
                        rs.getObject("created_at", LocalDateTime.class)));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public long createRefund(FinanceDtos.RefundRequest request) {
        long id = ids.next();
        jdbc.update("""
                INSERT INTO fin_refund_request
                    (id, tenant_id, code, source_type, source_id, partner_id, partner_name,
                     amount, reason, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?)
                """, id, TenantContext.tenantId(), "TK" + id, request.sourceType(),
                request.sourceId(), request.partnerId(), request.partnerName(),
                request.amount(), request.reason(), request.remark());
        event("REFUND", id, "refund.created", Map.of(
                "id", String.valueOf(id), "amount", request.amount()));
        return id;
    }

    @Transactional
    public void approveRefund(long id) {
        transitionRefund(id, "PENDING", "APPROVED");
        event("REFUND", id, "refund.approved", Map.of("id", String.valueOf(id)));
    }

    @Transactional
    public void rejectRefund(long id) {
        transitionRefund(id, "PENDING", "REJECTED");
        event("REFUND", id, "refund.rejected", Map.of("id", String.valueOf(id)));
    }

    @Transactional
    public void payRefund(long id) {
        transitionRefund(id, "APPROVED", "PAID");
        event("REFUND", id, "refund.paid", Map.of("id", String.valueOf(id)));
        List<RefundRecord> refunds = jdbc.query("""
                SELECT code, amount FROM fin_refund_request
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new RefundRecord(rs.getString("code"),
                rs.getBigDecimal("amount")), id, TenantContext.tenantId());
        if (!refunds.isEmpty()) {
            BigDecimal amount = refunds.get(0).amount();
            autoVoucher("REFUND", id, refunds.get(0).code(), LocalDate.now(),
                    List.of(new FinanceDtos.VoucherEntryRequest(
                                    accountId("6001"), "退款冲减收入", amount, null),
                            new FinanceDtos.VoucherEntryRequest(
                                    accountId("1001"), "退款支出", null, amount)),
                    "退款自动凭证");
        }
    }

    private void transitionRefund(long id, String from, String to) {
        int updated = jdbc.update("""
                UPDATE fin_refund_request SET status = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = ? AND deleted_at IS NULL
                """, to, id, TenantContext.tenantId(), from);
        if (updated == 0) {
            throw BizException.conflict("退款申请状态不允许该操作");
        }
    }

    // ------------------------------------------------------- estimated payables

    public PageResult<FinanceDtos.EstimatedPayableView> estimatedPayables(FinanceQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (order_code LIKE :keyword OR supplier_name LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        Long total = named.queryForObject(
                "SELECT COUNT(*) FROM fin_estimated_payable" + where, params, Long.class);
        List<FinanceDtos.EstimatedPayableView> records = named.query(
                "SELECT * FROM fin_estimated_payable" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> {
                    BigDecimal amount = rs.getBigDecimal("amount");
                    BigDecimal offset = rs.getBigDecimal("offset_amount");
                    return new FinanceDtos.EstimatedPayableView(
                            String.valueOf(rs.getLong("id")), rs.getString("source_type"),
                            rs.getObject("source_id") == null ? null
                                    : String.valueOf(rs.getLong("source_id")),
                            rs.getObject("purchase_order_id") == null ? null
                                    : String.valueOf(rs.getLong("purchase_order_id")),
                            rs.getString("order_code"),
                            String.valueOf(rs.getLong("supplier_id")),
                            rs.getString("supplier_name"), amount, offset,
                            amount.subtract(offset), rs.getString("status"),
                            rs.getString("remark"),
                            rs.getObject("created_at", LocalDateTime.class));
                });
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public long createEstimatedPayable(FinanceDtos.EstimatedPayableRequest request) {
        if (request.amount().signum() <= 0) {
            throw BizException.badRequest("暂估金额必须大于 0");
        }
        String sourceType = StringUtils.hasText(request.sourceType())
                ? request.sourceType() : "PURCHASE_RECEIPT";
        if (request.sourceId() != null) {
            Integer existing = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM fin_estimated_payable
                    WHERE tenant_id = ? AND source_type = ? AND source_id = ?
                      AND deleted_at IS NULL
                    """, Integer.class, TenantContext.tenantId(), sourceType,
                    request.sourceId());
            if (existing != null && existing > 0) {
                throw BizException.conflict("该来源单据已生成暂估应付");
            }
        }
        long id = ids.next();
        jdbc.update("""
                INSERT INTO fin_estimated_payable
                    (id, tenant_id, source_type, source_id, purchase_order_id, order_code,
                     supplier_id, supplier_name, amount, offset_amount, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 'OPEN', ?)
                """, id, TenantContext.tenantId(), sourceType, request.sourceId(),
                request.purchaseOrderId(), request.orderCode(), request.supplierId(),
                request.supplierName(), request.amount(), request.remark());
        event("ESTIMATED_PAYABLE", id, "estimated_payable.created", Map.of(
                "id", String.valueOf(id), "amount", request.amount()));
        autoVoucher("ESTIMATED_PAYABLE", id, request.orderCode(), LocalDate.now(),
                List.of(new FinanceDtos.VoucherEntryRequest(
                                accountId("1405"), "暂估入库", request.amount(), null),
                        new FinanceDtos.VoucherEntryRequest(
                                accountId("2203"), "暂估应付", null, request.amount())),
                "暂估应付自动凭证");
        return id;
    }

    @Transactional
    public void offsetEstimatedPayable(long id, FinanceDtos.EstimatedOffsetRequest request) {
        EstimatedRecord record = requireEstimated(id);
        BigDecimal balance = record.amount().subtract(record.offsetAmount());
        if (request.amount().signum() <= 0 || request.amount().compareTo(balance) > 0) {
            throw BizException.conflict("核销金额超出暂估应付余额");
        }
        long offsetId = ids.next();
        jdbc.update("""
                INSERT INTO fin_estimated_offset
                    (id, tenant_id, estimated_id, invoice_id, amount, remark)
                VALUES (?, ?, ?, ?, ?, ?)
                """, offsetId, TenantContext.tenantId(), id, request.invoiceId(),
                request.amount(), request.remark());
        autoVoucher("ESTIMATED_OFFSET", offsetId, String.valueOf(id), LocalDate.now(),
                List.of(new FinanceDtos.VoucherEntryRequest(
                                accountId("2203"), "暂估应付核销", request.amount(), null),
                        new FinanceDtos.VoucherEntryRequest(
                                accountId("1405"), "冲回暂估入库", null, request.amount())),
                "暂估核销自动凭证");
        BigDecimal offset = record.offsetAmount().add(request.amount());
        String status = offset.compareTo(record.amount()) >= 0 ? "CLOSED" : "PARTIAL";
        jdbc.update("""
                UPDATE fin_estimated_payable SET offset_amount = ?, status = ?,
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, offset, status, id, TenantContext.tenantId());
        event("ESTIMATED_PAYABLE", id, "estimated_payable.offset", Map.of(
                "id", String.valueOf(id), "amount", request.amount(),
                "invoiceId", String.valueOf(request.invoiceId()), "status", status));
    }

    private EstimatedRecord requireEstimated(long id) {
        List<EstimatedRecord> rows = jdbc.query("""
                SELECT id, amount, offset_amount, status FROM fin_estimated_payable
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new EstimatedRecord(rs.getLong("id"),
                rs.getBigDecimal("amount"), rs.getBigDecimal("offset_amount"),
                rs.getString("status")), id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("暂估应付单不存在");
        }
        EstimatedRecord record = rows.get(0);
        if ("CLOSED".equals(record.status())) {
            throw BizException.conflict("暂估应付单已核销完毕");
        }
        return record;
    }

    // --------------------------------------------------------- invoice verify

    @Transactional
    public FinanceDtos.InvoiceVerifyView verifyInvoice(long id) {
        List<InvoiceVerifyRecord> rows = jdbc.query("""
                SELECT id, invoice_no FROM fin_invoice
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new InvoiceVerifyRecord(rs.getLong("id"),
                rs.getString("invoice_no")), id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("发票不存在");
        }
        InvoiceVerifyRecord invoice = rows.get(0);
        InvoiceVerifier.VerificationResult result = invoiceVerifier.verify(invoice.id(),
                invoice.invoiceNo());
        LocalDateTime now = LocalDateTime.now();
        jdbc.update("""
                UPDATE fin_invoice SET verify_status = ?, verify_ref = ?, verify_message = ?,
                    verified_at = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, result.status(), result.ref(), result.message(), now, id,
                TenantContext.tenantId());
        event("INVOICE", id, "invoice.verified", Map.of(
                "id", String.valueOf(id), "status", result.status()));
        return new FinanceDtos.InvoiceVerifyView(String.valueOf(id), result.status(),
                result.ref(), result.message(), now);
    }

    // ----------------------------------------------------------------- helpers

    private MapSqlParameterSource params(FinanceQuery query) {
        return new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
    }

    private void event(String aggregateType, long id, String eventType, Map<?, ?> payload) {
        outbox.append(aggregateType, String.valueOf(id), eventType,
                json.writeValueAsString(payload));
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private record ReceivableRecord(long id, long customerId, BigDecimal totalAmount,
                                    BigDecimal receivedAmount, String status) {
    }

    private record PayableRecord(long id, long supplierId, BigDecimal totalAmount,
                                 BigDecimal paidAmount, String status) {
    }

    private record AccountRecord(long id, String code, String name) {
    }

    private record EntryTotals(BigDecimal debit, BigDecimal credit) {
    }

    private record ExpenseRecord(long id, String code, long applicantId, String title,
                                 LocalDate expenseDate, BigDecimal totalAmount, String status,
                                 String payee, String remark, LocalDateTime submittedAt,
                                 LocalDateTime approvedAt, LocalDateTime paidAt) {
    }

    private record VoucherRecord(long id, String code, LocalDate voucherDate, String period,
                                 String status, String sourceType, Long sourceId,
                                 String sourceNo, BigDecimal totalDebit, BigDecimal totalCredit,
                                 String remark, LocalDateTime postedAt,
                                 LocalDateTime createdAt) {
    }

    private record PrepaymentRecord(long id, BigDecimal totalAmount, BigDecimal usedAmount,
                                    BigDecimal refundedAmount, String status) {
    }

    private record InvoiceVerifyRecord(long id, String invoiceNo) {
    }

    private record EstimatedRecord(long id, BigDecimal amount, BigDecimal offsetAmount,
                                   String status) {
    }

    private record RefundRecord(String code, BigDecimal amount) {
    }
}
