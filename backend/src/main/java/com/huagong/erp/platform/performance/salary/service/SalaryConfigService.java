package com.huagong.erp.platform.performance.salary.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.performance.salary.dto.SalaryQuery;
import com.huagong.erp.platform.performance.salary.dto.SalaryRequest;
import com.huagong.erp.platform.performance.salary.dto.SalaryView;
import com.huagong.erp.platform.performance.salary.entity.HrSalaryConfig;
import com.huagong.erp.platform.performance.salary.mapper.HrSalaryConfigMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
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
public class SalaryConfigService {

    private final HrSalaryConfigMapper salaryMapper;
    private final SysUserMapper userMapper;

    public PageResult<SalaryView> page(SalaryQuery query) {
        var wrapper = Wrappers.<HrSalaryConfig>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            Set<Long> userIds = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                            .and(w -> w.like(SysUser::getUsername, keyword).or().like(SysUser::getRealName, keyword)))
                    .stream().map(SysUser::getId).collect(Collectors.toSet());
            if (userIds.isEmpty()) {
                return new PageResult<>(List.of(), 0, query.getCurrent(), query.getSize());
            }
            wrapper.in(HrSalaryConfig::getUserId, userIds);
        }
        if (query.getStatus() != null) {
            wrapper.eq(HrSalaryConfig::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(HrSalaryConfig::getCreatedAt).orderByDesc(HrSalaryConfig::getId);

        Page<HrSalaryConfig> page = salaryMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public List<HrSalaryConfig> activeConfigs() {
        return salaryMapper.selectList(Wrappers.<HrSalaryConfig>lambdaQuery()
                .eq(HrSalaryConfig::getStatus, 1)
                .orderByAsc(HrSalaryConfig::getUserId));
    }

    @Transactional
    public Long create(SalaryRequest request) {
        ensureUser(request.userId());
        ensureUnique(request.userId(), null);
        HrSalaryConfig config = new HrSalaryConfig();
        apply(config, request);
        salaryMapper.insert(config);
        return config.getId();
    }

    @Transactional
    public void update(Long id, SalaryRequest request) {
        HrSalaryConfig config = require(id);
        ensureUser(request.userId());
        ensureUnique(request.userId(), id);
        apply(config, request);
        salaryMapper.updateById(config);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        salaryMapper.hardDeleteById(id);
    }

    private void ensureUser(Long userId) {
        if (userMapper.selectById(userId) == null) {
            throw BizException.badRequest("员工不存在");
        }
    }

    private void ensureUnique(Long userId, Long excludeId) {
        Long count = salaryMapper.selectCount(Wrappers.<HrSalaryConfig>lambdaQuery()
                .eq(HrSalaryConfig::getUserId, userId)
                .ne(excludeId != null, HrSalaryConfig::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("该员工已配置薪资");
        }
    }

    private HrSalaryConfig require(Long id) {
        HrSalaryConfig config = salaryMapper.selectById(id);
        if (config == null) {
            throw BizException.notFound("薪资配置不存在");
        }
        return config;
    }

    private void apply(HrSalaryConfig config, SalaryRequest request) {
        config.setUserId(request.userId());
        config.setBaseSalary(request.baseSalary());
        config.setSocialBase(nz(request.socialBase()));
        config.setSocialRate(nz(request.socialRate()));
        config.setFundBase(nz(request.fundBase()));
        config.setFundRate(nz(request.fundRate()));
        config.setStatus(request.status() == null ? 1 : request.status());
        config.setRemark(request.remark());
    }

    private List<SalaryView> toViews(List<HrSalaryConfig> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = records.stream().map(HrSalaryConfig::getUserId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, SysUser> users = userIds.isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, user -> user));
        return records.stream().map(config -> {
            SysUser user = users.get(config.getUserId());
            return new SalaryView(config.getId(), config.getUserId(),
                    user == null ? null : user.getUsername(),
                    user == null ? null : user.getRealName(),
                    config.getBaseSalary(), config.getSocialBase(), config.getSocialRate(),
                    config.getFundBase(), config.getFundRate(), config.getStatus(),
                    config.getRemark(), config.getCreatedAt());
        }).toList();
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
