package com.huagong.erp.platform.export.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.excel.ExcelExportUtil;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.finance.payable.entity.FinPayable;
import com.huagong.erp.platform.finance.payable.mapper.FinPayableMapper;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.inventory.stock.dto.InventoryQuery;
import com.huagong.erp.platform.inventory.stock.dto.StockQuery;
import com.huagong.erp.platform.inventory.stock.entity.InvInventory;
import com.huagong.erp.platform.inventory.stock.entity.InvStockIn;
import com.huagong.erp.platform.inventory.stock.entity.InvStockInItem;
import com.huagong.erp.platform.inventory.stock.entity.InvStockOut;
import com.huagong.erp.platform.inventory.stock.entity.InvStockOutItem;
import com.huagong.erp.platform.inventory.stock.mapper.InvInventoryMapper;
import com.huagong.erp.platform.inventory.stock.mapper.InvStockInItemMapper;
import com.huagong.erp.platform.inventory.stock.mapper.InvStockInMapper;
import com.huagong.erp.platform.inventory.stock.mapper.InvStockOutItemMapper;
import com.huagong.erp.platform.inventory.stock.mapper.InvStockOutMapper;
import com.huagong.erp.platform.inventory.stocktake.dto.StocktakeQuery;
import com.huagong.erp.platform.inventory.stocktake.entity.InvStocktake;
import com.huagong.erp.platform.inventory.stocktake.mapper.InvStocktakeMapper;
import com.huagong.erp.platform.inventory.transfer.dto.TransferQuery;
import com.huagong.erp.platform.inventory.transfer.entity.InvTransfer;
import com.huagong.erp.platform.inventory.transfer.mapper.InvTransferMapper;
import com.huagong.erp.platform.inventory.warehouse.entity.InvWarehouse;
import com.huagong.erp.platform.inventory.warehouse.mapper.InvWarehouseMapper;
import com.huagong.erp.platform.performance.commission.dto.CommissionQuery;
import com.huagong.erp.platform.performance.commission.entity.FinCommission;
import com.huagong.erp.platform.performance.commission.mapper.FinCommissionMapper;
import com.huagong.erp.platform.performance.payroll.dto.PayrollQuery;
import com.huagong.erp.platform.performance.payroll.entity.HrPayroll;
import com.huagong.erp.platform.performance.payroll.mapper.HrPayrollMapper;
import com.huagong.erp.platform.purchase.order.dto.OrderQuery;
import com.huagong.erp.platform.purchase.order.entity.PurOrder;
import com.huagong.erp.platform.purchase.order.mapper.PurOrderMapper;
import com.huagong.erp.platform.purchase.supplier.dto.SupplierQuery;
import com.huagong.erp.platform.purchase.supplier.entity.PurSupplier;
import com.huagong.erp.platform.purchase.supplier.mapper.PurSupplierMapper;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.payment.entity.SalPaymentPlan;
import com.huagong.erp.platform.sales.payment.mapper.SalPaymentPlanMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ExportService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final PurSupplierMapper supplierMapper;
    private final PurOrderMapper orderMapper;
    private final InvStockInMapper stockInMapper;
    private final InvStockInItemMapper stockInItemMapper;
    private final InvStockOutMapper stockOutMapper;
    private final InvStockOutItemMapper stockOutItemMapper;
    private final InvTransferMapper transferMapper;
    private final InvStocktakeMapper stocktakeMapper;
    private final InvInventoryMapper inventoryMapper;
    private final InvProductMapper productMapper;
    private final InvWarehouseMapper warehouseMapper;
    private final SalPaymentPlanMapper planMapper;
    private final SalContractMapper contractMapper;
    private final CrmCustomerMapper customerMapper;
    private final FinPayableMapper payableMapper;
    private final FinCommissionMapper commissionMapper;
    private final HrPayrollMapper payrollMapper;
    private final SysUserMapper userMapper;
    private final com.huagong.erp.platform.company.service.CompanyService companyService;
    private final com.huagong.erp.platform.auth.security.DataScopeService dataScopeService;


    private <T> void applyCompany(LambdaQueryWrapper<T> wrapper,
            com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, ?> companyColumn) {
        Long selected = com.huagong.erp.platform.company.CompanyContext.get();
        if (selected != null) {
            companyService.assertAccess(selected);
            wrapper.eq(companyColumn, selected);
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(companyColumn, allowed);
            }
        }
    }

    private <T> void applyScope(LambdaQueryWrapper<T> wrapper,
            com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, ?> deptColumn,
            com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, ?> ownerColumn) {
        dataScopeService.apply(wrapper, deptColumn, ownerColumn);
    }

    private void applyPlanScope(LambdaQueryWrapper<SalPaymentPlan> wrapper) {
        String condition = dataScopeService.conditionSql("dept_id", "owner_id");
        if (condition == null) {
            return;
        }
        long tenant = com.huagong.erp.common.tenant.TenantContext.getOrDefault();
        String contractSub = "select id from sal_contract where tenant_id = " + tenant
                + " and deleted_at is null and " + condition;
        String customerSub = "select id from crm_customer where tenant_id = " + tenant
                + " and deleted_at is null and " + condition;
        wrapper.and(w -> w.inSql(SalPaymentPlan::getContractId, contractSub)
                .or(x -> x.isNull(SalPaymentPlan::getContractId)
                        .inSql(SalPaymentPlan::getCustomerId, customerSub)));
    }

    public void exportSuppliers(SupplierQuery query, HttpServletResponse response) throws IOException {
        var wrapper = Wrappers.<PurSupplier>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(PurSupplier::getName, keyword)
                    .or().like(PurSupplier::getCode, keyword)
                    .or().like(PurSupplier::getContact, keyword));
        }
        if (query.getStatus() != null) {
            wrapper.eq(PurSupplier::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(PurSupplier::getCreatedAt);
        List<List<Object>> rows = supplierMapper.selectList(wrapper).stream()
                .map(item -> row(item.getCode(), item.getName(), item.getContact(), item.getPhone(),
                        item.getEmail(), item.getAddress(), item.getStatus() != null && item.getStatus() == 1 ? "正常" : "停用",
                        item.getRemark()))
                .toList();
        ExcelExportUtil.write(response, "供应商列表.xlsx",
                List.of("供应商编号", "供应商名称", "联系人", "电话", "邮箱", "地址", "状态", "备注"), rows);
    }

    public void exportOrders(OrderQuery query, HttpServletResponse response) throws IOException {
        var wrapper = Wrappers.<PurOrder>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(PurOrder::getCode, keyword).or().like(PurOrder::getRemark, keyword));
        }
        if (query.getSupplierId() != null) {
            wrapper.eq(PurOrder::getSupplierId, query.getSupplierId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(PurOrder::getStatus, query.getStatus());
        }
        applyCompany(wrapper, PurOrder::getCompanyId);
        applyScope(wrapper, PurOrder::getEmployeeDeptId, PurOrder::getCreatedBy);
        wrapper.orderByDesc(PurOrder::getCreatedAt);
        List<PurOrder> orders = orderMapper.selectList(wrapper);
        Map<Long, PurSupplier> suppliers = suppliers(orders.stream().map(PurOrder::getSupplierId).toList());
        List<List<Object>> rows = orders.stream().map(order -> {
            PurSupplier supplier = suppliers.get(order.getSupplierId());
            return row(order.getCode(), supplier == null ? null : supplier.getName(),
                    date(order.getOrderDate()), date(order.getExpectedDate()), status(order.getStatus()),
                    num(order.getTotalQuantity()), money(order.getTotalAmount()),
                    order.getStockInCode(), order.getRemark());
        }).toList();
        ExcelExportUtil.write(response, "采购订单.xlsx",
                List.of("订单编号", "供应商", "下单日期", "预计到货", "状态", "数量合计", "金额合计", "入库单号", "备注"), rows);
    }

    public void exportStockIns(StockQuery query, HttpServletResponse response) throws IOException {
        var wrapper = Wrappers.<InvStockIn>lambdaQuery();
        applyStockQuery(wrapper, query, InvStockIn::getCode, InvStockIn::getWarehouseId, InvStockIn::getStatus);
        applyCompany(wrapper, InvStockIn::getCompanyId);
        applyScope(wrapper, InvStockIn::getEmployeeDeptId, InvStockIn::getCreatedBy);
        wrapper.orderByDesc(InvStockIn::getCreatedAt);
        List<InvStockIn> docs = stockInMapper.selectList(wrapper);
        Map<Long, InvWarehouse> warehouses = warehouses(docs.stream().map(InvStockIn::getWarehouseId).toList());
        Map<Long, InvStockIn> docMap = docs.stream().collect(Collectors.toMap(InvStockIn::getId, d -> d));
        List<InvStockInItem> items = docs.isEmpty() ? List.of()
                : stockInItemMapper.selectList(Wrappers.<InvStockInItem>lambdaQuery()
                .in(InvStockInItem::getStockInId, docMap.keySet())
                .orderByAsc(InvStockInItem::getId));
        List<List<Object>> rows = new ArrayList<>();
        for (InvStockInItem item : items) {
            InvStockIn doc = docMap.get(item.getStockInId());
            if (doc == null) continue;
            InvWarehouse warehouse = warehouses.get(doc.getWarehouseId());
            rows.add(row(doc.getCode(), warehouse == null ? null : warehouse.getName(), date(doc.getBizDate()),
                    status(doc.getStatus()), item.getProductName(), item.getBatchNo(), num(item.getQuantity()),
                    money(item.getUnitPrice()), money(item.getAmount()), item.getRemark()));
        }
        ExcelExportUtil.write(response, "入库单明细.xlsx",
                List.of("单据编号", "仓库", "业务日期", "状态", "产品", "批号", "数量", "单价", "金额", "备注"), rows);
    }

    public void exportStockOuts(StockQuery query, HttpServletResponse response) throws IOException {
        var wrapper = Wrappers.<InvStockOut>lambdaQuery();
        applyStockQuery(wrapper, query, InvStockOut::getCode, InvStockOut::getWarehouseId, InvStockOut::getStatus);
        applyCompany(wrapper, InvStockOut::getCompanyId);
        applyScope(wrapper, InvStockOut::getEmployeeDeptId, InvStockOut::getCreatedBy);
        wrapper.orderByDesc(InvStockOut::getCreatedAt);
        List<InvStockOut> docs = stockOutMapper.selectList(wrapper);
        Map<Long, InvWarehouse> warehouses = warehouses(docs.stream().map(InvStockOut::getWarehouseId).toList());
        Map<Long, InvStockOut> docMap = docs.stream().collect(Collectors.toMap(InvStockOut::getId, d -> d));
        List<InvStockOutItem> items = docs.isEmpty() ? List.of()
                : stockOutItemMapper.selectList(Wrappers.<InvStockOutItem>lambdaQuery()
                .in(InvStockOutItem::getStockOutId, docMap.keySet())
                .orderByAsc(InvStockOutItem::getId));
        List<List<Object>> rows = new ArrayList<>();
        for (InvStockOutItem item : items) {
            InvStockOut doc = docMap.get(item.getStockOutId());
            if (doc == null) continue;
            InvWarehouse warehouse = warehouses.get(doc.getWarehouseId());
            rows.add(row(doc.getCode(), warehouse == null ? null : warehouse.getName(), date(doc.getBizDate()),
                    status(doc.getStatus()), item.getProductName(), item.getBatchNo(), num(item.getQuantity()),
                    money(item.getUnitPrice()), money(item.getAmount()), item.getRemark()));
        }
        ExcelExportUtil.write(response, "出库单明细.xlsx",
                List.of("单据编号", "仓库", "业务日期", "状态", "产品", "批号", "数量", "单价", "金额", "备注"), rows);
    }

    public void exportTransfers(TransferQuery query, HttpServletResponse response) throws IOException {
        var wrapper = Wrappers.<InvTransfer>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(InvTransfer::getCode, keyword).or().like(InvTransfer::getRemark, keyword));
        }
        if (query.getWarehouseId() != null) {
            wrapper.eq(InvTransfer::getFromWarehouseId, query.getWarehouseId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(InvTransfer::getStatus, query.getStatus());
        }
        applyCompany(wrapper, InvTransfer::getCompanyId);
        applyScope(wrapper, InvTransfer::getEmployeeDeptId, InvTransfer::getCreatedBy);
        wrapper.orderByDesc(InvTransfer::getCreatedAt);
        List<InvTransfer> transfers = transferMapper.selectList(wrapper);
        Set<Long> warehouseIds = transfers.stream()
                .flatMap(item -> java.util.stream.Stream.of(item.getFromWarehouseId(), item.getToWarehouseId()))
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, InvWarehouse> warehouses = warehouses(warehouseIds);
        List<List<Object>> rows = transfers.stream().map(item -> row(item.getCode(),
                warehouses.containsKey(item.getFromWarehouseId()) ? warehouses.get(item.getFromWarehouseId()).getName() : null,
                warehouses.containsKey(item.getToWarehouseId()) ? warehouses.get(item.getToWarehouseId()).getName() : null,
                date(item.getBizDate()), status(item.getStatus()), num(item.getTotalQuantity()),
                money(item.getTotalAmount()), item.getRemark())).toList();
        ExcelExportUtil.write(response, "调拨单.xlsx",
                List.of("单据编号", "调出仓库", "调入仓库", "业务日期", "状态", "数量合计", "金额合计", "备注"), rows);
    }

    public void exportStocktakes(StocktakeQuery query, HttpServletResponse response) throws IOException {
        var wrapper = Wrappers.<InvStocktake>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(InvStocktake::getCode, keyword).or().like(InvStocktake::getRemark, keyword));
        }
        if (query.getWarehouseId() != null) {
            wrapper.eq(InvStocktake::getWarehouseId, query.getWarehouseId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(InvStocktake::getStatus, query.getStatus());
        }
        applyCompany(wrapper, InvStocktake::getCompanyId);
        applyScope(wrapper, InvStocktake::getEmployeeDeptId, InvStocktake::getCreatedBy);
        wrapper.orderByDesc(InvStocktake::getCreatedAt);
        List<InvStocktake> docs = stocktakeMapper.selectList(wrapper);
        Map<Long, InvWarehouse> warehouses = warehouses(docs.stream().map(InvStocktake::getWarehouseId).toList());
        List<List<Object>> rows = docs.stream().map(item -> row(item.getCode(),
                warehouses.containsKey(item.getWarehouseId()) ? warehouses.get(item.getWarehouseId()).getName() : null,
                date(item.getBizDate()), status(item.getStatus()), num(item.getTotalQuantity()),
                num(item.getDiffQuantity()), item.getRemark())).toList();
        ExcelExportUtil.write(response, "盘点单.xlsx",
                List.of("单据编号", "仓库", "业务日期", "状态", "实盘合计", "差异合计", "备注"), rows);
    }

    public void exportInventory(InventoryQuery query, HttpServletResponse response) throws IOException {
        var wrapper = Wrappers.<InvInventory>lambdaQuery();
        if (query.getProductId() != null) {
            wrapper.eq(InvInventory::getProductId, query.getProductId());
        }
        if (query.getWarehouseId() != null) {
            wrapper.eq(InvInventory::getWarehouseId, query.getWarehouseId());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            List<Long> ids = productMapper.selectList(Wrappers.<InvProduct>lambdaQuery()
                            .and(w -> w.like(InvProduct::getName, keyword)
                                    .or().like(InvProduct::getCode, keyword)
                                    .or().like(InvProduct::getSpec, keyword)))
                    .stream().map(InvProduct::getId).toList();
            if (ids.isEmpty()) {
                ExcelExportUtil.write(response, "库存余额.xlsx",
                        List.of("产品编号", "产品名称", "规格", "单位", "仓库", "库存数量", "平均成本", "库存金额"),
                        List.of());
                return;
            }
            wrapper.in(InvInventory::getProductId, ids);
        }
        wrapper.orderByDesc(InvInventory::getQuantity);
        List<InvInventory> inventories = inventoryMapper.selectList(wrapper);
        Map<Long, InvProduct> products = products(inventories.stream().map(InvInventory::getProductId).toList());
        Map<Long, InvWarehouse> warehouses = warehouses(inventories.stream().map(InvInventory::getWarehouseId).toList());
        List<List<Object>> rows = inventories.stream().map(item -> {
            InvProduct product = products.get(item.getProductId());
            InvWarehouse warehouse = warehouses.get(item.getWarehouseId());
            BigDecimal qty = item.getQuantity() == null ? ZERO : item.getQuantity();
            BigDecimal cost = item.getAvgCost() == null ? ZERO : item.getAvgCost();
            return row(product == null ? null : product.getCode(), product == null ? null : product.getName(),
                    product == null ? null : product.getSpec(), product == null ? null : product.getUnit(),
                    warehouse == null ? null : warehouse.getName(), qty, money(cost),
                    money(qty.multiply(cost).setScale(2, RoundingMode.HALF_UP)));
        }).toList();
        ExcelExportUtil.write(response, "库存余额.xlsx",
                List.of("产品编号", "产品名称", "规格", "单位", "仓库", "库存数量", "平均成本", "库存金额"), rows);
    }

    public void exportReceivables(String keyword, String status, HttpServletResponse response) throws IOException {
        var wrapper = Wrappers.<SalPaymentPlan>lambdaQuery();
        if (StringUtils.hasText(keyword)) {
            // Keep keyword semantics identical to ReceivableService.page: source_no, linked contract
            // (code/title/customer), and OPENING plans matched by customer name must all export too.
            String kw = keyword.trim();
            Set<Long> customerIds = customerMapper.selectList(Wrappers.<CrmCustomer>lambdaQuery()
                            .like(CrmCustomer::getName, kw))
                    .stream().map(CrmCustomer::getId).collect(Collectors.toSet());
            List<Long> contractIds = contractMapper.selectList(Wrappers.<SalContract>lambdaQuery()
                            .and(w -> {
                                w.like(SalContract::getCode, kw)
                                        .or().like(SalContract::getTitle, kw);
                                if (!customerIds.isEmpty()) {
                                    w.or().in(SalContract::getCustomerId, customerIds);
                                }
                            }))
                    .stream().map(SalContract::getId).toList();
            wrapper.and(w -> {
                w.like(SalPaymentPlan::getSourceNo, kw);
                if (!contractIds.isEmpty()) {
                    w.or().in(SalPaymentPlan::getContractId, contractIds);
                }
                if (!customerIds.isEmpty()) {
                    w.or(x -> x.eq(SalPaymentPlan::getSourceType, "OPENING")
                            .in(SalPaymentPlan::getCustomerId, customerIds));
                }
            });
        }
        applyPlanScope(wrapper);
        List<SalPaymentPlan> plans = planMapper.selectList(wrapper.orderByAsc(SalPaymentPlan::getPlanDate));
        Map<Long, SalContract> contracts = contracts(plans.stream().map(SalPaymentPlan::getContractId).toList());
        Map<Long, CrmCustomer> customers = customers(contracts.values().stream()
                .map(SalContract::getCustomerId).toList());
        LocalDate today = LocalDate.now();
        List<List<Object>> rows = new ArrayList<>();
        for (SalPaymentPlan plan : plans) {
            SalContract contract = plan.getContractId() == null ? null : contracts.get(plan.getContractId());
            Long customerId = contract == null ? plan.getCustomerId() : contract.getCustomerId();
            CrmCustomer customer = customerId == null ? null : customers.get(customerId);
            BigDecimal amount = plan.getAmount() == null ? ZERO : plan.getAmount();
            BigDecimal received = plan.getReceivedAmount() == null ? ZERO : plan.getReceivedAmount();
            String effective = receivableStatus(plan, amount, received, today);
            if (StringUtils.hasText(status) && !status.equals(effective)) {
                continue;
            }
            String contractCode = contract != null ? contract.getCode()
                    : (plan.getSourceNo() == null ? "期初应收" : plan.getSourceNo());
            String contractTitle = contract != null ? contract.getTitle() : "期初应收";
            rows.add(row(contractCode, contractTitle,
                    customer == null ? null : customer.getName(), plan.getSeq(), date(plan.getPlanDate()),
                    money(amount), money(received), money(amount.subtract(received)),
                    receivableStatusLabel(effective)));
        }
        ExcelExportUtil.write(response, "应收明细.xlsx",
                List.of("合同编号", "合同主题", "客户", "期次", "计划收款日", "计划金额", "已收", "未收", "状态"), rows);
    }

    public void exportPayables(String keyword, String status, HttpServletResponse response) throws IOException {
        var wrapper = Wrappers.<FinPayable>lambdaQuery();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(FinPayable::getOrderCode, keyword.trim())
                    .or().like(FinPayable::getRemark, keyword.trim()));
        }
        applyCompany(wrapper, FinPayable::getCompanyId);
        List<FinPayable> payables = payableMapper.selectList(wrapper.orderByAsc(FinPayable::getDueDate));
        Map<Long, PurSupplier> suppliers = suppliers(payables.stream().map(FinPayable::getSupplierId).toList());
        LocalDate today = LocalDate.now();
        List<List<Object>> rows = new ArrayList<>();
        for (FinPayable payable : payables) {
            BigDecimal total = payable.getTotalAmount() == null ? ZERO : payable.getTotalAmount();
            BigDecimal paid = payable.getPaidAmount() == null ? ZERO : payable.getPaidAmount();
            String effective = payableStatus(payable, today);
            if (StringUtils.hasText(status) && !status.equals(effective)) {
                continue;
            }
            PurSupplier supplier = suppliers.get(payable.getSupplierId());
            rows.add(row(payable.getOrderCode(), supplier == null ? null : supplier.getName(),
                    money(total), money(paid), money(total.subtract(paid)), date(payable.getDueDate()),
                    payableStatusLabel(effective), payable.getRemark()));
        }
        ExcelExportUtil.write(response, "应付明细.xlsx",
                List.of("采购订单", "供应商", "应付金额", "已付金额", "未付金额", "到期日", "状态", "备注"), rows);
    }

    public void exportCommissions(CommissionQuery query, HttpServletResponse response) throws IOException {
        var wrapper = Wrappers.<FinCommission>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(FinCommission::getContractCode, keyword)
                    .or().like(FinCommission::getContractTitle, keyword));
        }
        if (query.getUserId() != null) {
            wrapper.eq(FinCommission::getUserId, query.getUserId());
        }
        if (StringUtils.hasText(query.getPeriod())) {
            wrapper.eq(FinCommission::getPeriod, query.getPeriod());
        }
        applyScope(wrapper, FinCommission::getEmployeeDeptId, FinCommission::getUserId);
        wrapper.orderByDesc(FinCommission::getPeriod);
        List<FinCommission> commissions = commissionMapper.selectList(wrapper);
        Map<Long, SysUser> users = users(commissions.stream().map(FinCommission::getUserId).toList());
        List<List<Object>> rows = commissions.stream().map(item -> {
            SysUser user = users.get(item.getUserId());
            return row(item.getContractCode(), item.getContractTitle(),
                    user == null ? null : (user.getRealName() == null ? user.getUsername() : user.getRealName()),
                    money(item.getGrossProfit()), percent(item.getRate()), money(item.getAmount()),
                    money(item.getOriginalAmount()), money(item.getReversedAmount()),
                    item.getPeriod(), status(item.getStatus()));
        }).toList();
        ExcelExportUtil.write(response, "提成明细.xlsx",
                List.of("合同编号", "合同主题", "销售人员", "合同毛利", "提成比例", "净提成",
                        "原始提成", "退货冲回", "月份", "状态"), rows);
    }

    public void exportPayrolls(PayrollQuery query, HttpServletResponse response) throws IOException {
        String period = StringUtils.hasText(query.getPeriod()) ? query.getPeriod() : YearMonth.now().toString();
        var wrapper = Wrappers.<HrPayroll>lambdaQuery().eq(HrPayroll::getPeriod, period);
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(HrPayroll::getStatus, query.getStatus());
        }
        applyCompany(wrapper, HrPayroll::getCompanyId);
        applyScope(wrapper, HrPayroll::getEmployeeDeptId, HrPayroll::getUserId);
        wrapper.orderByAsc(HrPayroll::getUserId);
        List<HrPayroll> payrolls = payrollMapper.selectList(wrapper);
        Map<Long, SysUser> users = users(payrolls.stream().map(HrPayroll::getUserId).toList());
        List<List<Object>> rows = payrolls.stream().map(item -> {
            SysUser user = users.get(item.getUserId());
            return row(item.getPeriod(),
                    user == null ? null : (user.getRealName() == null ? user.getUsername() : user.getRealName()),
                    money(item.getBaseSalary()), money(item.getAttendanceDeduction()),
                    money(item.getCommissionAmount()), money(item.getSocialInsurance()),
                    money(item.getHousingFund()), money(item.getIncomeTax()),
                    money(item.getGrossAmount()), money(item.getBonusAmount()),
                    money(item.getDeductionAmount()), money(item.getNetAmount()),
                    "DRAFT".equals(item.getStatus()) ? "待发放" : "已发放");
        }).toList();
        ExcelExportUtil.write(response, "工资单-" + period + ".xlsx",
                List.of("月份", "员工", "基本工资", "考勤扣款", "提成", "社保", "公积金", "个税",
                        "应发合计", "奖金", "其他扣款", "实发工资", "状态"), rows);
    }

    private <T> void applyStockQuery(LambdaQueryWrapper<T> wrapper, StockQuery query,
                                     com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, String> codeColumn,
                                     com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, Long> warehouseColumn,
                                     com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, String> statusColumn) {
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(codeColumn, keyword));
        }
        if (query.getWarehouseId() != null) {
            wrapper.eq(warehouseColumn, query.getWarehouseId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(statusColumn, query.getStatus());
        }
    }

    private Map<Long, PurSupplier> suppliers(List<Long> ids) {
        Set<Long> set = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        return set.isEmpty() ? Map.of() : supplierMapper.selectBatchIds(set).stream()
                .collect(Collectors.toMap(PurSupplier::getId, Function.identity()));
    }

    private Map<Long, InvWarehouse> warehouses(List<Long> ids) {
        Set<Long> set = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        return set.isEmpty() ? Map.of() : warehouseMapper.selectBatchIds(set).stream()
                .collect(Collectors.toMap(InvWarehouse::getId, Function.identity()));
    }

    private Map<Long, InvWarehouse> warehouses(Set<Long> ids) {
        return ids.isEmpty() ? Map.of() : warehouseMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(InvWarehouse::getId, Function.identity()));
    }

    private Map<Long, InvProduct> products(List<Long> ids) {
        Set<Long> set = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        return set.isEmpty() ? Map.of() : productMapper.selectBatchIds(set).stream()
                .collect(Collectors.toMap(InvProduct::getId, Function.identity()));
    }

    private Map<Long, SalContract> contracts(List<Long> ids) {
        Set<Long> set = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        return set.isEmpty() ? Map.of() : contractMapper.selectBatchIds(set).stream()
                .collect(Collectors.toMap(SalContract::getId, Function.identity()));
    }

    private Map<Long, CrmCustomer> customers(List<Long> ids) {
        Set<Long> set = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        return set.isEmpty() ? Map.of() : customerMapper.selectBatchIds(set).stream()
                .collect(Collectors.toMap(CrmCustomer::getId, Function.identity()));
    }

    private Map<Long, SysUser> users(List<Long> ids) {
        Set<Long> set = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        return set.isEmpty() ? Map.of() : userMapper.selectBatchIds(set).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity()));
    }

    private String receivableStatus(SalPaymentPlan plan, BigDecimal amount, BigDecimal received, LocalDate today) {
        if ("PAID".equals(plan.getStatus())) return "PAID";
        if (plan.getPlanDate() != null && plan.getPlanDate().isBefore(today)) return "OVERDUE";
        if (received.signum() > 0) return "PARTIAL";
        return "PENDING";
    }

    private String receivableStatusLabel(String status) {
        return switch (status) {
            case "PAID" -> "已收款";
            case "OVERDUE" -> "已逾期";
            case "PARTIAL" -> "部分收款";
            default -> "待收款";
        };
    }

    private String payableStatus(FinPayable payable, LocalDate today) {
        if ("PAID".equals(payable.getStatus())) return "PAID";
        if (payable.getDueDate() != null && payable.getDueDate().isBefore(today)) return "OVERDUE";
        return payable.getStatus();
    }

    private String payableStatusLabel(String status) {
        return switch (status) {
            case "PAID" -> "已付清";
            case "OVERDUE" -> "已逾期";
            case "PARTIAL" -> "部分付款";
            default -> "未付款";
        };
    }

    private String status(String value) {
        if (value == null) return "";
        return switch (value) {
            case "DRAFT" -> "草稿";
            case "CONFIRMED" -> "已确认";
            case "RECEIVED" -> "已入库";
            case "CANCELLED" -> "已取消";
            case "PENDING" -> "待发放";
            case "PAID" -> "已发放";
            case "ACTIVE" -> "生效执行";
            case "COMPLETED" -> "已完成";
            case "CLOSED" -> "已关闭";
            default -> value;
        };
    }

    private String date(LocalDate value) {
        return value == null ? "" : value.toString();
    }

    private String money(BigDecimal value) {
        return (value == null ? ZERO : value).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private String num(BigDecimal value) {
        return (value == null ? ZERO : value).stripTrailingZeros().toPlainString();
    }

    private String percent(BigDecimal value) {
        return value == null ? "0%" : value.multiply(new BigDecimal("100")).stripTrailingZeros().toPlainString() + "%";
    }

    private List<Object> row(Object... values) {
        List<Object> row = new ArrayList<>(values.length);
        for (Object value : values) {
            row.add(value == null ? "" : value);
        }
        return row;
    }
}
