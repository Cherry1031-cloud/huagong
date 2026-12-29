package com.huagong.erp.platform.crm.followup.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.DataScopeService;
import com.huagong.erp.platform.auth.security.DataScopeType;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.crm.customer.entity.CrmContact;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmContactMapper;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.approval.entity.SysApprovalInstance;
import com.huagong.erp.platform.approval.mapper.SysApprovalInstanceMapper;
import com.huagong.erp.platform.crm.customer.service.CustomerService;
import com.huagong.erp.platform.crm.followup.dto.EmployeeActivity;
import com.huagong.erp.platform.crm.followup.dto.FollowUpRequest;
import com.huagong.erp.platform.crm.followup.dto.FollowUpView;
import com.huagong.erp.platform.crm.followup.dto.WorkLogExportRow;
import com.huagong.erp.platform.crm.followup.dto.WorkLogQuery;
import com.huagong.erp.platform.crm.followup.dto.WorkLogReport;
import com.huagong.erp.platform.crm.followup.dto.WorkLogSummary;
import com.huagong.erp.platform.crm.followup.dto.WorkLogView;
import com.huagong.erp.platform.crm.followup.entity.CrmFollowUp;
import com.huagong.erp.platform.crm.followup.mapper.CrmFollowUpMapper;
import com.huagong.erp.platform.crm.lead.dto.LeadFollowView;
import com.huagong.erp.platform.crm.lead.entity.CrmLead;
import com.huagong.erp.platform.crm.lead.entity.CrmLeadFollow;
import com.huagong.erp.platform.crm.lead.mapper.CrmLeadFollowMapper;
import com.huagong.erp.platform.crm.lead.mapper.CrmLeadMapper;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceClock;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceClockMapper;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.payment.entity.SalReceiptRecord;
import com.huagong.erp.platform.sales.payment.mapper.SalReceiptRecordMapper;
import com.huagong.erp.platform.dept.entity.SysDept;
import com.huagong.erp.platform.dept.mapper.SysDeptMapper;
import com.huagong.erp.platform.hr.employee.entity.HrEmployee;
import com.huagong.erp.platform.hr.employee.mapper.HrEmployeeMapper;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FollowUpService {

    private final CrmFollowUpMapper followUpMapper;
    private final SalContractMapper contractMapper;
    private final SysApprovalInstanceMapper approvalInstanceMapper;
    private final SalReceiptRecordMapper receiptRecordMapper;
    private final HrAttendanceClockMapper attendanceClockMapper;
    private final CustomerService customerService;
    private final CrmCustomerMapper customerMapper;
    private final CrmContactMapper contactMapper;
    private final SysUserMapper userMapper;
    private final EmployeeDirectory employeeDirectory;
    private final SysDeptMapper deptMapper;
    private final HrEmployeeMapper employeeMapper;
    private final DataScopeService dataScopeService;
    private final CrmLeadFollowMapper leadFollowMapper;
    private final CrmLeadMapper leadMapper;

    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    public PageResult<FollowUpView> pageByCustomer(Long customerId, PageParam query) {
        customerService.assertVisible(customerId);
        var wrapper = Wrappers.<CrmFollowUp>lambdaQuery().eq(CrmFollowUp::getCustomerId, customerId);
        dataScopeService.apply(wrapper, CrmFollowUp::getDeptId, CrmFollowUp::getOwnerId);
        wrapper.orderByDesc(CrmFollowUp::getCreatedAt).orderByDesc(CrmFollowUp::getId);

        Page<CrmFollowUp> page = followUpMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public PageResult<FollowUpView> reminders(String scope, PageParam query) {
        LoginUser user = CurrentUser.require();
        var wrapper = Wrappers.<CrmFollowUp>lambdaQuery()
                .eq(CrmFollowUp::getOwnerId, user.id())
                .isNotNull(CrmFollowUp::getNextTime);

        if ("TODAY".equalsIgnoreCase(scope)) {
            LocalDateTime start = LocalDate.now().atStartOfDay();
            wrapper.ge(CrmFollowUp::getNextTime, start)
                    .lt(CrmFollowUp::getNextTime, start.plusDays(1));
        } else if ("OVERDUE".equalsIgnoreCase(scope)) {
            wrapper.lt(CrmFollowUp::getNextTime, LocalDateTime.now());
        }

        wrapper.orderByAsc(CrmFollowUp::getNextTime).orderByDesc(CrmFollowUp::getId);
        Page<CrmFollowUp> page = followUpMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * One day of customer activity for the work-log page: every follow-up of
     * the day plus the customers touched, their intent level, and how many new
     * customers were created. Data scope is always applied, so a salesperson
     * sees only their own work and a manager sees their department.
     */
    public WorkLogReport workLog(WorkLogQuery query) {
        LocalDate date = query.getDate() == null ? LocalDate.now() : query.getDate();
        LocalDate from = query.getDateFrom() == null ? date : query.getDateFrom();
        LocalDate to = query.getDateTo() == null ? from : query.getDateTo();
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();

        List<CrmFollowUp> all = followUpMapper.selectList(workLogWrapper(query, start, end));
        Map<Long, CrmCustomer> customers = customersOf(all.stream()
                .map(CrmFollowUp::getCustomerId).filter(Objects::nonNull)
                .collect(Collectors.toSet()));

        Page<CrmFollowUp> page = followUpMapper.selectPage(query.toPage(),
                workLogWrapper(query, start, end)
                        .orderByDesc(CrmFollowUp::getCreatedAt)
                        .orderByDesc(CrmFollowUp::getId));

        Set<Long> visitedCustomers = all.stream()
                .map(CrmFollowUp::getCustomerId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        long highIntent = visitedCustomers.stream()
                .map(customers::get).filter(Objects::nonNull)
                .filter(customer -> "HIGH".equals(customer.getIntentLevel()))
                .count();
        Long reportOwnerId = query.getOwnerId();
        if (query.getEmployeeId() != null) {
            HrEmployee employee = employeeMapper.selectById(query.getEmployeeId());
            reportOwnerId = employee == null ? null : employee.getUserId();
        }
        List<CrmCustomer> newCustomers = customerMapper.selectList(
                newCustomerWrapper(reportOwnerId, start, end));

        List<SalContract> contracts = contractsSignedOn(date, reportOwnerId);
        List<SysApprovalInstance> approvals = approvalsSubmittedOn(date, reportOwnerId);
        List<SalReceiptRecord> receipts = receiptsOn(start, end, reportOwnerId);
        List<HrAttendanceClock> attendanceIssues = attendanceIssuesOn(date, reportOwnerId);
        List<CrmLeadFollow> leadFollows = leadFollowMapper.selectList(leadFollowWrapper(query, start, end));
        List<CrmLead> newLeads = leadMapper.selectList(newLeadWrapper(reportOwnerId, start, end));
        List<LeadFollowView> leadFollowViews = toLeadFollowViews(leadFollows);
        Set<Long> rosterOwners = new LinkedHashSet<>();
        LoginUser current = CurrentUser.get();
        if (current != null && current.dataScope() == DataScopeType.ALL
                && query.getOwnerId() == null && query.getEmployeeId() == null && query.getDeptId() == null) {
            for (SysUser user : userMapper.selectList(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getStatus, 1))) {
                rosterOwners.add(user.getId());
            }
        }
        BigDecimal contractAmount = contracts.stream()
                .map(SalContract::getTotalAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal receiptAmount = receipts.stream().map(SalReceiptRecord::getAmount)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        WorkLogSummary summary = new WorkLogSummary(date, all.size(),
                all.stream().filter(f -> "VISIT".equals(f.getType())).count(),
                visitedCustomers.size(), highIntent, newCustomers.size(),
                contracts.size(), contractAmount, receipts.size(), receiptAmount,
                leadFollows.size(), newLeads.size());
        return new WorkLogReport(summary, new PageResult<>(toWorkLogViews(page.getRecords(), customers),
                page.getTotal(), page.getCurrent(), page.getSize()),
                activities(all, newCustomers, contracts, approvals, receipts, attendanceIssues,
                        leadFollows, newLeads, rosterOwners), leadFollowViews);
    }

    private List<SalContract> contractsSignedOn(LocalDate date, Long ownerId) {
        var wrapper = Wrappers.<SalContract>lambdaQuery()
                .eq(SalContract::getSignDate, date)
                .in(SalContract::getStatus, "ACTIVE", "COMPLETED");
        if (ownerId != null) {
            wrapper.eq(SalContract::getOwnerId, ownerId);
        }
        dataScopeService.apply(wrapper, SalContract::getDeptId, SalContract::getOwnerId);
        return contractMapper.selectList(wrapper);
    }

    private List<SysApprovalInstance> approvalsSubmittedOn(LocalDate date, Long ownerId) {
        var wrapper = Wrappers.<SysApprovalInstance>lambdaQuery()
                .ge(SysApprovalInstance::getCreatedAt, date.atStartOfDay())
                .lt(SysApprovalInstance::getCreatedAt, date.plusDays(1).atStartOfDay());
        if (ownerId != null) {
            wrapper.eq(SysApprovalInstance::getApplicantId, ownerId);
        }
        dataScopeService.apply(wrapper, SysApprovalInstance::getEmployeeDeptId, SysApprovalInstance::getApplicantId);
        return approvalInstanceMapper.selectList(wrapper);
    }

    private List<SalReceiptRecord> receiptsOn(LocalDateTime start, LocalDateTime end, Long ownerId) {
        var wrapper = Wrappers.<SalReceiptRecord>lambdaQuery()
                .ge(SalReceiptRecord::getReceivedAt, start)
                .lt(SalReceiptRecord::getReceivedAt, end);
        if (ownerId != null) {
            wrapper.eq(SalReceiptRecord::getReceivedBy, ownerId);
        }
        dataScopeService.apply(wrapper, SalReceiptRecord::getEmployeeDeptId, SalReceiptRecord::getReceivedBy);
        return receiptRecordMapper.selectList(wrapper);
    }

    private List<HrAttendanceClock> attendanceIssuesOn(LocalDate date, Long ownerId) {
        var wrapper = Wrappers.<HrAttendanceClock>lambdaQuery()
                .eq(HrAttendanceClock::getWorkDate, date);
        if (ownerId != null) {
            wrapper.eq(HrAttendanceClock::getUserId, ownerId);
        }
        String userScope = dataScopeService.conditionSql("dept_id", "id");
        if (userScope != null) {
            long tenant = com.huagong.erp.common.tenant.TenantContext.getOrDefault();
            wrapper.inSql(HrAttendanceClock::getUserId, "select id from sys_user where tenant_id = "
                    + tenant + " and deleted_at is null and " + userScope);
        }
        return attendanceClockMapper.selectList(wrapper);
    }

    private List<EmployeeActivity> activities(List<CrmFollowUp> followUps,
                                              List<CrmCustomer> newCustomers,
                                              List<SalContract> contracts,
                                              List<SysApprovalInstance> approvals,
                                              List<SalReceiptRecord> receipts,
                                              List<HrAttendanceClock> attendanceIssues,
                                              List<CrmLeadFollow> leadFollows,
                                              List<CrmLead> newLeads,
                                              Set<Long> rosterOwners) {
        Set<Long> owners = new LinkedHashSet<>();
        owners.addAll(rosterOwners);
        followUps.forEach(f -> owners.add(f.getOwnerId()));
        newCustomers.forEach(c -> owners.add(c.getOwnerId()));
        contracts.forEach(c -> owners.add(c.getOwnerId()));
        approvals.forEach(a -> owners.add(a.getApplicantId()));
        receipts.forEach(r -> owners.add(r.getReceivedBy()));
        attendanceIssues.forEach(a -> owners.add(a.getUserId()));
        leadFollows.forEach(f -> owners.add(f.getOwnerId()));
        newLeads.forEach(l -> owners.add(l.getOwnerId()));
        if (owners.isEmpty()) {
            return List.of();
        }
        Set<Long> named = owners.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> names = new HashMap<>();
        Map<Long, com.huagong.erp.platform.hr.employee.service.EmployeeDirectory.EmployeeRef> employees =
                employeeDirectory.byUserIds(named);
        if (!named.isEmpty()) {
            userMapper.selectBatchIds(named).forEach(user ->
                    names.put(user.getId(), StringUtils.hasText(user.getRealName())
                            ? user.getRealName() : user.getUsername()));
        }
        employees.forEach((userId, employee) -> names.put(userId, employee.name()));

        List<EmployeeActivity> result = new ArrayList<>();
        for (Long ownerId : owners) {
            List<CrmFollowUp> mine = followUps.stream()
                    .filter(f -> Objects.equals(f.getOwnerId(), ownerId)).toList();
            long newCount = newCustomers.stream()
                    .filter(c -> Objects.equals(c.getOwnerId(), ownerId)).count();
            List<SalContract> myContracts = contracts.stream()
                    .filter(c -> Objects.equals(c.getOwnerId(), ownerId)).toList();
            BigDecimal amount = myContracts.stream().map(SalContract::getTotalAmount)
                    .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
            long approvalCount = approvals.stream()
                    .filter(a -> Objects.equals(a.getApplicantId(), ownerId)).count();
            List<SalReceiptRecord> myReceipts = receipts.stream()
                    .filter(r -> Objects.equals(r.getReceivedBy(), ownerId)).toList();
            BigDecimal receiptAmount = myReceipts.stream().map(SalReceiptRecord::getAmount)
                    .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
            List<HrAttendanceClock> myClocks = attendanceIssues.stream()
                    .filter(a -> Objects.equals(a.getUserId(), ownerId)).toList();
            long attendanceIssueCount = myClocks.stream()
                    .filter(a -> HrAttendanceClock.STATUS_LATE.equals(a.getStatus())
                            || HrAttendanceClock.STATUS_EARLY.equals(a.getStatus()))
                    .count();
            boolean hasIn = myClocks.stream().anyMatch(a -> "IN".equals(a.getClockType()));
            boolean hasOut = myClocks.stream().anyMatch(a -> "OUT".equals(a.getClockType()));
            if (!myClocks.isEmpty() && (!hasIn || !hasOut)) {
                attendanceIssueCount++;
            }
            var employee = ownerId == null ? null : employees.get(ownerId);
            long myLeadFollows = leadFollows.stream()
                    .filter(f -> Objects.equals(f.getOwnerId(), ownerId)).count();
            long myNewLeads = newLeads.stream()
                    .filter(l -> Objects.equals(l.getOwnerId(), ownerId)).count();
            String clockIn = myClocks.stream()
                    .filter(a -> "IN".equals(a.getClockType()) && a.getClockTime() != null)
                    .map(a -> a.getClockTime().toLocalTime())
                    .min(LocalTime::compareTo).map(t -> t.format(HHMM)).orElse(null);
            String clockOut = myClocks.stream()
                    .filter(a -> "OUT".equals(a.getClockType()) && a.getClockTime() != null)
                    .map(a -> a.getClockTime().toLocalTime())
                    .max(LocalTime::compareTo).map(t -> t.format(HHMM)).orElse(null);
            result.add(new EmployeeActivity(ownerId,
                    ownerId == null ? "未分配" : names.get(ownerId),
                    employee == null ? null : employee.id(),
                    employee == null ? null : employee.employeeNo(),
                    mine.size(),
                    mine.stream().filter(f -> "VISIT".equals(f.getType())).count(),
                    mine.stream().map(CrmFollowUp::getCustomerId).filter(Objects::nonNull)
                            .distinct().count(),
                    newCount, myContracts.size(), amount, approvalCount,
                    myReceipts.size(), receiptAmount, attendanceIssueCount,
                    myLeadFollows, myNewLeads, clockIn, clockOut));
        }
        result.sort((a, b) -> {
            int byFollow = Long.compare(b.followUpCount(), a.followUpCount());
            if (byFollow != 0) {
                return byFollow;
            }
            return String.valueOf(a.ownerName()).compareTo(String.valueOf(b.ownerName()));
        });
        return result;
    }

    public List<WorkLogExportRow> workLogExport(WorkLogQuery query) {
        LocalDate date = query.getDate() == null ? LocalDate.now() : query.getDate();
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        List<CrmFollowUp> all = followUpMapper.selectList(workLogWrapper(query, start, end)
                .orderByDesc(CrmFollowUp::getCreatedAt)
                .orderByDesc(CrmFollowUp::getId));
        Map<Long, CrmCustomer> customers = customersOf(all.stream()
                .map(CrmFollowUp::getCustomerId).filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        return toWorkLogViews(all, customers).stream().map(view -> {
            WorkLogExportRow row = new WorkLogExportRow();
            row.setDate(date.toString());
            row.setTime(view.createdAt() == null ? ""
                    : view.createdAt().toString().replace('T', ' '));
            row.setOwnerName(view.ownerName());
            row.setCustomerName(view.customerName());
            row.setCustomerLevel(switch (view.customerLevel() == null ? "" : view.customerLevel()) {
                case "A" -> "重点";
                case "B" -> "普通";
                case "C" -> "潜在";
                default -> view.customerLevel();
            });
            row.setCustomerIntent(switch (view.customerIntent() == null ? "" : view.customerIntent()) {
                case "HIGH" -> "高意向";
                case "MEDIUM" -> "中意向";
                case "LOW" -> "低意向";
                case "DEAL" -> "已成交";
                case "LOST" -> "已流失";
                default -> view.customerIntent();
            });
            row.setType(switch (view.type() == null ? "" : view.type()) {
                case "PHONE" -> "电话";
                case "VISIT" -> "拜访";
                case "WECHAT" -> "微信";
                case "EMAIL" -> "邮件";
                case "OTHER" -> "其他";
                default -> view.type();
            });
            row.setContent(view.content());
            row.setNextTime(view.nextTime() == null ? ""
                    : view.nextTime().toString().replace('T', ' '));
            return row;
        }).toList();
    }

    private com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<CrmFollowUp> workLogWrapper(
            WorkLogQuery query, LocalDateTime start, LocalDateTime end) {
        var wrapper = Wrappers.<CrmFollowUp>lambdaQuery()
                .ge(CrmFollowUp::getCreatedAt, start)
                .lt(CrmFollowUp::getCreatedAt, end);
        if (StringUtils.hasText(query.getType())) {
            wrapper.eq(CrmFollowUp::getType, query.getType());
        }
        if (query.getOwnerId() != null) {
            wrapper.eq(CrmFollowUp::getOwnerId, query.getOwnerId());
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(CrmFollowUp::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(CrmFollowUp::getEmployeeDeptId, query.getDeptId());
        }
        dataScopeService.apply(wrapper, CrmFollowUp::getDeptId, CrmFollowUp::getOwnerId);
        return wrapper;
    }

    private com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<CrmLeadFollow> leadFollowWrapper(
            WorkLogQuery query, LocalDateTime start, LocalDateTime end) {
        var wrapper = Wrappers.<CrmLeadFollow>lambdaQuery()
                .ge(CrmLeadFollow::getCreatedAt, start)
                .lt(CrmLeadFollow::getCreatedAt, end);
        if (query.getOwnerId() != null) {
            wrapper.eq(CrmLeadFollow::getOwnerId, query.getOwnerId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(CrmLeadFollow::getDeptId, query.getDeptId());
        }
        dataScopeService.apply(wrapper, CrmLeadFollow::getDeptId, CrmLeadFollow::getOwnerId);
        return wrapper;
    }

    private com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<CrmLead> newLeadWrapper(
            Long ownerId, LocalDateTime start, LocalDateTime end) {
        var wrapper = Wrappers.<CrmLead>lambdaQuery()
                .ge(CrmLead::getCreatedAt, start)
                .lt(CrmLead::getCreatedAt, end);
        if (ownerId != null) {
            wrapper.eq(CrmLead::getOwnerId, ownerId);
        }
        dataScopeService.apply(wrapper, CrmLead::getDeptId, CrmLead::getOwnerId);
        return wrapper;
    }

    private List<LeadFollowView> toLeadFollowViews(List<CrmLeadFollow> rows) {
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

    private com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<CrmCustomer> newCustomerWrapper(
            Long ownerId, LocalDateTime start, LocalDateTime end) {
        var wrapper = Wrappers.<CrmCustomer>lambdaQuery()
                .ge(CrmCustomer::getCreatedAt, start)
                .lt(CrmCustomer::getCreatedAt, end);
        if (ownerId != null) {
            wrapper.eq(CrmCustomer::getOwnerId, ownerId);
        }
        dataScopeService.apply(wrapper, CrmCustomer::getDeptId, CrmCustomer::getOwnerId);
        return wrapper;
    }

    private Map<Long, CrmCustomer> customersOf(Set<Long> customerIds) {
        return customerIds.isEmpty()
                ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream()
                        .collect(Collectors.toMap(CrmCustomer::getId, customer -> customer));
    }

    private List<WorkLogView> toWorkLogViews(List<CrmFollowUp> followUps,
                                             Map<Long, CrmCustomer> customers) {
        if (followUps.isEmpty()) {
            return List.of();
        }
        Set<Long> ownerIds = followUps.stream().map(CrmFollowUp::getOwnerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> ownerNames = ownerIds.isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(ownerIds).stream()
                        .collect(Collectors.toMap(SysUser::getId,
                                user -> StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername()));
        Set<Long> deptIds = followUps.stream().map(CrmFollowUp::getDeptId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> deptNames = deptIds.isEmpty()
                ? Map.of()
                : deptMapper.selectBatchIds(deptIds).stream()
                        .collect(Collectors.toMap(SysDept::getId, SysDept::getName));

        return followUps.stream().map(followUp -> {
            CrmCustomer customer = customers.get(followUp.getCustomerId());
            return new WorkLogView(
                    followUp.getId(),
                    followUp.getCustomerId(),
                    customer == null ? null : customer.getName(),
                    customer == null ? null : customer.getLevel(),
                    customer == null ? null : customer.getIntentLevel(),
                    followUp.getType(),
                    followUp.getContent(),
                    followUp.getNextTime(),
                    followUp.getOwnerId(),
                    followUp.getOwnerId() == null ? null
                            : (org.springframework.util.StringUtils.hasText(followUp.getEmployeeName())
                                ? followUp.getEmployeeName() : ownerNames.get(followUp.getOwnerId())),
                    followUp.getDeptId(),
                    followUp.getDeptId() == null ? null : deptNames.get(followUp.getDeptId()),
                    followUp.getCreatedAt());
        }).toList();
    }

    @Transactional
    public Long create(FollowUpRequest request) {
        customerService.assertVisible(request.customerId());
        validateContact(request.customerId(), request.contactId());
        LoginUser owner = CurrentUser.require();

        CrmFollowUp followUp = new CrmFollowUp();
        followUp.setCustomerId(request.customerId());
        followUp.setContactId(request.contactId());
        followUp.setType(request.type());
        followUp.setContent(request.content());
        followUp.setNextTime(request.nextTime());
        followUp.setOwnerId(owner.id());
        followUp.setDeptId(owner.deptId());
        employeeDirectory.fill(followUp, owner.id());
        followUpMapper.insert(followUp);
        return followUp.getId();
    }

    @Transactional
    public void update(Long id, FollowUpRequest request) {
        CrmFollowUp followUp = requireVisible(id);
        validateContact(followUp.getCustomerId(), request.contactId());
        followUp.setContactId(request.contactId());
        followUp.setType(request.type());
        followUp.setContent(request.content());
        followUp.setNextTime(request.nextTime());
        followUpMapper.updateById(followUp);
    }

    @Transactional
    public void delete(Long id) {
        requireVisible(id);
        followUpMapper.deleteById(id);
    }

    private void validateContact(Long customerId, Long contactId) {
        if (contactId == null) {
            return;
        }
        CrmContact contact = contactMapper.selectOne(Wrappers.<CrmContact>lambdaQuery()
                .eq(CrmContact::getId, contactId)
                .eq(CrmContact::getCustomerId, customerId));
        if (contact == null) {
            throw BizException.badRequest("联系人不属于该客户");
        }
    }

    private CrmFollowUp requireVisible(Long id) {
        var wrapper = Wrappers.<CrmFollowUp>lambdaQuery().eq(CrmFollowUp::getId, id);
        dataScopeService.apply(wrapper, CrmFollowUp::getDeptId, CrmFollowUp::getOwnerId);
        CrmFollowUp followUp = followUpMapper.selectOne(wrapper);
        if (followUp == null) {
            throw BizException.notFound("跟进记录不存在或无权访问");
        }
        return followUp;
    }

    private List<FollowUpView> toViews(List<CrmFollowUp> followUps) {
        if (followUps.isEmpty()) {
            return List.of();
        }
        Set<Long> customerIds = followUps.stream().map(CrmFollowUp::getCustomerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> customerNames = customerIds.isEmpty()
                ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream()
                        .collect(Collectors.toMap(CrmCustomer::getId, CrmCustomer::getName));
        Set<Long> contactIds = followUps.stream().map(CrmFollowUp::getContactId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> contactNames = contactIds.isEmpty()
                ? Map.of()
                : contactMapper.selectBatchIds(contactIds).stream()
                        .collect(Collectors.toMap(CrmContact::getId, CrmContact::getName));
        Set<Long> ownerIds = followUps.stream().map(CrmFollowUp::getOwnerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> ownerNames = ownerIds.isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(ownerIds).stream()
                        .collect(Collectors.toMap(SysUser::getId,
                                user -> StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername()));
        Set<Long> deptIds = followUps.stream().map(CrmFollowUp::getDeptId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> deptNames = deptIds.isEmpty()
                ? Map.of()
                : deptMapper.selectBatchIds(deptIds).stream()
                        .collect(Collectors.toMap(SysDept::getId, SysDept::getName));

        return followUps.stream().map(followUp -> new FollowUpView(
                followUp.getId(),
                followUp.getCustomerId(),
                customerNames.get(followUp.getCustomerId()),
                followUp.getContactId(),
                followUp.getContactId() == null ? null : contactNames.get(followUp.getContactId()),
                followUp.getType(),
                followUp.getContent(),
                followUp.getNextTime(),
                followUp.getOwnerId(),
                followUp.getOwnerId() == null ? null : ownerNames.get(followUp.getOwnerId()),
                followUp.getDeptId(),
                followUp.getDeptId() == null ? null : deptNames.get(followUp.getDeptId()),
                followUp.getCreatedAt())).toList();
    }
}
