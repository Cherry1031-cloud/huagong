package com.huagong.erp.platform.sales.sreturn.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import com.huagong.erp.platform.approval.service.ApprovalService;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.DataScopeService;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.finance.ledger.service.LedgerPostingService;
import com.huagong.erp.platform.finance.period.service.PeriodService;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.inventory.location.service.LocationStockService;
import com.huagong.erp.platform.inventory.stock.service.StockLedgerService;
import com.huagong.erp.platform.inventory.warehouse.entity.InvWarehouse;
import com.huagong.erp.platform.inventory.warehouse.mapper.InvWarehouseMapper;
import com.huagong.erp.platform.number.service.NumberRuleService;
import com.huagong.erp.platform.performance.commission.service.CommissionService;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.entity.SalContractItem;
import com.huagong.erp.platform.sales.contract.mapper.SalContractItemMapper;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.payment.entity.SalPaymentPlan;
import com.huagong.erp.platform.sales.payment.mapper.SalPaymentPlanMapper;
import com.huagong.erp.platform.sales.payment.service.PaymentPlanService;
import com.huagong.erp.platform.sales.sreturn.dto.ReturnableItemView;
import com.huagong.erp.platform.sales.sreturn.dto.SalesReturnItemRequest;
import com.huagong.erp.platform.sales.sreturn.dto.SalesReturnItemView;
import com.huagong.erp.platform.sales.sreturn.dto.SalesReturnQuery;
import com.huagong.erp.platform.sales.sreturn.dto.SalesReturnRequest;
import com.huagong.erp.platform.sales.sreturn.dto.SalesReturnView;
import com.huagong.erp.platform.sales.sreturn.dto.RefundView;
import com.huagong.erp.platform.sales.sreturn.entity.SalRefund;
import com.huagong.erp.platform.sales.sreturn.entity.SalReturn;
import com.huagong.erp.platform.sales.sreturn.entity.SalReturnItem;
import com.huagong.erp.platform.sales.sreturn.mapper.SalRefundMapper;
import com.huagong.erp.platform.sales.sreturn.mapper.SalReturnItemMapper;
import com.huagong.erp.platform.sales.sreturn.mapper.SalReturnMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 销售退货：确认后商品退回库存，并按退货金额冲减关联合同的未收款计划。
 */
@Service
@RequiredArgsConstructor
public class SalesReturnService {

    public static final String DRAFT = "DRAFT";
    public static final String CONFIRMED = "CONFIRMED";
    public static final String PENDING_APPROVAL = "PENDING_APPROVAL";
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final Set<String> RETURNABLE_CONTRACT_STATUS =
            Set.of("ACTIVE", "COMPLETED", "CLOSED");

    private final SalReturnMapper returnMapper;
    private final EmployeeDirectory employeeDirectory;
    private final SalReturnItemMapper itemMapper;
    private final CrmCustomerMapper customerMapper;
    private final SalContractMapper contractMapper;
    private final SalContractItemMapper contractItemMapper;
    private final InvProductMapper productMapper;
    private final InvWarehouseMapper warehouseMapper;
    private final SalPaymentPlanMapper planMapper;
    private final NumberRuleService numberRuleService;
    private final StockLedgerService ledgerService;
    private final com.huagong.erp.platform.inventory.batch.service.StockBatchService batchService;
    private final com.huagong.erp.platform.inventory.serial.service.SerialNumberService serialNumberService;
    private final PeriodService periodService;
    private final CommissionService commissionService;
    private final LedgerPostingService ledgerPostingService;
    private final ApprovalService approvalService;
    private final DataScopeService dataScopeService;
    private final LocationStockService locationStockService;
    private final SalRefundMapper refundMapper;

    public PageResult<SalesReturnView> page(SalesReturnQuery query) {
        var wrapper = Wrappers.<SalReturn>lambdaQuery();
        dataScopeService.apply(wrapper, SalReturn::getEmployeeDeptId, SalReturn::getCreatedBy);
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(SalReturn::getCode, keyword).or().like(SalReturn::getRemark, keyword));
        }
        if (query.getCustomerId() != null) {
            wrapper.eq(SalReturn::getCustomerId, query.getCustomerId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(SalReturn::getStatus, query.getStatus());
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(SalReturn::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(SalReturn::getEmployeeDeptId, query.getDeptId());
        }
        wrapper.orderByDesc(SalReturn::getCreatedAt).orderByDesc(SalReturn::getId);
        Page<SalReturn> page = returnMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords().stream().map(doc -> toView(doc, false)).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    public SalesReturnView view(Long id) {
        return toView(requireAccessible(id), true);
    }

    public List<ReturnableItemView> returnable(Long contractId) {
        SalContract contract = requireContract(contractId);
        dataScopeService.assertCanAccess(contract.getDeptId(), contract.getOwnerId());
        assertContractReturnable(contract);
        Map<Long, BigDecimal> returned = confirmedQuantities(contractId);
        return contractItemMapper.selectList(Wrappers.<SalContractItem>lambdaQuery()
                        .eq(SalContractItem::getContractId, contractId)
                        .orderByAsc(SalContractItem::getLineNo)
                        .orderByAsc(SalContractItem::getId))
                .stream()
                .map(item -> {
                    BigDecimal quantity = nz(item.getDeliveredQuantity());
                    BigDecimal already = item.getProductId() == null
                            ? ZERO : returned.getOrDefault(item.getProductId(), ZERO);
                    return new ReturnableItemView(item.getId(), item.getProductId(), item.getProductName(),
                            item.getSpec(), item.getUnit(), quantity, already,
                            quantity.subtract(already).max(ZERO), effectivePrice(item), nz(item.getCostPrice()),
                            item.getRemark());
                })
                .toList();
    }

    @Transactional
    public Long create(SalesReturnRequest request) {
        validate(request);
        Built built = buildItems(request);
        SalReturn doc = new SalReturn();
        doc.setCode(numberRuleService.next("SALES_RETURN"));
        doc.setCustomerId(request.customerId());
        doc.setContractId(request.contractId());
        doc.setWarehouseId(request.warehouseId());
        Long creatorId = CurrentUser.require().id();
        doc.setCreatedBy(creatorId);
        employeeDirectory.fill(doc, creatorId);
        doc.setReturnDate(request.returnDate() == null ? LocalDate.now() : request.returnDate());
        doc.setStatus(DRAFT);
        doc.setTotalQuantity(built.totalQuantity());
        doc.setTotalAmount(built.totalAmount());
        doc.setReason(request.reason());
        doc.setRemark(request.remark());
        returnMapper.insert(doc);
        saveItems(doc.getId(), built.items());
        return doc.getId();
    }

    @Transactional
    public void update(Long id, SalesReturnRequest request) {
        SalReturn doc = requireAccessible(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("只有草稿退货单可以修改");
        }
        validate(request);
        Built built = buildItems(request);
        doc.setCustomerId(request.customerId());
        doc.setContractId(request.contractId());
        doc.setWarehouseId(request.warehouseId());
        doc.setReturnDate(request.returnDate() == null ? LocalDate.now() : request.returnDate());
        doc.setTotalQuantity(built.totalQuantity());
        doc.setTotalAmount(built.totalAmount());
        doc.setReason(request.reason());
        doc.setRemark(request.remark());
        returnMapper.updateById(doc);
        itemMapper.delete(Wrappers.<SalReturnItem>lambdaQuery().eq(SalReturnItem::getReturnId, id));
        saveItems(id, built.items());
    }

    @Transactional
    public void delete(Long id) {
        SalReturn doc = requireAccessible(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("只有草稿退货单可以删除");
        }
        returnMapper.deleteById(id);
        itemMapper.delete(Wrappers.<SalReturnItem>lambdaQuery().eq(SalReturnItem::getReturnId, id));
    }

    @Transactional
    public void confirm(Long id) {
        SalReturn doc = requireAccessibleForUpdate(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("单据已确认或审批中");
        }
        periodService.assertOpen(doc.getReturnDate());
        List<SalReturnItem> items = loadItems(id);
        if (items.isEmpty()) {
            throw BizException.conflict("退货单没有明细");
        }
        SalContract contract = doc.getContractId() == null ? null : requireContract(doc.getContractId());
        if (contract != null) {
            assertContractReturnable(contract);
            validateQuantities(contract, items);
        }
        Long approvalId = approvalService.start("SALES_RETURN", doc.getId(), doc.getCode(),
                "销售退货审批：" + doc.getCode(), doc.getTotalAmount(), null);
        if (approvalId == null) {
            postConfirm(doc, items, contract);
            return;
        }
        doc.setStatus(PENDING_APPROVAL);
        returnMapper.updateById(doc);
    }

    @Transactional
    public void withdraw(Long id) {
        SalReturn doc = requireAccessible(id);
        if (!PENDING_APPROVAL.equals(doc.getStatus())) {
            throw BizException.conflict("只有审批中的退货单可以撤回");
        }
        approvalService.cancel("SALES_RETURN", doc.getId());
        doc.setStatus(DRAFT);
        returnMapper.updateById(doc);
    }

    @EventListener
    @Transactional
    public void onApprovalDecided(ApprovalDecidedEvent event) {
        if (!"SALES_RETURN".equals(event.bizType())) {
            return;
        }
        SalReturn doc = returnMapper.selectOne(Wrappers.<SalReturn>lambdaQuery().eq(SalReturn::getId, event.bizId()).last("FOR UPDATE"));
        if (doc == null || !PENDING_APPROVAL.equals(doc.getStatus())) {
            return;
        }
        if (!event.approved()) {
            doc.setStatus(DRAFT);
            if (event.comment() != null) {
                doc.setRemark(event.comment());
            }
            returnMapper.updateById(doc);
            return;
        }
        List<SalReturnItem> items = loadItems(doc.getId());
        SalContract contract = doc.getContractId() == null ? null : requireContract(doc.getContractId());
        if (contract != null) {
            validateQuantities(contract, items);
        }
        postConfirm(doc, items, contract);
    }

    private void postConfirm(SalReturn doc, List<SalReturnItem> items, SalContract contract) {
        periodService.assertOpen(doc.getReturnDate());
        BigDecimal refundDue = ZERO;
        if (contract != null) {
            refundDue = reduceReceivable(contract, doc.getTotalAmount());
        }
        for (SalReturnItem item : items) {
            if (batchService.hasAnyBatch(item.getProductId(), doc.getWarehouseId())) {
                batchService.increase(item.getProductId(), doc.getWarehouseId(),
                        "RET-" + doc.getCode(), null, null, item.getQuantity(), item.getCostPrice());
            }
            serialNumberService.returnAuto(item.getProductId(), doc.getWarehouseId(),
                    doc.getCustomerId(), item.getQuantity());
            ledgerService.increase(item.getProductId(), doc.getWarehouseId(), item.getQuantity(),
                    item.getUnitPrice(), item.getCostPrice(), "SALES_RETURN", doc.getId(), doc.getCode(),
                    null, null);
            locationStockService.increaseAcrossLocations(item.getProductId(), doc.getWarehouseId(), item.getQuantity());
        }
        if (refundDue.signum() > 0) {
            SalRefund refund = new SalRefund();
            refund.setCode("TK" + doc.getCode());
            refund.setReturnId(doc.getId());
            refund.setContractId(doc.getContractId());
            refund.setCustomerId(doc.getCustomerId());
            refund.setAmount(refundDue);
            refund.setStatus(SalRefund.PENDING);
            refund.setRemark("客户已付款部分退货，应退客户货款（退货单 " + doc.getCode() + "）");
            refundMapper.insert(refund);
        }
        doc.setStatus(CONFIRMED);
        if (returnMapper.updateById(doc) != 1) {
            throw BizException.conflict("退货单已被其他操作修改，请刷新后重试");
        }
        if (contract != null) {
            commissionService.refreshForContract(contract);
        }
        ledgerPostingService.postSalesReturn(doc, items, contract);
    }

    private void validateQuantities(SalContract contract, List<SalReturnItem> items) {
        Map<Long, BigDecimal> contractQuantities = new HashMap<>();
        for (SalContractItem item : contractItems(contract.getId())) {
            if (item.getProductId() != null) {
                contractQuantities.merge(item.getProductId(), nz(item.getDeliveredQuantity()), BigDecimal::add);
            }
        }
        Map<Long, BigDecimal> returned = confirmedQuantities(contract.getId());
        Map<Long, BigDecimal> requested = new HashMap<>();
        for (SalReturnItem item : items) {
            requested.merge(item.getProductId(), nz(item.getQuantity()), BigDecimal::add);
        }
        Map<Long, BigDecimal> unitPrices = new HashMap<>();
        for (SalReturnItem item : items) {
            unitPrices.merge(item.getProductId(), nz(item.getUnitPrice()), (a, b) -> a.compareTo(b) >= 0 ? a : b);
        }
        for (SalContractItem ci : contractItems(contract.getId())) {
            BigDecimal maxPrice = unitPrices.get(ci.getProductId());
            if (maxPrice != null && ci.getUnitPrice() != null
                    && maxPrice.compareTo(effectivePrice(ci)) > 0) {
                throw BizException.conflict("产品【" + ci.getProductName() + "】退货单价不能超过原合同成交单价");
            }
        }
        for (Map.Entry<Long, BigDecimal> entry : requested.entrySet()) {
            BigDecimal available = contractQuantities.getOrDefault(entry.getKey(), ZERO)
                    .subtract(returned.getOrDefault(entry.getKey(), ZERO));
            if (entry.getValue().compareTo(available) > 0) {
                String name = items.stream().filter(item -> entry.getKey().equals(item.getProductId()))
                        .map(SalReturnItem::getProductName).findFirst().orElse("商品");
                throw BizException.conflict(String.format("产品【%s】可退数量不足，最多可退 %s",
                        name, available.stripTrailingZeros().toPlainString()));
            }
        }
    }

    /**
     * 优先冲减合同未收款计划；客户已付清的部分不硬减计划（避免已收金额大于计划金额），
     * 而是返回差额由调用方生成客户应退款单（sal_refund）。
     */
    private BigDecimal reduceReceivable(SalContract contract, BigDecimal amount) {
        List<SalPaymentPlan> plans = planMapper.selectList(Wrappers.<SalPaymentPlan>lambdaQuery()
                .eq(SalPaymentPlan::getContractId, contract.getId())
                .orderByDesc(SalPaymentPlan::getSeq)
                .orderByDesc(SalPaymentPlan::getId)
                .last("FOR UPDATE"));
        BigDecimal reducible = plans.stream()
                .map(plan -> nz(plan.getAmount()).subtract(nz(plan.getReceivedAmount())).max(ZERO))
                .reduce(ZERO, BigDecimal::add);
        BigDecimal remaining = amount.min(reducible);
        for (SalPaymentPlan plan : plans) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal received = nz(plan.getReceivedAmount());
            BigDecimal open = nz(plan.getAmount()).subtract(received);
            if (open.signum() <= 0) {
                continue;
            }
            BigDecimal take = open.min(remaining);
            plan.setAmount(nz(plan.getAmount()).subtract(take));
            plan.setStatus(received.signum() <= 0 ? PaymentPlanService.PENDING
                    : received.compareTo(plan.getAmount()) >= 0 ? PaymentPlanService.PAID
                    : PaymentPlanService.PARTIAL);
            if (planMapper.updateById(plan) != 1) {
                throw BizException.conflict("收款计划已被其他操作修改，请刷新后重试");
            }
            remaining = remaining.subtract(take);
        }
        return amount.subtract(amount.min(reducible));
    }

    private Map<Long, BigDecimal> confirmedQuantities(Long contractId) {
        List<SalReturn> docs = returnMapper.selectList(Wrappers.<SalReturn>lambdaQuery()
                .eq(SalReturn::getContractId, contractId)
                .eq(SalReturn::getStatus, CONFIRMED));
        if (docs.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = docs.stream().map(SalReturn::getId).toList();
        Map<Long, BigDecimal> result = new HashMap<>();
        for (SalReturnItem item : itemMapper.selectList(Wrappers.<SalReturnItem>lambdaQuery()
                .in(SalReturnItem::getReturnId, ids))) {
            result.merge(item.getProductId(), nz(item.getQuantity()), BigDecimal::add);
        }
        return result;
    }

    private void validate(SalesReturnRequest request) {
        CrmCustomer customer = customerMapper.selectById(request.customerId());
        if (customer == null) {
            throw BizException.badRequest("客户不存在");
        }
        if (warehouseMapper.selectById(request.warehouseId()) == null) {
            throw BizException.badRequest("仓库不存在");
        }
        if (request.contractId() != null) {
            SalContract contract = requireContract(request.contractId());
            dataScopeService.assertCanAccess(contract.getDeptId(), contract.getOwnerId());
            if (!contract.getCustomerId().equals(request.customerId())) {
                throw BizException.badRequest("合同不属于该客户");
            }
            assertContractReturnable(contract);
        }
    }

    private void assertContractReturnable(SalContract contract) {
        if (!RETURNABLE_CONTRACT_STATUS.contains(contract.getStatus())) {
            throw BizException.conflict("合同当前状态不允许退货");
        }
    }

    private Built buildItems(SalesReturnRequest request) {
        SalContract contract = request.contractId() == null ? null : requireContract(request.contractId());
        Map<Long, List<SalContractItem>> contractItems = contract == null ? Map.of()
                : contractItems(contract.getId()).stream()
                        .filter(item -> item.getProductId() != null)
                        .collect(Collectors.groupingBy(SalContractItem::getProductId));

        List<SalReturnItem> items = new ArrayList<>();
        BigDecimal totalQuantity = ZERO;
        BigDecimal totalAmount = ZERO;
        for (SalesReturnItemRequest itemRequest : request.items()) {
            InvProduct product = productMapper.selectById(itemRequest.productId());
            if (product == null) {
                throw BizException.badRequest("产品不存在");
            }
            String productName = product.getName();
            String spec = product.getSpec();
            String unit = product.getUnit();
            BigDecimal unitPrice = itemRequest.unitPrice() == null ? product.getSalePrice() : itemRequest.unitPrice();
            BigDecimal costPrice = product.getPurchasePrice();

            if (contract != null) {
                List<SalContractItem> matches = contractItems.get(product.getId());
                if (matches == null || matches.isEmpty()) {
                    throw BizException.badRequest("产品【" + productName + "】不在合同明细中");
                }
                SalContractItem contractItem = matches.get(0);
                productName = contractItem.getProductName();
                spec = contractItem.getSpec();
                unit = contractItem.getUnit();
                if (itemRequest.unitPrice() == null) {
                    unitPrice = effectivePrice(contractItem);
                }
                if (contractItem.getCostPrice() != null && contractItem.getCostPrice().signum() > 0) {
                    costPrice = contractItem.getCostPrice();
                }
            }
            if (unitPrice == null) {
                unitPrice = ZERO;
            }
            if (costPrice == null) {
                costPrice = ZERO;
            }
            BigDecimal amount = itemRequest.quantity().multiply(unitPrice).setScale(4, RoundingMode.HALF_UP);

            SalReturnItem item = new SalReturnItem();
            item.setProductId(product.getId());
            item.setProductName(productName);
            item.setSpec(spec);
            item.setUnit(unit);
            item.setQuantity(itemRequest.quantity());
            item.setUnitPrice(unitPrice);
            item.setAmount(amount);
            item.setCostPrice(costPrice);
            item.setRemark(itemRequest.remark());
            items.add(item);
            totalQuantity = totalQuantity.add(itemRequest.quantity());
            totalAmount = totalAmount.add(amount);
        }
        return new Built(items, totalQuantity, totalAmount);
    }

    /**
     * 合同明细的含税净单价（扣除折扣率）。
     */
    private BigDecimal effectivePrice(SalContractItem item) {
        BigDecimal price = nz(item.getUnitPrice());
        BigDecimal discount = nz(item.getDiscountRate());
        return price.multiply(BigDecimal.ONE.subtract(discount)).setScale(4, RoundingMode.HALF_UP);
    }

    private List<SalContractItem> contractItems(Long contractId) {
        return contractItemMapper.selectList(Wrappers.<SalContractItem>lambdaQuery()
                .eq(SalContractItem::getContractId, contractId));
    }

    private SalContract requireContract(Long contractId) {
        SalContract contract = contractMapper.selectById(contractId);
        if (contract == null) {
            throw BizException.notFound("合同不存在");
        }
        return contract;
    }

    private void saveItems(Long returnId, List<SalReturnItem> items) {
        for (SalReturnItem item : items) {
            item.setReturnId(returnId);
            itemMapper.insert(item);
        }
    }

    private List<SalReturnItem> loadItems(Long returnId) {
        return itemMapper.selectList(Wrappers.<SalReturnItem>lambdaQuery()
                .eq(SalReturnItem::getReturnId, returnId)
                .orderByAsc(SalReturnItem::getId));
    }

    private SalReturn require(Long id) {
        SalReturn doc = returnMapper.selectById(id);
        if (doc == null) {
            throw BizException.notFound("销售退货单不存在");
        }
        return doc;
    }

    private SalReturn requireAccessible(Long id) {
        SalReturn doc = require(id);
        dataScopeService.assertCanAccess(doc.getEmployeeDeptId(), doc.getCreatedBy());
        return doc;
    }

    private SalReturn requireAccessibleForUpdate(Long id) {
        SalReturn doc = returnMapper.selectOne(Wrappers.<SalReturn>lambdaQuery()
                .eq(SalReturn::getId, id).last("FOR UPDATE"));
        if (doc == null) {
            throw BizException.notFound("销售退货单不存在");
        }
        dataScopeService.assertCanAccess(doc.getEmployeeDeptId(), doc.getCreatedBy());
        return doc;
    }

    public PageResult<RefundView> refunds(String status, Long customerId, Integer current, Integer size) {
        var q = Wrappers.<SalRefund>lambdaQuery();
        if (StringUtils.hasText(status)) {
            q.eq(SalRefund::getStatus, status);
        }
        if (customerId != null) {
            q.eq(SalRefund::getCustomerId, customerId);
        }
        q.orderByDesc(SalRefund::getCreatedAt).orderByDesc(SalRefund::getId);
        long pageNo = current == null || current < 1 ? 1 : current;
        long pageSize = size == null || size < 1 ? 20 : Math.min(size, 200);
        Page<SalRefund> page = refundMapper.selectPage(new Page<>(pageNo, pageSize), q);
        List<SalRefund> records = page.getRecords();
        Map<Long, SalReturn> returns = records.isEmpty() ? Map.of()
                : returnMapper.selectBatchIds(records.stream().map(SalRefund::getReturnId).toList()).stream()
                        .collect(Collectors.toMap(SalReturn::getId, r -> r));
        Set<Long> contractIds = records.stream().map(SalRefund::getContractId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> contractCodes = contractIds.isEmpty() ? Map.of()
                : contractMapper.selectBatchIds(contractIds).stream()
                        .collect(Collectors.toMap(SalContract::getId, SalContract::getCode));
        List<RefundView> views = records.stream().map(r -> {
            SalReturn ret = returns.get(r.getReturnId());
            CrmCustomer customer = customerMapper.selectById(r.getCustomerId());
            return new RefundView(r.getId(), r.getCode(), r.getReturnId(),
                    ret == null ? null : ret.getCode(), r.getContractId(),
                    r.getContractId() == null ? null : contractCodes.get(r.getContractId()),
                    r.getCustomerId(), customer == null ? null : customer.getName(),
                    r.getAmount(), r.getStatus(), r.getRefundedAt(), r.getRemark(), r.getCreatedAt());
        }).toList();
        return new PageResult<>(views, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public void payRefund(Long refundId) {
        SalRefund refund = refundMapper.selectOne(Wrappers.<SalRefund>lambdaQuery()
                .eq(SalRefund::getId, refundId).last("FOR UPDATE"));
        if (refund == null) {
            throw BizException.notFound("退款单不存在");
        }
        if (!SalRefund.PENDING.equals(refund.getStatus())) {
            throw BizException.conflict("该退款单已完成退款");
        }
        refund.setStatus(SalRefund.REFUNDED);
        refund.setRefundedAt(java.time.LocalDateTime.now());
        refund.setRefundedBy(CurrentUser.require().id());
        refundMapper.updateById(refund);
        Long companyId = null;
        if (refund.getContractId() != null) {
            SalContract contract = contractMapper.selectById(refund.getContractId());
            companyId = contract == null ? null : contract.getCompanyId();
        }
        ledgerPostingService.postCustomerRefund(refund, companyId);
    }

    private SalesReturnView toView(SalReturn doc, boolean includeItems) {
        CrmCustomer customer = customerMapper.selectById(doc.getCustomerId());
        InvWarehouse warehouse = warehouseMapper.selectById(doc.getWarehouseId());
        SalContract contract = doc.getContractId() == null ? null : contractMapper.selectById(doc.getContractId());
        List<SalesReturnItemView> items = includeItems
                ? loadItems(doc.getId()).stream().map(this::toItemView).toList()
                : List.of();
        return new SalesReturnView(doc.getId(), doc.getCode(), doc.getCustomerId(),
                customer == null ? null : customer.getName(), doc.getContractId(),
                contract == null ? null : contract.getCode(), doc.getWarehouseId(),
                warehouse == null ? null : warehouse.getName(), doc.getReturnDate(), doc.getStatus(),
                doc.getTotalQuantity(), doc.getTotalAmount(), doc.getReason(), doc.getRemark(),
                doc.getEmployeeName(), doc.getEmployeeNo(), doc.getCreatedAt(), items);
    }

    private SalesReturnItemView toItemView(SalReturnItem item) {
        return new SalesReturnItemView(item.getId(), item.getProductId(), item.getProductName(),
                item.getSpec(), item.getUnit(), item.getQuantity(), item.getUnitPrice(), item.getAmount(),
                item.getRemark());
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }

    private record Built(List<SalReturnItem> items, BigDecimal totalQuantity, BigDecimal totalAmount) {
    }
}
