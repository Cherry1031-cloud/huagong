package com.huagong.erp.platform.sales.channel.service;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.dataimport.dto.ImportError;
import com.huagong.erp.platform.dataimport.dto.ImportResult;
import com.huagong.erp.platform.sales.channel.dto.ChannelOrderImportRow;
import com.huagong.erp.platform.sales.channel.dto.ChannelOrderItemView;
import com.huagong.erp.platform.sales.channel.dto.ChannelOrderQuery;
import com.huagong.erp.platform.sales.channel.dto.ChannelOrderView;
import com.huagong.erp.platform.sales.channel.entity.SalChannelOrder;
import com.huagong.erp.platform.sales.channel.entity.SalChannelOrderItem;
import com.huagong.erp.platform.sales.channel.mapper.SalChannelOrderItemMapper;
import com.huagong.erp.platform.sales.channel.mapper.SalChannelOrderMapper;
import com.huagong.erp.platform.sales.contract.dto.ContractItemRequest;
import com.huagong.erp.platform.sales.contract.dto.ContractRequest;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.contract.service.ContractService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ChannelOrderService {

    public static final String IMPORTED = "IMPORTED";
    public static final String CONVERTED = "CONVERTED";
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final SalChannelOrderMapper orderMapper;
    private final SalChannelOrderItemMapper itemMapper;
    private final CrmCustomerMapper customerMapper;
    private final SalContractMapper contractMapper;
    private final ContractService contractService;
    private final com.huagong.erp.platform.inventory.product.mapper.InvProductMapper productMapper;

    public PageResult<ChannelOrderView> page(ChannelOrderQuery query) {
        var wrapper = Wrappers.<SalChannelOrder>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(SalChannelOrder::getExternalNo, keyword)
                    .or().like(SalChannelOrder::getCustomerName, keyword));
        }
        if (StringUtils.hasText(query.getChannel())) {
            wrapper.eq(SalChannelOrder::getChannel, query.getChannel());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(SalChannelOrder::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(SalChannelOrder::getCreatedAt).orderByDesc(SalChannelOrder::getId);
        Page<SalChannelOrder> page = orderMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords(), false), page.getTotal(),
                page.getCurrent(), page.getSize());
    }

    public ChannelOrderView view(Long id) {
        return toViews(List.of(require(id)), true).get(0);
    }

    @Transactional
    public ImportResult importOrders(MultipartFile file) {
        List<ChannelOrderImportRow> rows;
        try (InputStream input = file.getInputStream()) {
            rows = EasyExcel.read(input).head(ChannelOrderImportRow.class).sheet().doReadSync();
        } catch (IOException e) {
            throw BizException.badRequest("读取渠道订单文件失败");
        }
        List<ImportError> errors = new ArrayList<>();
        Map<String, Group> groups = new LinkedHashMap<>();
        int total = 0;
        int rowNo = 1;
        for (ChannelOrderImportRow row : rows) {
            rowNo++;
            if (!StringUtils.hasText(row.getExternalNo())
                    && !StringUtils.hasText(row.getCustomerName())
                    && !StringUtils.hasText(row.getProductName())) {
                continue;
            }
            total++;
            String externalNo = trim(row.getExternalNo());
            if (externalNo == null) {
                errors.add(new ImportError(rowNo, "渠道订单号不能为空"));
                continue;
            }
            String customerName = trim(row.getCustomerName());
            if (customerName == null) {
                errors.add(new ImportError(rowNo, "客户名称不能为空"));
                continue;
            }
            String productName = trim(row.getProductName());
            if (productName == null) {
                errors.add(new ImportError(rowNo, "商品名称不能为空"));
                continue;
            }
            BigDecimal quantity = row.getQuantity();
            if (quantity == null || quantity.signum() <= 0) {
                errors.add(new ImportError(rowNo, "数量必须大于 0"));
                continue;
            }
            BigDecimal unitPrice = row.getUnitPrice() == null ? ZERO : row.getUnitPrice();
            if (unitPrice.signum() < 0) {
                errors.add(new ImportError(rowNo, "单价不能为负"));
                continue;
            }
            LocalDate date = parseDate(row.getOrderDate());
            if (date == null) {
                errors.add(new ImportError(rowNo, "下单日期格式应为 yyyy-MM-dd"));
                continue;
            }
            Group group = groups.get(externalNo);
            if (group == null) {
                group = new Group(externalNo, channel(row.getChannel()), customerName, date, rowNo);
                groups.put(externalNo, group);
            }
            if (!group.customerName.equals(customerName)) {
                errors.add(new ImportError(rowNo, "同一渠道订单号的客户名称不一致"));
                continue;
            }
            BigDecimal amount = quantity.multiply(unitPrice).setScale(4, RoundingMode.HALF_UP);
            SalChannelOrderItem item = new SalChannelOrderItem();
            item.setProductName(productName);
            item.setQuantity(quantity);
            item.setUnitPrice(unitPrice);
            item.setAmount(amount);
            group.items.add(item);
            group.total = group.total.add(amount);
        }
        for (Group group : groups.values()) {
            CrmCustomer customer = customerMapper.selectOne(Wrappers.<CrmCustomer>lambdaQuery()
                    .eq(CrmCustomer::getName, group.customerName)
                    .last("limit 1"));
            if (customer == null) {
                errors.add(new ImportError(group.firstRow, "客户不存在：" + group.customerName));
                continue;
            }
            Long duplicate = orderMapper.selectCount(Wrappers.<SalChannelOrder>lambdaQuery()
                    .eq(SalChannelOrder::getExternalNo, group.externalNo));
            if (duplicate != null && duplicate > 0) {
                errors.add(new ImportError(group.firstRow, "渠道订单号已存在：" + group.externalNo));
            }
        }
        if (!errors.isEmpty()) {
            return new ImportResult(total, 0, errors);
        }
        for (Group group : groups.values()) {
            CrmCustomer customer = customerMapper.selectOne(Wrappers.<CrmCustomer>lambdaQuery()
                    .eq(CrmCustomer::getName, group.customerName)
                    .last("limit 1"));
            SalChannelOrder order = new SalChannelOrder();
            order.setChannel(group.channel);
            order.setExternalNo(group.externalNo);
            order.setCustomerId(customer.getId());
            order.setCustomerName(customer.getName());
            order.setOrderDate(group.date);
            order.setTotalAmount(group.total);
            order.setStatus(IMPORTED);
            orderMapper.insert(order);
            for (SalChannelOrderItem item : group.items) {
                item.setChannelOrderId(order.getId());
                itemMapper.insert(item);
            }
        }
        return new ImportResult(total, groups.size(), List.of());
    }

    @Transactional
    public Long convert(Long id) {
        SalChannelOrder order = require(id);
        if (!IMPORTED.equals(order.getStatus())) {
            throw BizException.conflict("渠道订单已转合同");
        }
        List<SalChannelOrderItem> items = loadItems(id);
        if (items.isEmpty()) {
            throw BizException.conflict("渠道订单没有明细");
        }
        List<ContractItemRequest> itemRequests = items.stream()
                .map(item -> {
                    var product = productMapper.selectOne(Wrappers.<com.huagong.erp.platform.inventory.product.entity.InvProduct>lambdaQuery()
                            .eq(com.huagong.erp.platform.inventory.product.entity.InvProduct::getName,
                                    item.getProductName())
                            .last("limit 1"));
                    return new ContractItemRequest(product == null ? null : product.getId(),
                            item.getProductName(), null, null,
                            item.getQuantity(), item.getUnitPrice(), ZERO, ZERO, ZERO, null,
                            item.getRemark());
                })
                .toList();
        ContractRequest request = new ContractRequest(order.getCustomerId(),
                "渠道订单 " + order.getExternalNo(), "PRODUCT", order.getOrderDate(), null, null,
                "CNY", null, ZERO, ZERO, ZERO, null, null, null,
                "渠道订单导入：" + order.getChannel(), itemRequests, null);
        Long contractId = contractService.create(request);
        order.setStatus(CONVERTED);
        order.setContractId(contractId);
        orderMapper.updateById(order);
        return contractId;
    }

    @Transactional
    public void delete(Long id) {
        SalChannelOrder order = require(id);
        if (CONVERTED.equals(order.getStatus())) {
            throw BizException.conflict("已转合同的渠道订单不能删除");
        }
        orderMapper.deleteById(id);
        itemMapper.delete(Wrappers.<SalChannelOrderItem>lambdaQuery()
                .eq(SalChannelOrderItem::getChannelOrderId, id));
    }

    private List<SalChannelOrderItem> loadItems(Long orderId) {
        return itemMapper.selectList(Wrappers.<SalChannelOrderItem>lambdaQuery()
                .eq(SalChannelOrderItem::getChannelOrderId, orderId)
                .orderByAsc(SalChannelOrderItem::getId));
    }

    private SalChannelOrder require(Long id) {
        SalChannelOrder order = orderMapper.selectById(id);
        if (order == null) {
            throw BizException.notFound("渠道订单不存在");
        }
        return order;
    }

    private List<ChannelOrderView> toViews(List<SalChannelOrder> orders, boolean includeItems) {
        if (orders.isEmpty()) {
            return List.of();
        }
        Set<Long> contractIds = orders.stream().map(SalChannelOrder::getContractId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> contractCodes = contractIds.isEmpty() ? Map.of()
                : contractMapper.selectBatchIds(contractIds).stream()
                        .collect(Collectors.toMap(SalContract::getId, SalContract::getCode));
        return orders.stream().map(order -> new ChannelOrderView(order.getId(), order.getChannel(),
                order.getExternalNo(), order.getCustomerId(), order.getCustomerName(), order.getOrderDate(),
                order.getTotalAmount(), order.getStatus(), order.getContractId(),
                order.getContractId() == null ? null : contractCodes.get(order.getContractId()),
                order.getRemark(), order.getCreatedAt(),
                includeItems ? loadItems(order.getId()).stream()
                        .map(item -> new ChannelOrderItemView(item.getId(), item.getProductName(),
                                item.getQuantity(), item.getUnitPrice(), item.getAmount(), item.getRemark()))
                        .toList() : List.of())).toList();
    }

    private String channel(String value) {
        return StringUtils.hasText(value) ? value.trim().toUpperCase(Locale.ROOT) : "OTHER";
    }

    private String trim(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private LocalDate parseDate(String value) {
        if (!StringUtils.hasText(value)) {
            return LocalDate.now();
        }
        String text = value.trim();
        if (text.length() > 10) {
            text = text.substring(0, 10);
        }
        try {
            return LocalDate.parse(text.replace('/', '-'));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static class Group {
        private final String externalNo;
        private final String channel;
        private final String customerName;
        private final LocalDate date;
        private final int firstRow;
        private final List<SalChannelOrderItem> items = new ArrayList<>();
        private BigDecimal total = ZERO;

        private Group(String externalNo, String channel, String customerName, LocalDate date, int firstRow) {
            this.externalNo = externalNo;
            this.channel = channel;
            this.customerName = customerName;
            this.date = date;
            this.firstRow = firstRow;
        }
    }
}
