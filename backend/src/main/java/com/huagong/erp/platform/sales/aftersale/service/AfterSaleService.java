package com.huagong.erp.platform.sales.aftersale.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.DataScopeService;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.entity.SysCompany;
import com.huagong.erp.platform.company.mapper.SysCompanyMapper;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.sales.aftersale.dto.AfterSaleItemRequest;
import com.huagong.erp.platform.sales.aftersale.dto.AfterSaleQuery;
import com.huagong.erp.platform.sales.aftersale.dto.AfterSaleRequest;
import com.huagong.erp.platform.sales.aftersale.dto.AfterSaleItemView;
import com.huagong.erp.platform.sales.aftersale.dto.AfterSaleView;
import com.huagong.erp.platform.sales.aftersale.entity.SalAfterSale;
import com.huagong.erp.platform.sales.aftersale.entity.SalAfterSaleItem;
import com.huagong.erp.platform.sales.aftersale.mapper.SalAfterSaleItemMapper;
import com.huagong.erp.platform.sales.aftersale.mapper.SalAfterSaleMapper;
import com.huagong.erp.platform.inventory.stock.dto.StockDocumentRequest;
import com.huagong.erp.platform.inventory.stock.dto.StockItemRequest;
import com.huagong.erp.platform.inventory.stock.service.StockInService;
import com.huagong.erp.platform.inventory.stock.service.StockOutService;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AfterSaleService {

    private final SalAfterSaleMapper afterSaleMapper;
    private final SalAfterSaleItemMapper itemMapper;
    private final StockInService stockInService;
    private final StockOutService stockOutService;
    private final InvProductMapper productMapper;
    private final JdbcTemplate jdbc;
    private final CrmCustomerMapper customerMapper;
    private final SalContractMapper contractMapper;
    private final SysUserMapper userMapper;
    private final EmployeeDirectory employeeDirectory;
    private final SysCompanyMapper companyMapper;
    private final CompanyService companyService;
    private final DataScopeService dataScopeService;

    public PageResult<AfterSaleView> page(AfterSaleQuery query) {
        var wrapper = Wrappers.<SalAfterSale>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(SalAfterSale::getTicketNo, keyword)
                    .or().like(SalAfterSale::getDescription, keyword)
                    .or().like(SalAfterSale::getResolution, keyword));
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(SalAfterSale::getStatus, query.getStatus());
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(SalAfterSale::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(SalAfterSale::getEmployeeDeptId, query.getDeptId());
        }
        if (StringUtils.hasText(query.getType())) {
            wrapper.eq(SalAfterSale::getType, query.getType());
        }
        Long companyId = query.getCompanyId() != null ? query.getCompanyId() : CompanyContext.get();
        if (companyId != null) {
            companyService.assertAccess(companyId);
            wrapper.eq(SalAfterSale::getCompanyId, companyId);
        } else if (!companyService.seesAllCompanies()) {
            Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(SalAfterSale::getCompanyId, allowed);
            }
        }
        dataScopeService.apply(wrapper, SalAfterSale::getDeptId, SalAfterSale::getOwnerId);
        wrapper.orderByDesc(SalAfterSale::getCreatedAt).orderByDesc(SalAfterSale::getId);
        Page<SalAfterSale> page = afterSaleMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public AfterSaleView view(Long id) {
        return toViews(List.of(requireVisible(id))).get(0);
    }

    @Transactional
    public Long create(AfterSaleRequest request) {
        ensureUnique(request.ticketNo(), null);
        LoginUser owner = CurrentUser.require();
        SalAfterSale record = new SalAfterSale();
        apply(record, request);
        record.setOwnerId(owner.id());
        record.setDeptId(owner.deptId());
        employeeDirectory.fill(record, owner.id());
        afterSaleMapper.insert(record);
        assertItemsAllowed(record, request.items());
        saveItems(record.getId(), request.items());
        return record.getId();
    }

    @Transactional
    public void update(Long id, AfterSaleRequest request) {
        SalAfterSale record = requireVisible(id);
        if (!Objects.equals(record.getTicketNo(), request.ticketNo())) {
            ensureUnique(request.ticketNo(), id);
        }
        apply(record, request);
        afterSaleMapper.updateById(record);
        assertItemsAllowed(record, request.items());
        itemMapper.delete(Wrappers.<SalAfterSaleItem>lambdaQuery()
                .eq(SalAfterSaleItem::getAfterSaleId, id));
        saveItems(id, request.items());
    }

    @Transactional
    public void delete(Long id) {
        requireVisible(id);
        afterSaleMapper.deleteById(id);
    }

    @Transactional
    public void confirmExchange(Long id) {
        SalAfterSale record = requireVisible(id);
        if (!"EXCHANGE".equalsIgnoreCase(record.getType())) {
            throw BizException.badRequest("只有换货类型的售后单可以确认库存");
        }
        if ("DONE".equals(record.getInventoryStatus())) {
            throw BizException.conflict("售后单已完成库存处理");
        }
        List<SalAfterSaleItem> items = itemMapper.selectList(Wrappers.<SalAfterSaleItem>lambdaQuery()
                .eq(SalAfterSaleItem::getAfterSaleId, id));
        if (items.isEmpty()) {
            throw BizException.badRequest("售后单没有明细，无法生成出入库");
        }
        for (SalAfterSaleItem item : items) {
            Long inDoc = stockInService.create(new StockDocumentRequest(
                    item.getWarehouseId(), null, item.getLocationId(), record.getCompanyId(),
                    LocalDate.now(), "售后退回:" + record.getTicketNo(),
                    List.of(new StockItemRequest(item.getProductId(), item.getQuantity(),
                            null, item.getBatchNo(), null, null, null, null))));
            stockInService.confirm(inDoc);
            item.setStockInId(inDoc);
            if (item.getReplacementQuantity() != null
                    && item.getReplacementQuantity().signum() > 0) {
                Long outDoc = stockOutService.create(new StockDocumentRequest(
                        item.getWarehouseId(), null, item.getLocationId(), record.getCompanyId(),
                        LocalDate.now(), "售后换出:" + record.getTicketNo(),
                        List.of(new StockItemRequest(
                                item.getReplacementProductId() == null
                                        ? item.getProductId() : item.getReplacementProductId(),
                                item.getReplacementQuantity(), null, null, null, null, null,
                                null))));
                stockOutService.confirm(outDoc);
                item.setStockOutId(outDoc);
            }
            itemMapper.updateById(item);
        }
        record.setInventoryStatus("DONE");
        afterSaleMapper.updateById(record);
    }

    private void assertItemsAllowed(SalAfterSale record, List<AfterSaleItemRequest> items) {
        if (items != null && !items.isEmpty()
                && !"EXCHANGE".equalsIgnoreCase(record.getType())) {
            throw BizException.badRequest("只有换货类型可以填写换货明细");
        }
    }

    private void saveItems(Long afterSaleId, List<AfterSaleItemRequest> requests) {
        if (requests == null) {
            return;
        }
        for (AfterSaleItemRequest request : requests) {
            SalAfterSaleItem item = new SalAfterSaleItem();
            item.setAfterSaleId(afterSaleId);
            item.setProductId(request.productId());
            InvProduct product = productMapper.selectById(request.productId());
            item.setProductName(product == null ? String.valueOf(request.productId()) : product.getName());
            item.setQuantity(request.quantity());
            item.setWarehouseId(request.warehouseId());
            item.setLocationId(request.locationId());
            item.setBatchNo(request.batchNo());
            item.setReplacementProductId(request.replacementProductId());
            item.setReplacementQuantity(request.replacementQuantity());
            itemMapper.insert(item);
        }
    }

    private void ensureUnique(String ticketNo, Long excludeId) {
        Long count = afterSaleMapper.selectCount(Wrappers.<SalAfterSale>lambdaQuery()
                .eq(SalAfterSale::getTicketNo, ticketNo)
                .ne(excludeId != null, SalAfterSale::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("售后单号已存在");
        }
    }

    private java.math.BigDecimal nonNegative(java.math.BigDecimal value, String label) {
        java.math.BigDecimal amount = value == null ? java.math.BigDecimal.ZERO : value;
        if (amount.signum() < 0) {
            throw BizException.badRequest(label + "不能为负");
        }
        return amount.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private void apply(SalAfterSale record, AfterSaleRequest request) {
        record.setTicketNo(request.ticketNo().trim());
        record.setCustomerId(request.customerId());
        record.setContractId(request.contractId());
        record.setType(StringUtils.hasText(request.type()) ? request.type() : "REPAIR");
        record.setStatus(StringUtils.hasText(request.status()) ? request.status() : "OPEN");
        record.setDescription(request.description());
        record.setResolution(request.resolution());
        java.math.BigDecimal hours = nonNegative(request.laborHours(), "工时");
        java.math.BigDecimal rate = nonNegative(request.laborRate(), "工时单价");
        java.math.BigDecimal parts = nonNegative(request.partsCost(), "备件费用");
        java.math.BigDecimal other = nonNegative(request.otherCost(), "其他费用");
        record.setLaborHours(hours);
        record.setLaborRate(rate);
        record.setPartsCost(parts);
        record.setOtherCost(other);
        record.setRepairCost(hours.multiply(rate).add(parts).add(other)
                .setScale(2, java.math.RoundingMode.HALF_UP));
        Long companyId = request.companyId();
        if (companyId == null) {
            companyId = record.getCompanyId();
        }
        if (companyId == null) {
            companyId = CompanyContext.get();
        }
        if (companyId == null) {
            companyId = companyService.resolveForCreate();
        } else {
            companyService.assertAccess(companyId);
        }
        record.setCompanyId(companyId);
    }

    private AfterSaleItemView toItemView(SalAfterSaleItem item) {
        return new AfterSaleItemView(item.getId(), item.getProductId(), item.getProductName(),
                item.getQuantity(), item.getWarehouseId(), item.getLocationId(),
                item.getBatchNo(), item.getReplacementProductId(),
                item.getReplacementQuantity(), item.getStockInId(), item.getStockOutId(),
                docCode("inv_stock_in", item.getStockInId()),
                docCode("inv_stock_out", item.getStockOutId()));
    }

    private String docCode(String table, Long id) {
        if (id == null) {
            return null;
        }
        List<String> codes = jdbc.queryForList(
                "SELECT code FROM " + table + " WHERE id = ? AND tenant_id = ?",
                String.class, id, com.huagong.erp.common.tenant.TenantContext.getOrDefault());
        return codes.isEmpty() ? null : codes.get(0);
    }

    private SalAfterSale requireVisible(Long id) {
        SalAfterSale record = require(id);
        companyService.assertAccess(record.getCompanyId());
        dataScopeService.assertCanAccess(record.getDeptId(), record.getOwnerId());
        return record;
    }

    private SalAfterSale require(Long id) {
        SalAfterSale record = afterSaleMapper.selectById(id);
        if (record == null) {
            throw BizException.notFound("售后单不存在");
        }
        return record;
    }

    private List<AfterSaleView> toViews(List<SalAfterSale> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Set<Long> customerIds = records.stream().map(SalAfterSale::getCustomerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> customerNames = customerIds.isEmpty() ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream()
                .collect(Collectors.toMap(CrmCustomer::getId, CrmCustomer::getName));
        Set<Long> contractIds = records.stream().map(SalAfterSale::getContractId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> contractCodes = contractIds.isEmpty() ? Map.of()
                : contractMapper.selectBatchIds(contractIds).stream()
                .collect(Collectors.toMap(SalContract::getId, SalContract::getCode));
        Set<Long> ownerIds = records.stream().map(SalAfterSale::getOwnerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> ownerNames = ownerIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(ownerIds).stream()
                .collect(Collectors.toMap(SysUser::getId,
                        user -> StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername()));
        Set<Long> companyIds = records.stream().map(SalAfterSale::getCompanyId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> companyNames = companyIds.isEmpty() ? Map.of()
                : companyMapper.selectBatchIds(companyIds).stream()
                .collect(Collectors.toMap(SysCompany::getId, SysCompany::getName));

        return records.stream().map(record -> new AfterSaleView(
                record.getId(), record.getCompanyId(),
                record.getCompanyId() == null ? null : companyNames.get(record.getCompanyId()),
                record.getTicketNo(), record.getCustomerId(),
                record.getCustomerId() == null ? null : customerNames.get(record.getCustomerId()),
                record.getContractId(),
                record.getContractId() == null ? null : contractCodes.get(record.getContractId()),
                record.getType(), record.getStatus(), record.getInventoryStatus(),
                record.getLaborHours(), record.getLaborRate(), record.getPartsCost(),
                record.getOtherCost(), record.getRepairCost(),
                record.getDescription(), record.getResolution(),
                record.getOwnerId(),
                record.getOwnerId() == null ? null
                        : (org.springframework.util.StringUtils.hasText(record.getEmployeeName())
                            ? record.getEmployeeName() : ownerNames.get(record.getOwnerId())),
                record.getCreatedAt(),
                itemMapper.selectList(Wrappers.<SalAfterSaleItem>lambdaQuery()
                                .eq(SalAfterSaleItem::getAfterSaleId, record.getId()))
                        .stream().map(this::toItemView).toList()))
                .toList();
    }
}
