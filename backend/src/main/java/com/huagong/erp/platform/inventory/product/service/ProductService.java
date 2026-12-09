package com.huagong.erp.platform.inventory.product.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.inventory.product.dto.ProductQuery;
import com.huagong.erp.platform.inventory.product.dto.ProductRequest;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.inventory.stock.entity.InvInventory;
import com.huagong.erp.platform.inventory.stock.mapper.InvInventoryMapper;
import com.huagong.erp.platform.number.service.NumberRuleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final InvProductMapper productMapper;
    private final InvInventoryMapper inventoryMapper;
    private final NumberRuleService numberRuleService;

    public PageResult<InvProduct> page(ProductQuery query) {
        var wrapper = Wrappers.<InvProduct>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(InvProduct::getName, keyword)
                    .or().like(InvProduct::getCode, keyword)
                    .or().like(InvProduct::getSpec, keyword)
                    .or().like(InvProduct::getBarcode, keyword));
        }
        if (StringUtils.hasText(query.getCategory())) {
            wrapper.eq(InvProduct::getCategory, query.getCategory());
        }
        if (query.getStatus() != null) {
            wrapper.eq(InvProduct::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(InvProduct::getCreatedAt).orderByDesc(InvProduct::getId);

        Page<InvProduct> page = productMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public Long create(ProductRequest request) {
        InvProduct product = new InvProduct();
        product.setCode(numberRuleService.next("PRODUCT"));
        apply(product, request);
        productMapper.insert(product);
        return product.getId();
    }

    @Transactional
    public void update(Long id, ProductRequest request) {
        InvProduct product = require(id);
        apply(product, request);
        productMapper.updateById(product);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        Long stockRows = inventoryMapper.selectCount(Wrappers.<InvInventory>lambdaQuery()
                .eq(InvInventory::getProductId, id));
        if (stockRows != null && stockRows > 0) {
            throw BizException.conflict("产品已有库存记录，不能删除，请改为停用");
        }
        productMapper.deleteById(id);
    }

    private InvProduct require(Long id) {
        InvProduct product = productMapper.selectById(id);
        if (product == null) {
            throw BizException.notFound("产品不存在");
        }
        return product;
    }

    private void apply(InvProduct product, ProductRequest request) {
        product.setName(request.name());
        product.setSpec(request.spec());
        product.setCategory(request.category());
        product.setUnit(request.unit());
        product.setBarcode(request.barcode());
        product.setStorageZone(org.springframework.util.StringUtils.hasText(request.storageZone())
                ? request.storageZone().trim().toUpperCase() : null);
        product.setHazardFlag(Integer.valueOf(1).equals(request.hazardFlag()) ? 1 : 0);
        product.setPurchasePrice(request.purchasePrice() == null ? BigDecimal.ZERO : request.purchasePrice());
        product.setSalePrice(request.salePrice() == null ? BigDecimal.ZERO : request.salePrice());
        product.setSafetyStock(request.safetyStock() == null ? BigDecimal.ZERO : request.safetyStock());
        product.setStatus(request.status() == null ? 1 : request.status());
        product.setRemark(request.remark());
    }
}
