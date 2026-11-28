package com.huagong.erp.platform.tenant.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.tenant.dto.TenantRequest;
import com.huagong.erp.platform.tenant.dto.TenantView;
import com.huagong.erp.platform.tenant.entity.SysTenant;
import com.huagong.erp.platform.tenant.mapper.SysTenantMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TenantService {

    private final SysTenantMapper tenantMapper;
    private final TenantProvisionService provisionService;
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    public PageResult<TenantView> page(PageParam query) {
        assertPlatform();
        var wrapper = Wrappers.<SysTenant>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(SysTenant::getCode, keyword).or().like(SysTenant::getName, keyword));
        }
        wrapper.orderByAsc(SysTenant::getId);
        Page<SysTenant> page = tenantMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords().stream().map(this::toView).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public Long create(TenantRequest request) {
        assertPlatform();
        String code = request.code().trim().toLowerCase();
        Long exists = tenantMapper.selectCount(Wrappers.<SysTenant>lambdaQuery()
                .eq(SysTenant::getCode, code));
        if (exists != null && exists > 0) {
            throw BizException.conflict("租户编码已存在");
        }
        SysTenant tenant = new SysTenant();
        tenant.setId(IdWorker.getId());
        tenant.setCode(code);
        tenant.setName(request.name().trim());
        tenant.setPlan(StringUtils.hasText(request.plan()) ? request.plan() : "STANDARD");
        tenant.setMaxUsers(request.maxUsers() == null ? 50 : request.maxUsers());
        tenant.setLogoUrl(request.logoUrl());
        tenant.setThemeColor(request.themeColor());
        tenant.setDomain(request.domain());
        tenant.setBillingEmail(request.billingEmail());
        tenant.setBillingPhone(request.billingPhone());
        tenant.setAutoRenew(Boolean.TRUE.equals(request.autoRenew()) ? 1 : 0);
        tenant.setAutoCharge(Boolean.TRUE.equals(request.autoCharge()) ? 1 : 0);
        tenant.setPaymentCustomerId(request.paymentCustomerId());
        validateAutoCharge(tenant);
        tenant.setRequireMfa(Boolean.TRUE.equals(request.requireMfa()) ? 1 : 0);
        tenant.setStatus(request.status() == null ? 1 : request.status());
        tenant.setExpireAt(request.expireAt());
        tenant.setRemark(request.remark());
        tenant.setCreatedAt(LocalDateTime.now());
        tenant.setUpdatedAt(LocalDateTime.now());
        tenantMapper.insert(tenant);
        String adminUsername = StringUtils.hasText(request.adminUsername())
                ? request.adminUsername().trim() : "admin";
        String adminPassword = StringUtils.hasText(request.adminPassword())
                ? request.adminPassword() : "Admin@123";
        provisionService.provision(tenant.getId(), adminUsername, adminPassword);
        return tenant.getId();
    }

    @Transactional
    public void update(Long id, TenantRequest request) {
        assertPlatform();
        SysTenant tenant = tenantMapper.selectById(id);
        if (tenant == null) {
            throw BizException.notFound("租户不存在");
        }
        tenant.setName(request.name().trim());
        tenant.setPlan(StringUtils.hasText(request.plan()) ? request.plan() : tenant.getPlan());
        tenant.setMaxUsers(request.maxUsers() == null ? tenant.getMaxUsers() : request.maxUsers());
        tenant.setLogoUrl(request.logoUrl());
        tenant.setThemeColor(request.themeColor());
        tenant.setDomain(request.domain());
        tenant.setBillingEmail(request.billingEmail());
        tenant.setBillingPhone(request.billingPhone());
        if (request.autoRenew() != null) {
            tenant.setAutoRenew(request.autoRenew() ? 1 : 0);
        }
        if (request.autoCharge() != null) {
            tenant.setAutoCharge(request.autoCharge() ? 1 : 0);
        }
        if (request.paymentCustomerId() != null) {
            tenant.setPaymentCustomerId(request.paymentCustomerId().trim());
        }
        validateAutoCharge(tenant);
        if (request.requireMfa() != null) {
            tenant.setRequireMfa(request.requireMfa() ? 1 : 0);
        }
        tenant.setStatus(request.status() == null ? tenant.getStatus() : request.status());
        tenant.setExpireAt(request.expireAt());
        tenant.setRemark(request.remark());
        tenant.setUpdatedAt(LocalDateTime.now());
        tenantMapper.updateById(tenant);
    }

    @Transactional
    public void delete(Long id) {
        assertPlatform();
        if (id == null || id == TenantContext.DEFAULT_TENANT_ID) {
            throw BizException.conflict("平台租户不能删除");
        }
        int updated = jdbc.update("""
                UPDATE sys_tenant
                SET deleted_at = NOW(3),
                    status = 0,
                    code = CONCAT(code, '__deleted_', id)
                WHERE id = ? AND deleted_at IS NULL
                """, id);
        if (updated == 0) {
            throw BizException.notFound("租户不存在");
        }
    }

    @Transactional
    public void resetAdminPassword(Long id, String password) {
        assertPlatform();
        SysTenant tenant = tenantMapper.selectById(id);
        if (tenant == null) {
            throw BizException.notFound("租户不存在");
        }
        List<Long> ids = jdbc.queryForList("""
                SELECT u.id FROM sys_user u
                JOIN sys_user_role ur ON ur.user_id = u.id AND ur.tenant_id = u.tenant_id
                JOIN sys_role r ON r.id = ur.role_id AND r.tenant_id = u.tenant_id
                WHERE u.tenant_id = ? AND r.code = 'R_SUPER' AND u.deleted_at IS NULL
                ORDER BY u.id LIMIT 1
                """, Long.class, id);
        Long userId = ids.isEmpty() ? null : ids.get(0);
        if (userId == null) {
            throw BizException.notFound("租户管理员账号不存在");
        }
        jdbc.update("UPDATE sys_user SET password_hash = ? WHERE id = ? AND tenant_id = ?",
                passwordEncoder.encode(password), userId, id);
    }

    private static void validateAutoCharge(SysTenant tenant) {
        if (!Integer.valueOf(1).equals(tenant.getAutoCharge())) {
            return;
        }
        if (!Integer.valueOf(1).equals(tenant.getAutoRenew())) {
            throw BizException.badRequest("开启自动扣款前请先开启自动续费");
        }
        if (!StringUtils.hasText(tenant.getPaymentCustomerId())) {
            throw BizException.badRequest("自动扣款需要填写支付客户号");
        }
    }

    private void assertPlatform() {
        if (TenantContext.getOrDefault() != TenantContext.DEFAULT_TENANT_ID) {
            throw new BizException(ErrorCode.FORBIDDEN, "只有平台租户可以管理租户");
        }
        if (!CurrentUser.require().roles().contains("R_SUPER")) {
            throw new BizException(ErrorCode.FORBIDDEN, "只有平台超级管理员可以管理租户");
        }
    }

    private TenantView toView(SysTenant tenant) {
        return new TenantView(tenant.getId(), tenant.getCode(), tenant.getName(), tenant.getPlan(),
                tenant.getMaxUsers(), tenant.getLogoUrl(), tenant.getThemeColor(), tenant.getDomain(),
                tenant.getBillingEmail(), tenant.getBillingPhone(),
                Integer.valueOf(1).equals(tenant.getAutoRenew()),
                Integer.valueOf(1).equals(tenant.getAutoCharge()),
                tenant.getPaymentCustomerId(),
                Integer.valueOf(1).equals(tenant.getRequireMfa()), tenant.getStatus(),
                tenant.getExpireAt(), tenant.getRemark(), tenant.getCreatedAt());
    }
}
