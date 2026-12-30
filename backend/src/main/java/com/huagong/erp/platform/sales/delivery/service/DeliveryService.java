package com.huagong.erp.platform.sales.delivery.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.finance.ledger.service.LedgerPostingService;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.DataScopeService;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import com.huagong.erp.platform.finance.period.service.PeriodService;
import com.huagong.erp.platform.inventory.stock.service.StockLedgerService;
import com.huagong.erp.platform.inventory.warehouse.entity.InvWarehouse;
import com.huagong.erp.platform.inventory.warehouse.mapper.InvWarehouseMapper;
import com.huagong.erp.platform.number.service.NumberRuleService;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.entity.SalContractItem;
import com.huagong.erp.platform.sales.contract.mapper.SalContractItemMapper;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.delivery.dto.DeliveryItemRequest;
import com.huagong.erp.platform.sales.delivery.dto.DeliveryItemView;
import com.huagong.erp.platform.sales.delivery.dto.DeliveryQuery;
import com.huagong.erp.platform.sales.delivery.dto.DeliveryRequest;
import com.huagong.erp.platform.sales.delivery.dto.DeliveryView;
import com.huagong.erp.platform.sales.delivery.entity.SalDelivery;
import com.huagong.erp.platform.sales.delivery.entity.SalDeliveryItem;
import com.huagong.erp.platform.sales.delivery.mapper.SalDeliveryItemMapper;
import com.huagong.erp.platform.sales.delivery.mapper.SalDeliveryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DeliveryService {

    public static final String DRAFT = "DRAFT";
    public static final String CONFIRMED = "CONFIRMED";
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final SalDeliveryMapper deliveryMapper;
    private final EmployeeDirectory employeeDirectory;
    private final SalDeliveryItemMapper itemMapper;
    private final SalContractMapper contractMapper;
    private final SalContractItemMapper contractItemMapper;
    private final InvWarehouseMapper warehouseMapper;
    private final NumberRuleService numberRuleService;
    private final StockLedgerService ledgerService;
    private final com.huagong.erp.platform.inventory.batch.service.StockBatchService batchService;
    private final com.huagong.erp.platform.inventory.serial.service.SerialNumberService serialNumberService;
    private final com.huagong.erp.platform.inventory.location.service.LocationStockService locationStockService;
    private final LedgerPostingService ledgerPostingService;
    private final PeriodService periodService;
    private final DataScopeService dataScopeService;

    public PageResult<DeliveryView> page(DeliveryQuery query) {
        var wrapper = Wrappers.<SalDelivery>lambdaQuery();
        dataScopeService.apply(wrapper, SalDelivery::getEmployeeDeptId, SalDelivery::getCreatedBy);
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.like(SalDelivery::getCode, query.getKeyword().trim());
        }
        if (query.getContractId() != null) {
            wrapper.eq(SalDelivery::getContractId, query.getContractId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(SalDelivery::getStatus, query.getStatus());
        }
        if (StringUtils.hasText(query.getLogisticsStatus())) {
            wrapper.eq(SalDelivery::getLogisticsStatus, query.getLogisticsStatus().trim());
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(SalDelivery::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(SalDelivery::getEmployeeDeptId, query.getDeptId());
        }
        wrapper.orderByDesc(SalDelivery::getCreatedAt).orderByDesc(SalDelivery::getId);
        Page<SalDelivery> page = deliveryMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords(), false), page.getTotal(),
                page.getCurrent(), page.getSize());
    }

    public DeliveryView view(Long id) {
        return toViews(List.of(requireAccessible(id)), true).get(0);
    }

    @Transactional
    public Long create(DeliveryRequest request) {
        Built built = buildItems(request);
        SalDelivery delivery = new SalDelivery();
        delivery.setCode(numberRuleService.next("DELIVERY"));
        delivery.setContractId(request.contractId());
        delivery.setWarehouseId(request.warehouseId());
        Long creatorId = CurrentUser.require().id();
        delivery.setCreatedBy(creatorId);
        employeeDirectory.fill(delivery, creatorId);
        delivery.setDeliveryDate(request.deliveryDate() == null ? LocalDate.now() : request.deliveryDate());
        delivery.setLogisticsCompany(request.logisticsCompany());
        delivery.setTrackingNo(request.trackingNo());
        delivery.setLogisticsStatus("PENDING");
        delivery.setStatus(DRAFT);
        delivery.setTotalQuantity(built.totalQuantity());
        delivery.setTotalAmount(built.totalAmount());
        delivery.setTotalCost(ZERO);
        delivery.setRemark(request.remark());
        deliveryMapper.insert(delivery);
        saveItems(delivery.getId(), built.items());
        return delivery.getId();
    }

    @Transactional
    public void update(Long id, DeliveryRequest request) {
        SalDelivery delivery = requireAccessible(id);
        if (!DRAFT.equals(delivery.getStatus())) {
            throw BizException.conflict("只有草稿出库单可以修改");
        }
        Built built = buildItems(request);
        delivery.setContractId(request.contractId());
        delivery.setWarehouseId(request.warehouseId());
        delivery.setDeliveryDate(request.deliveryDate() == null ? LocalDate.now() : request.deliveryDate());
        delivery.setLogisticsCompany(request.logisticsCompany());
        delivery.setTrackingNo(request.trackingNo());
        delivery.setTotalQuantity(built.totalQuantity());
        delivery.setTotalAmount(built.totalAmount());
        delivery.setRemark(request.remark());
        deliveryMapper.updateById(delivery);
        itemMapper.delete(Wrappers.<SalDeliveryItem>lambdaQuery().eq(SalDeliveryItem::getDeliveryId, id));
        saveItems(id, built.items());
    }

    @Transactional
    public void delete(Long id) {
        SalDelivery delivery = requireAccessible(id);
        if (!DRAFT.equals(delivery.getStatus())) {
            throw BizException.conflict("只有草稿出库单可以删除");
        }
        deliveryMapper.deleteById(id);
        itemMapper.delete(Wrappers.<SalDeliveryItem>lambdaQuery().eq(SalDeliveryItem::getDeliveryId, id));
    }

    @Transactional
    public void ship(Long id, String logisticsCompany, String trackingNo) {
        SalDelivery delivery = requireForUpdate(id);
        dataScopeService.assertCanAccess(delivery.getEmployeeDeptId(), delivery.getCreatedBy());
        if (!CONFIRMED.equals(delivery.getStatus())) {
            throw BizException.conflict("出库单确认出库后才能发货");
        }
        if (!"PENDING".equals(delivery.getLogisticsStatus())) {
            throw BizException.conflict("当前物流状态不允许重复发货");
        }
        delivery.setLogisticsCompany(logisticsCompany);
        delivery.setTrackingNo(trackingNo);
        delivery.setShippedAt(java.time.LocalDateTime.now());
        delivery.setLogisticsStatus("SHIPPED");
        if (deliveryMapper.updateById(delivery) != 1) {
            throw BizException.conflict("出库单已被其他操作修改，请刷新后重试");
        }
    }

    @Transactional
    public void receive(Long id, String receiver) {
        SalDelivery delivery = requireForUpdate(id);
        dataScopeService.assertCanAccess(delivery.getEmployeeDeptId(), delivery.getCreatedBy());
        if (!"SHIPPED".equals(delivery.getLogisticsStatus())) {
            throw BizException.conflict("只有已发货的单据可以签收");
        }
        delivery.setReceiver(receiver);
        delivery.setReceivedAt(java.time.LocalDateTime.now());
        delivery.setLogisticsStatus("RECEIVED");
        if (deliveryMapper.updateById(delivery) != 1) {
            throw BizException.conflict("出库单已被其他操作修改，请刷新后重试");
        }
    }

    @Transactional
    public void confirm(Long id) {
        SalDelivery delivery = requireForUpdate(id);
        dataScopeService.assertCanAccess(delivery.getEmployeeDeptId(), delivery.getCreatedBy());
        if (!DRAFT.equals(delivery.getStatus())) {
            throw BizException.conflict("出库单已确认");
        }
        periodService.assertOpen(delivery.getDeliveryDate());
        SalContract contract = requireContract(delivery.getContractId());
        if (!"ACTIVE".equals(contract.getStatus())) {
            throw BizException.conflict("只有生效执行中的合同可以出库");
        }
        List<SalDeliveryItem> items = loadItems(id);
        if (items.isEmpty()) {
            throw BizException.conflict("出库单没有明细");
        }
        // Aggregate by contract item and lock rows in a stable order to prevent overshipment (same-doc duplicates or concurrent confirms).
        Map<Long, BigDecimal> requestedByContractItem = new java.util.TreeMap<>();
        for (SalDeliveryItem item : items) {
            requestedByContractItem.merge(item.getContractItemId(), item.getQuantity(), BigDecimal::add);
        }
        Map<Long, SalContractItem> lockedContractItems = new java.util.HashMap<>();
        for (Map.Entry<Long, BigDecimal> entry : requestedByContractItem.entrySet()) {
            SalContractItem contractItem = contractItemMapper.selectOne(Wrappers.<SalContractItem>lambdaQuery()
                    .eq(SalContractItem::getId, entry.getKey()).last("FOR UPDATE"));
            if (contractItem == null) {
                throw BizException.conflict("合同明细不存在");
            }
            BigDecimal delivered = nz(contractItem.getDeliveredQuantity());
            BigDecimal remaining = nz(contractItem.getQuantity()).subtract(delivered);
            if (entry.getValue().compareTo(remaining) > 0) {
                throw BizException.conflict("产品【" + contractItem.getProductName() + "】出库数量超过未出库数量");
            }
            lockedContractItems.put(contractItem.getId(), contractItem);
        }
        BigDecimal totalCost = ZERO;
        for (SalDeliveryItem item : items) {
            // Keep batch and serial sub-ledgers aligned with total inventory and exclude QC-frozen batches.
            batchService.assertOutboundAllowed(item.getProductId(), delivery.getWarehouseId(), item.getQuantity());
            batchService.consumeFefo(item.getProductId(), delivery.getWarehouseId(), item.getQuantity());
            serialNumberService.outboundAuto(item.getProductId(), delivery.getWarehouseId(),
                    delivery.getId(), contract.getCustomerId(), item.getQuantity());
            locationStockService.decreaseAcrossLocations(item.getProductId(),
                    delivery.getWarehouseId(), item.getQuantity());
            BigDecimal unitCost = ledgerService.decrease(item.getProductId(), delivery.getWarehouseId(),
                    item.getQuantity(), item.getUnitPrice(), "SALES_DELIVERY", delivery.getId(), delivery.getCode());
            BigDecimal costAmount = unitCost.multiply(item.getQuantity()).setScale(4, RoundingMode.HALF_UP);
            item.setUnitCost(unitCost);
            item.setCostAmount(costAmount);
            itemMapper.updateById(item);
            totalCost = totalCost.add(costAmount);

            SalContractItem contractItem = lockedContractItems.get(item.getContractItemId());
            contractItem.setDeliveredQuantity(nz(contractItem.getDeliveredQuantity()).add(item.getQuantity()));
            contractItemMapper.updateById(contractItem);
        }
        contract.setDeliveredCostAmount(nz(contract.getDeliveredCostAmount()).add(totalCost));
        contractMapper.updateById(contract);
        delivery.setTotalCost(totalCost);
        delivery.setStatus(CONFIRMED);
        if (deliveryMapper.updateById(delivery) == 0) {
            throw BizException.conflict("出库单已被其他操作修改，请刷新后重试");
        }
        ledgerPostingService.postSalesDelivery(delivery, contract.getCompanyId());
        ledgerPostingService.postSalesDeliveryRevenue(delivery, contract);
    }

    private SalDelivery requireAccessible(Long id) {
        SalDelivery delivery = require(id);
        dataScopeService.assertCanAccess(delivery.getEmployeeDeptId(), delivery.getCreatedBy());
        return delivery;
    }

    private Built buildItems(DeliveryRequest request) {
        SalContract contract = requireContract(request.contractId());
        dataScopeService.assertCanAccess(contract.getDeptId(), contract.getOwnerId());
        if (warehouseMapper.selectById(request.warehouseId()) == null) {
            throw BizException.badRequest("仓库不存在");
        }
        Map<Long, SalContractItem> contractItems = contractItemMapper.selectList(
                        Wrappers.<SalContractItem>lambdaQuery()
                                .eq(SalContractItem::getContractId, request.contractId()))
                .stream().collect(Collectors.toMap(SalContractItem::getId, item -> item));
        // Merge duplicate contractItemId lines so validation and item rows are one-per-contract-item.
        Map<Long, BigDecimal> mergedQty = new java.util.LinkedHashMap<>();
        for (DeliveryItemRequest itemRequest : request.items()) {
            mergedQty.merge(itemRequest.contractItemId(), itemRequest.quantity(), BigDecimal::add);
        }
        List<SalDeliveryItem> items = new ArrayList<>();
        BigDecimal totalQuantity = ZERO;
        BigDecimal totalAmount = ZERO;
        for (Map.Entry<Long, BigDecimal> merged : mergedQty.entrySet()) {
            BigDecimal mergedQuantity = merged.getValue();
            SalContractItem contractItem = contractItems.get(merged.getKey());
            if (contractItem == null) {
                throw BizException.badRequest("合同明细不存在");
            }
            if (contractItem.getProductId() == null) {
                throw BizException.conflict("合同明细缺少产品，无法出库");
            }
            BigDecimal remaining = nz(contractItem.getQuantity()).subtract(nz(contractItem.getDeliveredQuantity()));
            if (mergedQuantity.compareTo(remaining) > 0) {
                throw BizException.conflict("产品【" + contractItem.getProductName() + "】出库数量超过未出库数量");
            }
            BigDecimal price = nz(contractItem.getUnitPrice())
                    .multiply(BigDecimal.ONE.subtract(nz(contractItem.getDiscountRate())))
                    .setScale(4, RoundingMode.HALF_UP);
            BigDecimal amount = mergedQuantity.multiply(price).setScale(4, RoundingMode.HALF_UP);
            SalDeliveryItem item = new SalDeliveryItem();
            item.setContractItemId(contractItem.getId());
            item.setProductId(contractItem.getProductId());
            item.setProductName(contractItem.getProductName());
            item.setUnit(contractItem.getUnit());
            item.setQuantity(mergedQuantity);
            item.setUnitPrice(price);
            item.setAmount(amount);
            item.setUnitCost(ZERO);
            item.setCostAmount(ZERO);
            item.setRemark(null);
            items.add(item);
            totalQuantity = totalQuantity.add(mergedQuantity);
            totalAmount = totalAmount.add(amount);
        }
        return new Built(items, totalQuantity, totalAmount);
    }

    private SalContract requireContract(Long id) {
        SalContract contract = contractMapper.selectById(id);
        if (contract == null) {
            throw BizException.notFound("合同不存在");
        }
        return contract;
    }

    private void saveItems(Long deliveryId, List<SalDeliveryItem> items) {
        for (SalDeliveryItem item : items) {
            item.setDeliveryId(deliveryId);
            itemMapper.insert(item);
        }
    }

    private List<SalDeliveryItem> loadItems(Long deliveryId) {
        return itemMapper.selectList(Wrappers.<SalDeliveryItem>lambdaQuery()
                .eq(SalDeliveryItem::getDeliveryId, deliveryId)
                .orderByAsc(SalDeliveryItem::getId));
    }

    private SalDelivery requireForUpdate(Long id) {
        SalDelivery delivery = deliveryMapper.selectOne(Wrappers.<SalDelivery>lambdaQuery()
                .eq(SalDelivery::getId, id).last("FOR UPDATE"));
        if (delivery == null) {
            throw BizException.notFound("销售出库单不存在");
        }
        return delivery;
    }

    private SalDelivery require(Long id) {
        SalDelivery delivery = deliveryMapper.selectById(id);
        if (delivery == null) {
            throw BizException.notFound("销售出库单不存在");
        }
        return delivery;
    }

    private List<DeliveryView> toViews(List<SalDelivery> deliveries, boolean includeItems) {
        if (deliveries.isEmpty()) {
            return List.of();
        }
        Set<Long> contractIds = deliveries.stream().map(SalDelivery::getContractId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> contractCodes = contractIds.isEmpty() ? Map.of()
                : contractMapper.selectBatchIds(contractIds).stream()
                        .collect(Collectors.toMap(SalContract::getId, SalContract::getCode));
        Set<Long> warehouseIds = deliveries.stream().map(SalDelivery::getWarehouseId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> warehouseNames = warehouseIds.isEmpty() ? Map.of()
                : warehouseMapper.selectBatchIds(warehouseIds).stream()
                        .collect(Collectors.toMap(InvWarehouse::getId, InvWarehouse::getName));
        return deliveries.stream().map(delivery -> new DeliveryView(delivery.getId(), delivery.getCode(),
                delivery.getContractId(), contractCodes.get(delivery.getContractId()), delivery.getWarehouseId(),
                warehouseNames.get(delivery.getWarehouseId()), delivery.getDeliveryDate(),
                delivery.getLogisticsCompany(), delivery.getTrackingNo(), delivery.getShippedAt(),
                delivery.getReceivedAt(), delivery.getReceiver(), delivery.getLogisticsStatus(),
                delivery.getStatus(),
                delivery.getTotalQuantity(), delivery.getTotalAmount(), delivery.getTotalCost(),
                delivery.getRemark(), delivery.getEmployeeName(), delivery.getEmployeeNo(), delivery.getCreatedAt(),
                includeItems ? loadItems(delivery.getId()).stream()
                        .map(item -> new DeliveryItemView(item.getId(), item.getContractItemId(),
                                item.getProductId(), item.getProductName(), item.getUnit(), item.getQuantity(),
                                item.getUnitPrice(), item.getAmount(), item.getUnitCost(), item.getCostAmount(),
                                item.getRemark())).toList() : List.of())).toList();
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }

    private record Built(List<SalDeliveryItem> items, BigDecimal totalQuantity, BigDecimal totalAmount) {
    }
}
