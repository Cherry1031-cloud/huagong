package com.huagong.erp.platform.sales.channel.controller;

import com.alibaba.excel.EasyExcel;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.dataimport.dto.ImportResult;
import com.huagong.erp.platform.sales.channel.dto.ChannelOrderImportRow;
import com.huagong.erp.platform.sales.channel.dto.ChannelOrderQuery;
import com.huagong.erp.platform.sales.channel.dto.ChannelOrderView;
import com.huagong.erp.platform.sales.channel.service.ChannelOrderService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/v1/sales/channel-orders")
@RequiredArgsConstructor
public class ChannelOrderController {

    private final ChannelOrderService channelOrderService;

    @GetMapping
    @RequiresPermission("sal:channel:query")
    public Result<PageResult<ChannelOrderView>> page(@Valid ChannelOrderQuery query) {
        return Result.success(channelOrderService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("sal:channel:query")
    public Result<ChannelOrderView> view(@PathVariable Long id) {
        return Result.success(channelOrderService.view(id));
    }

    @GetMapping("/template")
    @RequiresPermission("sal:channel:query")
    public void template(HttpServletResponse response) throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition", "attachment;filename*=utf-8''channel-order-template.xlsx");
        EasyExcel.write(response.getOutputStream(), ChannelOrderImportRow.class)
                .sheet("渠道订单")
                .doWrite(List.of());
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @AuditLog(module = "channel_order", action = "import")
    @RequiresPermission("sal:channel:import")
    public Result<ImportResult> importOrders(@RequestParam("file") MultipartFile file) {
        return Result.success(channelOrderService.importOrders(file));
    }

    @PostMapping("/{id}/convert")
    @AuditLog(module = "channel_order", action = "convert")
    @RequiresPermission("sal:channel:convert")
    public Result<String> convert(@PathVariable Long id) {
        return Result.success(String.valueOf(channelOrderService.convert(id)));
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "channel_order", action = "delete")
    @RequiresPermission("sal:channel:delete")
    public Result<Void> delete(@PathVariable Long id) {
        channelOrderService.delete(id);
        return Result.success();
    }
}
