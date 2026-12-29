package com.huagong.erp.platform.post.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.post.dto.PostRequest;
import com.huagong.erp.platform.post.entity.SysPost;
import com.huagong.erp.platform.post.service.PostService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/system/posts")
@RequiredArgsConstructor
public class PostController {

    private final PostService postService;

    @GetMapping
    @RequiresPermission({"system:post:query", "system:user:query", "hr:employee:query"})
    public Result<List<SysPost>> list() {
        return Result.success(postService.list());
    }

    @PostMapping
    @RequiresPermission("system:post:create")
    public Result<String> create(@Valid @RequestBody PostRequest request) {
        return Result.success(String.valueOf(postService.create(request)));
    }

    @PutMapping("/{id}")
    @RequiresPermission("system:post:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody PostRequest request) {
        postService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("system:post:delete")
    public Result<Void> delete(@PathVariable Long id) {
        postService.delete(id);
        return Result.success();
    }
}
