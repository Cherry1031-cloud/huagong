package com.huagong.erp.platform.crm;

import com.huagong.erp.platform.auth.security.DataScopeService;
import com.huagong.erp.platform.auth.security.DataScopeType;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.company.mapper.SysCompanyMapper;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.crm.customer.service.CustomerService;
import com.huagong.erp.platform.crm.lead.dto.LeadFollowRequest;
import com.huagong.erp.platform.crm.lead.dto.LeadFollowView;
import com.huagong.erp.platform.crm.lead.entity.CrmLead;
import com.huagong.erp.platform.crm.lead.entity.CrmLeadFollow;
import com.huagong.erp.platform.crm.lead.mapper.CrmLeadFollowMapper;
import com.huagong.erp.platform.crm.lead.mapper.CrmLeadMapper;
import com.huagong.erp.platform.crm.lead.service.LeadService;
import com.huagong.erp.platform.dept.mapper.SysDeptMapper;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for lead follow-up creation: records owner/dept, updates next
 * follow-up time, advances NEW leads to FOLLOWING and keeps other statuses.
 */
@ExtendWith(MockitoExtension.class)
class LeadServiceFollowUpTest {

    @Mock
    private CrmLeadMapper leadMapper;
    @Mock
    private CrmLeadFollowMapper followMapper;
    @Mock
    private CustomerService customerService;
    @Mock
    private CompanyService companyService;
    @Mock
    private DataScopeService dataScopeService;
    @Mock
    private SysCompanyMapper companyMapper;
    @Mock
    private SysDeptMapper deptMapper;
    @Mock
    private SysUserMapper userMapper;
    @Mock
    private EmployeeDirectory employeeDirectory;

    @InjectMocks
    private LeadService service;

    @BeforeEach
    void setUp() {
        LoginUser loginUser = new LoginUser(9L, "sales01", List.of("R_SALES"), 3L,
                DataScopeType.SELF, List.of(), 1L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static CrmLead lead(long id, String name, String status) {
        CrmLead lead = new CrmLead();
        lead.setId(id);
        lead.setName(name);
        lead.setStatus(status);
        lead.setOwnerId(9L);
        lead.setDeptId(3L);
        lead.setCompanyId(2L);
        return lead;
    }

    @Test
    void addsFollowUpAndAdvancesNewLeadToFollowing() {
        CrmLead lead = lead(1L, "宇硕新线索", "NEW");
        when(leadMapper.selectById(1L)).thenReturn(lead);
        when(leadMapper.selectBatchIds(any())).thenReturn(List.of(lead));
        SysUser user = new SysUser();
        user.setId(9L);
        user.setRealName("张三");
        user.setUsername("sales01");
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user));

        LocalDateTime next = LocalDateTime.of(2026, 12, 30, 10, 0);
        LeadFollowView view = service.addFollowUp(1L, new LeadFollowRequest("客户有采购意向，下周三回访", next));

        assertThat(view.content()).isEqualTo("客户有采购意向，下周三回访");
        assertThat(view.leadName()).isEqualTo("宇硕新线索");
        assertThat(view.ownerName()).isEqualTo("张三");
        assertThat(lead.getStatus()).isEqualTo("FOLLOWING");
        assertThat(lead.getNextFollowTime()).isEqualTo(next);

        ArgumentCaptor<CrmLeadFollow> captor = ArgumentCaptor.forClass(CrmLeadFollow.class);
        verify(followMapper).insert(captor.capture());
        assertThat(captor.getValue().getLeadId()).isEqualTo(1L);
        assertThat(captor.getValue().getOwnerId()).isEqualTo(9L);
        assertThat(captor.getValue().getDeptId()).isEqualTo(3L);
        assertThat(captor.getValue().getContent()).isEqualTo("客户有采购意向，下周三回访");
        verify(leadMapper).updateById(lead);
    }

    @Test
    void keepsExistingStatusAndNextFollowTimeWhenNotProvided() {
        CrmLead lead = lead(2L, "已报价线索", "QUALIFIED");
        LocalDateTime original = LocalDateTime.of(2026, 12, 29, 9, 30);
        lead.setNextFollowTime(original);
        when(leadMapper.selectById(2L)).thenReturn(lead);
        when(leadMapper.selectBatchIds(any())).thenReturn(List.of(lead));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of());

        LeadFollowView view = service.addFollowUp(2L, new LeadFollowRequest("电话确认报价", null));

        assertThat(view.ownerName()).isNull();
        assertThat(lead.getStatus()).isEqualTo("QUALIFIED");
        assertThat(lead.getNextFollowTime()).isEqualTo(original);
        verify(leadMapper).updateById(lead);
    }
}
