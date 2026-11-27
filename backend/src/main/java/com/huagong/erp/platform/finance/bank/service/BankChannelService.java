package com.huagong.erp.platform.finance.bank.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.finance.bank.dto.BankChannelRequest;
import com.huagong.erp.platform.finance.bank.dto.BankChannelView;
import com.huagong.erp.platform.finance.bank.dto.BankSyncResult;
import com.huagong.erp.platform.finance.bank.entity.FinBankAccount;
import com.huagong.erp.platform.finance.bank.entity.FinBankChannel;
import com.huagong.erp.platform.finance.bank.entity.FinBankStatement;
import com.huagong.erp.platform.finance.bank.mapper.FinBankChannelMapper;
import com.huagong.erp.platform.finance.bank.mapper.FinBankStatementMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class BankChannelService {

    private final FinBankChannelMapper channelMapper;
    private final FinBankStatementMapper statementMapper;
    private final BankAccountService bankAccountService;
    private final ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public PageResult<BankChannelView> page(PageParam query) {
        var wrapper = Wrappers.<FinBankChannel>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(FinBankChannel::getName, keyword)
                    .or().like(FinBankChannel::getApiUrl, keyword));
        }
        wrapper.orderByDesc(FinBankChannel::getId);
        Page<FinBankChannel> page = channelMapper.selectPage(query.toPage(), wrapper);
        Set<Long> accountIds = page.getRecords().stream().map(FinBankChannel::getBankAccountId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> names = bankAccountService.pageNames(accountIds);
        return new PageResult<>(page.getRecords().stream().map(item -> toView(item, names)).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public Long create(BankChannelRequest request) {
        validate(request);
        FinBankChannel channel = new FinBankChannel();
        apply(channel, request);
        channelMapper.insert(channel);
        return channel.getId();
    }

    @Transactional
    public void update(Long id, BankChannelRequest request) {
        FinBankChannel channel = require(id);
        validate(request);
        apply(channel, request);
        channelMapper.updateById(channel);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        channelMapper.deleteById(id);
    }

    @Transactional
    public BankSyncResult sync(Long id) {
        FinBankChannel channel = require(id);
        if (!Integer.valueOf(1).equals(channel.getEnabled())) {
            throw BizException.conflict("银企直连渠道已停用");
        }
        FinBankAccount account = bankAccountService.require(channel.getBankAccountId());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("appKey", channel.getAppKey());
        body.put("accountNo", account.getAccountNo());
        body.put("from", LocalDate.now().minusDays(7).toString());
        body.put("to", LocalDate.now().toString());
        String json;
        try {
            json = objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            throw BizException.badRequest("同步参数序列化失败");
        }
        String signature = sign(channel.getAppSecret(), json);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(channel.getApiUrl()))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json; charset=UTF-8")
                .header("X-App-Key", channel.getAppKey() == null ? "" : channel.getAppKey())
                .header("X-Signature", signature == null ? "" : signature)
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .build();
        JsonNode root;
        try {
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 400) {
                throw BizException.badRequest("银企接口返回 HTTP " + response.statusCode());
            }
            root = objectMapper.readTree(response.body());
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw BizException.badRequest("银企接口调用失败：" + e.getMessage());
        }
        JsonNode payload = root;
        if (root.has("data") && root.get("data").isObject()) {
            payload = root.get("data");
        }
        JsonNode transactions = payload.isArray() ? payload : payload.path("transactions");
        if (!transactions.isArray()) {
            throw BizException.badRequest("银企接口未返回 transactions 数组");
        }
        int imported = 0;
        int skipped = 0;
        for (JsonNode txn : transactions) {
            String externalId = text(txn, "externalId");
            if (externalId == null) {
                externalId = text(txn, "id");
            }
            if (externalId == null) {
                skipped++;
                continue;
            }
            Long existing = statementMapper.selectCount(Wrappers.<FinBankStatement>lambdaQuery()
                    .eq(FinBankStatement::getBankAccountId, channel.getBankAccountId())
                    .eq(FinBankStatement::getExternalId, externalId));
            if (existing != null && existing > 0) {
                skipped++;
                continue;
            }
            LocalDate date = parseDate(text(txn, "transactionDate"));
            String direction = parseDirection(text(txn, "direction"));
            BigDecimal amount = txn.path("amount").isNumber()
                    ? txn.path("amount").decimalValue() : parseAmount(text(txn, "amount"));
            if (date == null || direction == null || amount == null || amount.signum() <= 0) {
                skipped++;
                continue;
            }
            FinBankStatement statement = new FinBankStatement();
            statement.setBankAccountId(channel.getBankAccountId());
            statement.setTransactionDate(date);
            statement.setDirection(direction);
            statement.setAmount(amount);
            statement.setCounterparty(text(txn, "counterparty"));
            statement.setSummary(text(txn, "summary"));
            statement.setExternalId(externalId);
            statement.setStatus(BankReconService.UNMATCHED);
            statementMapper.insert(statement);
            imported++;
        }
        channel.setLastSyncAt(LocalDateTime.now());
        channelMapper.updateById(channel);
        return new BankSyncResult(imported, skipped, "同步完成");
    }

    private void validate(BankChannelRequest request) {
        bankAccountService.require(request.bankAccountId());
        String url = request.apiUrl().trim();
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw BizException.badRequest("接口地址必须以 http:// 或 https:// 开头");
        }
    }

    private void apply(FinBankChannel channel, BankChannelRequest request) {
        channel.setName(request.name());
        channel.setBankAccountId(request.bankAccountId());
        channel.setProvider(StringUtils.hasText(request.provider()) ? request.provider() : "GENERIC");
        channel.setApiUrl(request.apiUrl().trim());
        channel.setAppKey(request.appKey());
        if (StringUtils.hasText(request.appSecret())) {
            channel.setAppSecret(request.appSecret());
        }
        channel.setEnabled(request.enabled() == null ? 1 : request.enabled());
        channel.setRemark(request.remark());
    }

    private FinBankChannel require(Long id) {
        FinBankChannel channel = channelMapper.selectById(id);
        if (channel == null) {
            throw BizException.notFound("银企直连渠道不存在");
        }
        return channel;
    }

    private BankChannelView toView(FinBankChannel channel, Map<Long, String> names) {
        return new BankChannelView(channel.getId(), channel.getName(), channel.getBankAccountId(),
                names.get(channel.getBankAccountId()), channel.getProvider(), channel.getApiUrl(),
                channel.getAppKey(), StringUtils.hasText(channel.getAppSecret()), channel.getEnabled(),
                channel.getLastSyncAt(), channel.getRemark(), channel.getCreatedAt());
    }

    private String sign(String secret, String body) {
        if (!StringUtils.hasText(secret)) {
            return null;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC unavailable", e);
        }
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() || value.asText().isBlank() ? null : value.asText();
    }

    private LocalDate parseDate(String value) {
        if (value == null) {
            return null;
        }
        String text = value.length() > 10 ? value.substring(0, 10) : value;
        try {
            return LocalDate.parse(text.replace('/', '-'));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private String parseDirection(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim().toUpperCase(Locale.ROOT);
        if (BankReconService.IN.equals(text) || "收入".equals(value.trim())) {
            return BankReconService.IN;
        }
        if (BankReconService.OUT.equals(text) || "支出".equals(value.trim())) {
            return BankReconService.OUT;
        }
        return null;
    }

    private BigDecimal parseAmount(String value) {
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
