package com.huagong.erp.platform.inventory.warehouse.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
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

    public PageResult<InvWarehouse> page(WarehouseQuery query) {
        var wrapper = Wrappers.<InvWarehouse>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(InvWarehouse::getName, keyword).or().like(InvWarehouse::getCode, keyword));
        }
        if (query.getStatus() != null) {
            wrapper.eq(InvWarehouse::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(InvWarehouse::getCode);

        Page<InvWarehouse> page = warehouseMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public Long create(WarehouseRequest request) {
        ensureCodeUnique(request.code(), null);
        InvWarehouse warehouse = new InvWarehouse();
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
        warehouseMapper.deleteById(id);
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
