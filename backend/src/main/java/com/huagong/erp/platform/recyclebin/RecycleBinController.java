package com.huagong.erp.platform.recyclebin;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/recycle-bin")
public class RecycleBinController {

    private final RecycleBinService service;

    public RecycleBinController(RecycleBinService service) {
        this.service = service;
    }

    @GetMapping
    @RequiresPermission("system:recycle:query")
    public Result<PageResult<RecycleBinService.Row>> items(
            @RequestParam String entity,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword) {
        return Result.success(service.items(entity, page, size, keyword));
    }

    @PostMapping("/{entity}/{id}/restore")
    @RequiresPermission("system:recycle:restore")
    public Result<Void> restore(@PathVariable String entity, @PathVariable long id) {
        service.restore(entity, id);
        return Result.success();
    }

    @PostMapping("/{entity}/batch-restore")
    @RequiresPermission("system:recycle:restore")
    public Result<Integer> restoreBatch(@PathVariable String entity,
                                        @RequestBody BatchRequest request) {
        return Result.success(service.restoreBatch(entity, request.ids()));
    }

    @PostMapping("/{entity}/batch-purge")
    @RequiresPermission("system:recycle:delete")
    public Result<Integer> purgeBatch(@PathVariable String entity,
                                      @RequestBody BatchRequest request) {
        return Result.success(service.purgeBatch(entity, request.ids()));
    }

    public record BatchRequest(List<Long> ids) {
    }
}
