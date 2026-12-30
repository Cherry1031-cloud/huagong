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
import com.huagong.erp.platform.sales.aftersale.entity.SalAfterSale;
import com.huagong.erp.platform.sales.aftersale.mapper.SalAfterSaleMapper;
import com.huagong.erp.platform.hr.employee.entity.HrEmployee;
import com.huagong.erp.platform.hr.employee.entity.HrEmployeeContract;
import com.huagong.erp.platform.hr.employee.mapper.HrEmployeeContractMapper;
import com.huagong.erp.platform.hr.employee.mapper.HrEmployeeMapper;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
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
    public static final String TYPE_APPROVAL_RESULT = "APPROVAL_RESULT";
    public static final String TYPE_TENANT_BILL_DUE = "TENANT_BILL_DUE";
    public static final String TYPE_FOLLOW_UP_REMINDER = "FOLLOW_UP_REMINDER";
    public static final String TYPE_CONTRACT_EXPIRING = "CONTRACT_EXPIRING";
    public static final String TYPE_SALES_RETURN_PENDING = "SALES_RETURN_PENDING";
    public static final String TYPE_EMPLOYEE_CONTRACT_EXPIRING = "EMPLOYEE_CONTRACT_EXPIRING";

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
    private final SalAfterSaleMapper afterSaleMapper;
    private final HrEmployeeContractMapper employeeContractMapper;
    private final HrEmployeeMapper employeeMapper;
    private final NotificationStreamHub streamHub;
    private final JdbcTemplate jdbc;

    @Transactional
    public PageResult<NotificationView> page(NotificationQuery query) {
        refresh();
        LoginUser current = CurrentUser.require();
        var wrapper = Wrappers.<SysNotification>lambdaQuery();
        visibleToCurrentUser(wrapper);
        if (StringUtils.hasText(query.getType())) {
            wrapper.eq(SysNotification::getType, query.getType());
        }
        if (query.getReadFlag() != null) {
            applyReadFilter(wrapper, query.getReadFlag(), current.id());
        }
        wrapper.orderByDesc(SysNotification::getCreatedAt).orderByDesc(SysNotification::getId);

        Page<SysNotification> page = notificationMapper.selectPage(query.toPage(), wrapper);
        Set<Long> sharedRead = sharedReadIds(page.getRecords().stream()
                .filter(item -> item.getUserId() == null)
                .map(SysNotification::getId)
                .collect(Collectors.toSet()), current.id());
        return new PageResult<>(page.getRecords().stream()
                .map(item -> toView(item, sharedRead.contains(item.getId())))
                .toList(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public long unreadCount() {
        refresh();
        LoginUser current = CurrentUser.require();
        var wrapper = Wrappers.<SysNotification>lambdaQuery();
        visibleToCurrentUser(wrapper);
        applyReadFilter(wrapper, 0, current.id());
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
        if (notification.getUserId() == null) {
            markSharedRead(id, current.id());
            return;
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
                .eq(SysNotification::getUserId, current.id())
                .set(SysNotification::getReadFlag, 1));
        jdbc.update("""
                INSERT IGNORE INTO sys_notification_read (id, tenant_id, notification_id, user_id, read_at)
                SELECT n.id, n.tenant_id, n.id, ?, NOW(3)
                  FROM sys_notification n
                 WHERE n.tenant_id = ? AND n.user_id IS NULL AND n.read_flag = 0
                   AND n.deleted_at IS NULL
                """, current.id(), com.huagong.erp.common.tenant.TenantContext.getOrDefault());
    }

    private void markSharedRead(Long notificationId, Long userId) {
        notificationMapper.insertSharedRead(
                com.baomidou.mybatisplus.core.toolkit.IdWorker.getId(),
                com.huagong.erp.common.tenant.TenantContext.getOrDefault(),
                notificationId, userId);
    }

    private Set<Long> sharedReadIds(Set<Long> notificationIds, Long userId) {
        if (notificationIds.isEmpty()) {
            return Set.of();
        }
        String placeholders = notificationIds.stream().map(id -> "?").collect(Collectors.joining(","));
        Object[] args = new Object[notificationIds.size() + 2];
        args[0] = com.huagong.erp.common.tenant.TenantContext.getOrDefault();
        args[1] = userId;
        int index = 2;
        for (Long id : notificationIds) {
            args[index++] = id;
        }
        return Set.copyOf(jdbc.queryForList("""
                SELECT notification_id FROM sys_notification_read
                 WHERE tenant_id = ? AND user_id = ? AND notification_id IN (%s)
                """.formatted(placeholders), Long.class, args));
    }

    private void applyReadFilter(
            com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysNotification> wrapper,
            int readFlag, Long userId) {
        String sharedReadExists = String.format(
                "EXISTS (SELECT 1 FROM sys_notification_read r"
                        + " WHERE r.notification_id = sys_notification.id AND r.user_id = %d)", userId);
        if (readFlag == 0) {
            wrapper.and(w -> w
                    .and(own -> own.eq(SysNotification::getUserId, userId)
                            .eq(SysNotification::getReadFlag, 0))
                    .or(shared -> shared.isNull(SysNotification::getUserId)
                            .eq(SysNotification::getReadFlag, 0)
                            .apply("NOT " + sharedReadExists)));
        } else {
            wrapper.and(w -> w
                    .and(own -> own.eq(SysNotification::getUserId, userId)
                            .eq(SysNotification::getReadFlag, 1))
                    .or(shared -> shared.isNull(SysNotification::getUserId)
                            .and(done -> done.eq(SysNotification::getReadFlag, 1)
                                    .or().apply(sharedReadExists))));
        }
    }

    private final Map<Long, java.util.concurrent.locks.ReentrantLock> refreshLocks =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 扫描业务数据生成通知；同一类型 + 业务 id 只保留一条，未读时更新内容。
     * Single-flight per tenant: SSE events trigger unread-count and page in parallel,
     * and concurrent refresh() transactions would race on selectOne -> insert and hit
     * uk_notification_user_biz duplicate-key errors. If a refresh is already running for
     * this tenant, concurrent callers skip and read its committed/committed-soon rows.
     */
    public void refresh() {
        Long tenantId = com.huagong.erp.common.tenant.TenantContext.getOrDefault();
        java.util.concurrent.locks.ReentrantLock lock =
                refreshLocks.computeIfAbsent(tenantId, k -> new java.util.concurrent.locks.ReentrantLock());
        if (!lock.tryLock()) {
            return;
        }
        try {
            LocalDate today = LocalDate.now();
            refreshReceivableOverdue(today);
            refreshBatchExpiring(today);
            refreshLowStock();
            refreshPurchasePending(today);
            refreshFollowUpReminders(today);
            refreshContractExpiring(today);
            refreshApprovalPending();
            refreshSalesReturnPending();
            refreshEmployeeContractExpiring(today);
        } finally {
            lock.unlock();
        }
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
            upsertToRoles(TYPE_BATCH_EXPIRING, batch.getId(), "BATCH", title, content,
                    expired ? "ERROR" : "WARNING", Set.of("R_STOCK", "R_ADMIN", "R_SUPER"));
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
            upsertToRoles(TYPE_LOW_STOCK, item.product().getId(), "PRODUCT", title, content,
                    item.quantity().signum() == 0 ? "ERROR" : "WARNING", Set.of("R_STOCK", "R_ADMIN", "R_SUPER"));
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
            upsertToRoles(TYPE_PURCHASE_PENDING, order.getId(), "PURCHASE", title, content,
                    "WARNING", Set.of("R_PURCHASE", "R_ADMIN", "R_SUPER"));
        }
    }

    private void refreshSalesReturnPending() {
        List<SalAfterSale> tickets = afterSaleMapper.selectList(
                Wrappers.<SalAfterSale>lambdaQuery()
                        .eq(SalAfterSale::getStatus, "OPEN")
                        .orderByDesc(SalAfterSale::getCreatedAt)
                        .last("limit 200"));
        if (tickets.isEmpty()) {
            return;
        }
        Set<Long> customerIds = tickets.stream().map(SalAfterSale::getCustomerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> customerNames = customerIds.isEmpty() ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream()
                        .collect(Collectors.toMap(CrmCustomer::getId, CrmCustomer::getName));
        for (SalAfterSale ticket : tickets) {
            String type = "EXCHANGE".equals(ticket.getType()) ? "换货"
                    : "REPAIR".equals(ticket.getType()) ? "维修" : "退货";
            String title = "销售" + type + "待处理：" + ticket.getTicketNo();
            String content = "客户 " + (ticket.getCustomerId() == null ? "-"
                    : customerNames.getOrDefault(ticket.getCustomerId(), "-"))
                    + "，类型 " + type + "，状态待处理；请及时受理。";
            upsertToRoles(TYPE_SALES_RETURN_PENDING, ticket.getId(), "AFTER_SALE", title, content,
                    "WARNING", Set.of("R_SALES", "R_SALES_MANAGER", "R_ADMIN", "R_SUPER"));
        }
    }

    private void refreshEmployeeContractExpiring(LocalDate today) {
        List<HrEmployeeContract> contracts = employeeContractMapper.selectList(
                Wrappers.<HrEmployeeContract>lambdaQuery()
                        .eq(HrEmployeeContract::getStatus, "ACTIVE")
                        .isNotNull(HrEmployeeContract::getEndDate)
                        .ge(HrEmployeeContract::getEndDate, today)
                        .le(HrEmployeeContract::getEndDate, today.plusDays(30))
                        .last("limit 200"));
        if (contracts.isEmpty()) {
            return;
        }
        Set<Long> employeeIds = contracts.stream().map(HrEmployeeContract::getEmployeeId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, HrEmployee> employees = employeeIds.isEmpty() ? Map.of()
                : employeeMapper.selectBatchIds(employeeIds).stream()
                        .collect(Collectors.toMap(HrEmployee::getId, item -> item));
        for (HrEmployeeContract contract : contracts) {
            HrEmployee employee = contract.getEmployeeId() == null
                    ? null : employees.get(contract.getEmployeeId());
            long days = ChronoUnit.DAYS.between(today, contract.getEndDate());
            String name = employee == null ? "员工" : employee.getName();
            upsertToRoles(TYPE_EMPLOYEE_CONTRACT_EXPIRING, contract.getId(), "EMPLOYEE_CONTRACT",
                    "劳动合同即将到期：" + name,
                    "合同 " + contract.getContractNo() + " 将于 " + contract.getEndDate()
                            + " 到期，剩余 " + days + " 天",
                    days <= 7 ? "ERROR" : "WARNING",
                    Set.of("R_ADMIN", "R_SUPER", "R_GROUP"));
        }
    }

    private record PendingGroup(SysApprovalInstance instance, Set<Long> recipients) {
    }

    private void refreshApprovalPending() {
        syncPendingGroups(loadPendingGroups(), true);
    }

    /** Called right after a transaction commits (submit / next step) for immediate SSE delivery. */
    @Transactional
    public void syncApprovalInstance(Long instanceId) {
        if (instanceId == null) {
            return;
        }
        SysApprovalInstance instance = approvalInstanceMapper.selectById(instanceId);
        if (instance == null || !"PENDING".equals(instance.getStatus())) {
            cleanupPendingForInstances(Set.of(instanceId));
            return;
        }
        PendingGroup group = buildGroup(instance);
        syncPendingGroups(group == null ? List.of() : List.of(group), false, instanceId);
    }

    /** Called right after final approve/reject or cancel commits: clears stale todos and notifies applicant. */
    @Transactional
    public void finishApprovalNotifications(Long instanceId, String outcome, String comment) {
        if (instanceId == null) {
            return;
        }
        PendingCleanup cleanup = cleanupPendingForInstances(Set.of(instanceId));
        // Even when outcome is CANCELLED (withdraw/cancel) there is no result notification row;
        // still push SSE to users whose pending todos were removed so App/web badges clear at once.
        publishPendingCleanupSync(cleanup,
                "CANCELLED".equals(outcome) ? "审批已撤回或取消，待办已清理" : "审批待办已更新");
        if (!"APPROVED".equals(outcome) && !"REJECTED".equals(outcome)) {
            return;
        }
        SysApprovalInstance instance = approvalInstanceMapper.selectById(instanceId);
        if (instance == null || instance.getApplicantId() == null) {
            return;
        }
        boolean approved = "APPROVED".equals(outcome);
        String title = (approved ? "审批已通过：" : "审批已驳回：") + instance.getTitle();
        String content = "单号 " + (StringUtils.hasText(instance.getBizNo()) ? instance.getBizNo() : "-")
                + (StringUtils.hasText(comment) ? "，审批意见：" + comment : "");
        upsert(TYPE_APPROVAL_RESULT, instance.getId(), "APPROVAL", title, content,
                approved ? "INFO" : "WARNING", instance.getApplicantId());
    }

    private List<PendingGroup> loadPendingGroups() {
        List<SysApprovalInstance> instances = approvalInstanceMapper.selectList(
                Wrappers.<SysApprovalInstance>lambdaQuery()
                        .eq(SysApprovalInstance::getStatus, "PENDING")
                        .orderByDesc(SysApprovalInstance::getCreatedAt)
                        .last("limit 200"));
        List<PendingGroup> groups = new ArrayList<>();
        for (SysApprovalInstance instance : instances) {
            PendingGroup group = buildGroup(instance);
            if (group != null) {
                groups.add(group);
            }
        }
        return groups;
    }

    private PendingGroup buildGroup(SysApprovalInstance instance) {
        List<SysApprovalTask> currentTasks = approvalTaskMapper.selectList(
                Wrappers.<SysApprovalTask>lambdaQuery()
                        .eq(SysApprovalTask::getInstanceId, instance.getId())
                        .eq(SysApprovalTask::getStatus, "PENDING")
                        .eq(SysApprovalTask::getStepNo, instance.getCurrentStep()));
        if (currentTasks.isEmpty()) {
            return null;
        }
        Set<Long> recipients = new LinkedHashSet<>();
        Set<String> roleCodes = new java.util.HashSet<>();
        for (SysApprovalTask task : currentTasks) {
            if (task.getApproverId() != null) {
                recipients.add(task.getApproverId());
            } else if (StringUtils.hasText(task.getRoleCode())) {
                roleCodes.add(task.getRoleCode());
            }
        }
        if (!roleCodes.isEmpty()) {
            recipients.addAll(usersWithAnyRole(roleCodes));
        }
        // R_ADMIN can act on any pending node (ApprovalService.pickTask) and is the boss's usual role;
        // flow steps historically default to R_SUPER, which previously left R_ADMIN with zero alerts.
        recipients.addAll(usersWithAnyRole(Set.of("R_ADMIN", "R_SUPER")));
        return new PendingGroup(instance, recipients);
    }

    private String pendingContent(SysApprovalInstance instance) {
        String progress = "第 " + instance.getCurrentStep() + "/" + instance.getTotalSteps() + " 步待审批";
        if ("LEAVE_REQUEST".equals(instance.getBizType()) || "ATTENDANCE_APPLY".equals(instance.getBizType())) {
            return progress;
        }
        return "金额 " + money(instance.getAmount()) + " 元，" + progress;
    }

    private void syncPendingGroups(List<PendingGroup> groups, boolean cleanupAll) {
        syncPendingGroups(groups, cleanupAll, null);
    }

    private void syncPendingGroups(List<PendingGroup> groups, boolean cleanupAll, Long restrictInstanceId) {
        for (PendingGroup group : groups) {
            SysApprovalInstance instance = group.instance();
            String title = "待审批：" + instance.getTitle();
            String content = pendingContent(instance);
            if (group.recipients().isEmpty()) {
                upsert(TYPE_APPROVAL_PENDING, instance.getId(), "APPROVAL", title, content, "WARNING", null);
            } else {
                for (Long userId : group.recipients()) {
                    upsert(TYPE_APPROVAL_PENDING, instance.getId(), "APPROVAL", title, content, "WARNING", userId);
                }
            }
        }
        // Reconcile stale pending rows (instance finished/cancelled, step advanced, or no longer a recipient).
        var staleQuery = Wrappers.<SysNotification>lambdaQuery()
                .eq(SysNotification::getType, TYPE_APPROVAL_PENDING);
        if (!cleanupAll) {
            staleQuery.eq(SysNotification::getBizId, restrictInstanceId);
        }
        Map<Long, Set<Long>> expected = new java.util.HashMap<>();
        for (PendingGroup group : groups) {
            expected.put(group.instance().getId(), group.recipients());
        }
        List<SysNotification> staleCandidates = notificationMapper.selectList(staleQuery.last("limit 2000"));
        // Top-200 window guard: when cleanupAll reconciles a scan limited to the newest 200 PENDING
        // instances, never delete notifications belonging to older instances that are STILL PENDING.
        Set<Long> liveOutsideWindow = Set.of();
        if (cleanupAll && !staleCandidates.isEmpty()) {
            Set<Long> unmatchedIds = new java.util.HashSet<>();
            for (SysNotification row : staleCandidates) {
                if (!expected.containsKey(row.getBizId()) && row.getBizId() != null) {
                    unmatchedIds.add(row.getBizId());
                }
            }
            if (!unmatchedIds.isEmpty()) {
                Set<Long> live = new java.util.HashSet<>();
                List<Long> idList = new ArrayList<>(unmatchedIds);
                for (int i = 0; i < idList.size(); i += 500) {
                    for (SysApprovalInstance inst : approvalInstanceMapper.selectBatchIds(
                            idList.subList(i, Math.min(i + 500, idList.size())))) {
                        if (inst != null && "PENDING".equals(inst.getStatus())) {
                            live.add(inst.getId());
                        }
                    }
                }
                liveOutsideWindow = live;
            }
        }
        List<Long> toDelete = new ArrayList<>();
        Set<Long> removedUserIds = new LinkedHashSet<>();
        boolean removedShared = false;
        for (SysNotification row : staleCandidates) {
            Set<Long> users = expected.get(row.getBizId());
            boolean keep = users != null
                    ? (users.isEmpty() ? row.getUserId() == null : row.getUserId() != null && users.contains(row.getUserId()))
                    : (cleanupAll && liveOutsideWindow.contains(row.getBizId()));
            if (!keep) {
                toDelete.add(row.getId());
                if (row.getUserId() != null) {
                    removedUserIds.add(row.getUserId());
                } else {
                    removedShared = true;
                }
            }
        }
        hardDeleteNotifications(toDelete);
        if (!toDelete.isEmpty()) {
            publishPendingCleanupSync(new PendingCleanup(removedUserIds, removedShared), "待办已更新");
        }
    }

    private record PendingCleanup(Set<Long> userIds, boolean broadcast) {
    }

    private void publishPendingCleanupSync(PendingCleanup cleanup, String title) {
        if (cleanup == null || (cleanup.userIds().isEmpty() && !cleanup.broadcast())) {
            return;
        }
        Long tenantId = com.huagong.erp.common.tenant.TenantContext.getOrDefault();
        // Transient view (not persisted): carries readFlag=1 so it never inflates unread counts,
        // and matches NotificationView's String id contract consumed by both SSE clients.
        NotificationView syncView = new NotificationView(
                com.baomidou.mybatisplus.core.toolkit.IdWorker.getId(), "APPROVAL_SYNC",
                title, "相关审批待办状态已变化，列表与角标已同步", "APPROVAL", null,
                "INFO", 1, LocalDateTime.now());
        if (cleanup.broadcast()) {
            streamHub.publish(tenantId, null, syncView);
        }
        for (Long userId : cleanup.userIds()) {
            if (userId != null) {
                streamHub.publish(tenantId, userId, syncView);
            }
        }
    }

    private PendingCleanup cleanupPendingForInstances(Set<Long> instanceIds) {
        if (instanceIds == null || instanceIds.isEmpty()) {
            return new PendingCleanup(Set.of(), false);
        }
        List<SysNotification> rows = notificationMapper.selectList(Wrappers.<SysNotification>lambdaQuery()
                .select(SysNotification::getId, SysNotification::getUserId)
                .eq(SysNotification::getType, TYPE_APPROVAL_PENDING)
                .in(SysNotification::getBizId, instanceIds));
        Set<Long> userIds = new LinkedHashSet<>();
        boolean shared = false;
        for (SysNotification row : rows) {
            if (row.getUserId() != null) {
                userIds.add(row.getUserId());
            } else {
                shared = true;
            }
        }
        hardDeleteNotifications(rows.stream().map(SysNotification::getId).toList());
        return new PendingCleanup(userIds, shared);
    }

    /**
     * Hard delete because uk_notification_user_biz (tenant_id, type, biz_id, user_id) does not
     * include deleted_at: a logical-delete tombstone would block future re-insert of the same key.
     */
    private void hardDeleteNotifications(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        String placeholders = ids.stream().map(id -> "?").collect(Collectors.joining(","));
        Long tenant = com.huagong.erp.common.tenant.TenantContext.getOrDefault();
        for (String table : List.of("sys_notification_read", "sys_notification")) {
            String column = table.equals("sys_notification_read") ? "notification_id" : "id";
            List<Object> args = new ArrayList<>();
            args.add(tenant);
            args.addAll(ids);
            jdbc.update("DELETE FROM " + table + " WHERE tenant_id = ? AND " + column
                    + " IN (" + placeholders + ")", args.toArray());
        }
    }

    private List<Long> usersWithAnyRole(Set<String> roleCodes) {
        if (roleCodes == null || roleCodes.isEmpty()) {
            return List.of();
        }
        String placeholders = roleCodes.stream().map(code -> "?").collect(Collectors.joining(","));
        Object[] args = new Object[roleCodes.size() + 1];
        args[0] = com.huagong.erp.common.tenant.TenantContext.getOrDefault();
        int index = 1;
        for (String code : roleCodes) {
            args[index++] = code;
        }
        return jdbc.queryForList("""
                SELECT DISTINCT ur.user_id
                FROM sys_user_role ur
                JOIN sys_role r ON r.id = ur.role_id AND r.tenant_id = ur.tenant_id AND r.deleted_at IS NULL
                JOIN sys_user u ON u.id = ur.user_id AND u.status = 1 AND u.deleted_at IS NULL
                WHERE ur.tenant_id = ? AND r.code IN (%s)
                """.formatted(placeholders), Long.class, args);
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

    /** One-off notification for an in-app report subscription run. */
    @Transactional
    public void pushReportReady(Long subscriptionId, String title, String content, Long userId) {
        SysNotification notification = new SysNotification();
        notification.setType("REPORT_READY");
        notification.setTitle(title == null ? "报表已生成" : title);
        notification.setContent(content);
        notification.setBizType("REPORT");
        notification.setBizId(null);
        notification.setLevel("INFO");
        notification.setUserId(userId);
        notification.setReadFlag(0);
        notificationMapper.insert(notification);
        streamHub.publish(com.huagong.erp.common.tenant.TenantContext.getOrDefault(),
                userId, toView(notification, false));
    }

    private void upsert(String type, Long bizId, String bizType, String title, String content, String level) {
        upsert(type, bizId, bizType, title, content, level, null);
    }

    /**
     * Deliver a business reminder to every member of the given roles; when the
     * tenant has nobody in those roles yet, fall back to a tenant-wide notice so
     * the reminder is not lost.
     */
    private void upsertToRoles(String type, Long bizId, String bizType, String title, String content,
                               String level, Set<String> roleCodes) {
        List<Long> users = usersWithAnyRole(roleCodes);
        if (users.isEmpty()) {
            upsert(type, bizId, bizType, title, content, level, null);
            return;
        }
        for (Long userId : users) {
            upsert(type, bizId, bizType, title, content, level, userId);
        }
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
        SysNotification existing = notificationMapper.selectOne(
                query.orderByDesc(SysNotification::getId).last("limit 1"));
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
            try {
                notificationMapper.insert(notification);
            } catch (org.springframework.dao.DuplicateKeyException ex) {
                // Cross-instance or concurrent insert beat us: update the existing row instead of failing the request.
                SysNotification concurrent = notificationMapper.selectOne(
                        Wrappers.<SysNotification>lambdaQuery()
                                .eq(SysNotification::getType, type)
                                .eq(SysNotification::getBizId, bizId)
                                .eq(userId != null, SysNotification::getUserId, userId)
                                .isNull(userId == null, SysNotification::getUserId)
                                .orderByDesc(SysNotification::getId)
                                .last("limit 1"));
                if (concurrent != null) {
                    existing = concurrent;
                } else {
                    throw ex;
                }
            }
            if (existing == null || existing.getId() == null) {
                streamHub.publish(com.huagong.erp.common.tenant.TenantContext.getOrDefault(),
                        userId, toView(notification, false));
                return;
            }
        }
        if (!Integer.valueOf(1).equals(existing.getReadFlag())) {
            existing.setTitle(title);
            existing.setContent(content);
            existing.setBizType(bizType);
            existing.setLevel(level);
            notificationMapper.updateById(existing);
        } else if (TYPE_APPROVAL_PENDING.equals(type) && !Objects.equals(existing.getContent(), content)) {
            // Same approver on a later step of the same instance: surface it again as unread and push once.
            existing.setTitle(title);
            existing.setContent(content);
            existing.setBizType(bizType);
            existing.setLevel(level);
            existing.setReadFlag(0);
            notificationMapper.updateById(existing);
            streamHub.publish(com.huagong.erp.common.tenant.TenantContext.getOrDefault(),
                    userId, toView(existing, false));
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

    private NotificationView toView(SysNotification notification, boolean sharedRead) {
        int readFlag = notification.getUserId() == null && sharedRead
                ? 1 : notification.getReadFlag();
        return new NotificationView(notification.getId(), notification.getType(), notification.getTitle(),
                notification.getContent(), notification.getBizType(), notification.getBizId(),
                notification.getLevel(), readFlag, notification.getCreatedAt());
    }

    private String money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private String quantity(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).stripTrailingZeros().toPlainString();
    }
}
