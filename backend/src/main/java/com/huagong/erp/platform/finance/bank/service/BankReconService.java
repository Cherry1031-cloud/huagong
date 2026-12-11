package com.huagong.erp.platform.finance.bank.service;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.finance.bank.dto.BankMatchCandidate;
import com.huagong.erp.platform.dataimport.dto.ImportError;
import com.huagong.erp.platform.dataimport.dto.ImportResult;
import com.huagong.erp.platform.finance.bank.dto.BankStatementImportRow;
import com.huagong.erp.platform.finance.bank.dto.BankStatementQuery;
import com.huagong.erp.platform.finance.bank.dto.BankStatementRequest;
import com.huagong.erp.platform.finance.bank.dto.BankStatementView;
import com.huagong.erp.platform.finance.bank.dto.BankSummaryView;
import com.huagong.erp.platform.finance.bank.entity.FinBankAccount;
import com.huagong.erp.platform.finance.bank.entity.FinBankStatement;
import com.huagong.erp.platform.finance.bank.mapper.FinBankStatementMapper;
import com.huagong.erp.platform.finance.ledger.entity.FinVoucher;
import com.huagong.erp.platform.finance.ledger.entity.FinVoucherEntry;
import com.huagong.erp.platform.finance.ledger.mapper.FinVoucherEntryMapper;
import com.huagong.erp.platform.finance.ledger.mapper.FinVoucherMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BankReconService {

    public static final String UNMATCHED = "UNMATCHED";
    public static final String MATCHED = "MATCHED";
    public static final String IN = "IN";
    public static final String OUT = "OUT";
    public static final String MATCH_VOUCHER = "VOUCHER";

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final FinBankStatementMapper statementMapper;
    private final FinVoucherMapper voucherMapper;
    private final FinVoucherEntryMapper entryMapper;
    private final BankAccountService bankAccountService;

    public PageResult<BankStatementView> page(BankStatementQuery query) {
        var wrapper = Wrappers.<FinBankStatement>lambdaQuery();
        if (query.getBankAccountId() != null) {
            wrapper.eq(FinBankStatement::getBankAccountId, query.getBankAccountId());
        }
        if (query.getStatus() != null && !query.getStatus().isBlank()) {
            wrapper.eq(FinBankStatement::getStatus, query.getStatus());
        }
        if (query.getFrom() != null) {
            wrapper.ge(FinBankStatement::getTransactionDate, query.getFrom());
        }
        if (query.getTo() != null) {
            wrapper.le(FinBankStatement::getTransactionDate, query.getTo());
        }
        wrapper.orderByDesc(FinBankStatement::getTransactionDate).orderByDesc(FinBankStatement::getId);
        Page<FinBankStatement> page = statementMapper.selectPage(query.toPage(), wrapper);
        Set<Long> accountIds = page.getRecords().stream().map(FinBankStatement::getBankAccountId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> names = accountIds.isEmpty() ? Map.of()
                : bankAccountService.pageNames(accountIds);
        return new PageResult<>(page.getRecords().stream().map(item -> toView(item, names)).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public Long create(BankStatementRequest request) {
        validate(request);
        FinBankStatement statement = new FinBankStatement();
        apply(statement, request);
        statement.setStatus(UNMATCHED);
        statementMapper.insert(statement);
        return statement.getId();
    }

    @Transactional
    public void update(Long id, BankStatementRequest request) {
        FinBankStatement statement = require(id);
        if (MATCHED.equals(statement.getStatus())) {
            throw BizException.conflict("已匹配流水不能修改，请先取消匹配");
        }
        validate(request);
        apply(statement, request);
        statementMapper.updateById(statement);
    }

    @Transactional
    public void delete(Long id) {
        FinBankStatement statement = require(id);
        if (MATCHED.equals(statement.getStatus())) {
            throw BizException.conflict("已匹配流水不能删除，请先取消匹配");
        }
        statementMapper.deleteById(id);
    }

    public List<BankMatchCandidate> candidates(Long id) {
        FinBankStatement statement = require(id);
        return candidates(statement, bankAccountService.require(statement.getBankAccountId()));
    }

    @Transactional
    public void match(Long id, Long voucherId) {
        FinBankStatement statement = require(id);
        if (MATCHED.equals(statement.getStatus())) {
            throw BizException.conflict("流水已匹配");
        }
        List<BankMatchCandidate> candidates = candidates(statement,
                bankAccountService.require(statement.getBankAccountId()));
        BankMatchCandidate candidate = candidates.stream()
                .filter(item -> item.id().equals(voucherId))
                .findFirst()
                .orElseThrow(() -> BizException.badRequest("所选凭证不是有效匹配项"));
        statement.setStatus(MATCHED);
        statement.setMatchedType(MATCH_VOUCHER);
        statement.setMatchedId(candidate.id());
        statement.setMatchedNo(candidate.code());
        statement.setMatchedAt(LocalDateTime.now());
        statementMapper.updateById(statement);
    }

    @Transactional
    public void unmatch(Long id) {
        FinBankStatement statement = require(id);
        if (!MATCHED.equals(statement.getStatus())) {
            throw BizException.conflict("流水未匹配");
        }
        statement.setStatus(UNMATCHED);
        statement.setMatchedType(null);
        statement.setMatchedId(null);
        statement.setMatchedNo(null);
        statement.setMatchedAt(null);
        statementMapper.updateById(statement);
    }

    @Transactional
    public ImportResult importStatements(Long bankAccountId, MultipartFile file) {
        bankAccountService.require(bankAccountId);
        List<BankStatementImportRow> rows;
        try (InputStream input = file.getInputStream()) {
            rows = EasyExcel.read(input).head(BankStatementImportRow.class).sheet().doReadSync();
        } catch (IOException e) {
            throw BizException.badRequest("读取银行流水文件失败");
        }
        List<ImportError> errors = new ArrayList<>();
        List<FinBankStatement> valid = new ArrayList<>();
        int total = 0;
        int rowNo = 1;
        for (BankStatementImportRow row : rows) {
            rowNo++;
            if (isBlankRow(row)) {
                continue;
            }
            total++;
            LocalDate date = parseImportDate(row.getTransactionDate());
            if (date == null) {
                errors.add(new ImportError(rowNo, "交易日期格式应为 yyyy-MM-dd"));
            }
            String direction = parseDirection(row.getDirection());
            if (direction == null) {
                errors.add(new ImportError(rowNo, "收支方向应为 收入/支出 或 IN/OUT"));
            }
            BigDecimal amount = row.getAmount();
            if (amount == null || amount.signum() <= 0) {
                errors.add(new ImportError(rowNo, "金额必须大于 0"));
            }
            if (date == null || direction == null || amount == null || amount.signum() <= 0) {
                continue;
            }
            FinBankStatement statement = new FinBankStatement();
            statement.setBankAccountId(bankAccountId);
            statement.setTransactionDate(date);
            statement.setDirection(direction);
            statement.setAmount(amount);
            statement.setCounterparty(row.getCounterparty());
            statement.setSummary(row.getSummary());
            statement.setStatus(UNMATCHED);
            valid.add(statement);
        }
        if (!errors.isEmpty()) {
            return new ImportResult(total, 0, errors);
        }
        int imported = 0;
        int skipped = 0;
        for (FinBankStatement statement : valid) {
            Long duplicates = statementMapper.selectCount(Wrappers.<FinBankStatement>lambdaQuery()
                    .eq(FinBankStatement::getBankAccountId, bankAccountId)
                    .eq(FinBankStatement::getTransactionDate, statement.getTransactionDate())
                    .eq(FinBankStatement::getDirection, statement.getDirection())
                    .eq(FinBankStatement::getAmount, statement.getAmount())
                    .eq(StringUtils.hasText(statement.getCounterparty()),
                            FinBankStatement::getCounterparty, statement.getCounterparty())
                    .eq(StringUtils.hasText(statement.getSummary()),
                            FinBankStatement::getSummary, statement.getSummary()));
            if (duplicates != null && duplicates > 0) {
                skipped++;
                continue;
            }
            statementMapper.insert(statement);
            imported++;
        }
        return new ImportResult(total, imported, List.of(), skipped);
    }

    private boolean isBlankRow(BankStatementImportRow row) {
        return !StringUtils.hasText(row.getTransactionDate())
                && !StringUtils.hasText(row.getDirection())
                && row.getAmount() == null;
    }

    private LocalDate parseImportDate(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String text = value.trim();
        if (text.length() > 10) {
            text = text.substring(0, 10);
        }
        try {
            return LocalDate.parse(text.replace('/', '-'));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private String parseDirection(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String text = value.trim().toUpperCase();
        if (IN.equals(text) || "收入".equals(value.trim())) {
            return IN;
        }
        if (OUT.equals(text) || "支出".equals(value.trim())) {
            return OUT;
        }
        return null;
    }

    @Transactional
    public int autoMatch(Long bankAccountId) {
        FinBankAccount account = bankAccountService.require(bankAccountId);
        List<FinBankStatement> unmatched = statementMapper.selectList(Wrappers.<FinBankStatement>lambdaQuery()
                .eq(FinBankStatement::getBankAccountId, bankAccountId)
                .eq(FinBankStatement::getStatus, UNMATCHED));
        int matched = 0;
        for (FinBankStatement statement : unmatched) {
            List<BankMatchCandidate> candidates = candidates(statement, account);
            if (candidates.size() == 1) {
                BankMatchCandidate candidate = candidates.get(0);
                statement.setStatus(MATCHED);
                statement.setMatchedType(MATCH_VOUCHER);
                statement.setMatchedId(candidate.id());
                statement.setMatchedNo(candidate.code());
                statement.setMatchedAt(LocalDateTime.now());
                statementMapper.updateById(statement);
                matched++;
            }
        }
        return matched;
    }

    public BankSummaryView summary(Long bankAccountId, LocalDate to) {
        FinBankAccount account = bankAccountService.require(bankAccountId);
        LocalDate end = to == null ? LocalDate.now() : to;

        BigDecimal bookBalance = nz(account.getOpeningBalance());
        List<FinVoucher> vouchers = voucherMapper.selectList(Wrappers.<FinVoucher>lambdaQuery()
                .eq(FinVoucher::getStatus, "POSTED")
                .eq(account.getCompanyId() != null, FinVoucher::getCompanyId, account.getCompanyId())
                .le(FinVoucher::getVoucherDate, end));
        if (!vouchers.isEmpty()) {
            List<Long> ids = vouchers.stream().map(FinVoucher::getId).toList();
            bookBalance = entryMapper.selectList(Wrappers.<FinVoucherEntry>lambdaQuery()
                            .in(FinVoucherEntry::getVoucherId, ids)
                            .eq(FinVoucherEntry::getAccountCode, account.getGlAccountCode()))
                    .stream()
                    .map(entry -> nz(entry.getDebit()).subtract(nz(entry.getCredit())))
                    .reduce(ZERO, BigDecimal::add);
        }
        List<FinBankStatement> statements = statementMapper.selectList(Wrappers.<FinBankStatement>lambdaQuery()
                .eq(FinBankStatement::getBankAccountId, bankAccountId)
                .le(FinBankStatement::getTransactionDate, end));
        BigDecimal statementBalance = nz(account.getOpeningBalance());
        long unmatched = 0;
        for (FinBankStatement statement : statements) {
            if (IN.equals(statement.getDirection())) {
                statementBalance = statementBalance.add(nz(statement.getAmount()));
            } else {
                statementBalance = statementBalance.subtract(nz(statement.getAmount()));
            }
            if (UNMATCHED.equals(statement.getStatus())) {
                unmatched++;
            }
        }
        return new BankSummaryView(account.getId(), account.getAccountNo(),
                bookBalance.setScale(2, RoundingMode.HALF_UP),
                statementBalance.setScale(2, RoundingMode.HALF_UP),
                bookBalance.subtract(statementBalance).setScale(2, RoundingMode.HALF_UP), unmatched);
    }

    private List<BankMatchCandidate> candidates(FinBankStatement statement, FinBankAccount account) {
        BigDecimal amount = nz(statement.getAmount());
        var entryWrapper = Wrappers.<FinVoucherEntry>lambdaQuery()
                .eq(FinVoucherEntry::getAccountCode, account.getGlAccountCode());
        if (IN.equals(statement.getDirection())) {
            entryWrapper.eq(FinVoucherEntry::getDebit, amount);
        } else {
            entryWrapper.eq(FinVoucherEntry::getCredit, amount);
        }
        List<FinVoucherEntry> entries = entryMapper.selectList(entryWrapper);
        if (entries.isEmpty()) {
            return List.of();
        }
        Set<Long> voucherIds = entries.stream().map(FinVoucherEntry::getVoucherId).collect(Collectors.toSet());
        List<FinVoucher> vouchers = voucherMapper.selectList(Wrappers.<FinVoucher>lambdaQuery()
                .in(FinVoucher::getId, voucherIds)
                .eq(FinVoucher::getStatus, "POSTED")
                .eq(account.getCompanyId() != null, FinVoucher::getCompanyId, account.getCompanyId())
                .orderByDesc(FinVoucher::getVoucherDate));
        if (vouchers.isEmpty()) {
            return List.of();
        }
        Set<Long> matchedIds = statementMapper.selectList(Wrappers.<FinBankStatement>lambdaQuery()
                        .eq(FinBankStatement::getStatus, MATCHED)
                        .eq(FinBankStatement::getMatchedType, MATCH_VOUCHER)
                        .in(FinBankStatement::getMatchedId, voucherIds))
                .stream().map(FinBankStatement::getMatchedId).collect(Collectors.toSet());
        List<BankMatchCandidate> result = new ArrayList<>();
        for (FinVoucher voucher : vouchers) {
            if (matchedIds.contains(voucher.getId())) {
                continue;
            }
            result.add(new BankMatchCandidate(voucher.getId(), voucher.getCode(), voucher.getVoucherDate(),
                    voucher.getSourceNo(), voucher.getTotalDebit(), voucher.getTotalCredit(), voucher.getRemark()));
        }
        return result;
    }

    private void validate(BankStatementRequest request) {
        bankAccountService.require(request.bankAccountId());
        if (!IN.equals(request.direction()) && !OUT.equals(request.direction())) {
            throw BizException.badRequest("收支方向不合法");
        }
    }

    private void apply(FinBankStatement statement, BankStatementRequest request) {
        statement.setBankAccountId(request.bankAccountId());
        statement.setTransactionDate(request.transactionDate());
        statement.setDirection(request.direction());
        statement.setAmount(request.amount());
        statement.setCounterparty(request.counterparty());
        statement.setSummary(request.summary());
        statement.setRemark(request.remark());
    }

    private FinBankStatement require(Long id) {
        FinBankStatement statement = statementMapper.selectById(id);
        if (statement == null) {
            throw BizException.notFound("银行流水不存在");
        }
        return statement;
    }

    private BankStatementView toView(FinBankStatement statement, Map<Long, String> accountNames) {
        return new BankStatementView(statement.getId(), statement.getBankAccountId(),
                accountNames.get(statement.getBankAccountId()), statement.getTransactionDate(),
                statement.getDirection(), statement.getAmount(), statement.getCounterparty(),
                statement.getSummary(), statement.getExternalId(), statement.getStatus(),
                statement.getMatchedType(),
                statement.getMatchedId(), statement.getMatchedNo(), statement.getMatchedAt(),
                statement.getRemark(), statement.getCreatedAt());
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }
}
