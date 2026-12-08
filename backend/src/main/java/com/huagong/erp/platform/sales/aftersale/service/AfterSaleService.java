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
import com.huagong.erp.platform.sales.aftersale.dto.AfterSaleQuery;
import com.huagong.erp.platform.sales.aftersale.dto.AfterSaleRequest;
import com.huagong.erp.platform.sales.aftersale.dto.AfterSaleView;
import com.huagong.erp.platform.sales.aftersale.entity.SalAfterSale;
import com.huagong.erp.platform.sales.aftersale.mapper.SalAfterSaleMapper;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AfterSaleService {

    private final SalAfterSaleMapper afterSaleMapper;
    private final CrmCustomerMapper customerMapper;
    private final SalContractMapper contractMapper;
    private final SysUserMapper userMapper;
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
        return toViews(List.of(require(id))).get(0);
    }

    @Transactional
    public Long create(AfterSaleRequest request) {
        ensureUnique(request.ticketNo(), null);
        LoginUser owner = CurrentUser.require();
        SalAfterSale record = new SalAfterSale();
        apply(record, request);
        record.setOwnerId(owner.id());
        record.setDeptId(owner.deptId());
        afterSaleMapper.insert(record);
        return record.getId();
    }

    @Transactional
    public void update(Long id, AfterSaleRequest request) {
        SalAfterSale record = require(id);
        if (!Objects.equals(record.getTicketNo(), request.ticketNo())) {
            ensureUnique(request.ticketNo(), id);
        }
        apply(record, request);
        afterSaleMapper.updateById(record);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        afterSaleMapper.deleteById(id);
    }

    private void ensureUnique(String ticketNo, Long excludeId) {
        Long count = afterSaleMapper.selectCount(Wrappers.<SalAfterSale>lambdaQuery()
                .eq(SalAfterSale::getTicketNo, ticketNo)
                .ne(excludeId != null, SalAfterSale::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("售后单号已存在");
        }
    }

    private void apply(SalAfterSale record, AfterSaleRequest request) {
        record.setTicketNo(request.ticketNo().trim());
        record.setCustomerId(request.customerId());
        record.setContractId(request.contractId());
        record.setType(StringUtils.hasText(request.type()) ? request.type() : "REPAIR");
        record.setStatus(StringUtils.hasText(request.status()) ? request.status() : "OPEN");
        record.setDescription(request.description());
        record.setResolution(request.resolution());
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
                record.getType(), record.getStatus(), record.getDescription(), record.getResolution(),
                record.getOwnerId(),
                record.getOwnerId() == null ? null : ownerNames.get(record.getOwnerId()),
                record.getCreatedAt())).toList();
    }
}
