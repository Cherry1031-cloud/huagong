package com.huagong.erp.platform.post.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.post.dto.PostRequest;
import com.huagong.erp.platform.post.entity.SysPost;
import com.huagong.erp.platform.post.mapper.SysPostMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PostService {

    private final SysPostMapper postMapper;
    private final SysUserMapper userMapper;

    public List<SysPost> list() {
        return postMapper.selectList(Wrappers.<SysPost>lambdaQuery()
                .orderByAsc(SysPost::getSort)
                .orderByAsc(SysPost::getId));
    }

    @Transactional
    public Long create(PostRequest request) {
        ensureCodeUnique(request.code(), null);
        SysPost post = new SysPost();
        apply(post, request);
        postMapper.insert(post);
        return post.getId();
    }

    @Transactional
    public void update(Long id, PostRequest request) {
        SysPost post = requirePost(id);
        ensureCodeUnique(request.code(), id);
        apply(post, request);
        postMapper.updateById(post);
    }

    @Transactional
    public void delete(Long id) {
        requirePost(id);
        Long users = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getPostId, id));
        if (users != null && users > 0) {
            throw BizException.conflict("岗位下存在用户，不能删除");
        }
        postMapper.deleteById(id);
    }

    private SysPost requirePost(Long id) {
        SysPost post = postMapper.selectById(id);
        if (post == null) {
            throw BizException.notFound("岗位不存在");
        }
        return post;
    }

    private void ensureCodeUnique(String code, Long excludeId) {
        Long count = postMapper.selectCount(Wrappers.<SysPost>lambdaQuery()
                .eq(SysPost::getCode, code)
                .ne(excludeId != null, SysPost::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("岗位编码已存在");
        }
    }

    private void apply(SysPost post, PostRequest request) {
        post.setCode(request.code());
        post.setName(request.name());
        post.setSort(request.sort() == null ? 0 : request.sort());
        post.setStatus(request.status() == null ? 1 : request.status());
    }
}
