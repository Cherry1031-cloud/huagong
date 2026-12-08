package com.huagong.erp.platform.notification.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.approval.entity.SysApprovalInstance;
import com.huagong.erp.platform.approval.entity.SysApprovalTask;
import com.huagong.erp.platform.approval.mapper.SysApprovalTaskMapper;
import com.huagong.erp.platform.approval.mapper.SysApprovalInstanceMapper;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.crm.followup.entity.CrmFollowUp;
import com.huagong.erp.platform.crm.followup.mapper.CrmFollowUpMapper;
import com.huagong.erp.platform.inventory.batch.entity.InvStockBatch;
import com.huagong.erp.platform.inventory.batch.mapper.InvStockBatchMapper;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.inventory.stock.entity.InvInventory;
import com.huagong.erp.platform.inventory.stock.mapper.InvInventoryMapper;
import com.huagong.erp.platform.inventory.warehouse.entity.InvWarehouse;
import com.huagong.erp.platform.inventory.warehouse.mapper.InvWarehouseMapper;
import com.huagong.erp.platform.notification.dto.NotificationQuery;
import com.huagong.erp.platform.notification.dto.NotificationView;
import com.huagong.erp.platform.notification.entity.SysNotification;
import com.huagong.erp.platform.notification.mapper.SysNotificationMapper;
import com.huagong.erp.platform.purchase.order.entity.PurOrder;
import com.huagong.erp.platform.purchase.order.mapper.PurOrderMapper;
import com.huagong.erp.platform.purchase.supplier.entity.PurSupplier;
import com.huagong.erp.platform.purchase.supplier.mapper.PurSupplierMapper;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.payment.entity.SalPaymentPlan;
import com.huagong.erp.platform.sales.payment.mapper.SalPaymentPlanMapper;
import com.huagong.erp.platform.sales.payment.service.PaymentPlanService;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.tenant.entity.SysTenantBill;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class NotificationService {

    public static final String TYPE_RECEIVABLE_OVERDUE = "RECEIVABLE_OVERDUE";
    public static final String TYPE_BATCH_EXPIRING = "BATCH_EXPIRING";
    public static final String TYPE_LOW_STOCK = "LOW_STOCK";
    public static final String TYPE_PURCHASE_PENDING = "PURCHASE_PENDING_RECEIPT";
    public static final String TYPE_APPROVAL_PENDING = "APPROVAL_PENDING";
    public static final String TYPE_TENANT_BILL_DUE = "TENANT_BILL_DUE";
    public static final String TYPE_FOLLOW_UP_REMINDER = "FOLLOW_UP_REMINDER";
    public static final String TYPE_CONTRACT_EXPIRING = "CONTRACT_EXPIRING";

    private final SysNotificationMapper notificationMapper;
    private final SalPaymentPlanMapper planMapper;
    private final SalContractMapper contractMapper;
    private final CrmCustomerMapper customerMapper;
    private final InvStockBatchMapper batchMapper;
    private final InvProductMapper productMapper;
    private final InvWarehouseMapper warehouseMapper;
    private final InvInventoryMapper inventoryMapper;
    private final PurOrderMapper purchaseOrderMapper;
    private final PurSupplierMapper supplierMapper;
    private final SysApprovalInstanceMapper approvalInstanceMapper;
    private final SysApprovalTaskMapper approvalTaskMapper;
    private final CrmFollowUpMapper followUpMapper;
    private final JdbcTemplate jdbc;

    @Transactional
    public PageResult<NotificationView> page(NotificationQuery query) {
        refresh();
        var wrapper = Wrappers.<SysNotification>lambdaQuery();
        visibleToCurrentUser(wrapper);
        if (StringUtils.hasText(query.getType())) {
            wrapper.eq(SysNotification::getType, query.getType());
        }
        if (query.getReadFlag() != null) {
            wrapper.eq(SysNotification::getReadFlag, query.getReadFlag());
        }
        wrapper.orderByDesc(SysNotification::getCreatedAt).orderByDesc(SysNotification::getId);

        Page<SysNotification> page = notificationMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords().stream().map(this::toView).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public long unreadCount() {
        refresh();
        var wrapper = Wrappers.<SysNotification>lambdaQuery()
                .eq(SysNotification::getReadFlag, 0);
        visibleToCurrentUser(wrapper);
        Long count = notificationMapper.selectCount(wrapper);
        return count == null ? 0 : count;
    }

    @Transactional
    public void markRead(Long id) {
        SysNotification notification = notificationMapper.selectById(id);
        if (notification == null) {
            throw BizException.notFound("通知不存在");
        }
        LoginUser current = CurrentUser.require();
        if (notification.getUserId() != null && !notification.getUserId().equals(current.id())) {
            throw BizException.notFound("通知不存在");
        }
        if (!Integer.valueOf(1).equals(notification.getReadFlag())) {
            notification.setReadFlag(1);
            notificationMapper.updateById(notification);
        }
    }

    @Transactional
    public void markAllRead() {
        LoginUser current = CurrentUser.require();
        notificationMapper.update(null, Wrappers.<SysNotification>lambdaUpdate()
                .eq(SysNotification::getReadFlag, 0)
                .and(w -> w.isNull(SysNotification::getUserId)
                        .or().eq(SysNotification::getUserId, current.id()))
                .set(SysNotification::getReadFlag, 1));
    }

    /**
     * 扫描业务数据生成通知；同一类型 + 业务 id 只保留一条，未读时更新内容。
     */
    public void refresh() {
        LocalDate today = LocalDate.now();
        refreshReceivableOverdue(today);
        refreshBatchExpiring(today);
        refreshLowStock();
        refreshPurchasePending(today);
        refreshFollowUpReminders(today);
        refreshContractExpiring(today);
        refreshApprovalPending();
    }

    private void refreshReceivableOverdue(LocalDate today) {
        List<SalPaymentPlan> plans = planMapper.selectList(Wrappers.<SalPaymentPlan>lambdaQuery()
                .ne(SalPaymentPlan::getStatus, PaymentPlanService.PAID)
                .isNotNull(SalPaymentPlan::getPlanDate)
                .lt(SalPaymentPlan::getPlanDate, today)
                .last("limit 200"));
        if (plans.isEmpty()) {
            return;
        }
        Set<Long> contractIds = plans.stream().map(SalPaymentPlan::getContractId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, SalContract> contracts = contractIds.isEmpty()
                ? Map.of()
                : contractMapper.selectBatchIds(contractIds).stream()
                        .collect(Collectors.toMap(SalContract::getId, contract -> contract));
        Set<Long> customerIds = java.util.stream.Stream.concat(
                        contracts.values().stream().map(SalContract::getCustomerId),
                        plans.stream().map(SalPaymentPlan::getCustomerId))
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, CrmCustomer> customers = customerIds.isEmpty()
                ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream()
                        .collect(Collectors.toMap(CrmCustomer::getId, customer -> customer));
        for (SalPaymentPlan plan : plans) {
            BigDecimal amount = plan.getAmount() == null ? BigDecimal.ZERO : plan.getAmount();
            BigDecimal received = plan.getReceivedAmount() == null ? BigDecimal.ZERO : plan.getReceivedAmount();
            BigDecimal remaining = amount.subtract(received);
            if (remaining.signum() <= 0) {
                continue;
            }
            SalContract contract = plan.getContractId() == null ? null : contracts.get(plan.getContractId());
            Long customerId = contract == null ? plan.getCustomerId() : contract.getCustomerId();
            CrmCustomer customer = customerId == null ? null : customers.get(customerId);
            long days = ChronoUnit.DAYS.between(plan.getPlanDate(), today);
            String reference = contract != null ? contract.getCode()
                    : (plan.getSourceNo() == null ? "期初应收" : plan.getSourceNo());
            String title = "应收逾期：" + reference + " 第 " + plan.getSeq() + " 期";
            String content = "客户 " + (customer == null ? "-" : customer.getName())
                    + " 应于 " + plan.getPlanDate() + " 收款 " + money(remaining)
                    + " 元，已逾期 " + days + " 天";
            upsert(TYPE_RECEIVABLE_OVERDUE, plan.getId(), "RECEIVABLE", title, content,
                    days > 30 ? "ERROR" : "WARNING",
                    contract == null ? null : contract.getOwnerId());
        }
    }

    private void refreshBatchExpiring(LocalDate today) {
        List<InvStockBatch> batches = batchMapper.selectList(Wrappers.<InvStockBatch>query()
                .gt("quantity", BigDecimal.ZERO)
                .isNotNull("expiry_date")
                .le("expiry_date", today.plusDays(30))
                .last("limit 200"));
        if (batches.isEmpty()) {
            return;
        }
        Set<Long> productIds = batches.stream().map(InvStockBatch::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, InvProduct> products = productIds.isEmpty()
                ? Map.of()
                : productMapper.selectBatchIds(productIds).stream()
                        .collect(Collectors.toMap(InvProduct::getId, product -> product));
        Set<Long> warehouseIds = batches.stream().map(InvStockBatch::getWarehouseId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, InvWarehouse> warehouses = warehouseIds.isEmpty()
                ? Map.of()
                : warehouseMapper.selectBatchIds(warehouseIds).stream()
                        .collect(Collectors.toMap(InvWarehouse::getId, warehouse -> warehouse));
        for (InvStockBatch batch : batches) {
            InvProduct product = products.get(batch.getProductId());
            InvWarehouse warehouse = warehouses.get(batch.getWarehouseId());
            boolean expired = batch.getExpiryDate().isBefore(today);
            long days = Math.abs(ChronoUnit.DAYS.between(today, batch.getExpiryDate()));
            String title = (expired ? "批次过期：" : "批次临期：")
                    + (product == null ? "-" : product.getName()) + " / " + batch.getBatchNo();
            String content = "仓库 " + (warehouse == null ? "-" : warehouse.getName())
                    + "，到期日 " + batch.getExpiryDate()
                    + (expired ? "，已过期 " + days + " 天" : "，" + days + " 天后到期")
                    + "，剩余 " + quantity(batch.getQuantity());
            upsert(TYPE_BATCH_EXPIRING, batch.getId(), "BATCH", title, content,
                    expired ? "ERROR" : "WARNING");
        }
    }

    private void refreshLowStock() {
        List<InvInventory> inventories = inventoryMapper.selectList(Wrappers.<InvInventory>lambdaQuery());
        if (inventories.isEmpty()) {
            return;
        }
        Set<Long> productIds = inventories.stream().map(InvInventory::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, InvProduct> products = productMapper.selectBatchIds(productIds).stream()
                .collect(Collectors.toMap(InvProduct::getId, product -> product));
        Map<Long, BigDecimal> quantityByProduct = inventories.stream()
                .filter(inventory -> inventory.getProductId() != null)
                .collect(Collectors.toMap(InvInventory::getProductId,
                        inventory -> inventory.getQuantity() == null ? BigDecimal.ZERO : inventory.getQuantity(),
                        BigDecimal::add));

        record LowStock(InvProduct product, BigDecimal quantity, BigDecimal shortage) {
        }
        List<LowStock> items = quantityByProduct.entrySet().stream()
                .map(entry -> {
                    InvProduct product = products.get(entry.getKey());
                    if (product == null || product.getSafetyStock() == null
                            || product.getSafetyStock().signum() <= 0
                            || entry.getValue().compareTo(product.getSafetyStock()) >= 0) {
                        return null;
                    }
                    return new LowStock(product, entry.getValue(),
                            product.getSafetyStock().subtract(entry.getValue()));
                })
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(LowStock::shortage).reversed())
                .limit(50)
                .toList();
        for (LowStock item : items) {
            String title = "库存预警：" + item.product().getName();
            String content = "当前库存 " + quantity(item.quantity())
                    + "，安全库存 " + quantity(item.product().getSafetyStock())
                    + "，缺口 " + quantity(item.shortage());
            upsert(TYPE_LOW_STOCK, item.product().getId(), "PRODUCT", title, content,
                    item.quantity().signum() == 0 ? "ERROR" : "WARNING");
        }
    }

    private void refreshPurchasePending(LocalDate today) {
        List<PurOrder> orders = purchaseOrderMapper.selectList(Wrappers.<PurOrder>lambdaQuery()
                .eq(PurOrder::getStatus, "CONFIRMED")
                .isNotNull(PurOrder::getExpectedDate)
                .lt(PurOrder::getExpectedDate, today)
                .last("limit 100"));
        if (orders.isEmpty()) {
            return;
        }
        Set<Long> supplierIds = orders.stream().map(PurOrder::getSupplierId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, PurSupplier> suppliers = supplierIds.isEmpty()
                ? Map.of()
                : supplierMapper.selectBatchIds(supplierIds).stream()
                        .collect(Collectors.toMap(PurSupplier::getId, supplier -> supplier));
        for (PurOrder order : orders) {
            PurSupplier supplier = suppliers.get(order.getSupplierId());
            String title = "采购待入库：" + order.getCode();
            String content = "供应商 " + (supplier == null ? "-" : supplier.getName())
                    + "，预计到货 " + order.getExpectedDate()
                    + "，金额 " + money(order.getTotalAmount()) + " 元，尚未入库";
            upsert(TYPE_PURCHASE_PENDING, order.getId(), "PURCHASE", title, content, "WARNING");
        }
    }

    private void refreshApprovalPending() {
        List<SysApprovalInstance> instances = approvalInstanceMapper.selectList(
                Wrappers.<SysApprovalInstance>lambdaQuery()
                        .eq(SysApprovalInstance::getStatus, "PENDING")
                        .orderByDesc(SysApprovalInstance::getCreatedAt)
                        .last("limit 200"));
        for (SysApprovalInstance instance : instances) {
            String content = "金额 " + money(instance.getAmount()) + " 元，第 "
                    + instance.getCurrentStep() + "/" + instance.getTotalSteps() + " 步待审批";
            List<SysApprovalTask> tasks = approvalTaskMapper.selectList(
                    Wrappers.<SysApprovalTask>lambdaQuery()
                            .eq(SysApprovalTask::getInstanceId, instance.getId())
                            .eq(SysApprovalTask::getStatus, "PENDING")
                            .eq(SysApprovalTask::getStepNo, instance.getCurrentStep()));
            boolean anyUser = false;
            for (SysApprovalTask task : tasks) {
                for (Long userId : usersWithRole(task.getRoleCode())) {
                    anyUser = true;
                    upsert(TYPE_APPROVAL_PENDING, instance.getId(), "APPROVAL",
                            "待审批：" + instance.getTitle(), content, "WARNING", userId);
                }
            }
            if (!anyUser) {
                upsert(TYPE_APPROVAL_PENDING, instance.getId(), "APPROVAL",
                        "待审批：" + instance.getTitle(), content, "WARNING");
            }
        }
    }

    private List<Long> usersWithRole(String roleCode) {
        if (!StringUtils.hasText(roleCode)) {
            return List.of();
        }
        return jdbc.queryForList("""
                SELECT DISTINCT ur.user_id
                FROM sys_user_role ur
                JOIN sys_role r ON r.id = ur.role_id AND r.tenant_id = ur.tenant_id
                WHERE ur.tenant_id = ? AND r.code = ?
                """, Long.class, com.huagong.erp.common.tenant.TenantContext.getOrDefault(), roleCode);
    }

    private void refreshFollowUpReminders(LocalDate today) {
        LocalDateTime end = today.plusDays(1).atStartOfDay();
        List<CrmFollowUp> followUps = followUpMapper.selectList(
                Wrappers.<CrmFollowUp>lambdaQuery()
                        .isNotNull(CrmFollowUp::getOwnerId)
                        .isNotNull(CrmFollowUp::getNextTime)
                        .lt(CrmFollowUp::getNextTime, end)
                        .orderByAsc(CrmFollowUp::getNextTime)
                        .last("limit 500"));
        if (followUps.isEmpty()) {
            return;
        }
        Set<Long> customerIds = followUps.stream().map(CrmFollowUp::getCustomerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> customerNames = customerIds.isEmpty()
                ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream()
                        .collect(Collectors.toMap(CrmCustomer::getId, CrmCustomer::getName));
        for (CrmFollowUp followUp : followUps) {
            boolean overdue = followUp.getNextTime().isBefore(LocalDateTime.now());
            String customer = customerNames.getOrDefault(followUp.getCustomerId(), "客户");
            String title = (overdue ? "跟进已逾期：" : "今日跟进：") + customer;
            String content = "计划 " + followUp.getNextTime().toString().replace('T', ' ')
                    + "，内容：" + followUp.getContent();
            upsert(TYPE_FOLLOW_UP_REMINDER, followUp.getId(), "FOLLOW_UP", title, content,
                    overdue ? "WARNING" : "INFO", followUp.getOwnerId());
        }
    }

    private void refreshContractExpiring(LocalDate today) {
        List<SalContract> contracts = contractMapper.selectList(
                Wrappers.<SalContract>lambdaQuery()
                        .eq(SalContract::getStatus, "ACTIVE")
                        .isNotNull(SalContract::getEndDate)
                        .ge(SalContract::getEndDate, today)
                        .le(SalContract::getEndDate, today.plusDays(30))
                        .orderByAsc(SalContract::getEndDate)
                        .last("limit 200"));
        for (SalContract contract : contracts) {
            long days = ChronoUnit.DAYS.between(today, contract.getEndDate());
            upsert(TYPE_CONTRACT_EXPIRING, contract.getId(), "CONTRACT",
                    "合同即将到期：" + contract.getCode(),
                    "合同 " + contract.getTitle() + " 将于 " + contract.getEndDate()
                            + " 到期，剩余 " + days + " 天",
                    days <= 7 ? "ERROR" : "WARNING", contract.getOwnerId());
        }
    }

    /**
     * Platform-facing billing reminder. Always written to the platform tenant,
     * where super administrators manage subscriptions.
     */
    public void notifyTenantBill(SysTenantBill bill, String tenantName, boolean overdue) {
        String title = (overdue ? "租户账单已逾期：" : "租户账单待收款：") + tenantName;
        String content = "账单 " + bill.getBillNo() + "，账期 " + bill.getPeriodStart()
                + " ~ " + bill.getPeriodEnd() + "，金额 " + money(bill.getAmount())
                + " 元，请在租户管理中处理。";
        upsert(TYPE_TENANT_BILL_DUE, bill.getId(), "TENANT_BILL", title, content,
                overdue ? "WARNING" : "INFO");
    }

    private void upsert(String type, Long bizId, String bizType, String title, String content, String level) {
        upsert(type, bizId, bizType, title, content, level, null);
    }

    private void upsert(String type, Long bizId, String bizType, String title, String content,
                        String level, Long userId) {
        if (bizId == null) {
            return;
        }
        var query = Wrappers.<SysNotification>lambdaQuery()
                .eq(SysNotification::getType, type)
                .eq(SysNotification::getBizId, bizId);
        if (userId == null) {
            query.isNull(SysNotification::getUserId);
        } else {
            query.eq(SysNotification::getUserId, userId);
        }
        SysNotification existing = notificationMapper.selectOne(query.last("limit 1"));
        if (existing == null) {
            SysNotification notification = new SysNotification();
            notification.setType(type);
            notification.setTitle(title);
            notification.setContent(content);
            notification.setBizType(bizType);
            notification.setBizId(bizId);
            notification.setLevel(level);
            notification.setUserId(userId);
            notification.setReadFlag(0);
            notificationMapper.insert(notification);
            return;
        }
        if (!Integer.valueOf(1).equals(existing.getReadFlag())) {
            existing.setTitle(title);
            existing.setContent(content);
            existing.setBizType(bizType);
            existing.setLevel(level);
            notificationMapper.updateById(existing);
        }
    }

    private void visibleToCurrentUser(
            com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysNotification> wrapper) {
        LoginUser current = CurrentUser.get();
        if (current == null) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.and(w -> w.isNull(SysNotification::getUserId)
                .or().eq(SysNotification::getUserId, current.id()));
    }

    private NotificationView toView(SysNotification notification) {
        return new NotificationView(notification.getId(), notification.getType(), notification.getTitle(),
                notification.getContent(), notification.getBizType(), notification.getBizId(),
                notification.getLevel(), notification.getReadFlag(), notification.getCreatedAt());
    }

    private String money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private String quantity(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).stripTrailingZeros().toPlainString();
    }
}
