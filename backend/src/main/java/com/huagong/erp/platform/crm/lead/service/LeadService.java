package com.huagong.erp.platform.crm.lead.service;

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
import com.huagong.erp.platform.crm.customer.dto.CustomerRequest;
import com.huagong.erp.platform.crm.customer.service.CustomerService;
import com.huagong.erp.platform.crm.lead.dto.LeadFollowRequest;
import com.huagong.erp.platform.crm.lead.dto.LeadFollowView;
import com.huagong.erp.platform.crm.lead.dto.LeadQuery;
import com.huagong.erp.platform.crm.lead.dto.LeadRequest;
import com.huagong.erp.platform.crm.lead.dto.LeadView;
import com.huagong.erp.platform.crm.lead.entity.CrmLead;
import com.huagong.erp.platform.crm.lead.entity.CrmLeadFollow;
import com.huagong.erp.platform.crm.lead.mapper.CrmLeadFollowMapper;
import com.huagong.erp.platform.crm.lead.mapper.CrmLeadMapper;
import com.huagong.erp.platform.dept.entity.SysDept;
import com.huagong.erp.platform.dept.mapper.SysDeptMapper;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class LeadService {

    private final CrmLeadMapper leadMapper;
    private final CrmLeadFollowMapper followMapper;
    private final CustomerService customerService;
    private final CompanyService companyService;
    private final DataScopeService dataScopeService;
    private final SysCompanyMapper companyMapper;
    private final SysDeptMapper deptMapper;
    private final SysUserMapper userMapper;
    private final EmployeeDirectory employeeDirectory;

    public PageResult<LeadView> page(LeadQuery query) {
        var wrapper = Wrappers.<CrmLead>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(CrmLead::getName, keyword)
                    .or().like(CrmLead::getContact, keyword)
                    .or().like(CrmLead::getPhone, keyword));
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(CrmLead::getStatus, query.getStatus());
        }
        if (query.getOwnerId() != null) {
            wrapper.eq(CrmLead::getOwnerId, query.getOwnerId());
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(CrmLead::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(CrmLead::getEmployeeDeptId, query.getDeptId());
        }
        Long companyId = query.getCompanyId() != null ? query.getCompanyId() : CompanyContext.get();
        if (companyId != null) {
            companyService.assertAccess(companyId);
            wrapper.eq(CrmLead::getCompanyId, companyId);
        } else if (!companyService.seesAllCompanies()) {
            Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(CrmLead::getCompanyId, allowed);
            }
        }
        dataScopeService.apply(wrapper, CrmLead::getDeptId, CrmLead::getOwnerId);
        wrapper.orderByDesc(CrmLead::getCreatedAt).orderByDesc(CrmLead::getId);
        Page<CrmLead> page = leadMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public LeadView view(Long id) {
        return toViews(List.of(requireVisible(id))).get(0);
    }

    @Transactional
    public Long create(LeadRequest request) {
        LoginUser owner = CurrentUser.require();
        CrmLead lead = new CrmLead();
        apply(lead, request);
        lead.setOwnerId(owner.id());
        lead.setDeptId(owner.deptId());
        employeeDirectory.fill(lead, owner.id());
        leadMapper.insert(lead);
        return lead.getId();
    }

    @Transactional
    public void update(Long id, LeadRequest request) {
        CrmLead lead = requireVisible(id);
        apply(lead, request);
        leadMapper.updateById(lead);
    }

    @Transactional
    public void delete(Long id) {
        requireVisible(id);
        leadMapper.deleteById(id);
    }

    @Transactional
    public Long convert(Long id) {
        CrmLead lead = requireVisible(id);
        if ("CONVERTED".equals(lead.getStatus())) {
            throw BizException.conflict("该线索已转为客户");
        }
        Long previousCompany = CompanyContext.get();
        try {
            if (lead.getCompanyId() != null) {
                CompanyContext.set(lead.getCompanyId());
            }
            Long customerId = customerService.create(new CustomerRequest(
                    lead.getName(), null, "COMPANY", null, null, null, lead.getSource(),
                    null, null, lead.getPhone(), lead.getEmail(), null, null, null, null, 1, lead.getRemark()));
            lead.setStatus("CONVERTED");
            lead.setConvertedCustomerId(customerId);
            leadMapper.updateById(lead);
            return customerId;
        } finally {
            if (previousCompany == null) {
                CompanyContext.clear();
            } else {
                CompanyContext.set(previousCompany);
            }
        }
    }

    public List<LeadFollowView> followUps(Long id) {
        requireVisible(id);
        return toFollowViews(followMapper.selectList(Wrappers.<CrmLeadFollow>lambdaQuery()
                .eq(CrmLeadFollow::getLeadId, id)
                .orderByDesc(CrmLeadFollow::getCreatedAt)
                .orderByDesc(CrmLeadFollow::getId)));
    }

    @Transactional
    public LeadFollowView addFollowUp(Long id, LeadFollowRequest request) {
        CrmLead lead = requireVisible(id);
        LoginUser owner = CurrentUser.require();
        CrmLeadFollow follow = new CrmLeadFollow();
        follow.setLeadId(id);
        follow.setContent(request.content().trim());
        follow.setNextFollowTime(request.nextFollowTime());
        follow.setOwnerId(owner.id());
        follow.setDeptId(owner.deptId());
        followMapper.insert(follow);
        if (request.nextFollowTime() != null) {
            lead.setNextFollowTime(request.nextFollowTime());
        }
        if (!StringUtils.hasText(lead.getStatus()) || "NEW".equals(lead.getStatus())) {
            lead.setStatus("FOLLOWING");
        }
        leadMapper.updateById(lead);
        return toFollowViews(List.of(follow)).get(0);
    }

    private List<LeadFollowView> toFollowViews(List<CrmLeadFollow> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Set<Long> leadIds = rows.stream().map(CrmLeadFollow::getLeadId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> leadNames = new HashMap<>();
        if (!leadIds.isEmpty()) {
            for (CrmLead lead : leadMapper.selectBatchIds(leadIds)) {
                leadNames.put(lead.getId(), lead.getName());
            }
        }
        Set<Long> ownerIds = rows.stream().map(CrmLeadFollow::getOwnerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> ownerNames = new HashMap<>();
        if (!ownerIds.isEmpty()) {
            for (SysUser user : userMapper.selectBatchIds(ownerIds)) {
                ownerNames.put(user.getId(), StringUtils.hasText(user.getRealName())
                        ? user.getRealName() : user.getUsername());
            }
        }
        return rows.stream().map(follow -> new LeadFollowView(
                follow.getId(), follow.getLeadId(), leadNames.get(follow.getLeadId()),
                follow.getContent(), follow.getNextFollowTime(), follow.getOwnerId(),
                follow.getOwnerId() == null ? null : ownerNames.get(follow.getOwnerId()),
                follow.getCreatedAt())).toList();
    }

    private CrmLead requireVisible(Long id) {
        CrmLead lead = require(id);
        companyService.assertAccess(lead.getCompanyId());
        dataScopeService.assertCanAccess(lead.getDeptId(), lead.getOwnerId());
        return lead;
    }

    private CrmLead require(Long id) {
        CrmLead lead = leadMapper.selectById(id);
        if (lead == null) {
            throw BizException.notFound("线索不存在");
        }
        return lead;
    }

    private void apply(CrmLead lead, LeadRequest request) {
        lead.setName(request.name().trim());
        lead.setContact(request.contact());
        lead.setPhone(request.phone());
        lead.setEmail(request.email());
        lead.setSource(request.source());
        lead.setStatus(StringUtils.hasText(request.status()) ? request.status() : "NEW");
        lead.setNextFollowTime(request.nextFollowTime());
        lead.setRemark(request.remark());
        Long companyId = request.companyId();
        if (companyId == null) {
            companyId = lead.getCompanyId();
        }
        if (companyId == null) {
            companyId = CompanyContext.get();
        }
        if (companyId == null) {
            companyId = companyService.resolveForCreate();
        } else {
            companyService.assertAccess(companyId);
        }
        lead.setCompanyId(companyId);
    }

    private List<LeadView> toViews(List<CrmLead> leads) {
        if (leads.isEmpty()) {
            return List.of();
        }
        Set<Long> companyIds = leads.stream().map(CrmLead::getCompanyId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> companyNames = companyIds.isEmpty() ? Map.of()
                : companyMapper.selectBatchIds(companyIds).stream()
                .collect(Collectors.toMap(SysCompany::getId, SysCompany::getName));
        Set<Long> deptIds = leads.stream().map(CrmLead::getDeptId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> deptNames = deptIds.isEmpty() ? Map.of()
                : deptMapper.selectBatchIds(deptIds).stream()
                .collect(Collectors.toMap(SysDept::getId, SysDept::getName));
        Set<Long> ownerIds = leads.stream().map(CrmLead::getOwnerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> ownerNames = ownerIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(ownerIds).stream()
                .collect(Collectors.toMap(SysUser::getId,
                        user -> StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername()));

        return leads.stream().map(lead -> new LeadView(
                lead.getId(), lead.getCompanyId(),
                lead.getCompanyId() == null ? null : companyNames.get(lead.getCompanyId()),
                lead.getName(), lead.getContact(), lead.getPhone(), lead.getEmail(),
                lead.getSource(), lead.getStatus(), lead.getOwnerId(),
                lead.getOwnerId() == null ? null
                        : (org.springframework.util.StringUtils.hasText(lead.getEmployeeName())
                            ? lead.getEmployeeName() : ownerNames.get(lead.getOwnerId())),
                lead.getDeptId(),
                lead.getDeptId() == null ? null : deptNames.get(lead.getDeptId()),
                lead.getNextFollowTime(), lead.getConvertedCustomerId(), lead.getRemark(),
                lead.getCreatedAt())).toList();
    }
}
