package com.huagong.erp.platform.dataimport.controller;

import com.alibaba.excel.EasyExcel;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.dataimport.dto.CustomerImportRow;
import com.huagong.erp.platform.dataimport.dto.ImportResult;
import com.huagong.erp.platform.dataimport.dto.OpeningPayableImportRow;
import com.huagong.erp.platform.dataimport.dto.OpeningReceivableImportRow;
import com.huagong.erp.platform.dataimport.dto.OpeningStockImportRow;
import com.huagong.erp.platform.dataimport.dto.ProductImportRow;
import com.huagong.erp.platform.dataimport.dto.SupplierImportRow;
import com.huagong.erp.platform.dataimport.service.DataImportService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/v1/import")
@RequiredArgsConstructor
public class ImportController {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final DataImportService importService;

    @GetMapping("/templates/customers")
    @RequiresPermission("crm:customer:create")
    public void customerTemplate(HttpServletResponse response) throws IOException {
        writeTemplate(response, CustomerImportRow.class, "客户导入模板.xlsx");
    }

    @GetMapping("/templates/suppliers")
    @RequiresPermission("pur:supplier:create")
    public void supplierTemplate(HttpServletResponse response) throws IOException {
        writeTemplate(response, SupplierImportRow.class, "供应商导入模板.xlsx");
    }

    @GetMapping("/templates/products")
    @RequiresPermission("inv:product:create")
    public void productTemplate(HttpServletResponse response) throws IOException {
        writeTemplate(response, ProductImportRow.class, "产品导入模板.xlsx");
    }

    @GetMapping("/templates/opening-stocks")
    @RequiresPermission("inv:stockin:create")
    public void openingStockTemplate(HttpServletResponse response) throws IOException {
        writeTemplate(response, OpeningStockImportRow.class, "期初库存导入模板.xlsx");
    }

    @GetMapping("/templates/opening-receivables")
    @RequiresPermission("fin:receivable:receive")
    public void openingReceivableTemplate(HttpServletResponse response) throws IOException {
        writeTemplate(response, OpeningReceivableImportRow.class, "期初应收导入模板.xlsx");
    }

    @GetMapping("/templates/opening-payables")
    @RequiresPermission("fin:payable:pay")
    public void openingPayableTemplate(HttpServletResponse response) throws IOException {
        writeTemplate(response, OpeningPayableImportRow.class, "期初应付导入模板.xlsx");
    }

    @PostMapping("/customers")
    @AuditLog(module = "import", action = "customers")
    @RequiresPermission("crm:customer:create")
    public Result<ImportResult> importCustomers(@RequestParam("file") MultipartFile file,
                                                @RequestParam(defaultValue = "SKIP") String onDuplicate) {
        return Result.success(importService.importCustomers(file, onDuplicate));
    }

    @PostMapping("/suppliers")
    @AuditLog(module = "import", action = "suppliers")
    @RequiresPermission("pur:supplier:create")
    public Result<ImportResult> importSuppliers(@RequestParam("file") MultipartFile file,
                                                @RequestParam(defaultValue = "SKIP") String onDuplicate) {
        return Result.success(importService.importSuppliers(file, onDuplicate));
    }

    @PostMapping("/products")
    @AuditLog(module = "import", action = "products")
    @RequiresPermission("inv:product:create")
    public Result<ImportResult> importProducts(@RequestParam("file") MultipartFile file,
                                               @RequestParam(defaultValue = "SKIP") String onDuplicate) {
        return Result.success(importService.importProducts(file, onDuplicate));
    }

    @PostMapping("/opening-stocks")
    @AuditLog(module = "import", action = "opening_stocks")
    @RequiresPermission("inv:stockin:create")
    public Result<ImportResult> importOpeningStocks(@RequestParam("file") MultipartFile file,
                                                    @RequestParam(defaultValue = "SKIP") String onDuplicate) {
        return Result.success(importService.importOpeningStock(file, onDuplicate));
    }

    @PostMapping("/opening-receivables")
    @AuditLog(module = "import", action = "opening_receivables")
    @RequiresPermission("fin:receivable:receive")
    public Result<ImportResult> importOpeningReceivables(@RequestParam("file") MultipartFile file,
                                                         @RequestParam(defaultValue = "SKIP") String onDuplicate) {
        return Result.success(importService.importOpeningReceivables(file, onDuplicate));
    }

    @PostMapping("/opening-payables")
    @AuditLog(module = "import", action = "opening_payables")
    @RequiresPermission("fin:payable:pay")
    public Result<ImportResult> importOpeningPayables(@RequestParam("file") MultipartFile file,
                                                       @RequestParam(defaultValue = "SKIP") String onDuplicate) {
        return Result.success(importService.importOpeningPayables(file, onDuplicate));
    }

    private void writeTemplate(HttpServletResponse response, Class<?> head, String filename) throws IOException {
        response.setContentType(XLSX);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        response.setHeader("Content-Disposition", "attachment;filename*=UTF-8''" + encoded);
        EasyExcel.write(response.getOutputStream(), head).sheet("导入模板").doWrite(List.of());
    }
}
