package com.huagong.erp.platform.inventory.stock.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.finance.period.service.PeriodService;
import com.huagong.erp.platform.inventory.batch.service.StockBatchService;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.inventory.serial.service.SerialNumberService;
import com.huagong.erp.platform.inventory.stock.dto.StockDocumentRequest;
import com.huagong.erp.platform.inventory.stock.dto.StockDocumentView;
import com.huagong.erp.platform.inventory.stock.dto.StockItemRequest;
import com.huagong.erp.platform.inventory.stock.dto.StockItemView;
import com.huagong.erp.platform.inventory.stock.dto.StockQuery;
import com.huagong.erp.platform.inventory.location.entity.InvLocation;
import com.huagong.erp.platform.inventory.location.mapper.InvLocationMapper;
import com.huagong.erp.platform.inventory.location.service.LocationStockService;
import com.huagong.erp.platform.inventory.stock.entity.InvStockIn;
import com.huagong.erp.platform.inventory.stock.entity.InvStockInItem;
import com.huagong.erp.platform.inventory.stock.mapper.InvStockInItemMapper;
import com.huagong.erp.platform.inventory.stock.mapper.InvStockInMapper;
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
public class StockInService {

    public static final String DRAFT = "DRAFT";
    public static final String CONFIRMED = "CONFIRMED";

    private final com.huagong.erp.platform.auth.security.DataScopeService dataScopeService;
    private final InvStockInMapper stockInMapper;
    private final EmployeeDirectory employeeDirectory;
    private final InvStockInItemMapper itemMapper;
    private final InvProductMapper productMapper;
    private final InvWarehouseMapper warehouseMapper;
    private final NumberRuleService numberRuleService;
    private final StockLedgerService ledgerService;
    private final StockBatchService batchService;
    private final PeriodService periodService;
    private final CompanyService companyService;
    private final InvLocationMapper locationMapper;
    private final LocationStockService locationStockService;
    private final com.huagong.erp.platform.inventory.location.service.StorageCompatibilityService storageCompatibilityService;
    private final SerialNumberService serialNumberService;

    public PageResult<StockDocumentView> page(StockQuery query) {
        var wrapper = Wrappers.<InvStockIn>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(InvStockIn::getCode, keyword).or().like(InvStockIn::getRemark, keyword));
        }
        if (query.getWarehouseId() != null) {
            wrapper.eq(InvStockIn::getWarehouseId, query.getWarehouseId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(InvStockIn::getStatus, query.getStatus());
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(InvStockIn::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(InvStockIn::getEmployeeDeptId, query.getDeptId());
        }
        if (CompanyContext.get() != null) {
            wrapper.eq(InvStockIn::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(InvStockIn::getCompanyId, allowed);
            }
        }
        dataScopeService.apply(wrapper, InvStockIn::getEmployeeDeptId, InvStockIn::getCreatedBy);
        wrapper.orderByDesc(InvStockIn::getCreatedAt).orderByDesc(InvStockIn::getId);

        Page<InvStockIn> page = stockInMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords().stream().map(doc -> toView(doc, false)).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    public StockDocumentView view(Long id) {
        return toView(require(id), true);
    }

    @Transactional
    public Long create(StockDocumentRequest request) {
        periodService.assertOpen(request.bizDate());
        InvWarehouse warehouse = requireWarehouse(request.warehouseId());
        Long companyId = companyService.resolveForCreate(request.companyId());
        requireCompanyWarehouse(warehouse, companyId);
        Built built = buildItems(request);
        InvStockIn doc = new InvStockIn();
        doc.setCode(numberRuleService.next("STOCK_IN"));
        doc.setCompanyId(companyId);
        requireLocation(request.locationId(), warehouse.getId());
        doc.setLocationId(request.locationId());
        doc.setWarehouseId(warehouse.getId());
        Long creatorId = CurrentUser.require().id();
        doc.setCreatedBy(creatorId);
        employeeDirectory.fill(doc, creatorId);
        doc.setBizDate(request.bizDate() == null ? LocalDate.now() : request.bizDate());
        doc.setStatus(DRAFT);
        doc.setTotalQuantity(built.totalQuantity());
        doc.setTotalAmount(built.totalAmount());
        doc.setRemark(request.remark());
        stockInMapper.insert(doc);
        saveItems(doc.getId(), built.items());
        return doc.getId();
    }

    @Transactional
    public void update(Long id, StockDocumentRequest request) {
        InvStockIn doc = require(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("只有草稿入库单可以修改");
        }
        periodService.assertOpen(request.bizDate());
        InvWarehouse warehouse = requireWarehouse(request.warehouseId());
        requireCompanyWarehouse(warehouse, doc.getCompanyId());
        Built built = buildItems(request);
        requireLocation(request.locationId(), request.warehouseId());
        doc.setLocationId(request.locationId());
        doc.setWarehouseId(request.warehouseId());
        doc.setBizDate(request.bizDate() == null ? LocalDate.now() : request.bizDate());
        doc.setTotalQuantity(built.totalQuantity());
        doc.setTotalAmount(built.totalAmount());
        doc.setRemark(request.remark());
        stockInMapper.updateById(doc);
        itemMapper.delete(Wrappers.<InvStockInItem>lambdaQuery().eq(InvStockInItem::getStockInId, id));
        saveItems(id, built.items());
    }

    @Transactional
    public void delete(Long id) {
        InvStockIn doc = require(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("只有草稿入库单可以删除");
        }
        periodService.assertOpen(doc.getBizDate());
        stockInMapper.deleteById(id);
        itemMapper.delete(Wrappers.<InvStockInItem>lambdaQuery().eq(InvStockInItem::getStockInId, id));
    }

    @Transactional
    public void confirm(Long id) {
        InvStockIn doc = requireForUpdate(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("单据已确认");
        }
        periodService.assertOpen(doc.getBizDate());
        for (InvStockInItem item : loadItems(id)) {
            storageCompatibilityService.assertCompatible(item.getProductId(),
                    doc.getLocationId(), doc.getWarehouseId());
            if (StringUtils.hasText(item.getBatchNo())) {
                batchService.increase(item.getProductId(), doc.getWarehouseId(), item.getBatchNo(),
                        item.getProductionDate(), item.getExpiryDate(), item.getQuantity(),
                        item.getUnitPrice());
            }
            serialNumberService.inbound(doc.getCompanyId(), item.getProductId(), doc.getWarehouseId(),
                    item.getBatchNo(), doc.getId(), SerialNumberService.split(item.getSerialNos()));
            ledgerService.increase(item.getProductId(), doc.getWarehouseId(), item.getQuantity(),
                    item.getUnitPrice(), "STOCK_IN", doc.getId(), doc.getCode(),
                    item.getBatchNo(), item.getExpiryDate(), doc.getLocationId());
            locationStockService.increase(item.getProductId(), doc.getWarehouseId(),
                    doc.getLocationId(), item.getQuantity());
        }
        doc.setStatus(CONFIRMED);
        if (stockInMapper.updateById(doc) == 0) {
            throw BizException.conflict("单据已被其他操作修改，请刷新后重试");
        }
    }

    private Built buildItems(StockDocumentRequest request) {
        List<InvStockInItem> items = new ArrayList<>();
        BigDecimal totalQuantity = BigDecimal.ZERO;
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (StockItemRequest itemRequest : request.items()) {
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

            if ((itemRequest.productionDate() != null || itemRequest.expiryDate() != null)
                    && !StringUtils.hasText(itemRequest.batchNo())) {
                throw BizException.badRequest("填写生产日期或到期日期时必须填写批号");
            }

            InvStockInItem item = new InvStockInItem();
            item.setProductId(product.getId());
            item.setProductName(product.getName());
            item.setBatchNo(StringUtils.hasText(itemRequest.batchNo()) ? itemRequest.batchNo().trim() : null);
            item.setSerialNos(serialNumberService.normalize(itemRequest.serialNos(), quantity));
            item.setProductionDate(itemRequest.productionDate());
            item.setExpiryDate(itemRequest.expiryDate());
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

    private void saveItems(Long docId, List<InvStockInItem> items) {
        for (InvStockInItem item : items) {
            item.setStockInId(docId);
            itemMapper.insert(item);
        }
    }

    private List<InvStockInItem> loadItems(Long docId) {
        return itemMapper.selectList(Wrappers.<InvStockInItem>lambdaQuery()
                .eq(InvStockInItem::getStockInId, docId)
                .orderByAsc(InvStockInItem::getId));
    }

    private InvStockIn requireForUpdate(Long id) {
        InvStockIn doc = stockInMapper.selectOne(Wrappers.<InvStockIn>lambdaQuery()
                .eq(InvStockIn::getId, id).last("FOR UPDATE"));
        if (doc == null) {
            throw BizException.notFound("入库单不存在");
        }
        return doc;
    }

    private InvStockIn require(Long id) {
        InvStockIn doc = stockInMapper.selectById(id);
        if (doc == null) {
            throw BizException.notFound("入库单不存在");
        }
        return doc;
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

    private void requireCompanyWarehouse(InvWarehouse warehouse, Long companyId) {
        if (companyId != null && warehouse.getCompanyId() != null
                && !companyId.equals(warehouse.getCompanyId())) {
            throw BizException.badRequest("仓库不属于当前公司");
        }
    }

    private InvWarehouse requireWarehouse(Long id) {
        InvWarehouse warehouse = warehouseMapper.selectById(id);
        if (warehouse == null) {
            throw BizException.badRequest("仓库不存在");
        }
        return warehouse;
    }

    private StockDocumentView toView(InvStockIn doc, boolean includeItems) {
        InvWarehouse warehouse = warehouseMapper.selectById(doc.getWarehouseId());
        List<StockItemView> items = includeItems
                ? loadItems(doc.getId()).stream().map(this::toItemView).toList()
                : List.of();
        InvLocation location = doc.getLocationId() == null
                ? null : locationMapper.selectById(doc.getLocationId());
        return new StockDocumentView(
                doc.getId(), doc.getCode(), doc.getWarehouseId(),
                warehouse == null ? null : warehouse.getName(),
                null, null,
                doc.getLocationId(), location == null ? null : location.getName(),
                doc.getBizDate(), doc.getStatus(), doc.getTotalQuantity(), doc.getTotalAmount(),
                doc.getRemark(), doc.getEmployeeName(), doc.getEmployeeNo(), doc.getCreatedAt(), items);
    }

    private StockItemView toItemView(InvStockInItem item) {
        return new StockItemView(item.getId(), item.getProductId(), item.getProductName(),
                item.getBatchNo(), SerialNumberService.split(item.getSerialNos()),
                item.getProductionDate(), item.getExpiryDate(), item.getUnit(),
                item.getQuantity(), item.getUnitPrice(), item.getAmount(), item.getRemark());
    }

    private record Built(List<InvStockInItem> items, BigDecimal totalQuantity, BigDecimal totalAmount) {
    }
}
