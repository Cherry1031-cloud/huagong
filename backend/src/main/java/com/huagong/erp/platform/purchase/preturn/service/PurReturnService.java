package com.huagong.erp.platform.purchase.preturn.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import com.huagong.erp.platform.approval.service.ApprovalService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.finance.payable.entity.FinPayable;
import com.huagong.erp.platform.finance.payable.mapper.FinPayableMapper;
import com.huagong.erp.platform.finance.ledger.service.LedgerPostingService;
import com.huagong.erp.platform.finance.period.service.PeriodService;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.inventory.stock.service.StockLedgerService;
import com.huagong.erp.platform.inventory.warehouse.entity.InvWarehouse;
import com.huagong.erp.platform.inventory.warehouse.mapper.InvWarehouseMapper;
import com.huagong.erp.platform.number.service.NumberRuleService;
import com.huagong.erp.platform.purchase.order.entity.PurOrder;
import com.huagong.erp.platform.purchase.order.mapper.PurOrderMapper;
import com.huagong.erp.platform.purchase.preturn.dto.ReturnItemRequest;
import com.huagong.erp.platform.purchase.preturn.dto.ReturnItemView;
import com.huagong.erp.platform.purchase.preturn.dto.ReturnQuery;
import com.huagong.erp.platform.purchase.preturn.dto.ReturnRequest;
import com.huagong.erp.platform.purchase.preturn.dto.ReturnView;
import com.huagong.erp.platform.purchase.preturn.entity.PurReturn;
import com.huagong.erp.platform.purchase.preturn.entity.PurReturnItem;
import com.huagong.erp.platform.purchase.preturn.mapper.PurReturnItemMapper;
import com.huagong.erp.platform.purchase.preturn.mapper.PurReturnMapper;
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
import java.util.List;

@Service
@RequiredArgsConstructor
public class PurReturnService {

    public static final String DRAFT = "DRAFT";
    public static final String CONFIRMED = "CONFIRMED";
    public static final String PENDING_APPROVAL = "PENDING_APPROVAL";
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final PurReturnMapper returnMapper;
    private final PurReturnItemMapper itemMapper;
    private final PurSupplierMapper supplierMapper;
    private final PurOrderMapper orderMapper;
    private final InvProductMapper productMapper;
    private final InvWarehouseMapper warehouseMapper;
    private final FinPayableMapper payableMapper;
    private final NumberRuleService numberRuleService;
    private final StockLedgerService ledgerService;
    private final LedgerPostingService ledgerPostingService;
    private final PeriodService periodService;
    private final ApprovalService approvalService;

    public PageResult<ReturnView> page(ReturnQuery query) {
        var wrapper = Wrappers.<PurReturn>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(PurReturn::getCode, keyword).or().like(PurReturn::getRemark, keyword));
        }
        if (query.getSupplierId() != null) {
            wrapper.eq(PurReturn::getSupplierId, query.getSupplierId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(PurReturn::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(PurReturn::getCreatedAt).orderByDesc(PurReturn::getId);
        Page<PurReturn> page = returnMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords().stream().map(doc -> toView(doc, false)).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    public ReturnView view(Long id) {
        return toView(require(id), true);
    }

    @Transactional
    public Long create(ReturnRequest request) {
        validate(request);
        Built built = buildItems(request);
        PurReturn doc = new PurReturn();
        doc.setCode(numberRuleService.next("PURCHASE_RETURN"));
        doc.setSupplierId(request.supplierId());
        doc.setPurchaseOrderId(request.purchaseOrderId());
        doc.setWarehouseId(request.warehouseId());
        doc.setReturnDate(request.returnDate() == null ? LocalDate.now() : request.returnDate());
        doc.setStatus(DRAFT);
        doc.setTotalQuantity(built.totalQuantity());
        doc.setTotalAmount(built.totalAmount());
        doc.setRemark(request.remark());
        returnMapper.insert(doc);
        saveItems(doc.getId(), built.items());
        return doc.getId();
    }

    @Transactional
    public void update(Long id, ReturnRequest request) {
        PurReturn doc = require(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("只有草稿退货单可以修改");
        }
        validate(request);
        Built built = buildItems(request);
        doc.setSupplierId(request.supplierId());
        doc.setPurchaseOrderId(request.purchaseOrderId());
        doc.setWarehouseId(request.warehouseId());
        doc.setReturnDate(request.returnDate() == null ? LocalDate.now() : request.returnDate());
        doc.setTotalQuantity(built.totalQuantity());
        doc.setTotalAmount(built.totalAmount());
        doc.setRemark(request.remark());
        returnMapper.updateById(doc);
        itemMapper.delete(Wrappers.<PurReturnItem>lambdaQuery().eq(PurReturnItem::getReturnId, id));
        saveItems(id, built.items());
    }

    @Transactional
    public void delete(Long id) {
        PurReturn doc = require(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("只有草稿退货单可以删除");
        }
        returnMapper.deleteById(id);
        itemMapper.delete(Wrappers.<PurReturnItem>lambdaQuery().eq(PurReturnItem::getReturnId, id));
    }

    @Transactional
    public void confirm(Long id) {
        PurReturn doc = require(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("单据已确认或审批中");
        }
        periodService.assertOpen(doc.getReturnDate());
        List<PurReturnItem> items = loadItems(id);
        if (items.isEmpty()) {
            throw BizException.conflict("退货单没有明细");
        }
        Long approvalId = approvalService.start("PURCHASE_RETURN", doc.getId(), doc.getCode(),
                "采购退货审批：" + doc.getCode(), doc.getTotalAmount(), null);
        if (approvalId == null) {
            postConfirm(doc, items);
            return;
        }
        doc.setStatus(PENDING_APPROVAL);
        returnMapper.updateById(doc);
    }

    @EventListener
    public void onApprovalDecided(ApprovalDecidedEvent event) {
        if (!"PURCHASE_RETURN".equals(event.bizType())) {
            return;
        }
        PurReturn doc = returnMapper.selectById(event.bizId());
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
        postConfirm(doc, loadItems(doc.getId()));
    }

    private void postConfirm(PurReturn doc, List<PurReturnItem> items) {
        periodService.assertOpen(doc.getReturnDate());
        BigDecimal totalCost = ZERO;
        for (PurReturnItem item : items) {
            BigDecimal unitCost = ledgerService.decrease(item.getProductId(), doc.getWarehouseId(),
                    item.getQuantity(), item.getUnitPrice(), "PURCHASE_RETURN", doc.getId(), doc.getCode());
            totalCost = totalCost.add(unitCost.multiply(item.getQuantity()));
        }
        adjustPayable(doc);
        doc.setStatus(CONFIRMED);
        returnMapper.updateById(doc);
        ledgerPostingService.postPurchaseReturn(doc, totalCost);
    }

    private void adjustPayable(PurReturn doc) {
        if (doc.getPurchaseOrderId() == null) {
            return;
        }
        FinPayable payable = payableMapper.selectOne(Wrappers.<FinPayable>lambdaQuery()
                .eq(FinPayable::getPurchaseOrderId, doc.getPurchaseOrderId())
                .last("limit 1"));
        if (payable == null) {
            throw BizException.conflict("采购订单尚未生成应付账款，无法冲减");
        }
        BigDecimal total = payable.getTotalAmount() == null ? ZERO : payable.getTotalAmount();
        BigDecimal paid = payable.getPaidAmount() == null ? ZERO : payable.getPaidAmount();
        BigDecimal newTotal = total.subtract(doc.getTotalAmount());
        if (newTotal.compareTo(paid) < 0) {
            throw BizException.conflict("退货金额超过未付金额，请先与供应商对账");
        }
        payable.setTotalAmount(newTotal);
        payable.setStatus(paid.compareTo(newTotal) >= 0 ? "PAID"
                : paid.signum() > 0 ? "PARTIAL" : "UNPAID");
        payableMapper.updateById(payable);
    }

    private void validate(ReturnRequest request) {
        if (supplierMapper.selectById(request.supplierId()) == null) {
            throw BizException.badRequest("供应商不存在");
        }
        if (warehouseMapper.selectById(request.warehouseId()) == null) {
            throw BizException.badRequest("仓库不存在");
        }
        if (request.purchaseOrderId() != null) {
            PurOrder order = orderMapper.selectById(request.purchaseOrderId());
            if (order == null) {
                throw BizException.badRequest("采购订单不存在");
            }
            if (!order.getSupplierId().equals(request.supplierId())) {
                throw BizException.badRequest("采购订单不属于该供应商");
            }
        }
    }

    private Built buildItems(ReturnRequest request) {
        List<PurReturnItem> items = new ArrayList<>();
        BigDecimal totalQuantity = ZERO;
        BigDecimal totalAmount = ZERO;
        for (ReturnItemRequest itemRequest : request.items()) {
            InvProduct product = productMapper.selectById(itemRequest.productId());
            if (product == null) {
                throw BizException.badRequest("产品不存在");
            }
            BigDecimal quantity = itemRequest.quantity();
            BigDecimal unitPrice = itemRequest.unitPrice() == null ? product.getPurchasePrice() : itemRequest.unitPrice();
            if (unitPrice == null) {
                unitPrice = ZERO;
            }
            BigDecimal amount = quantity.multiply(unitPrice).setScale(4, RoundingMode.HALF_UP);
            PurReturnItem item = new PurReturnItem();
            item.setProductId(product.getId());
            item.setProductName(product.getName());
            item.setUnit(product.getUnit());
            item.setQuantity(quantity);
            item.setUnitPrice(unitPrice);
            item.setAmount(amount);
            item.setRemark(itemRequest.remark());
            items.add(item);
            totalQuantity = totalQuantity.add(quantity);
            totalAmount = totalAmount.add(amount);
        }
        return new Built(items, totalQuantity, totalAmount);
    }

    private void saveItems(Long returnId, List<PurReturnItem> items) {
        for (PurReturnItem item : items) {
            item.setReturnId(returnId);
            itemMapper.insert(item);
        }
    }

    private List<PurReturnItem> loadItems(Long returnId) {
        return itemMapper.selectList(Wrappers.<PurReturnItem>lambdaQuery()
                .eq(PurReturnItem::getReturnId, returnId)
                .orderByAsc(PurReturnItem::getId));
    }

    private PurReturn require(Long id) {
        PurReturn doc = returnMapper.selectById(id);
        if (doc == null) {
            throw BizException.notFound("采购退货单不存在");
        }
        return doc;
    }

    private ReturnView toView(PurReturn doc, boolean includeItems) {
        PurSupplier supplier = supplierMapper.selectById(doc.getSupplierId());
        InvWarehouse warehouse = warehouseMapper.selectById(doc.getWarehouseId());
        PurOrder order = doc.getPurchaseOrderId() == null ? null : orderMapper.selectById(doc.getPurchaseOrderId());
        List<ReturnItemView> items = includeItems
                ? loadItems(doc.getId()).stream().map(this::toItemView).toList()
                : List.of();
        return new ReturnView(doc.getId(), doc.getCode(), doc.getSupplierId(),
                supplier == null ? null : supplier.getName(), doc.getPurchaseOrderId(),
                order == null ? null : order.getCode(), doc.getWarehouseId(),
                warehouse == null ? null : warehouse.getName(), doc.getReturnDate(), doc.getStatus(),
                doc.getTotalQuantity(), doc.getTotalAmount(), doc.getRemark(), doc.getCreatedAt(), items);
    }

    private ReturnItemView toItemView(PurReturnItem item) {
        return new ReturnItemView(item.getId(), item.getProductId(), item.getProductName(), item.getUnit(),
                item.getQuantity(), item.getUnitPrice(), item.getAmount(), item.getRemark());
    }

    private record Built(List<PurReturnItem> items, BigDecimal totalQuantity, BigDecimal totalAmount) {
    }
}
