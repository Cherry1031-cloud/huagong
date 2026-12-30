package com.huagong.erp.platform.dataimport.service;

import com.alibaba.excel.EasyExcel;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.crm.customer.dto.CustomerRequest;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.crm.customer.service.CustomerService;
import com.huagong.erp.platform.dataimport.dto.CustomerImportRow;
import com.huagong.erp.platform.dataimport.dto.ImportError;
import com.huagong.erp.platform.dataimport.dto.ImportResult;
import com.huagong.erp.platform.dataimport.dto.OpeningPayableImportRow;
import com.huagong.erp.platform.dataimport.dto.OpeningReceivableImportRow;
import com.huagong.erp.platform.dataimport.dto.OpeningStockImportRow;
import com.huagong.erp.platform.dataimport.dto.ProductImportRow;
import com.huagong.erp.platform.dataimport.dto.SupplierImportRow;
import com.huagong.erp.platform.inventory.product.dto.ProductRequest;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.inventory.product.service.ProductService;
import com.huagong.erp.platform.inventory.stock.dto.StockDocumentRequest;
import com.huagong.erp.platform.inventory.stock.dto.StockItemRequest;
import com.huagong.erp.platform.inventory.stock.service.StockInService;
import com.huagong.erp.platform.inventory.warehouse.entity.InvWarehouse;
import com.huagong.erp.platform.finance.payable.entity.FinPayable;
import com.huagong.erp.platform.finance.payable.mapper.FinPayableMapper;
import com.huagong.erp.platform.inventory.warehouse.mapper.InvWarehouseMapper;
import com.huagong.erp.platform.purchase.supplier.dto.SupplierRequest;
import com.huagong.erp.platform.purchase.supplier.entity.PurSupplier;
import com.huagong.erp.platform.purchase.supplier.mapper.PurSupplierMapper;
import com.huagong.erp.platform.purchase.supplier.service.SupplierService;
import com.huagong.erp.platform.sales.payment.entity.SalPaymentPlan;
import com.huagong.erp.platform.sales.payment.mapper.SalPaymentPlanMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DataImportService {

    private static final int MAX_ROWS = 5000;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final CustomerService customerService;
    private final SupplierService supplierService;
    private final ProductService productService;
    private final StockInService stockInService;
    private final InvWarehouseMapper warehouseMapper;
    private final InvProductMapper productMapper;
    private final CrmCustomerMapper customerMapper;
    private final PurSupplierMapper supplierLookupMapper;
    private final SalPaymentPlanMapper paymentPlanMapper;
    private final FinPayableMapper payableMapper;

    @Transactional
    public ImportResult importCustomers(MultipartFile file, String onDuplicate) {
        boolean update = isUpdateMode(onDuplicate);
        List<CustomerImportRow> rows = read(file, CustomerImportRow.class);
        List<ImportError> errors = new ArrayList<>();
        List<ImportAction<CustomerRequest>> actions = new ArrayList<>();
        Map<String, Long> seenCodes = new LinkedHashMap<>();
        int total = 0;
        int skipped = 0;
        int rowNo = 1;
        for (CustomerImportRow row : rows) {
            rowNo++;
            if (isBlankCustomer(row)) {
                continue;
            }
            total++;
            int before = errors.size();
            String code = optional(row.getCode(), "客户编号", 50, rowNo, errors);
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
            if (errors.size() != before) {
                continue;
            }
            if (code != null && seenCodes.containsKey(code)) {
                errors.add(new ImportError(rowNo, "文件内客户编号重复：" + code));
                continue;
            }
            if (code != null) {
                seenCodes.put(code, (long) rowNo);
            }
            CustomerRequest request = new CustomerRequest(name, shortName, type, null, null, null,
                    null, null, null, phone, email, null, address, null, null, 1, remark);
            CrmCustomer existing = code == null ? null : customerMapper.selectOne(
                    com.baomidou.mybatisplus.core.toolkit.Wrappers.<CrmCustomer>lambdaQuery()
                            .eq(CrmCustomer::getCode, code).last("limit 1"));
            if (existing != null && !update) {
                skipped++;
                continue;
            }
            actions.add(new ImportAction<>(existing == null ? null : existing.getId(), code, request));
        }
        if (!errors.isEmpty()) {
            return new ImportResult(total, 0, errors, skipped);
        }
        int success = 0;
        for (ImportAction<CustomerRequest> action : actions) {
            if (action.id() == null) {
                Long id = customerService.create(action.request());
                if (action.code() != null) {
                    CrmCustomer created = customerMapper.selectById(id);
                    created.setCode(action.code());
                    customerMapper.updateById(created);
                }
            } else {
                customerService.update(action.id(), action.request());
            }
            success++;
        }
        return new ImportResult(total, success, List.of(), skipped);
    }

    private boolean isUpdateMode(String mode) {
        return "UPDATE".equalsIgnoreCase(mode == null ? "" : mode.trim());
    }

    private record ImportAction<T>(Long id, String code, T request) {
    }

    @Transactional
    public ImportResult importSuppliers(MultipartFile file, String onDuplicate) {
        boolean update = isUpdateMode(onDuplicate);
        List<SupplierImportRow> rows = read(file, SupplierImportRow.class);
        List<ImportError> errors = new ArrayList<>();
        List<ImportAction<SupplierRequest>> actions = new ArrayList<>();
        java.util.Set<String> seenCodes = new java.util.LinkedHashSet<>();
        int total = 0;
        int skipped = 0;
        int rowNo = 1;
        for (SupplierImportRow row : rows) {
            rowNo++;
            if (isBlankSupplier(row)) {
                continue;
            }
            total++;
            int before = errors.size();
            String code = optional(row.getCode(), "供应商编号", 50, rowNo, errors);
            String name = required(row.getName(), "供应商名称", 200, rowNo, errors);
            String contact = optional(row.getContact(), "联系人", 50, rowNo, errors);
            String phone = optional(row.getPhone(), "电话", 50, rowNo, errors);
            String email = optional(row.getEmail(), "邮箱", 100, rowNo, errors);
            if (email != null && !EMAIL.matcher(email).matches()) {
                errors.add(new ImportError(rowNo, "邮箱格式不正确"));
            }
            String address = optional(row.getAddress(), "地址", 500, rowNo, errors);
            String remark = optional(row.getRemark(), "备注", 500, rowNo, errors);
            if (errors.size() != before) {
                continue;
            }
            if (code != null && !seenCodes.add(code)) {
                errors.add(new ImportError(rowNo, "文件内供应商编号重复：" + code));
                continue;
            }
            SupplierRequest request = new SupplierRequest(name, contact, phone, email, address, 1, remark);
            PurSupplier existing = code == null ? null : supplierLookupMapper.selectOne(
                    com.baomidou.mybatisplus.core.toolkit.Wrappers.<PurSupplier>lambdaQuery()
                            .eq(PurSupplier::getCode, code).last("limit 1"));
            if (existing != null && !update) {
                skipped++;
                continue;
            }
            actions.add(new ImportAction<>(existing == null ? null : existing.getId(), code, request));
        }
        if (!errors.isEmpty()) {
            return new ImportResult(total, 0, errors, skipped);
        }
        int success = 0;
        for (ImportAction<SupplierRequest> action : actions) {
            if (action.id() == null) {
                Long id = supplierService.create(action.request());
                if (action.code() != null) {
                    PurSupplier created = supplierLookupMapper.selectById(id);
                    created.setCode(action.code());
                    supplierLookupMapper.updateById(created);
                }
            } else {
                supplierService.update(action.id(), action.request());
            }
            success++;
        }
        return new ImportResult(total, success, List.of(), skipped);
    }

    @Transactional
    public ImportResult importProducts(MultipartFile file, String onDuplicate) {
        boolean update = isUpdateMode(onDuplicate);
        List<ProductImportRow> rows = read(file, ProductImportRow.class);
        List<ImportError> errors = new ArrayList<>();
        List<ImportAction<ProductRequest>> actions = new ArrayList<>();
        java.util.Set<String> seenCodes = new java.util.LinkedHashSet<>();
        int total = 0;
        int skipped = 0;
        int rowNo = 1;
        for (ProductImportRow row : rows) {
            rowNo++;
            if (isBlankProduct(row)) {
                continue;
            }
            total++;
            int before = errors.size();
            String code = optional(row.getCode(), "产品编号", 50, rowNo, errors);
            String name = required(row.getName(), "产品名称", 200, rowNo, errors);
            String spec = optional(row.getSpec(), "规格", 100, rowNo, errors);
            String category = optional(row.getCategory(), "分类", 50, rowNo, errors);
            String unit = optional(row.getUnit(), "单位", 20, rowNo, errors);
            String barcode = optional(row.getBarcode(), "条码", 100, rowNo, errors);
            String remark = optional(row.getRemark(), "备注", 500, rowNo, errors);
            BigDecimal purchasePrice = decimal(row.getPurchasePrice(), "采购价", rowNo, errors);
            BigDecimal salePrice = decimal(row.getSalePrice(), "销售价", rowNo, errors);
            BigDecimal safetyStock = decimal(row.getSafetyStock(), "安全库存", rowNo, errors);
            if (errors.size() != before) {
                continue;
            }
            if (code != null && !seenCodes.add(code)) {
                errors.add(new ImportError(rowNo, "文件内产品编号重复：" + code));
                continue;
            }
            ProductRequest request = new ProductRequest(name, spec, category, unit, barcode,
                    null, null, purchasePrice, salePrice, safetyStock, 1, remark);
            InvProduct existing = code == null ? null : productMapper.selectOne(
                    com.baomidou.mybatisplus.core.toolkit.Wrappers.<InvProduct>lambdaQuery()
                            .eq(InvProduct::getCode, code).last("limit 1"));
            if (existing != null && !update) {
                skipped++;
                continue;
            }
            actions.add(new ImportAction<>(existing == null ? null : existing.getId(), code, request));
        }
        if (!errors.isEmpty()) {
            return new ImportResult(total, 0, errors, skipped);
        }
        int success = 0;
        for (ImportAction<ProductRequest> action : actions) {
            if (action.id() == null) {
                Long id = productService.create(action.request());
                if (action.code() != null) {
                    InvProduct created = productMapper.selectById(id);
                    created.setCode(action.code());
                    productMapper.updateById(created);
                }
            } else {
                productService.update(action.id(), action.request());
            }
            success++;
        }
        return new ImportResult(total, success, List.of(), skipped);
    }

    @Transactional
    public ImportResult importOpeningStock(MultipartFile file, String onDuplicate) {
        boolean update = isUpdateMode(onDuplicate);
        List<OpeningStockImportRow> rows = read(file, OpeningStockImportRow.class);
        List<ImportError> errors = new ArrayList<>();
        Map<Long, List<StockItemRequest>> grouped = new LinkedHashMap<>();
        Map<String, Long> itemKeys = new LinkedHashMap<>();
        int skipped = 0;

        List<InvWarehouse> warehouses = warehouseMapper.selectList(null);
        List<InvProduct> products = productMapper.selectList(null);
        Map<String, InvWarehouse> warehouseByCode = warehouses.stream()
                .filter(item -> item.getCode() != null)
                .collect(Collectors.toMap(InvWarehouse::getCode, item -> item, (a, b) -> a));
        Map<String, List<InvWarehouse>> warehousesByName = warehouses.stream()
                .filter(item -> item.getName() != null)
                .collect(Collectors.groupingBy(InvWarehouse::getName));
        Map<String, InvProduct> productByCode = products.stream()
                .filter(item -> item.getCode() != null)
                .collect(Collectors.toMap(InvProduct::getCode, item -> item, (a, b) -> a));
        Map<String, List<InvProduct>> productsByName = products.stream()
                .filter(item -> item.getName() != null)
                .collect(Collectors.groupingBy(InvProduct::getName));

        int total = 0;
        int rowNo = 1;
        for (OpeningStockImportRow row : rows) {
            rowNo++;
            if (isBlankOpeningStock(row)) {
                continue;
            }
            total++;
            int before = errors.size();
            InvWarehouse warehouse = resolveWarehouse(row, warehouseByCode, warehousesByName, rowNo, errors);
            InvProduct product = resolveProduct(row, productByCode, productsByName, rowNo, errors);
            BigDecimal quantity = decimal(row.getQuantity(), "数量", rowNo, errors);
            if (quantity != null && quantity.signum() <= 0) {
                errors.add(new ImportError(rowNo, "数量必须大于 0"));
            }
            String batchNo = optional(row.getBatchNo(), "批号", 50, rowNo, errors);
            LocalDate productionDate = date(row.getProductionDate(), "生产日期", rowNo, errors);
            LocalDate expiryDate = date(row.getExpiryDate(), "到期日期", rowNo, errors);
            if ((productionDate != null || expiryDate != null) && batchNo == null) {
                errors.add(new ImportError(rowNo, "填写生产日期或到期日期时必须填写批号"));
            }
            if (productionDate != null && expiryDate != null && expiryDate.isBefore(productionDate)) {
                errors.add(new ImportError(rowNo, "到期日期不能早于生产日期"));
            }
            if (errors.size() == before && warehouse != null && product != null && quantity != null) {
                String key = warehouse.getId() + "|" + product.getId() + "|"
                        + (batchNo == null ? "" : batchNo);
                StockItemRequest item = new StockItemRequest(product.getId(), quantity, null,
                        batchNo, null, productionDate, expiryDate, "期初库存");
                List<StockItemRequest> list = grouped.computeIfAbsent(warehouse.getId(),
                        ignored -> new ArrayList<>());
                if (itemKeys.containsKey(key)) {
                    if (!update) {
                        skipped++;
                        continue;
                    }
                    list.removeIf(existing -> key.equals(warehouse.getId() + "|"
                            + existing.productId() + "|"
                            + (existing.batchNo() == null ? "" : existing.batchNo())));
                }
                itemKeys.put(key, warehouse.getId());
                list.add(item);
            }
        }
        if (!errors.isEmpty()) {
            return new ImportResult(total, 0, errors, skipped);
        }
        for (Map.Entry<Long, List<StockItemRequest>> entry : grouped.entrySet()) {
            Long stockInId = stockInService.create(new StockDocumentRequest(
                    entry.getKey(), null, null, null, LocalDate.now(), "期初库存导入",
                    entry.getValue()));
            stockInService.confirm(stockInId);
        }
        return new ImportResult(total, total - skipped, List.of(), skipped);
    }

    private InvWarehouse resolveWarehouse(OpeningStockImportRow row, Map<String, InvWarehouse> byCode,
                                          Map<String, List<InvWarehouse>> byName, int rowNo,
                                          List<ImportError> errors) {
        String code = trimToNull(row.getWarehouseCode());
        String name = trimToNull(row.getWarehouseName());
        if (code != null) {
            InvWarehouse warehouse = byCode.get(code);
            if (warehouse == null) {
                errors.add(new ImportError(rowNo, "仓库编码不存在：" + code));
            }
            return warehouse;
        }
        if (name == null) {
            errors.add(new ImportError(rowNo, "仓库编码或仓库名称至少填写一个"));
            return null;
        }
        List<InvWarehouse> matches = byName.get(name);
        if (matches == null || matches.isEmpty()) {
            errors.add(new ImportError(rowNo, "仓库名称不存在：" + name));
            return null;
        }
        if (matches.size() > 1) {
            errors.add(new ImportError(rowNo, "仓库名称不唯一，请填写仓库编码"));
            return null;
        }
        return matches.get(0);
    }

    private InvProduct resolveProduct(OpeningStockImportRow row, Map<String, InvProduct> byCode,
                                      Map<String, List<InvProduct>> byName, int rowNo,
                                      List<ImportError> errors) {
        String code = trimToNull(row.getProductCode());
        String name = trimToNull(row.getProductName());
        if (code != null) {
            InvProduct product = byCode.get(code);
            if (product == null) {
                errors.add(new ImportError(rowNo, "产品编号不存在：" + code));
            }
            return product;
        }
        if (name == null) {
            errors.add(new ImportError(rowNo, "产品编号或产品名称至少填写一个"));
            return null;
        }
        List<InvProduct> matches = byName.get(name);
        if (matches == null || matches.isEmpty()) {
            errors.add(new ImportError(rowNo, "产品名称不存在：" + name));
            return null;
        }
        if (matches.size() > 1) {
            errors.add(new ImportError(rowNo, "产品名称不唯一，请填写产品编号"));
            return null;
        }
        return matches.get(0);
    }

    private LocalDate date(String value, String field, int row, List<ImportError> errors) {
        String text = trimToNull(value);
        if (text == null) {
            return null;
        }
        String normalized = text.length() > 10 ? text.substring(0, 10) : text;
        try {
            return LocalDate.parse(normalized);
        } catch (DateTimeParseException e) {
            errors.add(new ImportError(row, field + "格式应为 yyyy-MM-dd"));
            return null;
        }
    }

    private boolean isBlankOpeningStock(OpeningStockImportRow row) {
        return trimToNull(row.getWarehouseCode()) == null && trimToNull(row.getWarehouseName()) == null
                && trimToNull(row.getProductCode()) == null && trimToNull(row.getProductName()) == null
                && trimToNull(row.getQuantity()) == null && trimToNull(row.getBatchNo()) == null
                && trimToNull(row.getProductionDate()) == null && trimToNull(row.getExpiryDate()) == null;
    }

    @Transactional
    public ImportResult importOpeningReceivables(MultipartFile file, String onDuplicate) {
        boolean update = isUpdateMode(onDuplicate);
        List<OpeningReceivableImportRow> rows = read(file, OpeningReceivableImportRow.class);
        List<ImportError> errors = new ArrayList<>();
        List<SalPaymentPlan> plans = new ArrayList<>();
        List<SalPaymentPlan> updates = new ArrayList<>();
        int skipped = 0;
        List<CrmCustomer> customers = customerMapper.selectList(null);
        Map<String, CrmCustomer> byCode = customers.stream()
                .filter(item -> item.getCode() != null)
                .collect(Collectors.toMap(CrmCustomer::getCode, item -> item, (a, b) -> a));
        Map<String, List<CrmCustomer>> byName = customers.stream()
                .filter(item -> item.getName() != null)
                .collect(Collectors.groupingBy(CrmCustomer::getName));

        int total = 0;
        int rowNo = 1;
        for (OpeningReceivableImportRow row : rows) {
            rowNo++;
            if (isBlankOpeningReceivable(row)) {
                continue;
            }
            total++;
            int before = errors.size();
            CrmCustomer customer = resolveCustomer(row.getCustomerCode(), row.getCustomerName(),
                    byCode, byName, rowNo, errors);
            BigDecimal amount = decimal(row.getAmount(), "应收金额", rowNo, errors);
            BigDecimal received = decimal(row.getReceivedAmount(), "已收金额", rowNo, errors);
            if (amount == null) {
                errors.add(new ImportError(rowNo, "应收金额不能为空"));
            } else if (amount.signum() <= 0) {
                errors.add(new ImportError(rowNo, "应收金额必须大于 0"));
            }
            if (received != null && amount != null && received.compareTo(amount) > 0) {
                errors.add(new ImportError(rowNo, "已收金额不能大于应收金额"));
            }
            LocalDate dueDate = date(row.getDueDate(), "到期日期", rowNo, errors);
            String sourceNo = optional(row.getSourceNo(), "原合同编号", 50, rowNo, errors);
            String remark = optional(row.getRemark(), "备注", 500, rowNo, errors);
            if (errors.size() == before && customer != null && amount != null) {
                BigDecimal settled = received == null ? BigDecimal.ZERO : received;
                SalPaymentPlan plan = new SalPaymentPlan();
                plan.setContractId(null);
                plan.setSourceType("OPENING");
                plan.setCustomerId(customer.getId());
                plan.setSourceNo(sourceNo);
                plan.setSeq(1);
                plan.setPlanDate(dueDate == null ? LocalDate.now() : dueDate);
                plan.setRatio(BigDecimal.ZERO);
                plan.setAmount(amount);
                plan.setReceivedAmount(settled);
                plan.setStatus(settled.compareTo(amount) >= 0 ? "PAID"
                        : settled.signum() > 0 ? "PARTIAL" : "PENDING");
                plan.setRemark(remark == null ? "期初应收导入" : "期初应收导入：" + remark);

                var existingQuery = com.baomidou.mybatisplus.core.toolkit.Wrappers
                        .<SalPaymentPlan>lambdaQuery()
                        .eq(SalPaymentPlan::getSourceType, "OPENING")
                        .eq(SalPaymentPlan::getCustomerId, customer.getId());
                if (sourceNo != null) {
                    existingQuery.eq(SalPaymentPlan::getSourceNo, sourceNo);
                } else {
                    existingQuery.eq(SalPaymentPlan::getAmount, amount)
                            .eq(SalPaymentPlan::getPlanDate, plan.getPlanDate());
                }
                SalPaymentPlan existing = paymentPlanMapper.selectOne(existingQuery.last("limit 1"));
                if (existing != null) {
                    if (!update) {
                        skipped++;
                        continue;
                    }
                    existing.setSourceNo(sourceNo);
                    existing.setPlanDate(plan.getPlanDate());
                    existing.setAmount(amount);
                    existing.setReceivedAmount(settled);
                    existing.setStatus(plan.getStatus());
                    existing.setRemark(plan.getRemark());
                    updates.add(existing);
                } else {
                    plans.add(plan);
                }
            }
        }
        if (!errors.isEmpty()) {
            return new ImportResult(total, 0, errors, skipped);
        }
        plans.forEach(paymentPlanMapper::insert);
        updates.forEach(paymentPlanMapper::updateById);
        return new ImportResult(total, plans.size() + updates.size(), List.of(), skipped);
    }

    @Transactional
    public ImportResult importOpeningPayables(MultipartFile file, String onDuplicate) {
        boolean update = isUpdateMode(onDuplicate);
        List<OpeningPayableImportRow> rows = read(file, OpeningPayableImportRow.class);
        List<ImportError> errors = new ArrayList<>();
        List<FinPayable> payables = new ArrayList<>();
        List<FinPayable> updates = new ArrayList<>();
        int skipped = 0;
        List<PurSupplier> suppliers = supplierLookupMapper.selectList(null);
        Map<String, PurSupplier> byCode = suppliers.stream()
                .filter(item -> item.getCode() != null)
                .collect(Collectors.toMap(PurSupplier::getCode, item -> item, (a, b) -> a));
        Map<String, List<PurSupplier>> byName = suppliers.stream()
                .filter(item -> item.getName() != null)
                .collect(Collectors.groupingBy(PurSupplier::getName));

        int total = 0;
        int rowNo = 1;
        String batch = java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
                .format(java.time.LocalDateTime.now());
        for (OpeningPayableImportRow row : rows) {
            rowNo++;
            if (isBlankOpeningPayable(row)) {
                continue;
            }
            total++;
            int before = errors.size();
            PurSupplier supplier = resolveSupplier(row.getSupplierCode(), row.getSupplierName(),
                    byCode, byName, rowNo, errors);
            BigDecimal amount = decimal(row.getAmount(), "应付金额", rowNo, errors);
            BigDecimal paid = decimal(row.getPaidAmount(), "已付金额", rowNo, errors);
            if (amount == null) {
                errors.add(new ImportError(rowNo, "应付金额不能为空"));
            } else if (amount.signum() <= 0) {
                errors.add(new ImportError(rowNo, "应付金额必须大于 0"));
            }
            if (paid != null && amount != null && paid.compareTo(amount) > 0) {
                errors.add(new ImportError(rowNo, "已付金额不能大于应付金额"));
            }
            LocalDate dueDate = date(row.getDueDate(), "到期日期", rowNo, errors);
            String sourceNo = optional(row.getSourceNo(), "原采购单号", 50, rowNo, errors);
            String remark = optional(row.getRemark(), "备注", 500, rowNo, errors);
            if (errors.size() == before && supplier != null && amount != null) {
                BigDecimal settled = paid == null ? BigDecimal.ZERO : paid;
                FinPayable payable = new FinPayable();
                payable.setPurchaseOrderId(null);
                payable.setSourceType("OPENING");
                payable.setOrderCode(sourceNo == null ? "QC-" + batch + "-" + rowNo : sourceNo);
                payable.setSupplierId(supplier.getId());
                payable.setTotalAmount(amount);
                payable.setPaidAmount(settled);
                payable.setDueDate(dueDate == null ? LocalDate.now().plusDays(30) : dueDate);
                payable.setStatus(settled.compareTo(amount) >= 0 ? "PAID"
                        : settled.signum() > 0 ? "PARTIAL" : "UNPAID");
                payable.setRemark(remark == null ? "期初应付导入" : "期初应付导入：" + remark);

                var existingQuery = com.baomidou.mybatisplus.core.toolkit.Wrappers
                        .<FinPayable>lambdaQuery()
                        .eq(FinPayable::getSourceType, "OPENING")
                        .eq(FinPayable::getSupplierId, supplier.getId());
                if (sourceNo != null) {
                    existingQuery.eq(FinPayable::getOrderCode, sourceNo);
                } else {
                    existingQuery.eq(FinPayable::getTotalAmount, amount)
                            .eq(FinPayable::getDueDate, payable.getDueDate());
                }
                FinPayable existing = payableMapper.selectOne(existingQuery.last("limit 1"));
                if (existing != null) {
                    if (!update) {
                        skipped++;
                        continue;
                    }
                    existing.setOrderCode(payable.getOrderCode());
                    existing.setTotalAmount(amount);
                    existing.setPaidAmount(settled);
                    existing.setDueDate(payable.getDueDate());
                    existing.setStatus(payable.getStatus());
                    existing.setRemark(payable.getRemark());
                    updates.add(existing);
                } else {
                    payables.add(payable);
                }
            }
        }
        if (!errors.isEmpty()) {
            return new ImportResult(total, 0, errors, skipped);
        }
        payables.forEach(payableMapper::insert);
        updates.forEach(payableMapper::updateById);
        return new ImportResult(total, payables.size() + updates.size(), List.of(), skipped);
    }

    private CrmCustomer resolveCustomer(String code, String name, Map<String, CrmCustomer> byCode,
                                        Map<String, List<CrmCustomer>> byName, int rowNo,
                                        List<ImportError> errors) {
        String resolvedCode = trimToNull(code);
        String resolvedName = trimToNull(name);
        if (resolvedCode != null) {
            CrmCustomer customer = byCode.get(resolvedCode);
            if (customer == null) {
                errors.add(new ImportError(rowNo, "客户编码不存在：" + resolvedCode));
            }
            return customer;
        }
        if (resolvedName == null) {
            errors.add(new ImportError(rowNo, "客户编码或客户名称至少填写一个"));
            return null;
        }
        List<CrmCustomer> matches = byName.get(resolvedName);
        if (matches == null || matches.isEmpty()) {
            errors.add(new ImportError(rowNo, "客户名称不存在：" + resolvedName));
            return null;
        }
        if (matches.size() > 1) {
            errors.add(new ImportError(rowNo, "客户名称不唯一，请填写客户编码"));
            return null;
        }
        return matches.get(0);
    }

    private PurSupplier resolveSupplier(String code, String name, Map<String, PurSupplier> byCode,
                                        Map<String, List<PurSupplier>> byName, int rowNo,
                                        List<ImportError> errors) {
        String resolvedCode = trimToNull(code);
        String resolvedName = trimToNull(name);
        if (resolvedCode != null) {
            PurSupplier supplier = byCode.get(resolvedCode);
            if (supplier == null) {
                errors.add(new ImportError(rowNo, "供应商编码不存在：" + resolvedCode));
            }
            return supplier;
        }
        if (resolvedName == null) {
            errors.add(new ImportError(rowNo, "供应商编码或供应商名称至少填写一个"));
            return null;
        }
        List<PurSupplier> matches = byName.get(resolvedName);
        if (matches == null || matches.isEmpty()) {
            errors.add(new ImportError(rowNo, "供应商名称不存在：" + resolvedName));
            return null;
        }
        if (matches.size() > 1) {
            errors.add(new ImportError(rowNo, "供应商名称不唯一，请填写供应商编码"));
            return null;
        }
        return matches.get(0);
    }

    private boolean isBlankOpeningReceivable(OpeningReceivableImportRow row) {
        return trimToNull(row.getCustomerCode()) == null && trimToNull(row.getCustomerName()) == null
                && trimToNull(row.getSourceNo()) == null && trimToNull(row.getAmount()) == null
                && trimToNull(row.getReceivedAmount()) == null && trimToNull(row.getDueDate()) == null
                && trimToNull(row.getRemark()) == null;
    }

    private boolean isBlankOpeningPayable(OpeningPayableImportRow row) {
        return trimToNull(row.getSupplierCode()) == null && trimToNull(row.getSupplierName()) == null
                && trimToNull(row.getSourceNo()) == null && trimToNull(row.getAmount()) == null
                && trimToNull(row.getPaidAmount()) == null && trimToNull(row.getDueDate()) == null
                && trimToNull(row.getRemark()) == null;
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
