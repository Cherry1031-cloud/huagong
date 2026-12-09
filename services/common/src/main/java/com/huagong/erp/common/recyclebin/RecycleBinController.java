package com.huagong.erp.common.recyclebin;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.PageResult;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Generic per-service recycle bin, e.g. /api/v1/crm/recycle-bin?entity=customers.
 */
@RestController
@RequestMapping("/api/v1/${service.tenant.service-name}/recycle-bin")
public class RecycleBinController {

    private final RecycleBinService service;

    public RecycleBinController(RecycleBinService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<PageResult<RecycleBinDtos.RecycleItem>> items(
            @RequestParam String entity,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword) {
        return ApiResult.success(service.items(entity, page, size, keyword));
    }

    @PostMapping("/{entity}/{id}/restore")
    public ApiResult<Void> restore(@PathVariable String entity, @PathVariable long id) {
        service.restore(entity, id);
        return ApiResult.success();
    }

    @PostMapping("/{entity}/batch-restore")
    public ApiResult<Integer> restoreBatch(@PathVariable String entity,
                                           @org.springframework.web.bind.annotation.RequestBody
                                           RecycleBinDtos.BatchRequest request) {
        return ApiResult.success(service.restoreBatch(entity, request.ids()));
    }

    @PostMapping("/{entity}/batch-purge")
    public ApiResult<Integer> purgeBatch(@PathVariable String entity,
                                         @org.springframework.web.bind.annotation.RequestBody
                                         RecycleBinDtos.BatchRequest request) {
        return ApiResult.success(service.purgeBatch(entity, request.ids()));
    }

    @DeleteMapping("/{entity}/{id}")
    public ApiResult<Void> purge(@PathVariable String entity, @PathVariable long id) {
        service.purge(entity, id);
        return ApiResult.success();
    }
}
