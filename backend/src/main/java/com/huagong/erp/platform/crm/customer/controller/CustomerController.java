package com.huagong.erp.platform.crm.customer.controller;

import com.alibaba.excel.EasyExcel;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.crm.credit.dto.CreditView;
import com.huagong.erp.platform.crm.credit.service.CreditService;
import com.huagong.erp.platform.crm.customer.dto.ContactRequest;
import com.huagong.erp.platform.crm.customer.dto.CustomerExportRow;
import com.huagong.erp.platform.crm.customer.dto.CustomerQuery;
import com.huagong.erp.platform.crm.customer.dto.CustomerRequest;
import com.huagong.erp.platform.crm.customer.dto.CustomerView;
import com.huagong.erp.platform.crm.customer.dto.MergePreview;
import com.huagong.erp.platform.crm.customer.dto.PoolActionRequest;
import com.huagong.erp.platform.crm.customer.dto.PoolAssignRequest;
import com.huagong.erp.platform.crm.customer.dto.PoolLogView;
import com.huagong.erp.platform.crm.customer.dto.TransferRequest;
import com.huagong.erp.platform.crm.customer.entity.CrmContact;
import com.huagong.erp.platform.crm.customer.service.CustomerService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/v1/crm/customers")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;
    private final CreditService creditService;

    @GetMapping
    @RequiresPermission("crm:customer:query")
    public Result<PageResult<CustomerView>> page(@Valid CustomerQuery query) {
        return Result.success(customerService.page(query));
    }

    /** Minimal customer dropdown options; login required only (id/code/name within data scope). */
    @GetMapping("/options")
    public Result<List<com.huagong.erp.common.api.OptionItem>> options() {
        return Result.success(customerService.options());
    }

    @GetMapping("/{id}/credit")
    @RequiresPermission("crm:customer:query")
    public Result<CreditView> credit(@PathVariable Long id) {
        return Result.success(creditService.view(id));
    }

    @GetMapping("/{id}")
    @RequiresPermission("crm:customer:query")
    public Result<CustomerView> view(@PathVariable Long id) {
        return Result.success(customerService.view(id));
    }

    @PostMapping
    @RequiresPermission("crm:customer:create")
    public Result<String> create(@Valid @RequestBody CustomerRequest request) {
        return Result.success(String.valueOf(customerService.create(request)));
    }

    @PutMapping("/{id}")
    @RequiresPermission("crm:customer:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody CustomerRequest request) {
        customerService.update(id, request);
        return Result.success();
    }

    @GetMapping("/duplicates")
    @RequiresPermission("crm:customer:query")
    public Result<List<CustomerView>> duplicates(@RequestParam String name) {
        return Result.success(customerService.duplicates(name));
    }

    @GetMapping("/pool")
    @RequiresPermission("crm:customer:pool")
    public Result<PageResult<CustomerView>> pool(@Valid CustomerQuery query) {
        return Result.success(customerService.poolPage(query));
    }

    @PostMapping("/{id}/pool")
    @RequiresPermission("crm:customer:update")
    public Result<Void> releaseToPool(@PathVariable Long id,
                                      @Valid @RequestBody(required = false) PoolActionRequest request) {
        customerService.releaseToPool(id, request == null ? null : request.reason());
        return Result.success();
    }

    @PostMapping("/{id}/claim")
    @RequiresPermission("crm:customer:pool")
    public Result<Void> claim(@PathVariable Long id) {
        customerService.claim(id);
        return Result.success();
    }

    @PostMapping("/{id}/assign")
    @RequiresPermission("crm:customer:pool:manage")
    public Result<Void> assign(@PathVariable Long id, @Valid @RequestBody PoolAssignRequest request) {
        customerService.assignFromPool(id, request.ownerId(), request.reason());
        return Result.success();
    }

    @PostMapping("/{id}/recycle")
    @RequiresPermission("crm:customer:pool:manage")
    public Result<Void> recycle(@PathVariable Long id,
                                @Valid @RequestBody(required = false) PoolActionRequest request) {
        customerService.recycle(id, request == null ? null : request.reason());
        return Result.success();
    }

    @GetMapping("/{id}/pool-logs")
    @RequiresPermission("crm:customer:query")
    public Result<List<PoolLogView>> poolLogs(@PathVariable Long id) {
        return Result.success(customerService.poolLogs(id));
    }

    @GetMapping("/{id}/merge-preview")
    @RequiresPermission("crm:customer:query")
    public Result<MergePreview> mergePreview(@PathVariable Long id, @RequestParam Long targetId) {
        return Result.success(customerService.mergePreview(id, targetId));
    }

    @PostMapping("/{id}/merge/{targetId}")
    @RequiresPermission("crm:customer:update")
    public Result<Void> merge(@PathVariable Long id, @PathVariable Long targetId) {
        customerService.merge(id, targetId);
        return Result.success();
    }

    @PostMapping("/{id}/transfer")
    @RequiresPermission("crm:customer:update")
    public Result<Void> transfer(@PathVariable Long id,
                                 @Valid @RequestBody TransferRequest request) {
        customerService.transfer(id, request.ownerId());
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("crm:customer:delete")
    public Result<Void> delete(@PathVariable Long id) {
        customerService.delete(id);
        return Result.success();
    }

    @GetMapping("/export")
    @RequiresPermission("crm:customer:query")
    public void export(@Valid CustomerQuery query, HttpServletResponse response) throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String fileName = URLEncoder.encode("客户列表.xlsx", StandardCharsets.UTF_8).replace("+", "%20");
        response.setHeader("Content-Disposition", "attachment;filename*=utf-8''" + fileName);
        EasyExcel.write(response.getOutputStream(), CustomerExportRow.class)
                .sheet("客户")
                .doWrite(customerService.exportRows(query));
    }

    @GetMapping("/{id}/contacts")
    @RequiresPermission("crm:customer:query")
    public Result<List<CrmContact>> contacts(@PathVariable Long id) {
        return Result.success(customerService.contacts(id));
    }

    @PostMapping("/{id}/contacts")
    @RequiresPermission("crm:contact:create")
    public Result<String> addContact(@PathVariable Long id, @Valid @RequestBody ContactRequest request) {
        return Result.success(String.valueOf(customerService.addContact(id, request)));
    }

    @PutMapping("/{id}/contacts/{contactId}")
    @RequiresPermission("crm:contact:update")
    public Result<Void> updateContact(@PathVariable Long id, @PathVariable Long contactId,
                                      @Valid @RequestBody ContactRequest request) {
        customerService.updateContact(id, contactId, request);
        return Result.success();
    }

    @DeleteMapping("/{id}/contacts/{contactId}")
    @RequiresPermission("crm:contact:delete")
    public Result<Void> deleteContact(@PathVariable Long id, @PathVariable Long contactId) {
        customerService.deleteContact(id, contactId);
        return Result.success();
    }
}
