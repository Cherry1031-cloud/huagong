package com.huagong.erp.platform.inventory.stock.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.crm.credit.service.CreditService;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.finance.period.service.PeriodService;
import com.huagong.erp.platform.inventory.batch.entity.InvStockBatch;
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
import com.huagong.erp.platform.inventory.stock.entity.InvStockOut;
import com.huagong.erp.platform.inventory.stock.entity.InvStockOutItem;
import com.huagong.erp.platform.inventory.stock.mapper.InvStockOutItemMapper;
import com.huagong.erp.platform.inventory.stock.mapper.InvStockOutMapper;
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
public class StockOutService {

    public static final String DRAFT = "DRAFT";
    public static final String CONFIRMED = "CONFIRMED";

    private final com.huagong.erp.platform.auth.security.DataScopeService dataScopeService;
    private final InvStockOutMapper stockOutMapper;
    private final EmployeeDirectory employeeDirectory;
    private final InvStockOutItemMapper itemMapper;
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
    private final CrmCustomerMapper customerMapper;
    private final CreditService creditService;
    private final SerialNumberService serialNumberService;

    public PageResult<StockDocumentView> page(StockQuery query) {
        var wrapper = Wrappers.<InvStockOut>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(InvStockOut::getCode, keyword).or().like(InvStockOut::getRemark, keyword));
        }
        if (query.getWarehouseId() != null) {
            wrapper.eq(InvStockOut::getWarehouseId, query.getWarehouseId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(InvStockOut::getStatus, query.getStatus());
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(InvStockOut::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(InvStockOut::getEmployeeDeptId, query.getDeptId());
        }
        if (CompanyContext.get() != null) {
            wrapper.eq(InvStockOut::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(InvStockOut::getCompanyId, allowed);
            }
        }
        dataScopeService.apply(wrapper, InvStockOut::getEmployeeDeptId, InvStockOut::getCreatedBy);
        wrapper.orderByDesc(InvStockOut::getCreatedAt).orderByDesc(InvStockOut::getId);

        Page<InvStockOut> page = stockOutMapper.selectPage(query.toPage(), wrapper);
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
        requireCustomer(request.customerId());
        Built built = buildItems(request);
        InvStockOut doc = new InvStockOut();
        doc.setCode(numberRuleService.next("STOCK_OUT"));
        doc.setCompanyId(companyId);
        requireLocation(request.locationId(), warehouse.getId());
        doc.setLocationId(request.locationId());
        doc.setWarehouseId(warehouse.getId());
        doc.setCustomerId(request.customerId());
        Long creatorId = CurrentUser.require().id();
        doc.setCreatedBy(creatorId);
        employeeDirectory.fill(doc, creatorId);
        doc.setBizDate(request.bizDate() == null ? LocalDate.now() : request.bizDate());
        doc.setStatus(DRAFT);
        doc.setTotalQuantity(built.totalQuantity());
        doc.setTotalAmount(built.totalAmount());
        doc.setRemark(request.remark());
        stockOutMapper.insert(doc);
        saveItems(doc.getId(), built.items());
        return doc.getId();
    }

    @Transactional
    public void update(Long id, StockDocumentRequest request) {
        InvStockOut doc = require(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("只有草稿出库单可以修改");
        }
        periodService.assertOpen(request.bizDate());
        InvWarehouse warehouse = requireWarehouse(request.warehouseId());
        requireCompanyWarehouse(warehouse, doc.getCompanyId());
        requireCustomer(request.customerId());
        Built built = buildItems(request);
        requireLocation(request.locationId(), request.warehouseId());
        doc.setLocationId(request.locationId());
        doc.setWarehouseId(request.warehouseId());
        doc.setCustomerId(request.customerId());
        doc.setBizDate(request.bizDate() == null ? LocalDate.now() : request.bizDate());
        doc.setTotalQuantity(built.totalQuantity());
        doc.setTotalAmount(built.totalAmount());
        doc.setRemark(request.remark());
        stockOutMapper.updateById(doc);
        itemMapper.delete(Wrappers.<InvStockOutItem>lambdaQuery().eq(InvStockOutItem::getStockOutId, id));
        saveItems(id, built.items());
    }

    @Transactional
    public void delete(Long id) {
        InvStockOut doc = require(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("只有草稿出库单可以删除");
        }
        periodService.assertOpen(doc.getBizDate());
        stockOutMapper.deleteById(id);
        itemMapper.delete(Wrappers.<InvStockOutItem>lambdaQuery().eq(InvStockOutItem::getStockOutId, id));
    }

    @Transactional
    public void confirm(Long id) {
        InvStockOut doc = requireForUpdate(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("单据已确认");
        }
        periodService.assertOpen(doc.getBizDate());
        if (doc.getCustomerId() != null) {
            creditService.assertAvailable(doc.getCustomerId(), doc.getTotalAmount(),
                    doc.getCode());
        }
        for (InvStockOutItem item : loadItems(id)) {
            storageCompatibilityService.assertCompatible(item.getProductId(),
                    doc.getLocationId(), doc.getWarehouseId());
            String batchNo = StringUtils.hasText(item.getBatchNo()) ? item.getBatchNo() : null;
            LocalDate expiryDate = null;
            if (batchNo != null) {
                InvStockBatch batch = batchService.find(item.getProductId(), doc.getWarehouseId(), batchNo);
                if (batch == null) {
                    throw BizException.badRequest("批次不存在");
                }
                if (batch.getQualityStatus() != null && !"RELEASED".equals(batch.getQualityStatus())) {
                    throw BizException.conflict("批次【" + batchNo + "】质检未通过或处于待检冻结状态，禁止出库");
                }
                if (batch.getQuantity().compareTo(item.getQuantity()) < 0) {
                    throw BizException.conflict("批次库存不足，无法出库");
                }
                batchService.decrease(item.getProductId(), doc.getWarehouseId(), batchNo, item.getQuantity());
                expiryDate = batch.getExpiryDate();
            } else if (batchService.hasStock(item.getProductId(), doc.getWarehouseId())) {
                throw BizException.conflict("该产品存在批次库存，请选择批次后再出库");
            }
            serialNumberService.outbound(item.getProductId(), doc.getWarehouseId(), doc.getId(),
                    doc.getCustomerId(), SerialNumberService.split(item.getSerialNos()));
            locationStockService.decrease(item.getProductId(), doc.getWarehouseId(),
                    doc.getLocationId(), item.getQuantity());
            ledgerService.decrease(item.getProductId(), doc.getWarehouseId(), item.getQuantity(),
                    item.getUnitPrice(), "STOCK_OUT", doc.getId(), doc.getCode(), batchNo, expiryDate,
                    doc.getLocationId());
        }
        doc.setStatus(CONFIRMED);
        if (stockOutMapper.updateById(doc) == 0) {
            throw BizException.conflict("单据已被其他操作修改，请刷新后重试");
        }
    }

    private Built buildItems(StockDocumentRequest request) {
        List<InvStockOutItem> items = new ArrayList<>();
        BigDecimal totalQuantity = BigDecimal.ZERO;
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (StockItemRequest itemRequest : request.items()) {
            InvProduct product = productMapper.selectById(itemRequest.productId());
            if (product == null) {
                throw BizException.badRequest("产品不存在");
            }
            BigDecimal quantity = itemRequest.quantity();
            BigDecimal unitPrice = itemRequest.unitPrice() == null ? product.getSalePrice() : itemRequest.unitPrice();
            if (unitPrice == null) {
                unitPrice = BigDecimal.ZERO;
            }
            BigDecimal amount = quantity.multiply(unitPrice).setScale(4, RoundingMode.HALF_UP);

            InvStockOutItem item = new InvStockOutItem();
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

    private void saveItems(Long docId, List<InvStockOutItem> items) {
        for (InvStockOutItem item : items) {
            item.setStockOutId(docId);
            itemMapper.insert(item);
        }
    }

    private List<InvStockOutItem> loadItems(Long docId) {
        return itemMapper.selectList(Wrappers.<InvStockOutItem>lambdaQuery()
                .eq(InvStockOutItem::getStockOutId, docId)
                .orderByAsc(InvStockOutItem::getId));
    }

    private InvStockOut requireForUpdate(Long id) {
        InvStockOut doc = stockOutMapper.selectOne(Wrappers.<InvStockOut>lambdaQuery()
                .eq(InvStockOut::getId, id).last("FOR UPDATE"));
        if (doc == null) {
            throw BizException.notFound("出库单不存在");
        }
        return doc;
    }

    private InvStockOut require(Long id) {
        InvStockOut doc = stockOutMapper.selectById(id);
        if (doc == null) {
            throw BizException.notFound("出库单不存在");
        }
        return doc;
    }

    private InvWarehouse requireWarehouse(Long id) {
        InvWarehouse warehouse = warehouseMapper.selectById(id);
        if (warehouse == null) {
            throw BizException.badRequest("仓库不存在");
        }
        return warehouse;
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

    private void requireCustomer(Long id) {
        if (id != null && customerMapper.selectById(id) == null) {
            throw BizException.badRequest("客户不存在");
        }
    }

    private StockDocumentView toView(InvStockOut doc, boolean includeItems) {
        InvWarehouse warehouse = warehouseMapper.selectById(doc.getWarehouseId());
        CrmCustomer customer = doc.getCustomerId() == null
                ? null : customerMapper.selectById(doc.getCustomerId());
        List<StockItemView> items = includeItems
                ? loadItems(doc.getId()).stream().map(this::toItemView).toList()
                : List.of();
        InvLocation location = doc.getLocationId() == null
                ? null : locationMapper.selectById(doc.getLocationId());
        return new StockDocumentView(
                doc.getId(), doc.getCode(), doc.getWarehouseId(),
                warehouse == null ? null : warehouse.getName(),
                doc.getCustomerId(), customer == null ? null : customer.getName(),
                doc.getLocationId(), location == null ? null : location.getName(),
                doc.getBizDate(), doc.getStatus(), doc.getTotalQuantity(), doc.getTotalAmount(),
                doc.getRemark(), doc.getEmployeeName(), doc.getEmployeeNo(), doc.getCreatedAt(), items);
    }

    private StockItemView toItemView(InvStockOutItem item) {
        return new StockItemView(item.getId(), item.getProductId(), item.getProductName(),
                item.getBatchNo(), SerialNumberService.split(item.getSerialNos()), null, null, item.getUnit(),
                item.getQuantity(), item.getUnitPrice(), item.getAmount(), item.getRemark());
    }

    private record Built(List<InvStockOutItem> items, BigDecimal totalQuantity, BigDecimal totalAmount) {
    }
}
