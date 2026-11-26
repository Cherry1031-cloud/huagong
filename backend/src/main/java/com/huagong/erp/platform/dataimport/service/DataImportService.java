package com.huagong.erp.platform.dataimport.service;

import com.alibaba.excel.EasyExcel;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.crm.customer.dto.CustomerRequest;
import com.huagong.erp.platform.crm.customer.service.CustomerService;
import com.huagong.erp.platform.dataimport.dto.CustomerImportRow;
import com.huagong.erp.platform.dataimport.dto.ImportError;
import com.huagong.erp.platform.dataimport.dto.ImportResult;
import com.huagong.erp.platform.dataimport.dto.ProductImportRow;
import com.huagong.erp.platform.dataimport.dto.SupplierImportRow;
import com.huagong.erp.platform.inventory.product.dto.ProductRequest;
import com.huagong.erp.platform.inventory.product.service.ProductService;
import com.huagong.erp.platform.purchase.supplier.dto.SupplierRequest;
import com.huagong.erp.platform.purchase.supplier.service.SupplierService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class DataImportService {

    private static final int MAX_ROWS = 5000;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final CustomerService customerService;
    private final SupplierService supplierService;
    private final ProductService productService;

    @Transactional
    public ImportResult importCustomers(MultipartFile file) {
        List<CustomerImportRow> rows = read(file, CustomerImportRow.class);
        List<ImportError> errors = new ArrayList<>();
        List<CustomerRequest> requests = new ArrayList<>();
        int total = 0;
        int rowNo = 1;
        for (CustomerImportRow row : rows) {
            rowNo++;
            if (isBlankCustomer(row)) {
                continue;
            }
            total++;
            int before = errors.size();
            String name = required(row.getName(), "客户名称", 200, rowNo, errors);
            String shortName = optional(row.getShortName(), "简称", 100, rowNo, errors);
            String phone = optional(row.getPhone(), "电话", 50, rowNo, errors);
            String email = optional(row.getEmail(), "邮箱", 128, rowNo, errors);
            if (email != null && !EMAIL.matcher(email).matches()) {
                errors.add(new ImportError(rowNo, "邮箱格式不正确"));
            }
            String address = optional(row.getAddress(), "地址", 255, rowNo, errors);
            String remark = optional(row.getRemark(), "备注", 500, rowNo, errors);
            String type = customerType(row.getType(), rowNo, errors);
            if (errors.size() == before) {
                requests.add(new CustomerRequest(name, shortName, type, null, null, null, null, null,
                        phone, email, null, address, null, 1, remark));
            }
        }
        if (!errors.isEmpty()) {
            return new ImportResult(total, 0, errors);
        }
        requests.forEach(customerService::create);
        return new ImportResult(total, requests.size(), List.of());
    }

    @Transactional
    public ImportResult importSuppliers(MultipartFile file) {
        List<SupplierImportRow> rows = read(file, SupplierImportRow.class);
        List<ImportError> errors = new ArrayList<>();
        List<SupplierRequest> requests = new ArrayList<>();
        int total = 0;
        int rowNo = 1;
        for (SupplierImportRow row : rows) {
            rowNo++;
            if (isBlankSupplier(row)) {
                continue;
            }
            total++;
            int before = errors.size();
            String name = required(row.getName(), "供应商名称", 200, rowNo, errors);
            String contact = optional(row.getContact(), "联系人", 50, rowNo, errors);
            String phone = optional(row.getPhone(), "电话", 50, rowNo, errors);
            String email = optional(row.getEmail(), "邮箱", 100, rowNo, errors);
            if (email != null && !EMAIL.matcher(email).matches()) {
                errors.add(new ImportError(rowNo, "邮箱格式不正确"));
            }
            String address = optional(row.getAddress(), "地址", 500, rowNo, errors);
            String remark = optional(row.getRemark(), "备注", 500, rowNo, errors);
            if (errors.size() == before) {
                requests.add(new SupplierRequest(name, contact, phone, email, address, 1, remark));
            }
        }
        if (!errors.isEmpty()) {
            return new ImportResult(total, 0, errors);
        }
        requests.forEach(supplierService::create);
        return new ImportResult(total, requests.size(), List.of());
    }

    @Transactional
    public ImportResult importProducts(MultipartFile file) {
        List<ProductImportRow> rows = read(file, ProductImportRow.class);
        List<ImportError> errors = new ArrayList<>();
        List<ProductRequest> requests = new ArrayList<>();
        int total = 0;
        int rowNo = 1;
        for (ProductImportRow row : rows) {
            rowNo++;
            if (isBlankProduct(row)) {
                continue;
            }
            total++;
            int before = errors.size();
            String name = required(row.getName(), "产品名称", 200, rowNo, errors);
            String spec = optional(row.getSpec(), "规格", 100, rowNo, errors);
            String category = optional(row.getCategory(), "分类", 50, rowNo, errors);
            String unit = optional(row.getUnit(), "单位", 20, rowNo, errors);
            String barcode = optional(row.getBarcode(), "条码", 100, rowNo, errors);
            String remark = optional(row.getRemark(), "备注", 500, rowNo, errors);
            BigDecimal purchasePrice = decimal(row.getPurchasePrice(), "采购价", rowNo, errors);
            BigDecimal salePrice = decimal(row.getSalePrice(), "销售价", rowNo, errors);
            BigDecimal safetyStock = decimal(row.getSafetyStock(), "安全库存", rowNo, errors);
            if (errors.size() == before) {
                requests.add(new ProductRequest(name, spec, category, unit, barcode,
                        purchasePrice, salePrice, safetyStock, 1, remark));
            }
        }
        if (!errors.isEmpty()) {
            return new ImportResult(total, 0, errors);
        }
        requests.forEach(productService::create);
        return new ImportResult(total, requests.size(), List.of());
    }

    private <T> List<T> read(MultipartFile file, Class<T> head) {
        if (file == null || file.isEmpty()) {
            throw BizException.badRequest("请选择要导入的 Excel 文件");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !(filename.toLowerCase().endsWith(".xlsx")
                || filename.toLowerCase().endsWith(".xls"))) {
            throw BizException.badRequest("仅支持 .xlsx 或 .xls 文件");
        }
        try (InputStream inputStream = file.getInputStream()) {
            List<T> rows = EasyExcel.read(inputStream).head(head).sheet().doReadSync();
            if (rows.size() > MAX_ROWS) {
                throw BizException.badRequest("单次最多导入 " + MAX_ROWS + " 行");
            }
            return rows;
        } catch (IOException e) {
            throw BizException.badRequest("读取 Excel 失败，请检查文件格式");
        }
    }

    private String required(String value, String field, int maxLength, int row, List<ImportError> errors) {
        String text = trimToNull(value);
        if (text == null) {
            errors.add(new ImportError(row, field + "不能为空"));
            return null;
        }
        if (text.length() > maxLength) {
            errors.add(new ImportError(row, field + "长度不能超过 " + maxLength + " 个字符"));
        }
        return text;
    }

    private String optional(String value, String field, int maxLength, int row, List<ImportError> errors) {
        String text = trimToNull(value);
        if (text != null && text.length() > maxLength) {
            errors.add(new ImportError(row, field + "长度不能超过 " + maxLength + " 个字符"));
        }
        return text;
    }

    private BigDecimal decimal(String value, String field, int row, List<ImportError> errors) {
        String text = trimToNull(value);
        if (text == null) {
            return null;
        }
        try {
            BigDecimal number = new BigDecimal(text);
            if (number.signum() < 0) {
                errors.add(new ImportError(row, field + "不能为负"));
                return null;
            }
            return number;
        } catch (NumberFormatException e) {
            errors.add(new ImportError(row, field + "格式不正确"));
            return null;
        }
    }

    private String customerType(String value, int row, List<ImportError> errors) {
        String text = trimToNull(value);
        if (text == null || "单位".equals(text) || "企业".equals(text) || "公司".equals(text)
                || "COMPANY".equalsIgnoreCase(text)) {
            return "COMPANY";
        }
        if ("个人".equals(text) || "PERSON".equalsIgnoreCase(text)) {
            return "PERSON";
        }
        errors.add(new ImportError(row, "客户类型仅支持 单位/个人"));
        return "COMPANY";
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    private boolean isBlankCustomer(CustomerImportRow row) {
        return trimToNull(row.getName()) == null && trimToNull(row.getShortName()) == null
                && trimToNull(row.getType()) == null && trimToNull(row.getPhone()) == null
                && trimToNull(row.getEmail()) == null && trimToNull(row.getAddress()) == null
                && trimToNull(row.getRemark()) == null;
    }

    private boolean isBlankSupplier(SupplierImportRow row) {
        return trimToNull(row.getName()) == null && trimToNull(row.getContact()) == null
                && trimToNull(row.getPhone()) == null && trimToNull(row.getEmail()) == null
                && trimToNull(row.getAddress()) == null && trimToNull(row.getRemark()) == null;
    }

    private boolean isBlankProduct(ProductImportRow row) {
        return trimToNull(row.getName()) == null && trimToNull(row.getSpec()) == null
                && trimToNull(row.getCategory()) == null && trimToNull(row.getUnit()) == null
                && trimToNull(row.getBarcode()) == null && trimToNull(row.getPurchasePrice()) == null
                && trimToNull(row.getSalePrice()) == null && trimToNull(row.getSafetyStock()) == null
                && trimToNull(row.getRemark()) == null;
    }
}
