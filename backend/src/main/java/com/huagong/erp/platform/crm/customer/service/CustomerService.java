package com.huagong.erp.platform.crm.customer.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.auth.security.DataScopeService;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.crm.customer.dto.ContactRequest;
import com.huagong.erp.platform.crm.customer.dto.CustomerExportRow;
import com.huagong.erp.platform.crm.customer.dto.CustomerQuery;
import com.huagong.erp.platform.crm.customer.dto.CustomerRequest;
import com.huagong.erp.platform.crm.customer.dto.CustomerView;
import com.huagong.erp.platform.crm.customer.entity.CrmContact;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmContactMapper;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.crm.followup.entity.CrmFollowUp;
import com.huagong.erp.platform.crm.followup.mapper.CrmFollowUpMapper;
import com.huagong.erp.platform.dept.entity.SysDept;
import com.huagong.erp.platform.dept.mapper.SysDeptMapper;
import com.huagong.erp.platform.dept.service.DeptScopeService;
import com.huagong.erp.platform.number.service.NumberRuleService;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CustomerService {

    private final CrmCustomerMapper customerMapper;
    private final CrmContactMapper contactMapper;
    private final CrmFollowUpMapper followUpMapper;
    private final NumberRuleService numberRuleService;
    private final DataScopeService dataScopeService;
    private final DeptScopeService deptScopeService;
    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;
    private final CompanyService companyService;
    private final JdbcTemplate jdbc;

    public PageResult<CustomerView> page(CustomerQuery query) {
        Page<CrmCustomer> page = customerMapper.selectPage(query.toPage(), buildQuery(query));
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public List<CustomerExportRow> exportRows(CustomerQuery query) {
        List<CustomerView> views = toViews(customerMapper.selectList(buildQuery(query)));
        return views.stream().map(view -> {
            CustomerExportRow row = new CustomerExportRow();
            row.setCode(view.code());
            row.setName(view.name());
            row.setType(typeLabel(view.type()));
            row.setLevel(levelLabel(view.level()));
            row.setIntentLevel(intentLabel(view.intentLevel()));
            row.setSource(sourceLabel(view.source()));
            row.setOwnerName(view.ownerName());
            row.setDeptName(view.deptName());
            row.setLastFollowUpOwnerName(view.lastFollowUpOwnerName());
            row.setLastFollowUpTime(view.lastFollowUpTime() == null ? ""
                    : view.lastFollowUpTime().toString().replace('T', ' '));
            row.setPhone(view.phone());
            row.setEmail(view.email());
            row.setAddress(view.address());
            row.setCreditLimit(view.creditLimit());
            row.setStatusText(Integer.valueOf(1).equals(view.status()) ? "正常" : "停用");
            row.setCreatedAt(view.createdAt() == null ? "" : view.createdAt().toString().replace('T', ' '));
            return row;
        }).toList();
    }

    private com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<CrmCustomer> buildQuery(
            CustomerQuery query) {
        var wrapper = Wrappers.<CrmCustomer>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(CrmCustomer::getName, keyword)
                    .or().like(CrmCustomer::getCode, keyword)
                    .or().like(CrmCustomer::getPhone, keyword));
        }
        if (StringUtils.hasText(query.getType())) {
            wrapper.eq(CrmCustomer::getType, query.getType());
        }
        if (StringUtils.hasText(query.getLevel())) {
            wrapper.eq(CrmCustomer::getLevel, query.getLevel());
        }
        if (StringUtils.hasText(query.getIntentLevel())) {
            wrapper.eq(CrmCustomer::getIntentLevel, query.getIntentLevel());
        }
        if (query.getStatus() != null) {
            wrapper.eq(CrmCustomer::getStatus, query.getStatus());
        }
        if (query.getOwnerId() != null) {
            wrapper.eq(CrmCustomer::getOwnerId, query.getOwnerId());
        }
        if (query.getDeptId() != null) {
            Set<Long> deptIds = deptScopeService.descendantIds(query.getDeptId());
            if (deptIds.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(CrmCustomer::getDeptId, deptIds);
            }
        }
        if (CompanyContext.get() != null) {
            companyService.assertAccess(CompanyContext.get());
            wrapper.eq(CrmCustomer::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(CrmCustomer::getCompanyId, allowed);
            }
        }
        dataScopeService.apply(wrapper, CrmCustomer::getDeptId, CrmCustomer::getOwnerId);
        wrapper.orderByDesc(CrmCustomer::getCreatedAt).orderByDesc(CrmCustomer::getId);
        return wrapper;
    }

    private static String typeLabel(String type) {
        if ("PERSON".equals(type)) return "个人";
        if ("COMPANY".equals(type)) return "单位";
        return type;
    }

    private static String intentLabel(String intent) {
        if (intent == null) return "";
        return switch (intent) {
            case "HIGH" -> "高意向";
            case "MEDIUM" -> "中意向";
            case "LOW" -> "低意向";
            case "DEAL" -> "已成交";
            case "LOST" -> "已流失";
            default -> intent;
        };
    }

    private static String levelLabel(String level) {
        if ("A".equals(level)) return "重点";
        if ("B".equals(level)) return "普通";
        if ("C".equals(level)) return "潜在";
        return level;
    }

    private static String sourceLabel(String source) {
        if (source == null) return "";
        return switch (source) {
            case "PHONE" -> "电话";
            case "VISIT" -> "拜访";
            case "REFERRAL" -> "转介绍";
            case "WEB" -> "网络";
            case "OTHER" -> "其他";
            default -> source;
        };
    }

    public CustomerView view(Long id) {
        return toViews(List.of(requireVisible(id))).get(0);
    }

    @Transactional
    public Long create(CustomerRequest request) {
        LoginUser owner = CurrentUser.require();
        String code = numberRuleService.next("CUSTOMER");

        CrmCustomer customer = new CrmCustomer();
        customer.setCode(code);
        customer.setName(request.name());
        apply(customer, request);
        customer.setOwnerId(owner.id());
        customer.setDeptId(owner.deptId());
        customer.setCompanyId(companyService.resolveForCreate(request.companyId()));
        customerMapper.insert(customer);
        return customer.getId();
    }

    @Transactional
    public void update(Long id, CustomerRequest request) {
        CrmCustomer customer = requireVisible(id);
        customer.setName(request.name());
        apply(customer, request);
        customerMapper.updateById(customer);
    }

    @Transactional
    public void transfer(Long id, Long ownerId) {
        requireVisible(id);
        SysUser owner = userMapper.selectById(ownerId);
        if (owner == null || !Integer.valueOf(1).equals(owner.getStatus())) {
            throw BizException.badRequest("接收人不存在或已停用");
        }
        CrmCustomer customer = requireVisible(id);
        customer.setOwnerId(owner.getId());
        customer.setDeptId(owner.getDeptId());
        customerMapper.updateById(customer);
    }

    @Transactional
    public void merge(Long sourceId, Long targetId) {
        if (sourceId.equals(targetId)) {
            throw BizException.badRequest("不能合并到自身");
        }
        requireVisible(sourceId);
        requireVisible(targetId);
        Integer referenced = jdbc.queryForObject("""
                SELECT
                  (SELECT COUNT(*) FROM sal_contract WHERE customer_id = ? AND deleted_at IS NULL)
                + (SELECT COUNT(*) FROM sal_quotation WHERE customer_id = ? AND deleted_at IS NULL)
                """, Integer.class, sourceId, sourceId);
        if (referenced != null && referenced > 0) {
            throw BizException.conflict("源客户已有合同或报价，不能合并");
        }
        jdbc.update("UPDATE crm_contact SET customer_id = ? WHERE customer_id = ?",
                targetId, sourceId);
        jdbc.update("UPDATE crm_follow_up SET customer_id = ? WHERE customer_id = ?",
                targetId, sourceId);
        customerMapper.deleteById(sourceId);
    }

    public List<CustomerView> duplicates(String name) {
        if (!StringUtils.hasText(name)) {
            return List.of();
        }
        var wrapper = Wrappers.<CrmCustomer>lambdaQuery()
                .eq(CrmCustomer::getName, name.trim())
                .last("limit 10");
        dataScopeService.apply(wrapper, CrmCustomer::getDeptId, CrmCustomer::getOwnerId);
        return toViews(customerMapper.selectList(wrapper));
    }

    @Transactional
    public void delete(Long id) {
        requireVisible(id);
        customerMapper.deleteById(id);
        contactMapper.delete(Wrappers.<CrmContact>lambdaQuery().eq(CrmContact::getCustomerId, id));
    }

    public List<CrmContact> contacts(Long customerId) {
        requireVisible(customerId);
        return contactMapper.selectList(Wrappers.<CrmContact>lambdaQuery()
                .eq(CrmContact::getCustomerId, customerId)
                .orderByDesc(CrmContact::getIsPrimary)
                .orderByAsc(CrmContact::getId));
    }

    @Transactional
    public Long addContact(Long customerId, ContactRequest request) {
        requireVisible(customerId);
        if (Integer.valueOf(1).equals(request.isPrimary())) {
            clearPrimary(customerId, null);
        }
        CrmContact contact = new CrmContact();
        contact.setCustomerId(customerId);
        applyContact(contact, request);
        contactMapper.insert(contact);
        return contact.getId();
    }

    @Transactional
    public void updateContact(Long customerId, Long contactId, ContactRequest request) {
        requireVisible(customerId);
        CrmContact contact = contactMapper.selectOne(Wrappers.<CrmContact>lambdaQuery()
                .eq(CrmContact::getId, contactId)
                .eq(CrmContact::getCustomerId, customerId));
        if (contact == null) {
            throw BizException.notFound("联系人不存在");
        }
        if (Integer.valueOf(1).equals(request.isPrimary())) {
            clearPrimary(customerId, contactId);
        }
        applyContact(contact, request);
        contactMapper.updateById(contact);
    }

    @Transactional
    public void deleteContact(Long customerId, Long contactId) {
        requireVisible(customerId);
        contactMapper.delete(Wrappers.<CrmContact>lambdaQuery()
                .eq(CrmContact::getId, contactId)
                .eq(CrmContact::getCustomerId, customerId));
    }

    public void assertVisible(Long customerId) {
        requireVisible(customerId);
    }

    private CrmCustomer requireVisible(Long id) {
        var wrapper = Wrappers.<CrmCustomer>lambdaQuery().eq(CrmCustomer::getId, id);
        dataScopeService.apply(wrapper, CrmCustomer::getDeptId, CrmCustomer::getOwnerId);
        CrmCustomer customer = customerMapper.selectOne(wrapper);
        if (customer == null) {
            throw BizException.notFound("客户不存在或无权访问");
        }
        return customer;
    }

    private void clearPrimary(Long customerId, Long excludeId) {
        contactMapper.update(null, Wrappers.<CrmContact>lambdaUpdate()
                .eq(CrmContact::getCustomerId, customerId)
                .ne(excludeId != null, CrmContact::getId, excludeId)
                .set(CrmContact::getIsPrimary, 0));
    }

    private void apply(CrmCustomer customer, CustomerRequest request) {
        customer.setShortName(request.shortName());
        customer.setType(StringUtils.hasText(request.type()) ? request.type() : "COMPANY");
        customer.setCategory(request.category());
        customer.setLevel(request.level());
        customer.setIntentLevel(request.intentLevel());
        customer.setSource(request.source());
        customer.setIndustry(request.industry());
        customer.setRegion(request.region());
        customer.setPhone(request.phone());
        customer.setEmail(request.email());
        customer.setTaxNo(request.taxNo());
        customer.setAddress(request.address());
        customer.setCreditLimit(request.creditLimit() == null ? BigDecimal.ZERO : request.creditLimit());
        customer.setStatus(request.status() == null ? 1 : request.status());
        customer.setRemark(request.remark());
    }

    private void applyContact(CrmContact contact, ContactRequest request) {
        contact.setName(request.name());
        contact.setGender(request.gender());
        contact.setTitle(request.title());
        contact.setPhone(request.phone());
        contact.setMobile(request.mobile());
        contact.setEmail(request.email());
        contact.setWechat(request.wechat());
        contact.setIsPrimary(request.isPrimary() == null ? 0 : request.isPrimary());
        contact.setRemark(request.remark());
    }

    private List<CustomerView> toViews(List<CrmCustomer> customers) {
        if (customers.isEmpty()) {
            return List.of();
        }
        Set<Long> ownerIds = customers.stream().map(CrmCustomer::getOwnerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> ownerNames = ownerIds.isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(ownerIds).stream()
                        .collect(Collectors.toMap(SysUser::getId,
                                user -> StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername()));
        Set<Long> deptIds = customers.stream().map(CrmCustomer::getDeptId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> deptNames = deptIds.isEmpty()
                ? Map.of()
                : deptMapper.selectBatchIds(deptIds).stream()
                        .collect(Collectors.toMap(SysDept::getId, SysDept::getName));

        Set<Long> customerIds = customers.stream().map(CrmCustomer::getId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, CrmFollowUp> lastFollowUps = customerIds.isEmpty()
                ? Map.of()
                : followUpMapper.selectList(Wrappers.<CrmFollowUp>lambdaQuery()
                        .in(CrmFollowUp::getCustomerId, customerIds)
                        .orderByDesc(CrmFollowUp::getCreatedAt)
                        .orderByDesc(CrmFollowUp::getId)).stream()
                .collect(Collectors.toMap(CrmFollowUp::getCustomerId, followUp -> followUp,
                        (first, second) -> first));
        Set<Long> followUpOwnerIds = lastFollowUps.values().stream()
                .map(CrmFollowUp::getOwnerId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> followUpOwnerNames = followUpOwnerIds.isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(followUpOwnerIds).stream()
                        .collect(Collectors.toMap(SysUser::getId,
                                user -> StringUtils.hasText(user.getRealName())
                                        ? user.getRealName() : user.getUsername()));

        return customers.stream().map(customer -> {
            CrmFollowUp last = lastFollowUps.get(customer.getId());
            return new CustomerView(
                customer.getId(),
                customer.getCode(),
                customer.getCompanyId(),
                customer.getName(),
                customer.getShortName(),
                customer.getType(),
                customer.getCategory(),
                customer.getLevel(),
                customer.getIntentLevel(),
                customer.getSource(),
                customer.getIndustry(),
                customer.getRegion(),
                customer.getOwnerId(),
                customer.getOwnerId() == null ? null : ownerNames.get(customer.getOwnerId()),
                customer.getDeptId(),
                customer.getDeptId() == null ? null : deptNames.get(customer.getDeptId()),
                last == null || last.getOwnerId() == null ? null
                        : followUpOwnerNames.get(last.getOwnerId()),
                last == null ? null : last.getCreatedAt(),
                customer.getPhone(),
                customer.getEmail(),
                customer.getTaxNo(),
                customer.getAddress(),
                customer.getCreditLimit(),
                customer.getStatus(),
                customer.getRemark(),
                customer.getCreatedAt());
        }).toList();
    }
}
