package com.huagong.erp.platform.openapi.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.openapi.dto.ApiKeyCreatedView;
import com.huagong.erp.platform.openapi.dto.ApiKeyRequest;
import com.huagong.erp.platform.openapi.dto.ApiKeyView;
import com.huagong.erp.platform.openapi.entity.SysApiKey;
import com.huagong.erp.platform.openapi.mapper.SysApiKeyMapper;
import com.huagong.erp.platform.openapi.security.ApiKeyPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ApiKeyService {

    public static final String READ_CUSTOMERS = "READ_CUSTOMERS";
    public static final String READ_CONTRACTS = "READ_CONTRACTS";
    public static final String READ_RECEIVABLES = "READ_RECEIVABLES";

    private static final Set<String> ALLOWED_SCOPES =
            Set.of(READ_CUSTOMERS, READ_CONTRACTS, READ_RECEIVABLES);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SysApiKeyMapper apiKeyMapper;

    public PageResult<ApiKeyView> page(PageParam query) {
        var wrapper = Wrappers.<SysApiKey>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(SysApiKey::getName, keyword)
                    .or().like(SysApiKey::getAccessKey, keyword));
        }
        wrapper.orderByDesc(SysApiKey::getId);
        Page<SysApiKey> page = apiKeyMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords().stream().map(this::toView).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public ApiKeyCreatedView create(ApiKeyRequest request) {
        String scopes = normalizeScopes(request.scopes());
        String accessKey = "AK" + randomHex(16);
        String secret = "SK" + randomHex(24);
        SysApiKey key = new SysApiKey();
        key.setName(request.name().trim());
        key.setAccessKey(accessKey);
        key.setSecretHash(hash(secret));
        key.setScopes(scopes);
        key.setStatus(request.status() == null ? 1 : request.status());
        key.setRequestCount(0L);
        key.setRemark(request.remark());
        apiKeyMapper.insert(key);
        return new ApiKeyCreatedView(key.getId(), accessKey, secret);
    }

    @Transactional
    public void update(Long id, ApiKeyRequest request) {
        SysApiKey key = require(id);
        key.setName(request.name().trim());
        key.setScopes(normalizeScopes(request.scopes()));
        key.setStatus(request.status() == null ? 1 : request.status());
        key.setRemark(request.remark());
        apiKeyMapper.updateById(key);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        apiKeyMapper.deleteById(id);
    }

    @Transactional
    public ApiKeyCreatedView rotate(Long id) {
        SysApiKey key = require(id);
        String secret = "SK" + randomHex(24);
        key.setSecretHash(hash(secret));
        apiKeyMapper.updateById(key);
        return new ApiKeyCreatedView(key.getId(), key.getAccessKey(), secret);
    }

    public ApiKeyPrincipal authenticate(String accessKey, String secret) {
        if (!StringUtils.hasText(accessKey) || !StringUtils.hasText(secret)) {
            throw BizException.badRequest("缺少 API Key");
        }
        SysApiKey key = apiKeyMapper.selectByAccessKeyAcrossTenants(accessKey.trim());
        if (key == null || !Integer.valueOf(1).equals(key.getStatus())) {
            throw BizException.badRequest("API Key 无效或已停用");
        }
        if (!MessageDigest.isEqual(hash(secret).getBytes(StandardCharsets.UTF_8),
                key.getSecretHash().getBytes(StandardCharsets.UTF_8))) {
            throw BizException.badRequest("API Secret 不正确");
        }
        com.huagong.erp.common.tenant.TenantContext.set(key.getTenantId());
        key.setLastUsedAt(LocalDateTime.now());
        key.setRequestCount((key.getRequestCount() == null ? 0L : key.getRequestCount()) + 1);
        apiKeyMapper.updateById(key);
        return ApiKeyPrincipal.of(key.getAccessKey(), key.getTenantId(), key.getScopes());
    }

    private String normalizeScopes(String scopes) {
        List<String> values = Arrays.stream(scopes.split(","))
                .map(item -> item.trim().toUpperCase(Locale.ROOT))
                .filter(item -> !item.isEmpty())
                .toList();
        if (values.isEmpty()) {
            throw BizException.badRequest("至少选择一个权限范围");
        }
        for (String value : values) {
            if (!ALLOWED_SCOPES.contains(value)) {
                throw BizException.badRequest("不支持的权限范围：" + value);
            }
        }
        return new LinkedHashSet<>(values).stream().collect(Collectors.joining(","));
    }

    private SysApiKey require(Long id) {
        SysApiKey key = apiKeyMapper.selectById(id);
        if (key == null) {
            throw BizException.notFound("API Key 不存在");
        }
        return key;
    }

    private ApiKeyView toView(SysApiKey key) {
        return new ApiKeyView(key.getId(), key.getName(), key.getAccessKey(), key.getScopes(),
                key.getStatus(), key.getLastUsedAt(), key.getRequestCount(), key.getRemark(),
                key.getCreatedAt());
    }

    private static String randomHex(int bytes) {
        byte[] buffer = new byte[bytes];
        RANDOM.nextBytes(buffer);
        return HexFormat.of().formatHex(buffer);
    }

    private static String hash(String secret) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(secret.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
