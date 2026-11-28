package com.huagong.erp.platform.company.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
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

    /** Companies visible in the current tenant workspace. */
    public List<CompanyView> mine() {
        return companyMapper.selectList(Wrappers.<SysCompany>lambdaQuery()
                        .orderByAsc(SysCompany::getSort)
                        .orderByAsc(SysCompany::getId))
                .stream().map(this::toView).toList();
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
        TenantAccess.requirePlatform();
        Long tenantId = request.tenantId();
        if (tenantId == null) {
            throw BizException.badRequest("租户不能为空");
        }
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
        Long id = IdWorker.getId();
        jdbc.update("""
                        INSERT INTO sys_company
                        (id, tenant_id, code, name, sort, status, is_default, created_at, updated_at, version)
                        VALUES (?,?,?,?,?,?,?,NOW(3),NOW(3),0)
                        """,
                id, tenantId, code, request.name().trim(),
                request.sort() == null ? 0 : request.sort(),
                request.status() == null ? 1 : request.status(),
                count == null || count == 0 ? 1 : 0);
        return id;
    }

    @Transactional
    public void update(Long id, CompanyRequest request) {
        TenantAccess.requirePlatform();
        Map<String, Object> row = requireRow(id);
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
                id, ((Number) row.get("tenant_id")).longValue());
    }

    @Transactional
    public void delete(Long id) {
        TenantAccess.requirePlatform();
        Map<String, Object> row = requireRow(id);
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

    /** Company used when creating a document. */
    public Long resolveForCreate() {
        Long selected = CompanyContext.get();
        if (selected != null && companyMapper.selectById(selected) != null) {
            return selected;
        }
        Long defaultId = defaultId();
        if (defaultId == null) {
            throw BizException.badRequest("当前租户还没有公司，请先在租户管理中新增公司");
        }
        return defaultId;
    }

    public Long defaultId() {
        SysCompany company = companyMapper.selectOne(Wrappers.<SysCompany>lambdaQuery()
                .eq(SysCompany::getIsDefault, 1)
                .last("limit 1"));
        if (company != null) {
            return company.getId();
        }
        return companyMapper.selectList(Wrappers.<SysCompany>lambdaQuery()
                        .orderByAsc(SysCompany::getSort)
                        .orderByAsc(SysCompany::getId)
                        .last("limit 1"))
                .stream().findFirst().map(SysCompany::getId).orElse(null);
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
