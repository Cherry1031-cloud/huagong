package com.huagong.erp.platform.approval.service;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.approval.entity.SysApprovalInstance;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.finance.expense.service.ExpenseService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceApplyService;
import com.huagong.erp.platform.performance.leave.service.LeaveService;
import com.huagong.erp.platform.purchase.order.service.OrderService;
import com.huagong.erp.platform.sales.sreturn.service.SalesReturnService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Approval-center withdraw orchestration. Delegates to each business module's own
 * withdraw/cancel logic (or the exact inverse of its reject transition) so business
 * documents never stay stuck in PENDING/SUBMITTED after the approval is withdrawn.
 */
@Service
@RequiredArgsConstructor
public class ApprovalWithdrawService {

    private final ApprovalService approvalService;
    private final ExpenseService expenseService;
    private final OrderService orderService;
    private final SalesReturnService salesReturnService;
    private final LeaveService leaveService;
    private final AttendanceApplyService attendanceApplyService;
    private final JdbcTemplate jdbc;

    @Transactional
    public void withdraw(Long instanceId) {
        SysApprovalInstance instance = approvalService.lockForWithdraw(instanceId);
        if (!ApprovalService.WITHDRAWABLE_BIZ_TYPES.contains(instance.getBizType())) {
            throw BizException.badRequest("该业务类型请前往原单据页面撤回");
        }
        LoginUser user = CurrentUser.require();
        Long bizId = instance.getBizId();
        long tenantId = TenantContext.getOrDefault();
        switch (instance.getBizType()) {
            case "EXPENSE_REIMBURSEMENT" -> expenseService.withdraw(bizId);
            case "PURCHASE_ORDER" -> orderService.withdraw(bizId);
            case "SALES_RETURN" -> salesReturnService.withdraw(bizId);
            case "LEAVE_REQUEST" -> leaveService.cancel(user.id(), bizId);
            case "ATTENDANCE_APPLY" -> attendanceApplyService.cancel(user.id(), bizId);
            case "PERFORMANCE" -> {
                updateRequired("""
                        UPDATE hr_performance_summary SET status = 'CALCULATED', updated_at = NOW(3)
                         WHERE tenant_id = ? AND id = ? AND status = 'PENDING_APPROVAL' AND deleted_at IS NULL
                        """, tenantId, bizId);
                approvalService.cancel("PERFORMANCE", bizId);
            }
            case "QUOTATION" -> {
                updateRequired("""
                        UPDATE sal_quotation SET status = 'DRAFT', updated_at = NOW(3)
                         WHERE tenant_id = ? AND id = ? AND status = 'PENDING_APPROVAL' AND deleted_at IS NULL
                        """, tenantId, bizId);
                approvalService.cancel("QUOTATION", bizId);
            }
            case "PURCHASE_RETURN" -> {
                updateRequired("""
                        UPDATE pur_return SET status = 'DRAFT', updated_at = NOW(3)
                         WHERE tenant_id = ? AND id = ? AND status = 'PENDING_APPROVAL' AND deleted_at IS NULL
                        """, tenantId, bizId);
                approvalService.cancel("PURCHASE_RETURN", bizId);
            }
            case "STOCKTAKE" -> {
                updateRequired("""
                        UPDATE inv_stocktake SET status = 'DRAFT', updated_at = NOW(3)
                         WHERE tenant_id = ? AND id = ? AND status = 'PENDING_APPROVAL' AND deleted_at IS NULL
                        """, tenantId, bizId);
                approvalService.cancel("STOCKTAKE", bizId);
            }
            case "CONTRACT" -> {
                updateRequired("""
                        UPDATE sal_contract SET status = 'DRAFT', updated_at = NOW(3)
                         WHERE tenant_id = ? AND id = ? AND status = 'PENDING' AND deleted_at IS NULL
                        """, tenantId, bizId);
                approvalService.cancel("CONTRACT", bizId);
            }
            case "CONTRACT_DISCOUNT" -> {
                updateRequired("""
                        UPDATE sal_contract SET status = 'PENDING', updated_at = NOW(3)
                         WHERE tenant_id = ? AND id = ? AND status = 'PENDING_APPROVAL' AND deleted_at IS NULL
                        """, tenantId, bizId);
                approvalService.cancel("CONTRACT_DISCOUNT", bizId);
            }
            case "PAYABLE_PAYMENT" -> approvalService.cancel("PAYABLE_PAYMENT", bizId);
            case "RECEIVABLE_RECEIVE" -> approvalService.cancel("RECEIVABLE_RECEIVE", bizId);
            default -> throw BizException.badRequest("该业务类型请前往原单据页面撤回");
        }
    }

    private void updateRequired(String sql, Object... args) {
        int updated = jdbc.update(sql, args);
        if (updated != 1) {
            throw BizException.conflict("当前业务单据状态不允许撤回，请刷新后重试");
        }
    }
}
