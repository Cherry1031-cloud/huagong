package com.huagong.erp.platform.company.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.dto.CompanyRequest;
import com.huagong.erp.platform.company.dto.CompanyView;
import com.huagong.erp.platform.company.entity.SysCompany;
import com.huagong.erp.platform.company.mapper.SysCompanyMapper;
import com.huagong.erp.platform.tenant.service.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CompanyService {

    private final SysCompanyMapper companyMapper;
    private final JdbcTemplate jdbc;

    /** Companies visible to the current user in this tenant. */
    public List<CompanyView> mine() {
        List<SysCompany> all = companyMapper.selectList(Wrappers.<SysCompany>lambdaQuery()
                .orderByAsc(SysCompany::getSort)
                .orderByAsc(SysCompany::getId));
        if (seesAllCompanies()) {
            return all.stream().map(this::toView).toList();
        }
        java.util.Set<Long> allowed = accessibleCompanyIds();
        return all.stream().filter(company -> allowed.contains(company.getId()))
                .map(this::toView).toList();
    }

    /** Companies of the current tenant, for tenant-side company management. */
    public List<CompanyView> currentTenant() {
        return jdbc.queryForList("""
                        SELECT id, tenant_id, code, name, sort, status, is_default
                        FROM sys_company
                        WHERE tenant_id = ? AND deleted_at IS NULL
                        ORDER BY sort, id
                        """, com.huagong.erp.common.tenant.TenantContext.getOrDefault())
                .stream().map(this::fromMap).toList();
    }

    public java.util.Set<Long> accessibleCompanyIds() {
        LoginUser user = CurrentUser.require();
        if (seesAllCompanies()) {
            return allCompanyIds();
        }
        List<Long> ids = jdbc.queryForList(
                "SELECT company_id FROM sys_user_company WHERE tenant_id = ? AND user_id = ?",
                Long.class, user.tenantId(), user.id());
        java.util.Set<Long> allowed = ids.isEmpty()
                ? allCompanyIds() : new java.util.HashSet<>(ids);
        java.util.Set<Long> roleScope = roleCompanyScope(user.tenantId(), user.id());
        if (roleScope != null) {
            allowed.retainAll(roleScope);
        }
        return allowed;
    }

    /**
     * Union of the company rows on the user's roles. {@code null} means the
     * roles do not restrict companies: at least one assigned role has no rows.
     */
    private java.util.Set<Long> roleCompanyScope(Long tenantId, Long userId) {
        List<Long> roleIds = jdbc.queryForList(
                "SELECT role_id FROM sys_user_role WHERE tenant_id = ? AND user_id = ?",
                Long.class, tenantId, userId);
        if (roleIds.isEmpty()) {
            return null;
        }
        String placeholders = String.join(",",
                java.util.Collections.nCopies(roleIds.size(), "?"));
        List<Object> args = new java.util.ArrayList<>();
        args.add(tenantId);
        args.addAll(roleIds);
        Integer scopedRoles = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT role_id) FROM sys_role_company"
                        + " WHERE tenant_id = ? AND role_id IN (" + placeholders + ")",
                Integer.class, args.toArray());
        if (scopedRoles == null || scopedRoles < roleIds.size()) {
            return null;
        }
        return new java.util.HashSet<>(jdbc.queryForList(
                "SELECT DISTINCT company_id FROM sys_role_company"
                        + " WHERE tenant_id = ? AND role_id IN (" + placeholders + ")",
                Long.class, args.toArray()));
    }

    private java.util.Set<Long> allCompanyIds() {
        return companyMapper.selectList(Wrappers.<SysCompany>lambdaQuery())
                .stream().map(SysCompany::getId).collect(java.util.stream.Collectors.toSet());
    }

    public void assertAccess(Long companyId) {
        if (companyId == null) {
            return;
        }
        // The tenant interceptor scopes this lookup, so a company from another
        // tenant is rejected even for a platform super administrator.
        if (companyMapper.selectById(companyId) == null) {
            throw BizException.notFound("公司不存在");
        }
        if (seesAllCompanies()) {
            return;
        }
        if (!accessibleCompanyIds().contains(companyId)) {
            throw new BizException(com.huagong.erp.common.exception.ErrorCode.FORBIDDEN,
                    "没有该公司的权限");
        }
    }

    public boolean isSuperUser() {
        LoginUser user = CurrentUser.get();
        return user != null && user.roles() != null && user.roles().contains("R_SUPER");
    }

    /** R_SUPER and the group role can view every company in the tenant. */
    public boolean seesAllCompanies() {
        LoginUser user = CurrentUser.get();
        return user != null && user.roles() != null
                && (user.roles().contains("R_SUPER") || user.roles().contains("R_GROUP"));
    }

    /** Platform management list for one tenant. */
    public List<CompanyView> byTenant(Long tenantId) {
        TenantAccess.requirePlatform();
        if (tenantId == null) {
            throw BizException.badRequest("租户不能为空");
        }
        return jdbc.queryForList("""
                        SELECT id, tenant_id, code, name, sort, status, is_default
                        FROM sys_company
                        WHERE tenant_id = ? AND deleted_at IS NULL
                        ORDER BY sort, id
                        """, tenantId)
                .stream().map(this::fromMap).toList();
    }

    @Transactional
    public Long create(CompanyRequest request) {
        long tenantId = resolveWriteTenant(request.tenantId());
        Integer tenantExists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_tenant WHERE id = ? AND deleted_at IS NULL",
                Integer.class, tenantId);
        if (tenantExists == null || tenantExists == 0) {
            throw BizException.notFound("租户不存在");
        }
        String code = request.code().trim().toLowerCase();
        Integer exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_company WHERE tenant_id = ? AND code = ? AND deleted_at IS NULL",
                Integer.class, tenantId, code);
        if (exists != null && exists > 0) {
            throw BizException.conflict("公司编码已存在");
        }
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_company WHERE tenant_id = ? AND deleted_at IS NULL",
                Integer.class, tenantId);
        boolean makeDefault = Boolean.TRUE.equals(request.isDefault())
                || count == null || count == 0;
        if (makeDefault) {
            jdbc.update("UPDATE sys_company SET is_default = 0 WHERE tenant_id = ? AND deleted_at IS NULL",
                    tenantId);
        }
        Long id = IdWorker.getId();
        jdbc.update("""
                        INSERT INTO sys_company
                        (id, tenant_id, code, name, sort, status, is_default, created_at, updated_at, version)
                        VALUES (?,?,?,?,?,?,?,NOW(3),NOW(3),0)
                        """,
                id, tenantId, code, request.name().trim(),
                request.sort() == null ? 0 : request.sort(),
                request.status() == null ? 1 : request.status(),
                makeDefault ? 1 : 0);
        return id;
    }

    @Transactional
    public void update(Long id, CompanyRequest request) {
        Map<String, Object> row = requireRow(id);
        long tenantId = ((Number) row.get("tenant_id")).longValue();
        assertWritableTenant(tenantId);
        String code = request.code().trim().toLowerCase();
        Integer exists = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM sys_company
                        WHERE tenant_id = ? AND code = ? AND id <> ? AND deleted_at IS NULL
                        """, Integer.class, ((Number) row.get("tenant_id")).longValue(), code, id);
        if (exists != null && exists > 0) {
            throw BizException.conflict("公司编码已存在");
        }
        jdbc.update("""
                        UPDATE sys_company
                        SET code = ?, name = ?, sort = ?, status = ?
                        WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                        """,
                code, request.name().trim(),
                request.sort() == null ? 0 : request.sort(),
                request.status() == null ? 1 : request.status(),
                id, tenantId);
        if (Boolean.TRUE.equals(request.isDefault())) {
            jdbc.update("UPDATE sys_company SET is_default = 0 WHERE tenant_id = ? AND deleted_at IS NULL",
                    tenantId);
            jdbc.update("UPDATE sys_company SET is_default = 1 WHERE id = ? AND tenant_id = ?",
                    id, tenantId);
        }
    }

    @Transactional
    public void delete(Long id) {
        Map<String, Object> row = requireRow(id);
        assertWritableTenant(((Number) row.get("tenant_id")).longValue());
        if (Integer.valueOf(1).equals(((Number) row.get("is_default")).intValue())) {
            throw BizException.conflict("默认公司不能删除");
        }
        Integer referenced = jdbc.queryForObject("""
                        SELECT
                          (SELECT COUNT(*) FROM crm_customer WHERE company_id = ? AND deleted_at IS NULL)
                        + (SELECT COUNT(*) FROM sal_contract WHERE company_id = ? AND deleted_at IS NULL)
                        + (SELECT COUNT(*) FROM sal_quotation WHERE company_id = ? AND deleted_at IS NULL)
                        + (SELECT COUNT(*) FROM pur_order WHERE company_id = ? AND deleted_at IS NULL)
                        """, Integer.class, id, id, id, id);
        if (referenced != null && referenced > 0) {
            throw BizException.conflict("该公司已有业务单据，不能删除");
        }
        jdbc.update("UPDATE sys_company SET deleted_at = NOW(3) WHERE id = ?", id);
    }

    /**
     * Platform super administrators may write any tenant (request carries the
     * tenant id). Everyone else may only write companies of their own tenant.
     */
    private long resolveWriteTenant(Long requestedTenantId) {
        long current = com.huagong.erp.common.tenant.TenantContext.getOrDefault();
        if (requestedTenantId == null || requestedTenantId == current) {
            assertWritableTenant(current);
            return current;
        }
        assertWritableTenant(requestedTenantId);
        return requestedTenantId;
    }

    private void assertWritableTenant(long tenantId) {
        long current = com.huagong.erp.common.tenant.TenantContext.getOrDefault();
        if (tenantId == current) {
            return;
        }
        TenantAccess.requirePlatform();
    }

    /** Company used when creating a document. */
    public Long resolveForCreate(Long requested) {
        if (requested == null) {
            return resolveForCreate();
        }
        assertAccess(requested);
        if (companyMapper.selectById(requested) == null) {
            throw BizException.badRequest("公司不存在");
        }
        return requested;
    }

    /** Company used when creating a document. */
    public Long resolveForCreate() {
        Long selected = CompanyContext.get();
        if (selected != null && companyMapper.selectById(selected) != null) {
            assertAccess(selected);
            return selected;
        }
        Long defaultId = defaultId();
        if (defaultId == null) {
            throw BizException.badRequest("当前租户还没有公司，请先在 系统管理 → 公司管理 中新增公司");
        }
        return defaultId;
    }

    public Long defaultId() {
        java.util.Set<Long> allowed = seesAllCompanies() ? null : accessibleCompanyIds();
        SysCompany company = companyMapper.selectOne(Wrappers.<SysCompany>lambdaQuery()
                .eq(SysCompany::getIsDefault, 1)
                .last("limit 1"));
        if (company != null && (allowed == null || allowed.contains(company.getId()))) {
            return company.getId();
        }
        return companyMapper.selectList(Wrappers.<SysCompany>lambdaQuery()
                        .orderByAsc(SysCompany::getSort)
                        .orderByAsc(SysCompany::getId))
                .stream()
                .filter(item -> allowed == null || allowed.contains(item.getId()))
                .findFirst().map(SysCompany::getId).orElse(null);
    }

    private Map<String, Object> requireRow(Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM sys_company WHERE id = ? AND deleted_at IS NULL", id);
        if (rows.isEmpty()) {
            throw BizException.notFound("公司不存在");
        }
        return rows.get(0);
    }

    private CompanyView toView(SysCompany company) {
        return new CompanyView(company.getId(), company.getTenantId(), company.getCode(),
                company.getName(), company.getSort(), company.getStatus(),
                Integer.valueOf(1).equals(company.getIsDefault()));
    }

    private CompanyView fromMap(Map<String, Object> row) {
        return new CompanyView(
                ((Number) row.get("id")).longValue(),
                ((Number) row.get("tenant_id")).longValue(),
                String.valueOf(row.get("code")),
                String.valueOf(row.get("name")),
                row.get("sort") == null ? 0 : ((Number) row.get("sort")).intValue(),
                row.get("status") == null ? 1 : ((Number) row.get("status")).intValue(),
                row.get("is_default") != null && ((Number) row.get("is_default")).intValue() == 1);
    }
}
