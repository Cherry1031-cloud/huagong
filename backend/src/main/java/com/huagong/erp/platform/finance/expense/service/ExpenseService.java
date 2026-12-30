package com.huagong.erp.platform.finance.expense.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import com.huagong.erp.platform.approval.service.ApprovalService;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.DataScopeService;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.finance.expense.dto.ExpenseItemRequest;
import com.huagong.erp.platform.finance.expense.dto.ExpenseItemView;
import com.huagong.erp.platform.finance.expense.dto.ExpenseQuery;
import com.huagong.erp.platform.finance.expense.dto.ExpenseRequest;
import com.huagong.erp.platform.finance.expense.dto.ExpenseView;
import com.huagong.erp.platform.finance.expense.entity.FinExpense;
import com.huagong.erp.platform.finance.expense.entity.FinExpenseItem;
import com.huagong.erp.platform.finance.expense.mapper.FinExpenseItemMapper;
import com.huagong.erp.platform.finance.expense.mapper.FinExpenseMapper;
import com.huagong.erp.platform.finance.ledger.service.LedgerPostingService;
import com.huagong.erp.platform.number.service.NumberRuleService;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ExpenseService {

    private final CompanyService companyService;

    public static final String DRAFT = "DRAFT";
    public static final String SUBMITTED = "SUBMITTED";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    public static final String PAID = "PAID";

    private static final String BIZ_TYPE = "EXPENSE_REIMBURSEMENT";
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final FinExpenseMapper expenseMapper;
    private final EmployeeDirectory employeeDirectory;
    private final FinExpenseItemMapper itemMapper;
    private final NumberRuleService numberRuleService;
    private final DataScopeService dataScopeService;
    private final ApprovalService approvalService;
    private final com.huagong.erp.platform.finance.payable.service.PayableService payableService;
    private final LedgerPostingService ledgerPostingService;
    private final SysUserMapper userMapper;

    public PageResult<ExpenseView> page(ExpenseQuery query) {
        var wrapper = Wrappers.<FinExpense>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(FinExpense::getCode, keyword).or().like(FinExpense::getTitle, keyword));
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(FinExpense::getStatus, query.getStatus());
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(FinExpense::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(FinExpense::getEmployeeDeptId, query.getDeptId());
        }
        if (query.getApplicantId() != null) {
            wrapper.eq(FinExpense::getApplicantId, query.getApplicantId());
        }
        if (CompanyContext.get() != null) {
            wrapper.eq(FinExpense::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(FinExpense::getCompanyId, allowed);
            }
        }
        dataScopeService.apply(wrapper, FinExpense::getDeptId, FinExpense::getApplicantId);
        wrapper.orderByDesc(FinExpense::getCreatedAt).orderByDesc(FinExpense::getId);
        Page<FinExpense> page = expenseMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords(), false), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public ExpenseView view(Long id) {
        return toViews(List.of(requireVisible(id)), true).get(0);
    }

    @Transactional
    public Long create(ExpenseRequest request) {
        LoginUser applicant = CurrentUser.require();
        Built built = buildItems(request);
        FinExpense expense = new FinExpense();
        expense.setCompanyId(companyService.resolveForCreate(request.companyId()));
        expense.setCode(numberRuleService.next("EXPENSE"));
        expense.setApplicantId(applicant.id());
        expense.setDeptId(applicant.deptId());
        employeeDirectory.fill(expense, applicant.id());
        expense.setTitle(request.title());
        expense.setExpenseDate(request.expenseDate() == null ? LocalDate.now() : request.expenseDate());
        expense.setTotalAmount(built.total());
        expense.setStatus(DRAFT);
        expense.setPayee(request.payee());
        expense.setRemark(request.remark());
        expenseMapper.insert(expense);
        saveItems(expense.getId(), built.items());
        return expense.getId();
    }

    @Transactional
    public void update(Long id, ExpenseRequest request) {
        FinExpense expense = requireVisible(id);
        if (!DRAFT.equals(expense.getStatus()) && !REJECTED.equals(expense.getStatus())) {
            throw BizException.conflict("只有草稿或被驳回的报销单可以修改");
        }
        Built built = buildItems(request);
        expense.setTitle(request.title());
        expense.setExpenseDate(request.expenseDate() == null ? LocalDate.now() : request.expenseDate());
        expense.setTotalAmount(built.total());
        expense.setPayee(request.payee());
        expense.setRemark(request.remark());
        expenseMapper.updateById(expense);
        itemMapper.delete(Wrappers.<FinExpenseItem>lambdaQuery().eq(FinExpenseItem::getExpenseId, id));
        saveItems(id, built.items());
    }

    @Transactional
    public void delete(Long id) {
        FinExpense expense = requireVisible(id);
        if (!DRAFT.equals(expense.getStatus())) {
            throw BizException.conflict("只有草稿报销单可以删除");
        }
        expenseMapper.deleteById(id);
        itemMapper.delete(Wrappers.<FinExpenseItem>lambdaQuery().eq(FinExpenseItem::getExpenseId, id));
    }

    @Transactional
    public void submit(Long id) {
        FinExpense expense = requireVisible(id);
        if (!DRAFT.equals(expense.getStatus()) && !REJECTED.equals(expense.getStatus())) {
            throw BizException.conflict("当前状态不允许提交");
        }
        if (loadItems(id).isEmpty()) {
            throw BizException.conflict("报销单没有明细");
        }
        expense.setStatus(SUBMITTED);
        expense.setSubmittedAt(LocalDateTime.now());
        expense.setApprovedAt(null);
        expenseMapper.updateById(expense);

        Long approvalId = approvalService.start(BIZ_TYPE, expense.getId(), expense.getCode(),
                "费用报销审批：" + expense.getCode() + " " + expense.getTitle(),
                expense.getTotalAmount(), null);
        if (approvalId == null) {
            expense.setStatus(APPROVED);
            expense.setApprovedAt(LocalDateTime.now());
            expenseMapper.updateById(expense);
            payableService.addForExpense(expense);
        }
    }

    @Transactional
    public void withdraw(Long id) {
        FinExpense expense = requireVisible(id);
        if (!SUBMITTED.equals(expense.getStatus())) {
            throw BizException.conflict("只有审批中的报销单可以撤回");
        }
        approvalService.cancel(BIZ_TYPE, expense.getId());
        expense.setStatus(DRAFT);
        expenseMapper.updateById(expense);
    }

    @EventListener
    @Transactional
    public void onApprovalDecided(ApprovalDecidedEvent event) {
        if (!BIZ_TYPE.equals(event.bizType())) {
            return;
        }
        FinExpense expense = expenseMapper.selectById(event.bizId());
        if (expense == null || !SUBMITTED.equals(expense.getStatus())) {
            return;
        }
        if (event.approved()) {
            expense.setStatus(APPROVED);
            expense.setApprovedAt(LocalDateTime.now());
        } else {
            expense.setStatus(REJECTED);
            expense.setApprovedAt(null);
        }
        expenseMapper.updateById(expense);
        if (event.approved()) {
            payableService.addForExpense(expense);
        }
    }

    @Transactional
    public void pay(Long id) {
        FinExpense expense = requireVisibleForUpdate(id);
        if (!APPROVED.equals(expense.getStatus())) {
            throw BizException.conflict("只有审批通过的报销单可以付款");
        }
        expense.setStatus(PAID);
        expense.setPaidAt(LocalDateTime.now());
        if (expenseMapper.updateById(expense) == 0) {
            throw BizException.conflict("报销单已被其他操作修改，请刷新后重试");
        }
        // Single payment path: settle the payable and post debit AP / credit bank.
        payableService.payExpense(expense);
    }

    private Built buildItems(ExpenseRequest request) {
        List<FinExpenseItem> items = new ArrayList<>();
        BigDecimal total = ZERO;
        for (ExpenseItemRequest itemRequest : request.items()) {
            FinExpenseItem item = new FinExpenseItem();
            item.setExpenseDate(itemRequest.expenseDate());
            item.setCategory(itemRequest.category());
            item.setAmount(itemRequest.amount());
            item.setRemark(itemRequest.remark());
            items.add(item);
            total = total.add(itemRequest.amount());
        }
        return new Built(items, total);
    }

    private void saveItems(Long expenseId, List<FinExpenseItem> items) {
        for (FinExpenseItem item : items) {
            item.setExpenseId(expenseId);
            itemMapper.insert(item);
        }
    }

    private List<FinExpenseItem> loadItems(Long expenseId) {
        return itemMapper.selectList(Wrappers.<FinExpenseItem>lambdaQuery()
                .eq(FinExpenseItem::getExpenseId, expenseId)
                .orderByAsc(FinExpenseItem::getId));
    }

    private FinExpense requireVisible(Long id) {
        var wrapper = Wrappers.<FinExpense>lambdaQuery().eq(FinExpense::getId, id);
        dataScopeService.apply(wrapper, FinExpense::getDeptId, FinExpense::getApplicantId);
        FinExpense expense = expenseMapper.selectOne(wrapper);
        if (expense == null) {
            throw BizException.notFound("报销单不存在或无权访问");
        }
        companyService.assertAccess(expense.getCompanyId());
        return expense;
    }

    private FinExpense requireVisibleForUpdate(Long id) {
        FinExpense expense = expenseMapper.selectOne(Wrappers.<FinExpense>lambdaQuery()
                .eq(FinExpense::getId, id).last("FOR UPDATE"));
        if (expense == null) {
            throw BizException.notFound("报销单不存在");
        }
        companyService.assertAccess(expense.getCompanyId());
        dataScopeService.assertCanAccess(expense.getDeptId(), expense.getApplicantId());
        return expense;
    }

    private List<ExpenseView> toViews(List<FinExpense> expenses, boolean includeItems) {
        if (expenses.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = expenses.stream().map(FinExpense::getApplicantId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> names = userIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId,
                                user -> StringUtils.hasText(user.getRealName())
                                        ? user.getRealName() : user.getUsername()));
        return expenses.stream().map(expense -> new ExpenseView(expense.getId(), expense.getCode(),
                expense.getApplicantId(),
                expense.getEmployeeName() != null ? expense.getEmployeeName() : names.get(expense.getApplicantId()),
                expense.getEmployeeNo(), expense.getDeptId(),
                expense.getTitle(), expense.getExpenseDate(), expense.getTotalAmount(), expense.getStatus(),
                expense.getPayee(), expense.getRemark(), expense.getSubmittedAt(), expense.getApprovedAt(),
                expense.getPaidAt(), expense.getCreatedAt(),
                includeItems ? loadItems(expense.getId()).stream().map(this::toItemView).toList()
                        : List.of())).toList();
    }

    private ExpenseItemView toItemView(FinExpenseItem item) {
        return new ExpenseItemView(item.getId(), item.getExpenseDate(), item.getCategory(),
                item.getAmount(), item.getRemark());
    }

    private record Built(List<FinExpenseItem> items, BigDecimal total) {
    }
}
