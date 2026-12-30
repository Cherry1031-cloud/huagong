package com.huagong.erp.platform.hr.employee.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.entity.SysCompany;
import com.huagong.erp.platform.company.mapper.SysCompanyMapper;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.dept.entity.SysDept;
import com.huagong.erp.platform.dept.mapper.SysDeptMapper;
import com.huagong.erp.platform.hr.employee.dto.ChangeRequest;
import com.huagong.erp.platform.hr.employee.dto.ChangeView;
import com.huagong.erp.platform.hr.employee.dto.ContractRequest;
import com.huagong.erp.platform.hr.employee.dto.ContractView;
import com.huagong.erp.platform.hr.employee.dto.EmployeeQuery;
import com.huagong.erp.platform.hr.employee.dto.EmployeeRequest;
import com.huagong.erp.platform.hr.employee.dto.EmployeeView;
import com.huagong.erp.platform.hr.employee.entity.HrEmployee;
import com.huagong.erp.platform.hr.employee.entity.HrEmployeeChange;
import com.huagong.erp.platform.hr.employee.entity.HrEmployeeContract;
import com.huagong.erp.platform.hr.employee.mapper.HrEmployeeChangeMapper;
import com.huagong.erp.platform.hr.employee.mapper.HrEmployeeContractMapper;
import com.huagong.erp.platform.hr.employee.mapper.HrEmployeeMapper;
import com.huagong.erp.platform.post.entity.SysPost;
import com.huagong.erp.platform.post.mapper.SysPostMapper;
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
public class EmployeeService {

    private final HrEmployeeMapper employeeMapper;
    private final HrEmployeeContractMapper contractMapper;
    private final HrEmployeeChangeMapper changeMapper;
    private final SysDeptMapper deptMapper;
    private final SysPostMapper postMapper;
    private final SysCompanyMapper companyMapper;
    private final SysUserMapper userMapper;
    private final CompanyService companyService;

    public PageResult<EmployeeView> page(EmployeeQuery query) {
        var wrapper = Wrappers.<HrEmployee>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(HrEmployee::getName, keyword)
                    .or().like(HrEmployee::getEmployeeNo, keyword)
                    .or().like(HrEmployee::getPhone, keyword));
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(HrEmployee::getStatus, query.getStatus());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(HrEmployee::getDeptId, query.getDeptId());
        }
        Long companyId = query.getCompanyId() != null ? query.getCompanyId() : CompanyContext.get();
        if (companyId != null) {
            companyService.assertAccess(companyId);
            wrapper.eq(HrEmployee::getCompanyId, companyId);
        } else if (!companyService.seesAllCompanies()) {
            Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(HrEmployee::getCompanyId, allowed);
            }
        }
        wrapper.orderByDesc(HrEmployee::getCreatedAt).orderByDesc(HrEmployee::getId);
        Page<HrEmployee> page = employeeMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public EmployeeView view(Long id) {
        return toViews(List.of(require(id))).get(0);
    }

    /**
     * Lightweight dropdown options available to any logged-in user so non-HR roles
     * (e.g. sales filtering customers or approvals) do not hit 403 on the HR page API.
     */
    public List<com.huagong.erp.platform.hr.employee.dto.EmployeeOption> options() {
        var wrapper = Wrappers.<HrEmployee>lambdaQuery();
        Long companyId = CompanyContext.get();
        if (companyId != null) {
            wrapper.eq(HrEmployee::getCompanyId, companyId);
        } else if (!companyService.seesAllCompanies()) {
            Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(HrEmployee::getCompanyId, allowed);
            }
        }
        wrapper.orderByAsc(HrEmployee::getEmployeeNo).last("limit 1000");
        return employeeMapper.selectList(wrapper).stream()
                .map(e -> new com.huagong.erp.platform.hr.employee.dto.EmployeeOption(
                        e.getId(), e.getName(), e.getEmployeeNo(), e.getDeptId()))
                .toList();
    }

    @Transactional
    public Long create(EmployeeRequest request) {
        ensureNoUnique(request.employeeNo(), null);
        HrEmployee employee = new HrEmployee();
        apply(employee, request);
        employeeMapper.insert(employee);
        return employee.getId();
    }

    @Transactional
    public void update(Long id, EmployeeRequest request) {
        HrEmployee employee = require(id);
        ensureNoUnique(request.employeeNo(), id);
        apply(employee, request);
        employeeMapper.updateById(employee);
    }

    @Transactional
    public void onboard(Long id, com.huagong.erp.platform.hr.employee.dto.OnboardRequest request) {
        HrEmployee employee = require(id);
        if ("RESIGNED".equals(employee.getStatus())) {
            throw BizException.conflict("离职员工不能重新入职");
        }
        employee.setStatus("PROBATION");
        if (request.hireDate() != null) {
            employee.setHireDate(request.hireDate());
        }
        if (request.deptId() != null) {
            employee.setDeptId(request.deptId());
        }
        if (request.postId() != null) {
            employee.setPostId(request.postId());
        }
        employeeMapper.updateById(employee);
        recordChange(employee, "ONBOARD", request.reason(), null, null);
    }

    @Transactional
    public void regularize(Long id, com.huagong.erp.platform.hr.employee.dto.RegularizeRequest request) {
        HrEmployee employee = require(id);
        if (!"PROBATION".equals(employee.getStatus())) {
            throw BizException.conflict("只有试用期员工可以转正");
        }
        employee.setStatus("ACTIVE");
        employeeMapper.updateById(employee);
        recordChange(employee, "REGULAR", request.reason(),
                request.effectiveDate(), null);
    }

    private void recordChange(HrEmployee employee, String type, String reason,
                              java.time.LocalDate effectiveDate, String ignored) {
        HrEmployeeChange change = new HrEmployeeChange();
        change.setEmployeeId(employee.getId());
        change.setChangeType(type);
        change.setEffectiveDate(effectiveDate == null ? java.time.LocalDate.now() : effectiveDate);
        change.setFromDeptId(employee.getDeptId());
        change.setToDeptId(employee.getDeptId());
        change.setFromPostId(employee.getPostId());
        change.setToPostId(employee.getPostId());
        change.setReason(reason);
        change.setStatus("DONE");
        changeMapper.insert(change);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        employeeMapper.deleteById(id);
    }

    public List<ContractView> contracts(Long employeeId) {
        require(employeeId);
        return contractMapper.selectList(Wrappers.<HrEmployeeContract>lambdaQuery()
                        .eq(HrEmployeeContract::getEmployeeId, employeeId)
                        .orderByDesc(HrEmployeeContract::getStartDate)
                        .orderByDesc(HrEmployeeContract::getId))
                .stream().map(this::toContractView).toList();
    }

    @Transactional
    public Long createContract(Long employeeId, ContractRequest request) {
        require(employeeId);
        HrEmployeeContract contract = new HrEmployeeContract();
        contract.setEmployeeId(employeeId);
        applyContract(contract, request);
        contractMapper.insert(contract);
        return contract.getId();
    }

    @Transactional
    public void updateContract(Long employeeId, Long contractId, ContractRequest request) {
        require(employeeId);
        HrEmployeeContract contract = contractMapper.selectById(contractId);
        if (contract == null || !Objects.equals(contract.getEmployeeId(), employeeId)) {
            throw BizException.notFound("劳动合同不存在");
        }
        applyContract(contract, request);
        contractMapper.updateById(contract);
    }

    public List<ChangeView> changes(Long employeeId) {
        require(employeeId);
        return changeMapper.selectList(Wrappers.<HrEmployeeChange>lambdaQuery()
                        .eq(HrEmployeeChange::getEmployeeId, employeeId)
                        .orderByDesc(HrEmployeeChange::getEffectiveDate)
                        .orderByDesc(HrEmployeeChange::getId))
                .stream().map(this::toChangeView).toList();
    }

    @Transactional
    public Long createChange(Long employeeId, ChangeRequest request) {
        HrEmployee employee = require(employeeId);
        HrEmployeeChange change = new HrEmployeeChange();
        change.setEmployeeId(employeeId);
        change.setChangeType(request.changeType());
        change.setEffectiveDate(request.effectiveDate());
        change.setFromDeptId(employee.getDeptId());
        change.setFromPostId(employee.getPostId());
        change.setToDeptId(request.toDeptId());
        change.setToPostId(request.toPostId());
        change.setReason(request.reason());
        change.setStatus("DONE");
        changeMapper.insert(change);

        if ("TRANSFER".equalsIgnoreCase(request.changeType())
                || "PROMOTION".equalsIgnoreCase(request.changeType())) {
            if (request.toDeptId() != null) {
                employee.setDeptId(request.toDeptId());
            }
            if (request.toPostId() != null) {
                employee.setPostId(request.toPostId());
            }
            employeeMapper.updateById(employee);
        } else if ("RESIGN".equalsIgnoreCase(request.changeType())) {
            employee.setStatus("RESIGNED");
            employeeMapper.updateById(employee);
        }
        return change.getId();
    }

    private HrEmployee require(Long id) {
        HrEmployee employee = employeeMapper.selectById(id);
        if (employee == null) {
            throw BizException.notFound("员工不存在");
        }
        return employee;
    }

    private void validateUserLink(HrEmployee employee, Long userId) {
        if (userId == null) {
            return;
        }
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw BizException.badRequest("关联的系统用户不存在");
        }
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw BizException.badRequest("关联的系统用户已停用");
        }
        Long linked = employeeMapper.selectCount(Wrappers.<HrEmployee>lambdaQuery()
                .eq(HrEmployee::getUserId, userId)
                .ne(employee.getId() != null, HrEmployee::getId, employee.getId()));
        if (linked != null && linked > 0) {
            throw BizException.conflict("该用户已关联其他员工");
        }
    }

    private void ensureNoUnique(String employeeNo, Long excludeId) {
        Long count = employeeMapper.selectCount(Wrappers.<HrEmployee>lambdaQuery()
                .eq(HrEmployee::getEmployeeNo, employeeNo)
                .ne(excludeId != null, HrEmployee::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("员工编号已存在");
        }
    }

    private void apply(HrEmployee employee, EmployeeRequest request) {
        employee.setEmployeeNo(request.employeeNo().trim());
        employee.setName(request.name().trim());
        employee.setGender(request.gender());
        employee.setPhone(request.phone());
        employee.setEmail(request.email());
        employee.setIdCard(request.idCard());
        Long companyId = request.companyId();
        if (companyId == null) {
            companyId = CompanyContext.get();
        }
        if (companyId == null) {
            companyId = companyService.resolveForCreate();
        } else {
            companyService.assertAccess(companyId);
        }
        employee.setCompanyId(companyId);
        employee.setDeptId(request.deptId());
        employee.setPostId(request.postId());
        Long userId = request.userId();
        if (!Objects.equals(employee.getUserId(), userId)) {
            validateUserLink(employee, userId);
        }
        employee.setUserId(userId);
        employee.setHireDate(request.hireDate());
        employee.setStatus(StringUtils.hasText(request.status()) ? request.status() : "ACTIVE");
        employee.setAddress(request.address());
        employee.setEmergencyContact(request.emergencyContact());
        employee.setEmergencyPhone(request.emergencyPhone());
        employee.setRemark(request.remark());
    }

    private void applyContract(HrEmployeeContract contract, ContractRequest request) {
        contract.setContractNo(request.contractNo().trim());
        contract.setContractType(StringUtils.hasText(request.contractType()) ? request.contractType() : "FIXED");
        contract.setStartDate(request.startDate());
        contract.setEndDate(request.endDate());
        contract.setStatus(StringUtils.hasText(request.status()) ? request.status() : "ACTIVE");
        contract.setRemark(request.remark());
    }

    private List<EmployeeView> toViews(List<HrEmployee> employees) {
        if (employees.isEmpty()) {
            return List.of();
        }
        Set<Long> deptIds = employees.stream().map(HrEmployee::getDeptId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> deptNames = deptIds.isEmpty() ? Map.of()
                : deptMapper.selectBatchIds(deptIds).stream()
                .collect(Collectors.toMap(SysDept::getId, SysDept::getName));
        Set<Long> postIds = employees.stream().map(HrEmployee::getPostId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> postNames = postIds.isEmpty() ? Map.of()
                : postMapper.selectBatchIds(postIds).stream()
                .collect(Collectors.toMap(SysPost::getId, SysPost::getName));
        Set<Long> companyIds = employees.stream().map(HrEmployee::getCompanyId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> companyNames = companyIds.isEmpty() ? Map.of()
                : companyMapper.selectBatchIds(companyIds).stream()
                .collect(Collectors.toMap(SysCompany::getId, SysCompany::getName));
        Set<Long> userIds = employees.stream().map(HrEmployee::getUserId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> userNames = userIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, SysUser::getUsername));

        return employees.stream().map(employee -> new EmployeeView(
                employee.getId(), employee.getEmployeeNo(), employee.getName(),
                employee.getGender(), employee.getPhone(), employee.getEmail(), employee.getIdCard(),
                employee.getCompanyId(),
                employee.getCompanyId() == null ? null : companyNames.get(employee.getCompanyId()),
                employee.getDeptId(),
                employee.getDeptId() == null ? null : deptNames.get(employee.getDeptId()),
                employee.getPostId(),
                employee.getPostId() == null ? null : postNames.get(employee.getPostId()),
                employee.getUserId(),
                employee.getUserId() == null ? null : userNames.get(employee.getUserId()),
                employee.getHireDate(), employee.getStatus(),
                employee.getAddress(), employee.getEmergencyContact(), employee.getEmergencyPhone(),
                employee.getRemark(), employee.getCreatedAt())).toList();
    }

    private ContractView toContractView(HrEmployeeContract contract) {
        return new ContractView(contract.getId(), contract.getEmployeeId(), contract.getContractNo(),
                contract.getContractType(), contract.getStartDate(), contract.getEndDate(),
                contract.getStatus(), contract.getRemark(), contract.getCreatedAt());
    }

    private ChangeView toChangeView(HrEmployeeChange change) {
        return new ChangeView(change.getId(), change.getEmployeeId(), change.getChangeType(),
                change.getEffectiveDate(), change.getFromDeptId(), change.getToDeptId(),
                change.getFromPostId(), change.getToPostId(), change.getReason(),
                change.getStatus(), change.getCreatedAt());
    }
}
