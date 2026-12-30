package com.huagong.erp.platform.dashboard.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.platform.auth.security.DataScopeService;
import com.huagong.erp.platform.auth.security.PermissionChecker;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.dto.CompanyView;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.dashboard.dto.AgingBucket;
import com.huagong.erp.platform.dashboard.dto.DashboardInsights;
import com.huagong.erp.platform.dashboard.dto.CompanySummary;
import com.huagong.erp.platform.dashboard.dto.DashboardSummary;
import com.huagong.erp.platform.dashboard.dto.LowStockItem;
import com.huagong.erp.platform.dashboard.dto.ShippedUnreceivedItem;
import com.huagong.erp.platform.dashboard.dto.TrendPoint;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.inventory.stock.entity.InvInventory;
import com.huagong.erp.platform.inventory.stock.mapper.InvInventoryMapper;
import com.huagong.erp.platform.performance.commission.entity.FinCommission;
import com.huagong.erp.platform.performance.commission.mapper.FinCommissionMapper;
import com.huagong.erp.platform.purchase.order.entity.PurOrder;
import com.huagong.erp.platform.purchase.order.mapper.PurOrderMapper;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.delivery.entity.SalDelivery;
import com.huagong.erp.platform.sales.delivery.mapper.SalDeliveryMapper;
import com.huagong.erp.platform.sales.payment.entity.SalPaymentPlan;
import com.huagong.erp.platform.sales.payment.mapper.SalPaymentPlanMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final CrmCustomerMapper customerMapper;
    private final SalContractMapper contractMapper;
    private final SalPaymentPlanMapper planMapper;
    private final SalDeliveryMapper deliveryMapper;
    private final PurOrderMapper purchaseOrderMapper;
    private final InvInventoryMapper inventoryMapper;
    private final InvProductMapper productMapper;
    private final FinCommissionMapper commissionMapper;
    private final DataScopeService dataScopeService;
    private final CompanyService companyService;

    /**
     * Shipped but still unpaid: delivered amount of each contract minus the
     * amount already received on its payment plans.
     */
    public List<ShippedUnreceivedItem> shippedUnreceived() {
        List<SalDelivery> deliveries = deliveryMapper.selectList(
                Wrappers.<SalDelivery>lambdaQuery().isNotNull(SalDelivery::getShippedAt));
        if (deliveries.isEmpty()) {
            return List.of();
        }
        Map<Long, List<SalDelivery>> byContract = deliveries.stream()
                .filter(delivery -> delivery.getContractId() != null)
                .collect(Collectors.groupingBy(SalDelivery::getContractId));
        var contractWrapper = Wrappers.<SalContract>lambdaQuery()
                .in(SalContract::getId, byContract.keySet());
        applyCompanyFilter(contractWrapper, SalContract::getCompanyId);
        dataScopeService.apply(contractWrapper, SalContract::getDeptId, SalContract::getOwnerId);
        Map<Long, SalContract> contracts = contractMapper.selectList(contractWrapper).stream()
                .collect(Collectors.toMap(SalContract::getId, contract -> contract));
        if (contracts.isEmpty()) {
            return List.of();
        }
        Map<Long, BigDecimal> received = planMapper.selectList(
                        Wrappers.<SalPaymentPlan>lambdaQuery()
                                .in(SalPaymentPlan::getContractId, contracts.keySet()))
                .stream()
                .collect(Collectors.groupingBy(SalPaymentPlan::getContractId,
                        Collectors.reducing(BigDecimal.ZERO,
                                plan -> plan.getReceivedAmount() == null ? BigDecimal.ZERO : plan.getReceivedAmount(),
                                BigDecimal::add)));
        Set<Long> customerIds = contracts.values().stream().map(SalContract::getCustomerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> customerNames = customerIds.isEmpty()
                ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream()
                        .collect(Collectors.toMap(CrmCustomer::getId, CrmCustomer::getName));

        List<ShippedUnreceivedItem> result = new ArrayList<>();
        for (SalContract contract : contracts.values()) {
            List<SalDelivery> rows = byContract.get(contract.getId());
            BigDecimal delivered = rows.stream().map(SalDelivery::getTotalAmount)
                    .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (delivered.signum() <= 0) {
                continue;
            }
            BigDecimal paid = received.getOrDefault(contract.getId(), BigDecimal.ZERO);
            BigDecimal unpaid = delivered.subtract(paid);
            if (unpaid.signum() <= 0) {
                continue;
            }
            LocalDate lastDate = rows.stream().map(SalDelivery::getDeliveryDate)
                    .filter(Objects::nonNull).max(LocalDate::compareTo).orElse(null);
            result.add(new ShippedUnreceivedItem(contract.getId(), contract.getCode(),
                    contract.getTitle(),
                    contract.getCustomerId() == null ? null : customerNames.get(contract.getCustomerId()),
                    delivered, paid, unpaid, lastDate));
        }
        result.sort(Comparator.comparing(ShippedUnreceivedItem::unpaidAmount).reversed());
        return result.size() > 50 ? result.subList(0, 50) : result;
    }

    /** Per-company totals for the "all companies" overview. */
    public List<CompanySummary> companySummary() {
        List<CompanyView> companies = companyService.mine();
        List<CompanySummary> result = new ArrayList<>();
        for (CompanyView company : companies) {
            var customerWrapper = Wrappers.<CrmCustomer>lambdaQuery()
                    .eq(CrmCustomer::getCompanyId, company.id());
            dataScopeService.apply(customerWrapper, CrmCustomer::getDeptId, CrmCustomer::getOwnerId);
            long customers = customerMapper.selectCount(customerWrapper);

            var contractWrapper = Wrappers.<SalContract>lambdaQuery()
                    .eq(SalContract::getCompanyId, company.id());
            contractWrapper.in(SalContract::getStatus, List.of("ACTIVE", "COMPLETED"));
            dataScopeService.apply(contractWrapper, SalContract::getDeptId, SalContract::getOwnerId);
            List<SalContract> contracts = contractMapper.selectList(contractWrapper);
            BigDecimal contractAmount = contracts.stream().map(SalContract::getTotalAmount)
                    .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
            Set<Long> contractIds = contracts.stream().map(SalContract::getId)
                    .collect(Collectors.toSet());
            BigDecimal receivable = BigDecimal.ZERO;
            if (!contractIds.isEmpty()) {
                for (SalPaymentPlan plan : planMapper.selectList(
                        Wrappers.<SalPaymentPlan>lambdaQuery()
                                .in(SalPaymentPlan::getContractId, contractIds)
                                .ne(SalPaymentPlan::getStatus, "PAID"))) {
                    BigDecimal amount = plan.getAmount() == null ? BigDecimal.ZERO : plan.getAmount();
                    BigDecimal paid = plan.getReceivedAmount() == null
                            ? BigDecimal.ZERO : plan.getReceivedAmount();
                    BigDecimal remaining = amount.subtract(paid);
                    if (remaining.signum() > 0) {
                        receivable = receivable.add(remaining);
                    }
                }
            }
            result.add(new CompanySummary(company.id(), company.code(), company.name(),
                    customers, contractAmount, receivable));
        }
        return result;
    }

    public DashboardSummary summary() {
        var customerWrapper = Wrappers.<CrmCustomer>lambdaQuery();
        applyCompanyFilter(customerWrapper, CrmCustomer::getCompanyId);
        dataScopeService.apply(customerWrapper, CrmCustomer::getDeptId, CrmCustomer::getOwnerId);
        List<CrmCustomer> visibleCustomers = customerMapper.selectList(customerWrapper);
        long customerCount = visibleCustomers.size();
        Set<Long> visibleCustomerIds = visibleCustomers.stream().map(CrmCustomer::getId)
                .collect(Collectors.toSet());

        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        var newCustomerWrapper = Wrappers.<CrmCustomer>lambdaQuery()
                .ge(CrmCustomer::getCreatedAt, monthStart);
        applyCompanyFilter(newCustomerWrapper, CrmCustomer::getCompanyId);
        dataScopeService.apply(newCustomerWrapper, CrmCustomer::getDeptId, CrmCustomer::getOwnerId);
        long newCustomerCount = customerMapper.selectCount(newCustomerWrapper);

        var contractWrapper = Wrappers.<SalContract>lambdaQuery()
                .select(SalContract::getId, SalContract::getBaseTotalAmount, SalContract::getTotalAmount);
        contractWrapper.in(SalContract::getStatus, List.of("ACTIVE", "COMPLETED"));
        applyCompanyFilter(contractWrapper, SalContract::getCompanyId);
        dataScopeService.apply(contractWrapper, SalContract::getDeptId, SalContract::getOwnerId);
        List<SalContract> contracts = contractMapper.selectList(contractWrapper);
        long contractCount = contracts.size();
        BigDecimal contractAmount = contracts.stream()
                .map(contract -> contract.getBaseTotalAmount() != null
                        && contract.getBaseTotalAmount().signum() > 0
                        ? contract.getBaseTotalAmount() : contract.getTotalAmount())
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Set<Long> contractIds = contracts.stream().map(SalContract::getId).collect(Collectors.toSet());
        BigDecimal receivable = BigDecimal.ZERO;
        BigDecimal overdue = BigDecimal.ZERO;
        if (!contractIds.isEmpty() || !visibleCustomerIds.isEmpty()) {
            List<SalPaymentPlan> plans = planMapper.selectList(Wrappers.<SalPaymentPlan>lambdaQuery()
                    .select(SalPaymentPlan::getContractId, SalPaymentPlan::getSourceType,
                            SalPaymentPlan::getCustomerId, SalPaymentPlan::getAmount,
                            SalPaymentPlan::getReceivedAmount, SalPaymentPlan::getPlanDate)
                    .and(w -> {
                        if (!contractIds.isEmpty()) {
                            w.in(SalPaymentPlan::getContractId, contractIds);
                            if (!visibleCustomerIds.isEmpty()) {
                                w.or(x -> x.eq(SalPaymentPlan::getSourceType, "OPENING")
                                        .in(SalPaymentPlan::getCustomerId, visibleCustomerIds));
                            }
                        } else if (!visibleCustomerIds.isEmpty()) {
                            w.eq(SalPaymentPlan::getSourceType, "OPENING")
                                    .in(SalPaymentPlan::getCustomerId, visibleCustomerIds);
                        }
                    }));
            LocalDate today = LocalDate.now();
            for (SalPaymentPlan plan : plans) {
                BigDecimal amount = plan.getAmount() == null ? BigDecimal.ZERO : plan.getAmount();
                BigDecimal received = plan.getReceivedAmount() == null ? BigDecimal.ZERO : plan.getReceivedAmount();
                BigDecimal remaining = amount.subtract(received);
                if (remaining.compareTo(BigDecimal.ZERO) > 0) {
                    receivable = receivable.add(remaining);
                    if (plan.getPlanDate() != null && plan.getPlanDate().isBefore(today)) {
                        overdue = overdue.add(remaining);
                    }
                }
            }
        }

        return new DashboardSummary(
                customerCount,
                newCustomerCount,
                contractCount,
                scale(contractAmount),
                scale(receivable),
                scale(overdue));
    }

    public DashboardInsights insights() {
        YearMonth current = YearMonth.now();
        List<String> months = IntStream.rangeClosed(0, 5)
                .mapToObj(i -> current.minusMonths(5 - i).toString())
                .toList();

        LocalDate windowStart = current.minusMonths(5).atDay(1);
        var contractWrapper = Wrappers.<SalContract>lambdaQuery()
                .select(SalContract::getId, SalContract::getSignDate, SalContract::getCreatedAt,
                        SalContract::getBaseTotalAmount, SalContract::getTotalAmount,
                        SalContract::getBaseGrossProfit, SalContract::getGrossProfit)
                .in(SalContract::getStatus, List.of("ACTIVE", "COMPLETED"))
                .and(w -> w.ge(SalContract::getSignDate, windowStart)
                        .or(x -> x.isNull(SalContract::getSignDate)
                                .ge(SalContract::getCreatedAt, windowStart.atStartOfDay())));
        applyCompanyFilter(contractWrapper, SalContract::getCompanyId);
        dataScopeService.apply(contractWrapper, SalContract::getDeptId, SalContract::getOwnerId);
        List<SalContract> contracts = contractMapper.selectList(contractWrapper);

        // 应收账龄覆盖全部历史合同，只取 id 降低查询负载。
        var agingContractWrapper = Wrappers.<SalContract>lambdaQuery().select(SalContract::getId);
        applyCompanyFilter(agingContractWrapper, SalContract::getCompanyId);
        dataScopeService.apply(agingContractWrapper, SalContract::getDeptId, SalContract::getOwnerId);
        Set<Long> contractIds = contractMapper.selectList(agingContractWrapper).stream()
                .map(SalContract::getId).collect(Collectors.toSet());

        Map<String, BigDecimal> salesByMonth = zeroMonths(months);
        Map<String, BigDecimal> grossByMonth = zeroMonths(months);
        BigDecimal monthSales = BigDecimal.ZERO;
        BigDecimal monthGross = BigDecimal.ZERO;
        for (SalContract contract : contracts) {
            LocalDate contractDate = contract.getSignDate() != null
                    ? contract.getSignDate()
                    : (contract.getCreatedAt() == null ? null : contract.getCreatedAt().toLocalDate());
            if (contractDate == null) {
                continue;
            }
            String month = YearMonth.from(contractDate).toString();
            BigDecimal amount = contract.getBaseTotalAmount() != null
                    && contract.getBaseTotalAmount().signum() > 0
                    ? contract.getBaseTotalAmount()
                    : (contract.getTotalAmount() == null ? BigDecimal.ZERO : contract.getTotalAmount());
            BigDecimal gross = contract.getBaseGrossProfit() != null
                    && contract.getBaseGrossProfit().signum() > 0
                    ? contract.getBaseGrossProfit()
                    : (contract.getGrossProfit() == null ? BigDecimal.ZERO : contract.getGrossProfit());
            if (salesByMonth.containsKey(month)) {
                salesByMonth.merge(month, amount, BigDecimal::add);
                grossByMonth.merge(month, gross, BigDecimal::add);
            }
            if (month.equals(current.toString())) {
                monthSales = monthSales.add(amount);
                monthGross = monthGross.add(gross);
            }
        }
        List<TrendPoint> salesTrend = months.stream()
                .map(month -> new TrendPoint(month, scale(salesByMonth.get(month)), scale(grossByMonth.get(month))))
                .toList();

        Map<String, BigDecimal> purchaseByMonth = zeroMonths(months);
        BigDecimal monthPurchase = BigDecimal.ZERO;
        // 采购数据仅对有采购权限的角色展示（老板/采购），避免销售看到全公司采购额。
        List<PurOrder> orders = List.of();
        if (PermissionChecker.has("pur:order:query")) {
            var purchaseWrapper = Wrappers.<PurOrder>lambdaQuery()
                    .select(PurOrder::getId, PurOrder::getOrderDate, PurOrder::getTotalAmount)
                    .ne(PurOrder::getStatus, "CANCELLED")
                    .isNotNull(PurOrder::getOrderDate)
                    .ge(PurOrder::getOrderDate, windowStart);
            applyCompanyFilter(purchaseWrapper, PurOrder::getCompanyId);
            orders = purchaseOrderMapper.selectList(purchaseWrapper);
        }
        for (PurOrder order : orders) {
            String month = YearMonth.from(order.getOrderDate()).toString();
            BigDecimal amount = order.getTotalAmount() == null ? BigDecimal.ZERO : order.getTotalAmount();
            if (purchaseByMonth.containsKey(month)) {
                purchaseByMonth.merge(month, amount, BigDecimal::add);
            }
            if (month.equals(current.toString())) {
                monthPurchase = monthPurchase.add(amount);
            }
        }
        List<TrendPoint> purchaseTrend = PermissionChecker.has("pur:order:query")
                ? months.stream()
                        .map(month -> new TrendPoint(month, scale(purchaseByMonth.get(month)), ZERO))
                        .toList()
                : List.of();

        BigDecimal notDue = BigDecimal.ZERO;
        BigDecimal overdue30 = BigDecimal.ZERO;
        BigDecimal overdue60 = BigDecimal.ZERO;
        BigDecimal overdue90 = BigDecimal.ZERO;
        var insightCustomerWrapper = Wrappers.<CrmCustomer>lambdaQuery();
        applyCompanyFilter(insightCustomerWrapper, CrmCustomer::getCompanyId);
        dataScopeService.apply(insightCustomerWrapper, CrmCustomer::getDeptId, CrmCustomer::getOwnerId);
        Set<Long> visibleCustomerIds = customerMapper.selectList(insightCustomerWrapper).stream()
                .map(CrmCustomer::getId).collect(Collectors.toSet());
        if (!contractIds.isEmpty() || !visibleCustomerIds.isEmpty()) {
            List<SalPaymentPlan> plans = planMapper.selectList(Wrappers.<SalPaymentPlan>lambdaQuery()
                    .select(SalPaymentPlan::getContractId, SalPaymentPlan::getSourceType,
                            SalPaymentPlan::getCustomerId, SalPaymentPlan::getAmount,
                            SalPaymentPlan::getReceivedAmount, SalPaymentPlan::getPlanDate)
                    .and(w -> {
                        if (!contractIds.isEmpty()) {
                            w.in(SalPaymentPlan::getContractId, contractIds);
                            if (!visibleCustomerIds.isEmpty()) {
                                w.or(x -> x.eq(SalPaymentPlan::getSourceType, "OPENING")
                                        .in(SalPaymentPlan::getCustomerId, visibleCustomerIds));
                            }
                        } else if (!visibleCustomerIds.isEmpty()) {
                            w.eq(SalPaymentPlan::getSourceType, "OPENING")
                                    .in(SalPaymentPlan::getCustomerId, visibleCustomerIds);
                        }
                    }));
            LocalDate today = LocalDate.now();
            for (SalPaymentPlan plan : plans) {
                BigDecimal amount = plan.getAmount() == null ? BigDecimal.ZERO : plan.getAmount();
                BigDecimal received = plan.getReceivedAmount() == null ? BigDecimal.ZERO : plan.getReceivedAmount();
                BigDecimal remaining = amount.subtract(received);
                if (remaining.signum() <= 0) {
                    continue;
                }
                if (plan.getPlanDate() == null || !plan.getPlanDate().isBefore(today)) {
                    notDue = notDue.add(remaining);
                } else {
                    long days = ChronoUnit.DAYS.between(plan.getPlanDate(), today);
                    if (days <= 30) {
                        overdue30 = overdue30.add(remaining);
                    } else if (days <= 60) {
                        overdue60 = overdue60.add(remaining);
                    } else {
                        overdue90 = overdue90.add(remaining);
                    }
                }
            }
        }
        List<AgingBucket> aging = List.of(
                new AgingBucket("未到期", scale(notDue)),
                new AgingBucket("逾期 1-30 天", scale(overdue30)),
                new AgingBucket("逾期 31-60 天", scale(overdue60)),
                new AgingBucket("逾期 60 天以上", scale(overdue90)));

        List<InvInventory> inventories = PermissionChecker.has("inv:stock:query")
                ? inventoryMapper.selectList(Wrappers.<InvInventory>lambdaQuery()
                        .select(InvInventory::getProductId, InvInventory::getQuantity, InvInventory::getAvgCost))
                : List.of();
        Set<Long> productIds = inventories.stream().map(InvInventory::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, InvProduct> products = productIds.isEmpty()
                ? Map.of()
                : productMapper.selectList(Wrappers.<InvProduct>lambdaQuery()
                                .in(InvProduct::getId, productIds)
                                .select(InvProduct::getId, InvProduct::getCode,
                                        InvProduct::getName, InvProduct::getSafetyStock))
                        .stream().collect(Collectors.toMap(InvProduct::getId, product -> product));
        Map<Long, BigDecimal> quantityByProduct = inventories.stream()
                .filter(inventory -> inventory.getProductId() != null)
                .collect(Collectors.toMap(InvInventory::getProductId,
                        inventory -> inventory.getQuantity() == null ? BigDecimal.ZERO : inventory.getQuantity(),
                        BigDecimal::add));
        BigDecimal inventoryValue = BigDecimal.ZERO;
        for (InvInventory inventory : inventories) {
            InvProduct product = products.get(inventory.getProductId());
            if (product == null) {
                continue;
            }
            BigDecimal cost = inventory.getAvgCost() == null ? BigDecimal.ZERO : inventory.getAvgCost();
            BigDecimal quantity = inventory.getQuantity() == null ? BigDecimal.ZERO : inventory.getQuantity();
            inventoryValue = inventoryValue.add(quantity.multiply(cost));
        }
        List<LowStockItem> lowStock = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> entry : quantityByProduct.entrySet()) {
            InvProduct product = products.get(entry.getKey());
            if (product == null || product.getSafetyStock() == null
                    || product.getSafetyStock().signum() <= 0
                    || entry.getValue().compareTo(product.getSafetyStock()) >= 0) {
                continue;
            }
            lowStock.add(new LowStockItem(product.getId(), product.getCode(), product.getName(),
                    entry.getValue(), product.getSafetyStock()));
        }
        lowStock.sort(Comparator.comparing(item -> item.quantity().subtract(item.safetyStock())));
        if (lowStock.size() > 10) {
            lowStock = lowStock.subList(0, 10);
        }

        BigDecimal monthCommission = PermissionChecker.has("fin:commission:query")
                ? commissionMapper.selectList(Wrappers.<FinCommission>lambdaQuery()
                                .eq(FinCommission::getPeriod, current.toString()))
                        .stream()
                        .map(FinCommission::getAmount)
                        .filter(Objects::nonNull)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                : BigDecimal.ZERO;

        return new DashboardInsights(
                salesTrend,
                purchaseTrend,
                aging,
                lowStock,
                scale(inventoryValue),
                scale(monthSales),
                scale(monthPurchase),
                scale(monthGross),
                scale(monthCommission));
    }

    private Map<String, BigDecimal> zeroMonths(List<String> months) {
        Map<String, BigDecimal> values = new LinkedHashMap<>();
        months.forEach(month -> values.put(month, BigDecimal.ZERO));
        return values;
    }

    private <T> void applyCompanyFilter(
            com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<T> wrapper,
            com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, ?> companyColumn) {
        Long selected = CompanyContext.get();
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

    private static BigDecimal scale(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }
}
