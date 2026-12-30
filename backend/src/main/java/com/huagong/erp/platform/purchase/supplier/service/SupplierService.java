package com.huagong.erp.platform.purchase.supplier.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.number.service.NumberRuleService;
import com.huagong.erp.platform.purchase.order.entity.PurOrder;
import com.huagong.erp.platform.purchase.order.mapper.PurOrderMapper;
import com.huagong.erp.platform.purchase.supplier.dto.SupplierQuery;
import com.huagong.erp.platform.purchase.supplier.dto.SupplierRequest;
import com.huagong.erp.platform.purchase.supplier.entity.PurSupplier;
import com.huagong.erp.platform.purchase.supplier.mapper.PurSupplierMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class SupplierService {

    private final PurSupplierMapper supplierMapper;
    private final PurOrderMapper orderMapper;
    private final NumberRuleService numberRuleService;

    /** Minimal supplier dropdown options for payable/statement/invoice selectors (login-only). */
    public java.util.List<com.huagong.erp.common.api.OptionItem> options() {
        return supplierMapper.selectList(Wrappers.<PurSupplier>lambdaQuery()
                        .select(PurSupplier::getId, PurSupplier::getCode, PurSupplier::getName)
                        .orderByAsc(PurSupplier::getName)
                        .last("limit 1000"))
                .stream()
                .map(s -> new com.huagong.erp.common.api.OptionItem(s.getId(), s.getCode(), s.getName()))
                .toList();
    }

    public PageResult<PurSupplier> page(SupplierQuery query) {
        var wrapper = Wrappers.<PurSupplier>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(PurSupplier::getName, keyword)
                    .or().like(PurSupplier::getCode, keyword)
                    .or().like(PurSupplier::getContact, keyword)
                    .or().like(PurSupplier::getPhone, keyword));
        }
        if (query.getStatus() != null) {
            wrapper.eq(PurSupplier::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(PurSupplier::getCreatedAt).orderByDesc(PurSupplier::getId);

        Page<PurSupplier> page = supplierMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public PurSupplier get(Long id) {
        return require(id);
    }

    @Transactional
    public Long create(SupplierRequest request) {
        PurSupplier supplier = new PurSupplier();
        supplier.setCode(numberRuleService.next("SUPPLIER"));
        apply(supplier, request);
        supplierMapper.insert(supplier);
        return supplier.getId();
    }

    @Transactional
    public void update(Long id, SupplierRequest request) {
        PurSupplier supplier = require(id);
        apply(supplier, request);
        supplierMapper.updateById(supplier);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        Long orders = orderMapper.selectCount(Wrappers.<PurOrder>lambdaQuery()
                .eq(PurOrder::getSupplierId, id));
        if (orders != null && orders > 0) {
            throw BizException.conflict("供应商已有采购订单，不能删除，请改为停用");
        }
        supplierMapper.deleteById(id);
    }

    private PurSupplier require(Long id) {
        PurSupplier supplier = supplierMapper.selectById(id);
        if (supplier == null) {
            throw BizException.notFound("供应商不存在");
        }
        return supplier;
    }

    private void apply(PurSupplier supplier, SupplierRequest request) {
        supplier.setName(request.name());
        supplier.setContact(request.contact());
        supplier.setPhone(request.phone());
        supplier.setEmail(request.email());
        supplier.setAddress(request.address());
        supplier.setStatus(request.status() == null ? 1 : request.status());
        supplier.setRemark(request.remark());
    }
}
