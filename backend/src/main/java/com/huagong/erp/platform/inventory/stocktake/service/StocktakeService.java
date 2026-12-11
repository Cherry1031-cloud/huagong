package com.huagong.erp.platform.inventory.stocktake.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import com.huagong.erp.platform.approval.service.ApprovalService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.inventory.location.entity.InvLocation;
import com.huagong.erp.platform.inventory.location.mapper.InvLocationMapper;
import com.huagong.erp.platform.inventory.location.service.LocationStockService;
import com.huagong.erp.platform.finance.period.service.PeriodService;
import com.huagong.erp.platform.inventory.batch.service.StockBatchService;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.inventory.stock.entity.InvInventory;
import com.huagong.erp.platform.inventory.stock.mapper.InvInventoryMapper;
import com.huagong.erp.platform.inventory.stock.service.StockLedgerService;
import com.huagong.erp.platform.inventory.stocktake.dto.StocktakeItemRequest;
import com.huagong.erp.platform.inventory.stocktake.dto.StocktakeItemView;
import com.huagong.erp.platform.inventory.stocktake.dto.StocktakeQuery;
import com.huagong.erp.platform.inventory.stocktake.dto.StocktakeRequest;
import com.huagong.erp.platform.inventory.stocktake.dto.StocktakeView;
import com.huagong.erp.platform.inventory.stocktake.entity.InvStocktake;
import com.huagong.erp.platform.inventory.stocktake.entity.InvStocktakeItem;
import com.huagong.erp.platform.inventory.stocktake.mapper.InvStocktakeItemMapper;
import com.huagong.erp.platform.inventory.stocktake.mapper.InvStocktakeMapper;
import com.huagong.erp.platform.inventory.warehouse.entity.InvWarehouse;
import com.huagong.erp.platform.inventory.warehouse.mapper.InvWarehouseMapper;
import com.huagong.erp.platform.number.service.NumberRuleService;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class StocktakeService {

    public static final String DRAFT = "DRAFT";
    public static final String CONFIRMED = "CONFIRMED";
    public static final String PENDING_APPROVAL = "PENDING_APPROVAL";

    private final com.huagong.erp.platform.auth.security.DataScopeService dataScopeService;
    private final InvStocktakeMapper stocktakeMapper;
    private final EmployeeDirectory employeeDirectory;
    private final InvStocktakeItemMapper itemMapper;
    private final InvInventoryMapper inventoryMapper;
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
    private final ApprovalService approvalService;
    private final com.huagong.erp.platform.inventory.serial.service.SerialNumberService serialNumberService;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public PageResult<StocktakeView> page(StocktakeQuery query) {
        var wrapper = Wrappers.<InvStocktake>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(InvStocktake::getCode, keyword).or().like(InvStocktake::getRemark, keyword));
        }
        if (query.getWarehouseId() != null) {
            wrapper.eq(InvStocktake::getWarehouseId, query.getWarehouseId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(InvStocktake::getStatus, query.getStatus());
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(InvStocktake::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(InvStocktake::getEmployeeDeptId, query.getDeptId());
        }
        if (CompanyContext.get() != null) {
            wrapper.eq(InvStocktake::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(InvStocktake::getCompanyId, allowed);
            }
        }
        dataScopeService.apply(wrapper, InvStocktake::getEmployeeDeptId, InvStocktake::getCreatedBy);
        wrapper.orderByDesc(InvStocktake::getCreatedAt).orderByDesc(InvStocktake::getId);

        Page<InvStocktake> page = stocktakeMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords().stream().map(doc -> toView(doc, false)).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    public StocktakeView view(Long id) {
        return toView(require(id), true);
    }

    @Transactional
    public Long create(StocktakeRequest request) {
        periodService.assertOpen(request.bizDate());
        InvWarehouse warehouse = requireWarehouse(request.warehouseId());
        Long companyId = companyService.resolveForCreate(request.companyId());
        requireCompanyWarehouse(warehouse, companyId);
        Built built = buildItems(warehouse.getId(), request.locationId(), request.items());
        InvStocktake doc = new InvStocktake();
        doc.setCode(numberRuleService.next("STOCKTAKE"));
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
        doc.setDiffQuantity(built.diffQuantity());
        doc.setRemark(request.remark());
        stocktakeMapper.insert(doc);
        saveItems(doc.getId(), built.items());
        return doc.getId();
    }

    @Transactional
    public void update(Long id, StocktakeRequest request) {
        InvStocktake doc = require(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("只有草稿盘点单可以修改");
        }
        periodService.assertOpen(request.bizDate());
        InvWarehouse warehouse = requireWarehouse(request.warehouseId());
        requireCompanyWarehouse(warehouse, doc.getCompanyId());
        Built built = buildItems(request.warehouseId(), request.locationId(), request.items());
        requireLocation(request.locationId(), request.warehouseId());
        if (request.locationId() != null) {
            doc.setLocationId(request.locationId());
        }
        doc.setWarehouseId(request.warehouseId());
        doc.setBizDate(request.bizDate() == null ? LocalDate.now() : request.bizDate());
        doc.setTotalQuantity(built.totalQuantity());
        doc.setDiffQuantity(built.diffQuantity());
        doc.setRemark(request.remark());
        stocktakeMapper.updateById(doc);
        itemMapper.delete(Wrappers.<InvStocktakeItem>lambdaQuery().eq(InvStocktakeItem::getStocktakeId, id));
        saveItems(id, built.items());
    }

    @Transactional
    public void delete(Long id) {
        InvStocktake doc = require(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("只有草稿盘点单可以删除");
        }
        periodService.assertOpen(doc.getBizDate());
        stocktakeMapper.deleteById(id);
        itemMapper.delete(Wrappers.<InvStocktakeItem>lambdaQuery().eq(InvStocktakeItem::getStocktakeId, id));
    }

    @Transactional
    public void confirm(Long id) {
        InvStocktake doc = requireForUpdate(id);
        if (!DRAFT.equals(doc.getStatus())) {
            throw BizException.conflict("单据已确认或审批中");
        }
        periodService.assertOpen(doc.getBizDate());
        List<InvStocktakeItem> items = loadItems(id);
        boolean hasDiff = items.stream()
                .anyMatch(item -> item.getDiffQty() != null && item.getDiffQty().signum() != 0);
        if (hasDiff) {
            Long approvalId = approvalService.start("STOCKTAKE", doc.getId(), doc.getCode(),
                    "盘点差异审批：" + doc.getCode(), null, null);
            if (approvalId != null) {
                doc.setStatus(PENDING_APPROVAL);
                stocktakeMapper.updateById(doc);
                return;
            }
        }
        postConfirm(doc, items);
    }

    @EventListener
    @Transactional
    public void onApprovalDecided(ApprovalDecidedEvent event) {
        if (!"STOCKTAKE".equals(event.bizType())) {
            return;
        }
        InvStocktake doc = requireForUpdate(event.bizId());
        if (doc == null || !PENDING_APPROVAL.equals(doc.getStatus())) {
            return;
        }
        if (!event.approved()) {
            doc.setStatus(DRAFT);
            if (event.comment() != null) {
                doc.setRemark(event.comment());
            }
            stocktakeMapper.updateById(doc);
            return;
        }
        postConfirm(doc, loadItems(doc.getId()));
    }

    private void postConfirm(InvStocktake doc, List<InvStocktakeItem> items) {
        periodService.assertOpen(doc.getBizDate());
        for (InvStocktakeItem item : items) {
            storageCompatibilityService.assertCompatible(item.getProductId(),
                    doc.getLocationId(), doc.getWarehouseId());
            if (item.getDiffQty().signum() == 0) {
                BigDecimal current = currentQuantity(item.getProductId(), doc.getWarehouseId(), doc.getLocationId());
                if (current.compareTo(item.getBookQty()) != 0) {
                    throw BizException.conflict("库存已发生变化，请重新盘点");
                }
                continue;
            }
            ledgerService.adjust(item.getProductId(), doc.getWarehouseId(), item.getDiffQty(),
                    item.getUnitPrice(), "STOCKTAKE", doc.getId(), doc.getCode(), item.getBookQty());
            if (doc.getLocationId() != null) {
                if (item.getDiffQty().signum() > 0) {
                    locationStockService.increase(item.getProductId(), doc.getWarehouseId(),
                            doc.getLocationId(), item.getDiffQty());
                } else {
                    locationStockService.decrease(item.getProductId(), doc.getWarehouseId(),
                            doc.getLocationId(), item.getDiffQty().abs());
                }
            }
            if (item.getDiffQty().signum() < 0) {
                batchService.consumeFefo(item.getProductId(), doc.getWarehouseId(), item.getDiffQty().abs());
            } else if (batchService.hasAnyBatch(item.getProductId(), doc.getWarehouseId())) {
                batchService.addAdjustment(item.getProductId(), doc.getWarehouseId(), item.getDiffQty());
            }
            if (item.getSerialNos() != null) {
                serialNumberService.stocktakeReconcile(doc.getCompanyId(), item.getProductId(),
                        doc.getWarehouseId(), doc.getId(), null,
                        com.huagong.erp.platform.inventory.serial.service.SerialNumberService
                                .split(item.getSerialNos()));
            }
        }
        doc.setStatus(CONFIRMED);
        if (stocktakeMapper.updateById(doc) == 0) {
            throw BizException.conflict("盘点单已被其他操作修改，请刷新后重试");
        }
    }

    private Built buildItems(Long warehouseId, Long locationId, List<StocktakeItemRequest> requests) {
        List<InvStocktakeItem> items = new ArrayList<>();
        BigDecimal totalQuantity = BigDecimal.ZERO;
        BigDecimal diffQuantity = BigDecimal.ZERO;

        if (requests == null || requests.isEmpty()) {
            List<InvInventory> inventories = inventoryMapper.selectList(Wrappers.<InvInventory>lambdaQuery()
                    .eq(InvInventory::getWarehouseId, warehouseId)
                    .orderByAsc(InvInventory::getProductId));
            for (InvInventory inventory : inventories) {
                InvProduct product = productMapper.selectById(inventory.getProductId());
                if (product == null) {
                    continue;
                }
                InvStocktakeItem item = newItem(product, inventory.getQuantity(), inventory.getQuantity(), null);
                items.add(item);
                totalQuantity = totalQuantity.add(item.getActualQty());
                diffQuantity = diffQuantity.add(item.getDiffQty());
            }
            if (items.isEmpty()) {
                throw BizException.badRequest("仓库暂无可盘点库存");
            }
            return new Built(items, totalQuantity, diffQuantity);
        }

        Set<Long> seen = new HashSet<>();
        for (StocktakeItemRequest request : requests) {
            if (!seen.add(request.productId())) {
                throw BizException.badRequest("盘点明细中存在重复产品");
            }
            InvProduct product = productMapper.selectById(request.productId());
            if (product == null) {
                throw BizException.badRequest("产品不存在");
            }
            BigDecimal bookQty = currentQuantity(product.getId(), warehouseId, locationId);
            String serialNos = serialNumberService.normalize(request.serialNos(), request.actualQty());
            InvStocktakeItem item = newItem(product, bookQty, request.actualQty(), request.remark());
            item.setSerialNos(serialNos);
            items.add(item);
            totalQuantity = totalQuantity.add(item.getActualQty());
            diffQuantity = diffQuantity.add(item.getDiffQty());
        }
        return new Built(items, totalQuantity, diffQuantity);
    }

    private InvStocktakeItem newItem(InvProduct product, BigDecimal bookQty, BigDecimal actualQty, String remark) {
        InvStocktakeItem item = new InvStocktakeItem();
        item.setProductId(product.getId());
        item.setProductName(product.getName());
        item.setUnit(product.getUnit());
        item.setBookQty(bookQty);
        item.setActualQty(actualQty);
        item.setDiffQty(actualQty.subtract(bookQty));
        item.setUnitPrice(product.getPurchasePrice() == null ? BigDecimal.ZERO : product.getPurchasePrice());
        item.setRemark(remark);
        return item;
    }

    private BigDecimal currentQuantity(Long productId, Long warehouseId, Long locationId) {
        if (locationId != null) {
            java.math.BigDecimal qty = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(quantity), 0) FROM inv_location_stock
                    WHERE tenant_id = ? AND product_id = ? AND warehouse_id = ? AND location_id = ?
                    """, java.math.BigDecimal.class,
                    com.huagong.erp.common.tenant.TenantContext.getOrDefault(),
                    productId, warehouseId, locationId);
            return qty == null ? BigDecimal.ZERO : qty;
        }
        InvInventory inventory = inventoryMapper.selectByProductWarehouse(productId, warehouseId);
        return inventory == null || inventory.getQuantity() == null ? BigDecimal.ZERO : inventory.getQuantity();
    }

    private void saveItems(Long docId, List<InvStocktakeItem> items) {
        for (InvStocktakeItem item : items) {
            item.setStocktakeId(docId);
            itemMapper.insert(item);
        }
    }

    private List<InvStocktakeItem> loadItems(Long docId) {
        return itemMapper.selectList(Wrappers.<InvStocktakeItem>lambdaQuery()
                .eq(InvStocktakeItem::getStocktakeId, docId)
                .orderByAsc(InvStocktakeItem::getId));
    }

    private InvStocktake requireForUpdate(Long id) {
        InvStocktake doc = stocktakeMapper.selectOne(Wrappers.<InvStocktake>lambdaQuery()
                .eq(InvStocktake::getId, id).last("FOR UPDATE"));
        if (doc == null) {
            throw BizException.notFound("盘点单不存在");
        }
        return doc;
    }

    private InvStocktake require(Long id) {
        InvStocktake doc = stocktakeMapper.selectById(id);
        if (doc == null) {
            throw BizException.notFound("盘点单不存在");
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

    private StocktakeView toView(InvStocktake doc, boolean includeItems) {
        InvWarehouse warehouse = warehouseMapper.selectById(doc.getWarehouseId());
        List<StocktakeItemView> items = includeItems
                ? loadItems(doc.getId()).stream().map(this::toItemView).toList()
                : List.of();
        return new StocktakeView(
                doc.getId(), doc.getCode(), doc.getWarehouseId(),
                warehouse == null ? null : warehouse.getName(),
                doc.getBizDate(), doc.getStatus(), doc.getTotalQuantity(), doc.getDiffQuantity(),
                doc.getRemark(), doc.getEmployeeName(), doc.getEmployeeNo(), doc.getCreatedAt(), items);
    }

    private StocktakeItemView toItemView(InvStocktakeItem item) {
        return new StocktakeItemView(item.getId(), item.getProductId(), item.getProductName(), item.getUnit(),
                item.getBookQty(), item.getActualQty(), item.getDiffQty(), item.getSerialNos(),
                item.getUnitPrice(), item.getRemark());
    }

    private record Built(List<InvStocktakeItem> items, BigDecimal totalQuantity, BigDecimal diffQuantity) {
    }
}
