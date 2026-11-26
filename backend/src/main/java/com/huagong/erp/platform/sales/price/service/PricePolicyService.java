package com.huagong.erp.platform.sales.price.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.sales.price.dto.PriceMatchView;
import com.huagong.erp.platform.sales.price.dto.PricePolicyQuery;
import com.huagong.erp.platform.sales.price.dto.PricePolicyRequest;
import com.huagong.erp.platform.sales.price.dto.PricePolicyView;
import com.huagong.erp.platform.sales.price.entity.SalPricePolicy;
import com.huagong.erp.platform.sales.price.mapper.SalPricePolicyMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 价格策略：按客户/商品/数量匹配折扣，客户专属优先于全局，其次优先级、最小数量。
 */
@Service
@RequiredArgsConstructor
public class PricePolicyService {

    private static final BigDecimal ZERO = new BigDecimal("0.0000");
    private static final BigDecimal ONE = BigDecimal.ONE;

    private final SalPricePolicyMapper policyMapper;
    private final CrmCustomerMapper customerMapper;
    private final InvProductMapper productMapper;

    public PageResult<PricePolicyView> page(PricePolicyQuery query) {
        var wrapper = Wrappers.<SalPricePolicy>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.like(SalPricePolicy::getName, query.getKeyword().trim());
        }
        if (query.getStatus() != null) {
            wrapper.eq(SalPricePolicy::getStatus, query.getStatus());
        }
        if (query.getCustomerId() != null) {
            wrapper.eq(SalPricePolicy::getCustomerId, query.getCustomerId());
        }
        if (query.getProductId() != null) {
            wrapper.eq(SalPricePolicy::getProductId, query.getProductId());
        }
        wrapper.orderByDesc(SalPricePolicy::getPriority).orderByDesc(SalPricePolicy::getId);
        Page<SalPricePolicy> page = policyMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public Long create(PricePolicyRequest request) {
        validate(request);
        SalPricePolicy policy = new SalPricePolicy();
        apply(policy, request);
        policyMapper.insert(policy);
        return policy.getId();
    }

    @Transactional
    public void update(Long id, PricePolicyRequest request) {
        SalPricePolicy policy = require(id);
        validate(request);
        apply(policy, request);
        policyMapper.updateById(policy);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        policyMapper.deleteById(id);
    }

    /**
     * 按客户、商品、数量匹配最优惠/最具体的有效策略。
     */
    public PriceMatchView match(Long customerId, Long productId, BigDecimal quantity) {
        InvProduct product = productMapper.selectById(productId);
        if (product == null) {
            throw BizException.badRequest("产品不存在");
        }
        BigDecimal qty = quantity == null ? ZERO : quantity;
        LocalDate today = LocalDate.now();

        var wrapper = Wrappers.<SalPricePolicy>lambdaQuery()
                .eq(SalPricePolicy::getStatus, 1)
                .and(w -> w.isNull(SalPricePolicy::getProductId)
                        .or().eq(SalPricePolicy::getProductId, productId));
        if (customerId == null) {
            wrapper.isNull(SalPricePolicy::getCustomerId);
        } else {
            wrapper.and(w -> w.isNull(SalPricePolicy::getCustomerId)
                    .or().eq(SalPricePolicy::getCustomerId, customerId));
        }
        List<SalPricePolicy> policies = policyMapper.selectList(wrapper).stream()
                .filter(policy -> policy.getStartDate() == null || !policy.getStartDate().isAfter(today))
                .filter(policy -> policy.getEndDate() == null || !policy.getEndDate().isBefore(today))
                .sorted(policyComparator())
                .toList();

        SalPricePolicy matched = policies.stream()
                .filter(policy -> qty.compareTo(nz(policy.getMinQuantity())) >= 0)
                .findFirst().orElse(null);
        BigDecimal listPrice = product.getSalePrice() == null ? ZERO : product.getSalePrice();
        BigDecimal discount = matched == null ? ZERO : nz(matched.getDiscountRate());
        BigDecimal finalPrice = listPrice.multiply(ONE.subtract(discount)).setScale(4, RoundingMode.HALF_UP);
        return new PriceMatchView(matched == null ? null : matched.getId(),
                matched == null ? null : matched.getName(), product.getId(), product.getName(),
                listPrice, discount, finalPrice);
    }

    private Comparator<SalPricePolicy> policyComparator() {
        return Comparator.comparing((SalPricePolicy policy) -> policy.getCustomerId() != null)
                .reversed()
                .thenComparing(SalPricePolicy::getPriority,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(SalPricePolicy::getMinQuantity,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(SalPricePolicy::getId,
                        Comparator.nullsLast(Comparator.reverseOrder()));
    }

    private void validate(PricePolicyRequest request) {
        if (request.customerId() != null && customerMapper.selectById(request.customerId()) == null) {
            throw BizException.badRequest("客户不存在");
        }
        if (request.productId() != null && productMapper.selectById(request.productId()) == null) {
            throw BizException.badRequest("产品不存在");
        }
        if (request.startDate() != null && request.endDate() != null
                && request.startDate().isAfter(request.endDate())) {
            throw BizException.badRequest("开始日期不能晚于结束日期");
        }
    }

    private void apply(SalPricePolicy policy, PricePolicyRequest request) {
        policy.setName(request.name());
        policy.setCustomerId(request.customerId());
        policy.setProductId(request.productId());
        policy.setDiscountRate(nz(request.discountRate()));
        policy.setMinQuantity(nz(request.minQuantity()));
        policy.setPriority(request.priority() == null ? 0 : request.priority());
        policy.setStartDate(request.startDate());
        policy.setEndDate(request.endDate());
        policy.setStatus(request.status() == null ? 1 : request.status());
        policy.setRemark(request.remark());
    }

    private SalPricePolicy require(Long id) {
        SalPricePolicy policy = policyMapper.selectById(id);
        if (policy == null) {
            throw BizException.notFound("价格策略不存在");
        }
        return policy;
    }

    private List<PricePolicyView> toViews(List<SalPricePolicy> policies) {
        if (policies.isEmpty()) {
            return List.of();
        }
        Set<Long> customerIds = policies.stream().map(SalPricePolicy::getCustomerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> customerNames = customerIds.isEmpty() ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream()
                        .collect(Collectors.toMap(CrmCustomer::getId, CrmCustomer::getName));
        Set<Long> productIds = policies.stream().map(SalPricePolicy::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> productNames = productIds.isEmpty() ? Map.of()
                : productMapper.selectBatchIds(productIds).stream()
                        .collect(Collectors.toMap(InvProduct::getId, InvProduct::getName));
        return policies.stream().map(policy -> new PricePolicyView(policy.getId(), policy.getName(),
                policy.getCustomerId(), policy.getCustomerId() == null ? "全部客户"
                        : customerNames.get(policy.getCustomerId()),
                policy.getProductId(), policy.getProductId() == null ? "全部产品"
                        : productNames.get(policy.getProductId()),
                policy.getDiscountRate(), policy.getMinQuantity(), policy.getPriority(),
                policy.getStartDate(), policy.getEndDate(), policy.getStatus(), policy.getRemark(),
                policy.getCreatedAt())).toList();
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }
}
