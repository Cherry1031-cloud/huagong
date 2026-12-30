package com.huagong.erp.platform.purchase.order.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import com.huagong.erp.platform.approval.service.ApprovalService;
import com.huagong.erp.platform.finance.payable.service.PayableService;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.inventory.stock.dto.StockDocumentRequest;
import com.huagong.erp.platform.inventory.stock.dto.StockDocumentView;
import com.huagong.erp.platform.inventory.stock.dto.StockItemRequest;
import com.huagong.erp.platform.inventory.stock.service.StockInService;
import com.huagong.erp.platform.number.service.NumberRuleService;
import com.huagong.erp.platform.purchase.order.dto.OrderItemRequest;
import com.huagong.erp.platform.purchase.order.dto.OrderItemView;
import com.huagong.erp.platform.purchase.order.dto.OrderQuery;
import com.huagong.erp.platform.purchase.order.dto.OrderRequest;
import com.huagong.erp.platform.purchase.order.dto.OrderView;
import com.huagong.erp.platform.purchase.order.dto.ReceiveItemRequest;
import com.huagong.erp.platform.purchase.order.dto.ReceiveRequest;
import com.huagong.erp.platform.purchase.order.entity.PurOrder;
import com.huagong.erp.platform.purchase.order.entity.PurOrderItem;
import com.huagong.erp.platform.purchase.order.mapper.PurOrderItemMapper;
import com.huagong.erp.platform.purchase.order.mapper.PurOrderMapper;
import com.huagong.erp.platform.purchase.supplier.entity.PurSupplier;
import com.huagong.erp.platform.purchase.supplier.mapper.PurSupplierMapper;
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

@Service
@RequiredArgsConstructor
public class OrderService {

    public static final String DRAFT = "DRAFT";
    public static final String CONFIRMED = "CONFIRMED";
    public static final String PENDING_APPROVAL = "PENDING_APPROVAL";
    public static final String PARTIALLY_RECEIVED = "PARTIALLY_RECEIVED";
    public static final String RECEIVED = "RECEIVED";
    public static final String CANCELLED = "CANCELLED";

    private final PurOrderMapper orderMapper;
    private final PurOrderItemMapper itemMapper;
    private final PurSupplierMapper supplierMapper;
    private final EmployeeDirectory employeeDirectory;
    private final InvProductMapper productMapper;
    private final NumberRuleService numberRuleService;
    private final StockInService stockInService;
    private final PayableService payableService;
    private final ApprovalService approvalService;
    private final CompanyService companyService;
    private final com.huagong.erp.platform.auth.security.DataScopeService dataScopeService;

    public PageResult<OrderView> page(OrderQuery query) {
        var wrapper = Wrappers.<PurOrder>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(PurOrder::getCode, keyword).or().like(PurOrder::getRemark, keyword));
        }
        if (query.getSupplierId() != null) {
            wrapper.eq(PurOrder::getSupplierId, query.getSupplierId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(PurOrder::getStatus, query.getStatus());
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(PurOrder::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(PurOrder::getEmployeeDeptId, query.getDeptId());
        }
        if (CompanyContext.get() != null) {
            companyService.assertAccess(CompanyContext.get());
            wrapper.eq(PurOrder::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(PurOrder::getCompanyId, allowed);
            }
        }
        dataScopeService.apply(wrapper, PurOrder::getEmployeeDeptId, PurOrder::getCreatedBy);
        wrapper.orderByDesc(PurOrder::getCreatedAt).orderByDesc(PurOrder::getId);

        Page<PurOrder> page = orderMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords().stream().map(order -> toView(order, false)).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    public OrderView view(Long id) {
        return toView(requireVisible(id), true);
    }

    @Transactional
    public Long create(OrderRequest request) {
        requireSupplier(request.supplierId());
        Built built = buildItems(request);
        PurOrder order = new PurOrder();
        order.setCode(numberRuleService.next("PURCHASE_ORDER"));
        order.setSupplierId(request.supplierId());
        order.setCompanyId(companyService.resolveForCreate(request.companyId()));
        Long creatorId = CurrentUser.require().id();
        order.setCreatedBy(creatorId);
        employeeDirectory.fill(order, creatorId);
        order.setOrderDate(request.orderDate() == null ? LocalDate.now() : request.orderDate());
        order.setExpectedDate(request.expectedDate());
        order.setStatus(DRAFT);
        order.setTotalQuantity(built.totalQuantity());
        order.setTotalAmount(built.totalAmount());
        order.setRemark(request.remark());
        orderMapper.insert(order);
        saveItems(order.getId(), built.items());
        return order.getId();
    }

    @Transactional
    public void update(Long id, OrderRequest request) {
        PurOrder order = requireVisible(id);
        if (!DRAFT.equals(order.getStatus())) {
            throw BizException.conflict("只有草稿采购订单可以修改");
        }
        requireSupplier(request.supplierId());
        Built built = buildItems(request);
        order.setSupplierId(request.supplierId());
        order.setOrderDate(request.orderDate() == null ? LocalDate.now() : request.orderDate());
        order.setExpectedDate(request.expectedDate());
        order.setTotalQuantity(built.totalQuantity());
        order.setTotalAmount(built.totalAmount());
        order.setRemark(request.remark());
        orderMapper.updateById(order);
        itemMapper.delete(Wrappers.<PurOrderItem>lambdaQuery().eq(PurOrderItem::getOrderId, id));
        saveItems(id, built.items());
    }

    @Transactional
    public void delete(Long id) {
        PurOrder order = requireVisible(id);
        if (!DRAFT.equals(order.getStatus())) {
            throw BizException.conflict("只有草稿采购订单可以删除");
        }
        orderMapper.deleteById(id);
        itemMapper.delete(Wrappers.<PurOrderItem>lambdaQuery().eq(PurOrderItem::getOrderId, id));
    }

    @Transactional
    public void confirm(Long id) {
        PurOrder order = requireVisible(id);
        if (!DRAFT.equals(order.getStatus())) {
            throw BizException.conflict("只有草稿采购订单可以确认");
        }
        Long approvalId = approvalService.start("PURCHASE_ORDER", order.getId(), order.getCode(),
                "采购订单审批：" + order.getCode(), order.getTotalAmount(), null);
        order.setStatus(approvalId == null ? CONFIRMED : PENDING_APPROVAL);
        orderMapper.updateById(order);
    }

    @EventListener
    @Transactional
    public void onApprovalDecided(ApprovalDecidedEvent event) {
        if (!"PURCHASE_ORDER".equals(event.bizType())) {
            return;
        }
        PurOrder order = orderMapper.selectById(event.bizId());
        if (order == null || !PENDING_APPROVAL.equals(order.getStatus())) {
            return;
        }
        order.setStatus(event.approved() ? CONFIRMED : DRAFT);
        if (!event.approved() && event.comment() != null) {
            order.setRemark(event.comment());
        }
        orderMapper.updateById(order);
    }

    @Transactional
    public void withdraw(Long id) {
        PurOrder order = requireVisible(id);
        if (!PENDING_APPROVAL.equals(order.getStatus())) {
            throw BizException.conflict("只有审批中的采购订单可以撤回");
        }
        approvalService.cancel("PURCHASE_ORDER", order.getId());
        order.setStatus(DRAFT);
        orderMapper.updateById(order);
    }

    @Transactional
    public void cancel(Long id) {
        PurOrder order = requireVisible(id);
        if (PENDING_APPROVAL.equals(order.getStatus())) {
            throw BizException.conflict("审批中的采购订单不能取消");
        }
        if (PARTIALLY_RECEIVED.equals(order.getStatus())) {
            throw BizException.conflict("已部分入库的采购订单不能取消");
        }
        if (RECEIVED.equals(order.getStatus()) || CANCELLED.equals(order.getStatus())) {
            throw BizException.conflict("当前状态不能取消");
        }
        order.setStatus(CANCELLED);
        orderMapper.updateById(order);
    }

    @Transactional
    public String receive(Long id, ReceiveRequest request) {
        PurOrder order = requireForUpdateVisible(id);
        if (!CONFIRMED.equals(order.getStatus()) && !PARTIALLY_RECEIVED.equals(order.getStatus())) {
            throw BizException.conflict("当前采购订单状态不允许入库");
        }
        List<PurOrderItem> items = loadItems(id);
        if (items.isEmpty()) {
            throw BizException.conflict("采购订单没有明细，无法入库");
        }
        Map<Long, PurOrderItem> byId = new HashMap<>();
        items.forEach(item -> byId.put(item.getId(), item));

        boolean explicit = request.items() != null && !request.items().isEmpty();
        Map<Long, BigDecimal> requested = new HashMap<>();
        if (explicit) {
            for (ReceiveItemRequest item : request.items()) {
                if (!byId.containsKey(item.orderItemId())) {
                    throw BizException.badRequest("采购明细不存在");
                }
                requested.merge(item.orderItemId(), item.quantity(), BigDecimal::add);
            }
        }

        List<StockItemRequest> stockItems = new ArrayList<>();
        boolean allReceived = true;
        for (PurOrderItem item : items) {
            BigDecimal received = item.getReceivedQuantity() == null ? BigDecimal.ZERO : item.getReceivedQuantity();
            BigDecimal remaining = item.getQuantity().subtract(received);
            BigDecimal receiveQty = explicit ? requested.getOrDefault(item.getId(), BigDecimal.ZERO) : remaining;
            if (receiveQty.signum() == 0) {
                if (remaining.signum() > 0) {
                    allReceived = false;
                }
                continue;
            }
            if (receiveQty.compareTo(remaining) > 0) {
                throw BizException.conflict("入库数量超过未入库数量：" + item.getProductName());
            }
            stockItems.add(new StockItemRequest(item.getProductId(), receiveQty, item.getUnitPrice(),
                    null, null, null, null, "采购入库"));
            BigDecimal newReceived = received.add(receiveQty);
            item.setReceivedQuantity(newReceived);
            if (itemMapper.updateById(item) == 0) {
                throw BizException.conflict("采购明细已被其他操作修改，请刷新后重试");
            }
            if (newReceived.compareTo(item.getQuantity()) < 0) {
                allReceived = false;
            }
        }
        if (stockItems.isEmpty()) {
            throw BizException.conflict("没有可入库的采购明细");
        }

        Long stockInId = stockInService.create(new StockDocumentRequest(
                request.warehouseId(), null, null, order.getCompanyId(), LocalDate.now(),
                "采购订单 " + order.getCode(), stockItems));
        StockDocumentView stockIn = stockInService.view(stockInId);
        stockInService.confirm(stockInId);
        BigDecimal receiptAmount = stockItems.stream()
                .map(item -> item.quantity().multiply(
                        item.unitPrice() == null ? BigDecimal.ZERO : item.unitPrice()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP);
        payableService.addForReceipt(order, receiptAmount);

        order.setStatus(allReceived ? RECEIVED : PARTIALLY_RECEIVED);
        order.setStockInId(stockInId);
        order.setStockInCode(stockIn.code());
        if (orderMapper.updateById(order) == 0) {
            throw BizException.conflict("采购订单已被其他操作修改，请刷新后重试");
        }
        return stockIn.code();
    }

    private PurSupplier requireSupplier(Long id) {
        PurSupplier supplier = supplierMapper.selectById(id);
        if (supplier == null) {
            throw BizException.badRequest("供应商不存在");
        }
        return supplier;
    }

    private Built buildItems(OrderRequest request) {
        List<PurOrderItem> items = new ArrayList<>();
        BigDecimal totalQuantity = BigDecimal.ZERO;
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (OrderItemRequest itemRequest : request.items()) {
            InvProduct product = productMapper.selectById(itemRequest.productId());
            if (product == null) {
                throw BizException.badRequest("产品不存在");
            }
            BigDecimal quantity = itemRequest.quantity();
            BigDecimal unitPrice = itemRequest.unitPrice() == null ? product.getPurchasePrice() : itemRequest.unitPrice();
            if (unitPrice == null) {
                unitPrice = BigDecimal.ZERO;
            }
            BigDecimal amount = quantity.multiply(unitPrice).setScale(4, RoundingMode.HALF_UP);

            PurOrderItem item = new PurOrderItem();
            item.setProductId(product.getId());
            item.setProductName(product.getName());
            item.setUnit(product.getUnit());
            item.setQuantity(quantity);
            item.setReceivedQuantity(BigDecimal.ZERO);
            item.setUnitPrice(unitPrice);
            item.setAmount(amount);
            item.setRemark(itemRequest.remark());
            items.add(item);

            totalQuantity = totalQuantity.add(quantity);
            totalAmount = totalAmount.add(amount);
        }
        return new Built(items, totalQuantity, totalAmount);
    }

    private void saveItems(Long orderId, List<PurOrderItem> items) {
        for (PurOrderItem item : items) {
            item.setOrderId(orderId);
            itemMapper.insert(item);
        }
    }

    private List<PurOrderItem> loadItems(Long orderId) {
        return itemMapper.selectList(Wrappers.<PurOrderItem>lambdaQuery()
                .eq(PurOrderItem::getOrderId, orderId)
                .orderByAsc(PurOrderItem::getId));
    }

    private PurOrder requireVisible(Long id) {
        PurOrder order = require(id);
        companyService.assertAccess(order.getCompanyId());
        dataScopeService.assertCanAccess(order.getEmployeeDeptId(), order.getCreatedBy());
        return order;
    }

    private PurOrder requireForUpdateVisible(Long id) {
        PurOrder order = orderMapper.selectOne(Wrappers.<PurOrder>lambdaQuery()
                .eq(PurOrder::getId, id).last("FOR UPDATE"));
        if (order == null) {
            throw BizException.notFound("采购订单不存在");
        }
        companyService.assertAccess(order.getCompanyId());
        dataScopeService.assertCanAccess(order.getEmployeeDeptId(), order.getCreatedBy());
        return order;
    }

    private PurOrder require(Long id) {
        PurOrder order = orderMapper.selectById(id);
        if (order == null) {
            throw BizException.notFound("采购订单不存在");
        }
        return order;
    }

    private OrderView toView(PurOrder order, boolean includeItems) {
        PurSupplier supplier = supplierMapper.selectById(order.getSupplierId());
        List<OrderItemView> items = includeItems
                ? loadItems(order.getId()).stream().map(this::toItemView).toList()
                : List.of();
        return new OrderView(
                order.getId(), order.getCode(), order.getSupplierId(),
                supplier == null ? null : supplier.getName(),
                order.getOrderDate(), order.getExpectedDate(), order.getStatus(),
                order.getTotalQuantity(), order.getTotalAmount(),
                order.getStockInId(), order.getStockInCode(), order.getRemark(),
                order.getEmployeeName(), order.getEmployeeNo(),
                order.getCreatedAt(), items);
    }

    private OrderItemView toItemView(PurOrderItem item) {
        return new OrderItemView(item.getId(), item.getProductId(), item.getProductName(), item.getUnit(),
                item.getQuantity(),
                item.getReceivedQuantity() == null ? BigDecimal.ZERO : item.getReceivedQuantity(),
                item.getUnitPrice(), item.getAmount(), item.getRemark());
    }

    private record Built(List<PurOrderItem> items, BigDecimal totalQuantity, BigDecimal totalAmount) {
    }
}
