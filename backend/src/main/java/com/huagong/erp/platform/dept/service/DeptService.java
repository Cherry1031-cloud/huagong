package com.huagong.erp.platform.dept.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.dept.dto.DeptNode;
import com.huagong.erp.platform.dept.dto.DeptRequest;
import com.huagong.erp.platform.dept.entity.SysDept;
import com.huagong.erp.platform.dept.mapper.SysDeptMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class DeptService {

    private final SysDeptMapper deptMapper;
    private final SysUserMapper userMapper;
    private final DeptScopeService deptScopeService;

    public List<DeptNode> tree() {
        List<SysDept> all = deptMapper.selectList(Wrappers.<SysDept>lambdaQuery()
                .orderByAsc(SysDept::getSort)
                .orderByAsc(SysDept::getId));
        return buildChildren(0L, all);
    }

    @Transactional
    public Long create(DeptRequest request) {
        ensureCodeUnique(request.code(), null);
        SysDept dept = new SysDept();
        apply(dept, request);
        deptMapper.insert(dept);
        return dept.getId();
    }

    @Transactional
    public void update(Long id, DeptRequest request) {
        SysDept dept = requireDept(id);
        ensureCodeUnique(request.code(), id);
        if (request.parentId() != 0 && deptScopeService.descendantIds(id).contains(request.parentId())) {
            throw BizException.conflict("不能把部门移动到自己的下级");
        }
        apply(dept, request);
        deptMapper.updateById(dept);
    }

    @Transactional
    public void delete(Long id) {
        requireDept(id);
        Long children = deptMapper.selectCount(Wrappers.<SysDept>lambdaQuery().eq(SysDept::getParentId, id));
        if (children != null && children > 0) {
            throw BizException.conflict("存在下级部门，不能删除");
        }
        Long users = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getDeptId, id));
        if (users != null && users > 0) {
            throw BizException.conflict("部门下存在用户，不能删除");
        }
        deptMapper.deleteById(id);
    }

    public SysDept requireDept(Long id) {
        SysDept dept = deptMapper.selectById(id);
        if (dept == null) {
            throw BizException.notFound("部门不存在");
        }
        return dept;
    }

    private void ensureCodeUnique(String code, Long excludeId) {
        Long count = deptMapper.selectCount(Wrappers.<SysDept>lambdaQuery()
                .eq(SysDept::getCode, code)
                .ne(excludeId != null, SysDept::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("部门编码已存在");
        }
    }

    private void apply(SysDept dept, DeptRequest request) {
        dept.setParentId(request.parentId() == null ? 0L : request.parentId());
        dept.setName(request.name());
        dept.setCode(request.code());
        dept.setLeader(request.leader());
        dept.setPhone(request.phone());
        dept.setSort(request.sort() == null ? 0 : request.sort());
        dept.setStatus(request.status() == null ? 1 : request.status());
    }

    private List<DeptNode> buildChildren(Long parentId, List<SysDept> all) {
        return all.stream()
                .filter(dept -> Objects.equals(dept.getParentId(), parentId))
                .map(dept -> new DeptNode(
                        dept.getId(),
                        dept.getParentId(),
                        dept.getName(),
                        dept.getCode(),
                        dept.getLeader(),
                        dept.getPhone(),
                        dept.getSort(),
                        dept.getStatus(),
                        buildChildren(dept.getId(), all)))
                .toList();
    }
}
