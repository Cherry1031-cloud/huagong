package com.huagong.erp.platform.audit.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.audit.dto.AuditLogQuery;
import com.huagong.erp.platform.audit.dto.LoginLogQuery;
import com.huagong.erp.platform.audit.entity.SysAuditLog;
import com.huagong.erp.platform.audit.mapper.SysAuditLogMapper;
import com.huagong.erp.platform.log.entity.SysLoginLog;
import com.huagong.erp.platform.log.mapper.SysLoginLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final SysAuditLogMapper auditLogMapper;
    private final SysLoginLogMapper loginLogMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String module, String action, String method, String path, String targetId,
                       String beforeJson, String afterJson, Long operatorId, String operatorName,
                       String ip, String ua) {
        SysAuditLog log = new SysAuditLog();
        log.setTenantId(TenantContext.DEFAULT_TENANT_ID);
        log.setModule(module);
        log.setAction(action);
        log.setMethod(method);
        log.setPath(path);
        log.setTargetId(targetId);
        log.setBeforeJson(beforeJson);
        log.setAfterJson(afterJson);
        log.setOperatorId(operatorId);
        log.setOperatorName(operatorName);
        log.setIp(ip);
        log.setUa(ua);
        log.setCreatedAt(LocalDateTime.now());
        auditLogMapper.insert(log);
    }

    public PageResult<SysAuditLog> page(AuditLogQuery query) {
        var wrapper = Wrappers.<SysAuditLog>lambdaQuery();
        if (StringUtils.hasText(query.getModule())) {
            wrapper.eq(SysAuditLog::getModule, query.getModule());
        }
        if (StringUtils.hasText(query.getAction())) {
            wrapper.eq(SysAuditLog::getAction, query.getAction());
        }
        if (query.getOperatorId() != null) {
            wrapper.eq(SysAuditLog::getOperatorId, query.getOperatorId());
        }
        if (query.getStart() != null) {
            wrapper.ge(SysAuditLog::getCreatedAt, query.getStart());
        }
        if (query.getEnd() != null) {
            wrapper.le(SysAuditLog::getCreatedAt, query.getEnd());
        }
        wrapper.orderByDesc(SysAuditLog::getCreatedAt).orderByDesc(SysAuditLog::getId);

        Page<SysAuditLog> page = auditLogMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public PageResult<SysLoginLog> pageLoginLogs(LoginLogQuery query) {
        var wrapper = Wrappers.<SysLoginLog>lambdaQuery();
        if (StringUtils.hasText(query.getUsername())) {
            wrapper.like(SysLoginLog::getUsername, query.getUsername().trim());
        }
        if (query.getSuccess() != null) {
            wrapper.eq(SysLoginLog::getSuccess, query.getSuccess());
        }
        if (query.getStart() != null) {
            wrapper.ge(SysLoginLog::getCreatedAt, query.getStart());
        }
        if (query.getEnd() != null) {
            wrapper.le(SysLoginLog::getCreatedAt, query.getEnd());
        }
        wrapper.orderByDesc(SysLoginLog::getCreatedAt).orderByDesc(SysLoginLog::getId);

        Page<SysLoginLog> page = loginLogMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }
}
