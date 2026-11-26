package com.huagong.erp.platform.dept.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.platform.dept.entity.SysDept;
import com.huagong.erp.platform.dept.mapper.SysDeptMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class DeptScopeService {

    private final SysDeptMapper deptMapper;

    /**
     * Returns the department and all of its descendants.
     */
    public Set<Long> descendantIds(Long deptId) {
        if (deptId == null) {
            return Set.of();
        }

        List<SysDept> all = deptMapper.selectList(Wrappers.<SysDept>lambdaQuery()
                .select(SysDept::getId, SysDept::getParentId));

        Map<Long, List<Long>> children = new HashMap<>();
        for (SysDept dept : all) {
            if (dept.getParentId() != null) {
                children.computeIfAbsent(dept.getParentId(), key -> new ArrayList<>()).add(dept.getId());
            }
        }

        Set<Long> result = new LinkedHashSet<>();
        Deque<Long> queue = new ArrayDeque<>();
        queue.add(deptId);
        while (!queue.isEmpty()) {
            Long current = queue.poll();
            if (!result.add(current)) {
                continue;
            }
            children.getOrDefault(current, List.of()).forEach(queue::add);
        }
        return result;
    }
}
