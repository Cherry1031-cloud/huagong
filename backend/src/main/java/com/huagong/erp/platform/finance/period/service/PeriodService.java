package com.huagong.erp.platform.finance.period.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.finance.period.dto.PeriodView;
import com.huagong.erp.platform.finance.period.entity.FinPeriod;
import com.huagong.erp.platform.finance.period.mapper.FinPeriodMapper;
import com.huagong.erp.platform.inventory.stock.entity.InvStockIn;
import com.huagong.erp.platform.inventory.stock.entity.InvStockOut;
import com.huagong.erp.platform.inventory.stock.mapper.InvStockInMapper;
import com.huagong.erp.platform.inventory.stock.mapper.InvStockOutMapper;
import com.huagong.erp.platform.inventory.stocktake.entity.InvStocktake;
import com.huagong.erp.platform.inventory.stocktake.mapper.InvStocktakeMapper;
import com.huagong.erp.platform.inventory.transfer.entity.InvTransfer;
import com.huagong.erp.platform.inventory.transfer.mapper.InvTransferMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PeriodService {

    public static final String OPEN = "OPEN";
    public static final String CLOSED = "CLOSED";

    private final FinPeriodMapper periodMapper;
    private final InvStockInMapper stockInMapper;
    private final InvStockOutMapper stockOutMapper;
    private final InvTransferMapper transferMapper;
    private final InvStocktakeMapper stocktakeMapper;
    private final SysUserMapper userMapper;

    public PageResult<PeriodView> page(PageParam query) {
        var wrapper = Wrappers.<FinPeriod>lambdaQuery().orderByDesc(FinPeriod::getPeriod);
        Page<FinPeriod> page = periodMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public PeriodView close(String period) {
        YearMonth month = parse(period);
        LocalDate start = month.atDay(1);
        LocalDate end = month.atEndOfMonth();
        long drafts = count(stockInMapper.selectCount(Wrappers.<InvStockIn>lambdaQuery()
                .eq(InvStockIn::getStatus, "DRAFT")
                .between(InvStockIn::getBizDate, start, end)))
                + count(stockOutMapper.selectCount(Wrappers.<InvStockOut>lambdaQuery()
                .eq(InvStockOut::getStatus, "DRAFT")
                .between(InvStockOut::getBizDate, start, end)))
                + count(transferMapper.selectCount(Wrappers.<InvTransfer>lambdaQuery()
                .eq(InvTransfer::getStatus, "DRAFT")
                .between(InvTransfer::getBizDate, start, end)))
                + count(stocktakeMapper.selectCount(Wrappers.<InvStocktake>lambdaQuery()
                .eq(InvStocktake::getStatus, "DRAFT")
                .between(InvStocktake::getBizDate, start, end)));
        if (drafts > 0) {
            throw BizException.conflict("该期间存在 " + drafts + " 张草稿单据，请处理后再月结");
        }
        FinPeriod record = find(period);
        if (record != null && CLOSED.equals(record.getStatus())) {
            throw BizException.conflict("该期间已月结");
        }
        if (record == null) {
            record = new FinPeriod();
            record.setPeriod(period);
            record.setStatus(CLOSED);
            record.setClosedAt(LocalDateTime.now());
            LoginUser user = CurrentUser.get();
            record.setClosedBy(user == null ? null : user.id());
            periodMapper.insert(record);
        } else {
            record.setStatus(CLOSED);
            record.setClosedAt(LocalDateTime.now());
            LoginUser user = CurrentUser.get();
            record.setClosedBy(user == null ? null : user.id());
            periodMapper.updateById(record);
        }
        return toView(record);
    }

    @Transactional
    public void reopen(String period) {
        parse(period);
        FinPeriod record = find(period);
        if (record == null || !CLOSED.equals(record.getStatus())) {
            throw BizException.conflict("该期间未月结");
        }
        record.setStatus(OPEN);
        record.setClosedAt(null);
        record.setClosedBy(null);
        periodMapper.updateById(record);
    }

    public void assertOpen(LocalDate date) {
        LocalDate target = date == null ? LocalDate.now() : date;
        String period = YearMonth.from(target).toString();
        FinPeriod record = find(period);
        if (record != null && CLOSED.equals(record.getStatus())) {
            throw BizException.conflict("期间 " + period + " 已月结，不能修改库存单据");
        }
    }

    private FinPeriod find(String period) {
        return periodMapper.selectOne(Wrappers.<FinPeriod>lambdaQuery()
                .eq(FinPeriod::getPeriod, period)
                .last("limit 1"));
    }

    private YearMonth parse(String period) {
        try {
            return YearMonth.parse(period);
        } catch (DateTimeParseException | NullPointerException e) {
            throw BizException.badRequest("期间格式应为 YYYY-MM");
        }
    }

    private long count(Long value) {
        return value == null ? 0 : value;
    }

    private List<PeriodView> toViews(List<FinPeriod> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = records.stream().map(FinPeriod::getClosedBy)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, SysUser> users = userIds.isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, user -> user));
        return records.stream().map(record -> {
            SysUser user = record.getClosedBy() == null ? null : users.get(record.getClosedBy());
            String name = user == null ? null
                    : (user.getRealName() == null ? user.getUsername() : user.getRealName());
            return new PeriodView(record.getId(), record.getPeriod(), record.getStatus(), record.getClosedAt(),
                    name, record.getRemark(), record.getUpdatedAt());
        }).toList();
    }

    private PeriodView toView(FinPeriod record) {
        String name = null;
        if (record.getClosedBy() != null) {
            SysUser user = userMapper.selectById(record.getClosedBy());
            if (user != null) {
                name = user.getRealName() == null ? user.getUsername() : user.getRealName();
            }
        }
        return new PeriodView(record.getId(), record.getPeriod(), record.getStatus(), record.getClosedAt(),
                name, record.getRemark(), record.getUpdatedAt());
    }
}
