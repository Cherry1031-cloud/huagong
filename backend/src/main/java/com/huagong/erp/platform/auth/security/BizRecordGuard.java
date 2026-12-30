package com.huagong.erp.platform.auth.security;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.company.service.CompanyService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Checks access to a business record referenced by a generic feature (files,
 * custom fields). Table and column names come from a fixed whitelist so they
 * can be safely interpolated into SQL.
 */
@Service
@RequiredArgsConstructor
public class BizRecordGuard {

    private record Mapping(String table, String ownerColumn, String deptColumn, String companyColumn) {
    }

    private static final Map<String, Mapping> MAPPINGS = Map.ofEntries(
            Map.entry("CUSTOMER", new Mapping("crm_customer", "owner_id", "dept_id", "company_id")),
            Map.entry("CONTACT", new Mapping("crm_contact", null, null, null)),
            Map.entry("SUPPLIER", new Mapping("pur_supplier", null, null, null)),
            Map.entry("PRODUCT", new Mapping("inv_product", null, null, null)),
            Map.entry("CONTRACT", new Mapping("sal_contract", "owner_id", "dept_id", "company_id")),
            Map.entry("QUOTATION", new Mapping("sal_quotation", "owner_id", "dept_id", "company_id")),
            Map.entry("PURCHASE_ORDER", new Mapping("pur_order", "created_by", "employee_dept_id", "company_id")),
            Map.entry("SALES_RETURN", new Mapping("sal_return", "created_by", "employee_dept_id", null)),
            Map.entry("PURCHASE_RETURN", new Mapping("pur_return", "created_by", "employee_dept_id", null)),
            Map.entry("INVOICE", new Mapping("fin_invoice", "created_by", "employee_dept_id", "company_id")),
            Map.entry("EXPENSE", new Mapping("fin_expense", "applicant_id", "dept_id", "company_id")),
            Map.entry("AFTER_SALE", new Mapping("sal_after_sale", "owner_id", "dept_id", "company_id")),
            Map.entry("EMPLOYEE", new Mapping("hr_employee", "user_id", "dept_id", "company_id")),
            // Quality inspections are company-scoped shared operational records (InspectionService.page/view
            // apply company filter only, no dept/owner data scope); qc_inspection has no dept_id column, so
            // mapping inspector_id with null dept broke DEPT-scoped roles like R_STOCK on attachments/fields.
            Map.entry("QUALITY", new Mapping("qc_inspection", null, null, "company_id")),
            Map.entry("PAYMENT", new Mapping("fin_payment_record", null, null, null)),
            Map.entry("APPROVAL", new Mapping("sys_approval_instance", "applicant_id", "employee_dept_id", null))
    );

    private final JdbcTemplate jdbc;
    private final DataScopeService dataScopeService;
    private final CompanyService companyService;

    /**
     * Throws 404 when the record does not exist in the current tenant and 403
     * when the current user may not access it.
     */
    public void assertAccess(String entityType, Long entityId) {
        if (!MAPPINGS.containsKey(entityType)) {
            // Not a table-backed entity (e.g. OTHER); callers enforce permissions.
            return;
        }
        Row row = load(entityType, entityId);
        if (row == null) {
            throw BizException.notFound("业务记录不存在");
        }
        if (row.companyId() != null) {
            companyService.assertAccess(row.companyId());
        }
        Mapping mapping = MAPPINGS.get(entityType);
        // Records without owner/dept columns (contacts, suppliers, products, payments)
        // are shared master/business data; module permission already guards them.
        if (mapping != null && mapping.ownerColumn() == null && mapping.deptColumn() == null) {
            return;
        }
        dataScopeService.assertCanAccess(row.deptId(), row.ownerId());
    }

    /** Non-throwing variant used when several attachments are evaluated. */
    public boolean canAccess(String entityType, Long entityId) {
        try {
            assertAccess(entityType, entityId);
            return true;
        } catch (BizException | org.springframework.security.access.AccessDeniedException ex) {
            return false;
        }
    }

    private Row load(String entityType, Long entityId) {
        if (entityType == null || entityId == null) {
            return null;
        }
        Mapping mapping = MAPPINGS.get(entityType);
        if (mapping == null) {
            return null;
        }
        StringBuilder columns = new StringBuilder("id");
        if (mapping.ownerColumn() != null) {
            columns.append(", ").append(mapping.ownerColumn());
        }
        if (mapping.deptColumn() != null) {
            columns.append(", ").append(mapping.deptColumn());
        }
        if (mapping.companyColumn() != null) {
            columns.append(", ").append(mapping.companyColumn());
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select " + columns + " from " + mapping.table()
                        + " where id = ? and tenant_id = ? and deleted_at is null limit 1",
                entityId, TenantContext.getOrDefault());
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> row = rows.get(0);
        return new Row(number(row.get(mapping.ownerColumn())),
                number(row.get(mapping.deptColumn())),
                number(row.get(mapping.companyColumn())));
    }

    private static Long number(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    private record Row(Long ownerId, Long deptId, Long companyId) {
    }
}
