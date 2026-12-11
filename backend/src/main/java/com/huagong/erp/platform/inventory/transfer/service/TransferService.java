package com.huagong.erp.platform.inventory.transfer.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.inventory.location.entity.InvLocation;
import com.huagong.erp.platform.inventory.location.mapper.InvLocationMapper;
import com.huagong.erp.platform.inventory.location.service.LocationStockService;
import com.huagong.erp.platform.finance.period.service.PeriodService;
import com.huagong.erp.platform.inventory.batch.entity.InvStockBatch;
import com.huagong.erp.platform.inventory.batch.service.StockBatchService;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.inventory.stock.service.StockLedgerService;
import com.huagong.erp.platform.inventory.transfer.dto.TransferItemRequest;
import com.huagong.erp.platform.inventory.transfer.dto.TransferItemView;
import com.huagong.erp.platform.inventory.transfer.dto.TransferQuery;
import com.huagong.erp.platform.inventory.transfer.dto.TransferRequest;
import com.huagong.erp.platform.inventory.transfer.dto.TransferView;
import com.huagong.erp.platform.inventory.transfer.entity.InvTransfer;
import com.huagong.erp.platform.inventory.transfer.entity.InvTransferItem;
import com.huagong.erp.platform.inventory.transfer.mapper.InvTransferItemMapper;
import com.huagong.erp.platform.inventory.transfer.mapper.InvTransferMapper;
import com.huagong.erp.platform.inventory.warehouse.entity.InvWarehouse;
import com.huagong.erp.platform.inventory.warehouse.mapper.InvWarehouseMapper;
import com.huagong.erp.platform.number.service.NumberRuleService;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import lombok.RequiredArgsConstructor;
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
public class TransferService {

    public static final String DRAFT = "DRAFT";
    public static final String CONFIRMED = "CONFIRMED";

    private final com.huagong.erp.platform.auth.security.DataScopeService dataScopeService;
    private final InvTransferMapper transferMapper;
    private final EmployeeDirectory employeeDirectory;
    private final InvTransferItemMapper itemMapper;
    private final InvProductMapper productMapper;
    private final InvWarehouseMapper warehouseMapper;
    private final NumberRuleService numberRuleService;
    private final StockLedgerService ledgerService;
    private final StockBatchService batchService;
    private final PeriodService periodService;
    private final CompanyService companyService;
    private final InvLocationMapper locationMapper;
    private final com.huagong.erp.platform.inventory.serial.service.SerialNumberService serialNumberService;
    private final LocationStockService locationStockService;
    private final com.huagong.erp.platform.inventory.location.service.StorageCompatibilityService storageCompatibilityService;

    public PageResult<TransferView> page(TransferQuery query) {
        var wrapper = Wrappers.<InvTransfer>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(InvTransfer::getCode, keyword).or().like(InvTransfer::getRemark, keyword));
        }
        if (query.getWarehouseId() != null) {
            wrapper.eq(InvTransfer::getFromWarehouseId, query.getWarehouseId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(InvTransfer::getStatus, query.getStatus());
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(InvTransfer::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(InvTransfer::getEmployeeDeptId, query.getDeptId());
        }
        if (CompanyContext.get() != null) {
            wrapper.eq(InvTransfer::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(InvTransfer::getCompanyId, allowed);
            }
        }
        dataScopeService.apply(wrapper, InvTransfer::getEmployeeDeptId, InvTransfer::getCreatedBy);
        wrapper.orderByDesc(InvTransfer::getCreatedAt).orderByDesc(InvTransfer::getId);

        Page<InvTransfer> page = transferMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords().stream().map(doc -> toView(doc, false)).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    public TransferView view(Long id) {
        return toView(require(id), true);
    }

    @Transactional
    public Long create(TransferRequest request) {
        periodService.assertOpen(request.bizDate());
        Long companyId = companyService.resolveForCreate(request.companyId());
        validateWarehouses(request.fromWarehouseId(), request.toWarehouseId(), companyId);
        Built built = buildItems(request);
        InvTransfer doc = new InvTransfer();
        doc.setCode(numberRuleService.next("TRANSFER"));
        doc.setCompanyId(companyId);
        requireLocation(request.fromLocationId(), request.fromWarehouseId());
        requireLocation(request.toLocationId(), request.toWarehouseId());
        doc.setFromLocationId(request.fromLocationId());
        doc.setToLocationId(request.toLocationId());
        if (request.fromLocationId() != null) {
            doc.setFromLocationId(request.fromLocationId());
        }
        if (request.toLocationId() != null) {
            doc.setToLocationId(request.toLocationId());
        }
        doc.setFromWarehouseId(request.fromWarehouseId());
        doc.setToWarehouseId(request.toWarehouseId());
        Long creatorId = CurrentUser.require().id();
        doc.setCreatedBy(creatorId);
        employeeDirectory.fill(doc, creatorId);
        doc.setBizDate(request.bizDate() == null ? LocalDate.now() : request.bizDate());
        doc.setStatus(DRAFT);
        doc.setTotalQuantity(built.totalQuantity());
        doc.setTotalAmount(built.totalAmount());
        doc.setRemark(request.remark());
        transferMapper.insert(doc);
        saveItems(doc.getId(), built.items());
        return doc.getId();
    }

    @Transactional
    public void update(Long id, TransferRequest request) {
        InvTransfer doc = require(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("只有草稿调拨单可以修改");
        }
        periodService.assertOpen(request.bizDate());
        validateWarehouses(request.fromWarehouseId(), request.toWarehouseId(),
                doc.getCompanyId());
        Built built = buildItems(request);
        requireLocation(request.fromLocationId(), request.fromWarehouseId());
        requireLocation(request.toLocationId(), request.toWarehouseId());
        doc.setFromLocationId(request.fromLocationId());
        doc.setToLocationId(request.toLocationId());
        doc.setFromWarehouseId(request.fromWarehouseId());
        doc.setToWarehouseId(request.toWarehouseId());
        doc.setBizDate(request.bizDate() == null ? LocalDate.now() : request.bizDate());
        doc.setTotalQuantity(built.totalQuantity());
        doc.setTotalAmount(built.totalAmount());
        doc.setRemark(request.remark());
        transferMapper.updateById(doc);
        itemMapper.delete(Wrappers.<InvTransferItem>lambdaQuery().eq(InvTransferItem::getTransferId, id));
        saveItems(id, built.items());
    }

    @Transactional
    public void delete(Long id) {
        InvTransfer doc = require(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("只有草稿调拨单可以删除");
        }
        periodService.assertOpen(doc.getBizDate());
        transferMapper.deleteById(id);
        itemMapper.delete(Wrappers.<InvTransferItem>lambdaQuery().eq(InvTransferItem::getTransferId, id));
    }

    @Transactional
    public void confirm(Long id) {
        InvTransfer doc = requireForUpdate(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("单据已确认");
        }
        periodService.assertOpen(doc.getBizDate());
        for (InvTransferItem item : loadItems(id)) {
            storageCompatibilityService.assertCompatible(item.getProductId(),
                    doc.getFromLocationId(), doc.getFromWarehouseId());
            storageCompatibilityService.assertCompatible(item.getProductId(),
                    doc.getToLocationId(), doc.getToWarehouseId());
            String batchNo = StringUtils.hasText(item.getBatchNo()) ? item.getBatchNo() : null;
            LocalDate productionDate = null;
            LocalDate expiryDate = null;
            if (batchNo != null) {
                InvStockBatch batch = batchService.find(item.getProductId(), doc.getFromWarehouseId(), batchNo);
                if (batch == null) {
                    throw BizException.badRequest("批次不存在");
                }
                if (batch.getQuantity().compareTo(item.getQuantity()) < 0) {
                    throw BizException.conflict("批次库存不足，无法调拨");
                }
                productionDate = batch.getProductionDate();
                expiryDate = batch.getExpiryDate();
                batchService.decrease(item.getProductId(), doc.getFromWarehouseId(), batchNo, item.getQuantity());
                batchService.increase(item.getProductId(), doc.getToWarehouseId(), batchNo,
                        productionDate, expiryDate, item.getQuantity(), batch.getUnitCost());
            } else if (batchService.hasStock(item.getProductId(), doc.getFromWarehouseId())) {
                throw BizException.conflict("该产品存在批次库存，请选择批次后再调拨");
            }
            locationStockService.decrease(item.getProductId(), doc.getFromWarehouseId(),
                    doc.getFromLocationId(), item.getQuantity());
            BigDecimal unitCost = ledgerService.decrease(item.getProductId(), doc.getFromWarehouseId(),
                    item.getQuantity(), item.getUnitPrice(), "STOCK_TRANSFER", doc.getId(), doc.getCode(),
                    batchNo, expiryDate, doc.getFromLocationId());
            ledgerService.increase(item.getProductId(), doc.getToWarehouseId(), item.getQuantity(),
                    item.getUnitPrice(), unitCost, "STOCK_TRANSFER", doc.getId(), doc.getCode(),
                    batchNo, expiryDate, doc.getToLocationId());
            locationStockService.increase(item.getProductId(), doc.getToWarehouseId(),
                    doc.getToLocationId(), item.getQuantity());
            serialNumberService.transfer(item.getProductId(), doc.getFromWarehouseId(),
                    doc.getToWarehouseId(), doc.getId(),
                    com.huagong.erp.platform.inventory.serial.service.SerialNumberService
                            .split(item.getSerialNos()));
        }
        doc.setStatus(CONFIRMED);
        if (transferMapper.updateById(doc) == 0) {
            throw BizException.conflict("单据已被其他操作修改，请刷新后重试");
        }
    }

    private void requireLocation(Long locationId, Long warehouseId) {
        if (locationId == null) {
            return;
        }
        InvLocation location = locationMapper.selectById(locationId);
        if (location == null || !warehouseId.equals(location.getWarehouseId())) {
            throw BizException.badRequest("库位不存在或不属于该仓库");
        }
    }

    private void validateWarehouses(Long fromId, Long toId, Long companyId) {
        if (fromId.equals(toId)) {
            throw BizException.badRequest("调出仓库与调入仓库不能相同");
        }
        InvWarehouse from = warehouseMapper.selectById(fromId);
        InvWarehouse to = warehouseMapper.selectById(toId);
        if (from == null) {
            throw BizException.badRequest("调出仓库不存在");
        }
        if (to == null) {
            throw BizException.badRequest("调入仓库不存在");
        }
        if (companyId != null && ((from.getCompanyId() != null
                && !companyId.equals(from.getCompanyId()))
                || (to.getCompanyId() != null && !companyId.equals(to.getCompanyId())))) {
            throw BizException.badRequest("调拨仓库不属于当前公司");
        }
    }

    private Built buildItems(TransferRequest request) {
        List<InvTransferItem> items = new ArrayList<>();
        BigDecimal totalQuantity = BigDecimal.ZERO;
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (TransferItemRequest itemRequest : request.items()) {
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

            InvTransferItem item = new InvTransferItem();
            item.setProductId(product.getId());
            item.setProductName(product.getName());
            item.setBatchNo(StringUtils.hasText(itemRequest.batchNo()) ? itemRequest.batchNo().trim() : null);
            item.setSerialNos(serialNumberService.normalize(itemRequest.serialNos(), quantity));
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

    private void saveItems(Long docId, List<InvTransferItem> items) {
        for (InvTransferItem item : items) {
            item.setTransferId(docId);
            itemMapper.insert(item);
        }
    }

    private List<InvTransferItem> loadItems(Long docId) {
        return itemMapper.selectList(Wrappers.<InvTransferItem>lambdaQuery()
                .eq(InvTransferItem::getTransferId, docId)
                .orderByAsc(InvTransferItem::getId));
    }

    private InvTransfer requireForUpdate(Long id) {
        InvTransfer doc = transferMapper.selectOne(Wrappers.<InvTransfer>lambdaQuery()
                .eq(InvTransfer::getId, id).last("FOR UPDATE"));
        if (doc == null) {
            throw BizException.notFound("调拨单不存在");
        }
        return doc;
    }

    private InvTransfer require(Long id) {
        InvTransfer doc = transferMapper.selectById(id);
        if (doc == null) {
            throw BizException.notFound("调拨单不存在");
        }
        return doc;
    }

    private TransferView toView(InvTransfer doc, boolean includeItems) {
        InvWarehouse from = warehouseMapper.selectById(doc.getFromWarehouseId());
        InvWarehouse to = warehouseMapper.selectById(doc.getToWarehouseId());
        List<TransferItemView> items = includeItems
                ? loadItems(doc.getId()).stream().map(this::toItemView).toList()
                : List.of();
        return new TransferView(
                doc.getId(), doc.getCode(),
                doc.getFromWarehouseId(), from == null ? null : from.getName(),
                doc.getToWarehouseId(), to == null ? null : to.getName(),
                doc.getBizDate(), doc.getStatus(), doc.getTotalQuantity(), doc.getTotalAmount(),
                doc.getRemark(), doc.getEmployeeName(), doc.getEmployeeNo(), doc.getCreatedAt(), items);
    }

    private TransferItemView toItemView(InvTransferItem item) {
        return new TransferItemView(item.getId(), item.getProductId(), item.getProductName(),
                item.getBatchNo(), item.getSerialNos(), item.getUnit(),
                item.getQuantity(), item.getUnitPrice(), item.getAmount(), item.getRemark());
    }

    private record Built(List<InvTransferItem> items, BigDecimal totalQuantity, BigDecimal totalAmount) {
    }
}
