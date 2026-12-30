package com.huagong.erp.platform.inventory.warehouse.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.inventory.stock.entity.InvInventory;
import com.huagong.erp.platform.inventory.stock.entity.InvStockIn;
import com.huagong.erp.platform.inventory.stock.entity.InvStockOut;
import com.huagong.erp.platform.inventory.stock.mapper.InvInventoryMapper;
import com.huagong.erp.platform.inventory.stock.mapper.InvStockInMapper;
import com.huagong.erp.platform.inventory.stock.mapper.InvStockOutMapper;
import com.huagong.erp.platform.inventory.stocktake.entity.InvStocktake;
import com.huagong.erp.platform.inventory.stocktake.mapper.InvStocktakeMapper;
import com.huagong.erp.platform.inventory.transfer.entity.InvTransfer;
import com.huagong.erp.platform.inventory.transfer.mapper.InvTransferMapper;
import com.huagong.erp.platform.inventory.warehouse.dto.WarehouseQuery;
import com.huagong.erp.platform.inventory.warehouse.dto.WarehouseRequest;
import com.huagong.erp.platform.inventory.warehouse.entity.InvWarehouse;
import com.huagong.erp.platform.inventory.warehouse.mapper.InvWarehouseMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class WarehouseService {

    private final InvWarehouseMapper warehouseMapper;
    private final InvInventoryMapper inventoryMapper;
    private final InvStockInMapper stockInMapper;
    private final InvStockOutMapper stockOutMapper;
    private final InvTransferMapper transferMapper;
    private final InvStocktakeMapper stocktakeMapper;
    private final CompanyService companyService;

    public PageResult<InvWarehouse> page(WarehouseQuery query) {
        var wrapper = Wrappers.<InvWarehouse>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(InvWarehouse::getName, keyword).or().like(InvWarehouse::getCode, keyword));
        }
        if (query.getStatus() != null) {
            wrapper.eq(InvWarehouse::getStatus, query.getStatus());
        }
        if (CompanyContext.get() != null) {
            wrapper.eq(InvWarehouse::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(InvWarehouse::getCompanyId, allowed);
            }
        }
        wrapper.orderByAsc(InvWarehouse::getCode);

        Page<InvWarehouse> page = warehouseMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    /** Warehouse dropdown list scoped to the same accessible companies as {@link #page}. */
    public java.util.List<InvWarehouse> options() {
        var wrapper = Wrappers.<InvWarehouse>lambdaQuery();
        if (CompanyContext.get() != null) {
            wrapper.eq(InvWarehouse::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(InvWarehouse::getCompanyId, allowed);
            }
        }
        wrapper.orderByDesc(InvWarehouse::getStatus).orderByAsc(InvWarehouse::getCode).last("limit 500");
        return warehouseMapper.selectList(wrapper);
    }

    @Transactional
    public Long create(WarehouseRequest request) {
        ensureCodeUnique(request.code(), null);
        InvWarehouse warehouse = new InvWarehouse();
        warehouse.setCompanyId(companyService.resolveForCreate());
        apply(warehouse, request);
        warehouseMapper.insert(warehouse);
        return warehouse.getId();
    }

    @Transactional
    public void update(Long id, WarehouseRequest request) {
        InvWarehouse warehouse = require(id);
        ensureCodeUnique(request.code(), id);
        apply(warehouse, request);
        warehouseMapper.updateById(warehouse);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        Long stockRows = inventoryMapper.selectCount(Wrappers.<InvInventory>lambdaQuery()
                .eq(InvInventory::getWarehouseId, id));
        if (stockRows != null && stockRows > 0) {
            throw BizException.conflict("仓库已有库存记录，不能删除，请改为停用");
        }
        long documents = count(stockInMapper.selectCount(Wrappers.<InvStockIn>lambdaQuery()
                .eq(InvStockIn::getWarehouseId, id)))
                + count(stockOutMapper.selectCount(Wrappers.<InvStockOut>lambdaQuery()
                .eq(InvStockOut::getWarehouseId, id)))
                + count(transferMapper.selectCount(Wrappers.<InvTransfer>lambdaQuery()
                .eq(InvTransfer::getFromWarehouseId, id)
                .or()
                .eq(InvTransfer::getToWarehouseId, id)))
                + count(stocktakeMapper.selectCount(Wrappers.<InvStocktake>lambdaQuery()
                .eq(InvStocktake::getWarehouseId, id)));
        if (documents > 0) {
            throw BizException.conflict("仓库已有业务单据，不能删除，请改为停用");
        }
        warehouseMapper.deleteById(id);
    }

    private long count(Long value) {
        return value == null ? 0 : value;
    }

    private InvWarehouse require(Long id) {
        InvWarehouse warehouse = warehouseMapper.selectById(id);
        if (warehouse == null) {
            throw BizException.notFound("仓库不存在");
        }
        return warehouse;
    }

    private void ensureCodeUnique(String code, Long excludeId) {
        Long count = warehouseMapper.selectCount(Wrappers.<InvWarehouse>lambdaQuery()
                .eq(InvWarehouse::getCode, code)
                .ne(excludeId != null, InvWarehouse::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("仓库编码已存在");
        }
    }

    private void apply(InvWarehouse warehouse, WarehouseRequest request) {
        warehouse.setCode(request.code());
        warehouse.setName(request.name());
        warehouse.setAddress(request.address());
        warehouse.setManager(request.manager());
        warehouse.setPhone(request.phone());
        warehouse.setStatus(request.status() == null ? 1 : request.status());
        warehouse.setRemark(request.remark());
    }
}
