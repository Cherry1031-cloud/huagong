package com.huagong.erp.platform.sales.quotation.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import com.huagong.erp.platform.approval.service.ApprovalService;
import org.springframework.context.event.EventListener;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.DataScopeService;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.crm.customer.service.CustomerService;
import com.huagong.erp.platform.number.service.NumberRuleService;
import com.huagong.erp.platform.sales.contract.dto.ContractItemRequest;
import com.huagong.erp.platform.sales.contract.dto.ContractRequest;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.contract.service.ContractService;
import com.huagong.erp.platform.sales.quotation.dto.QuotationItemRequest;
import com.huagong.erp.platform.sales.quotation.dto.QuotationItemView;
import com.huagong.erp.platform.sales.quotation.dto.QuotationQuery;
import com.huagong.erp.platform.sales.quotation.dto.QuotationRequest;
import com.huagong.erp.platform.sales.quotation.dto.QuotationView;
import com.huagong.erp.platform.sales.quotation.entity.SalQuotation;
import com.huagong.erp.platform.sales.quotation.entity.SalQuotationItem;
import com.huagong.erp.platform.sales.quotation.mapper.SalQuotationItemMapper;
import com.huagong.erp.platform.sales.quotation.mapper.SalQuotationMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class QuotationService {

    public static final String DRAFT = "DRAFT";
    public static final String PENDING_APPROVAL = "PENDING_APPROVAL";
    public static final String SENT = "SENT";
    public static final String ACCEPTED = "ACCEPTED";
    public static final String REJECTED = "REJECTED";
    public static final String CONVERTED = "CONVERTED";

    private static final BigDecimal ZERO = new BigDecimal("0.0000");
    private static final BigDecimal ONE = BigDecimal.ONE;

    private final SalQuotationMapper quotationMapper;
    private final SalQuotationItemMapper itemMapper;
    private final SalContractMapper contractMapper;
    private final CrmCustomerMapper customerMapper;
    private final CustomerService customerService;
    private final SysUserMapper userMapper;
    private final EmployeeDirectory employeeDirectory;
    private final NumberRuleService numberRuleService;
    private final DataScopeService dataScopeService;
    private final ContractService contractService;
    private final ApprovalService approvalService;
    private final CompanyService companyService;

    public PageResult<QuotationView> page(QuotationQuery query) {
        var wrapper = Wrappers.<SalQuotation>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(SalQuotation::getCode, keyword).or().like(SalQuotation::getTitle, keyword));
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(SalQuotation::getStatus, query.getStatus());
        }
        if (query.getCustomerId() != null) {
            wrapper.eq(SalQuotation::getCustomerId, query.getCustomerId());
        }
        if (query.getOwnerId() != null) {
            wrapper.eq(SalQuotation::getOwnerId, query.getOwnerId());
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(SalQuotation::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(SalQuotation::getEmployeeDeptId, query.getDeptId());
        }
        if (CompanyContext.get() != null) {
            companyService.assertAccess(CompanyContext.get());
            wrapper.eq(SalQuotation::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(SalQuotation::getCompanyId, allowed);
            }
        }
        dataScopeService.apply(wrapper, SalQuotation::getDeptId, SalQuotation::getOwnerId);
        wrapper.orderByDesc(SalQuotation::getCreatedAt).orderByDesc(SalQuotation::getId);
        Page<SalQuotation> page = quotationMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords(), false), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public QuotationView view(Long id) {
        return toViews(List.of(requireVisible(id)), true).get(0);
    }

    @Transactional
    public Long create(QuotationRequest request) {
        customerService.assertVisible(request.customerId());
        LoginUser owner = CurrentUser.require();
        Calculated calculated = calculate(request);

        SalQuotation quotation = new SalQuotation();
        quotation.setCode(numberRuleService.next("QUOTATION"));
        quotation.setStatus(DRAFT);
        quotation.setOwnerId(owner.id());
        quotation.setDeptId(owner.deptId());
        employeeDirectory.fill(quotation, owner.id());
        quotation.setCompanyId(companyService.resolveForCreate(request.companyId()));
        apply(quotation, request, calculated);
        quotationMapper.insert(quotation);
        saveItems(quotation.getId(), calculated.items());
        return quotation.getId();
    }

    @Transactional
    public void update(Long id, QuotationRequest request) {
        SalQuotation quotation = requireVisible(id);
        if (!DRAFT.equals(quotation.getStatus())) {
            throw BizException.conflict("只有草稿报价单可以修改");
        }
        customerService.assertVisible(request.customerId());
        Calculated calculated = calculate(request);
        apply(quotation, request, calculated);
        quotationMapper.updateById(quotation);
        itemMapper.delete(Wrappers.<SalQuotationItem>lambdaQuery().eq(SalQuotationItem::getQuotationId, id));
        saveItems(id, calculated.items());
    }

    @Transactional
    public void delete(Long id) {
        SalQuotation quotation = requireVisible(id);
        if (!DRAFT.equals(quotation.getStatus())) {
            throw BizException.conflict("只有草稿报价单可以删除");
        }
        quotationMapper.deleteById(id);
        itemMapper.delete(Wrappers.<SalQuotationItem>lambdaQuery().eq(SalQuotationItem::getQuotationId, id));
    }

    @Transactional
    public void submit(Long id) {
        SalQuotation quotation = requireVisible(id);
        if (!DRAFT.equals(quotation.getStatus())) {
            throw BizException.conflict("只有草稿报价单可以提交审批");
        }
        Long approvalId = approvalService.start("QUOTATION", quotation.getId(),
                quotation.getCode(), "报价单审批：" + quotation.getCode(),
                quotation.getTotalAmount(), null);
        quotation.setStatus(approvalId == null ? SENT : PENDING_APPROVAL);
        quotationMapper.updateById(quotation);
    }

    @EventListener
    @Transactional
    public void onApprovalDecided(ApprovalDecidedEvent event) {
        if (!"QUOTATION".equals(event.bizType())) {
            return;
        }
        SalQuotation quotation = quotationMapper.selectById(event.bizId());
        if (quotation == null || !PENDING_APPROVAL.equals(quotation.getStatus())) {
            return;
        }
        quotation.setStatus(event.approved() ? SENT : DRAFT);
        quotationMapper.updateById(quotation);
    }

    @Transactional
    public void send(Long id) {
        // 统一走 submit：配置了 QUOTATION 审批流时进入审批，避免绕过审批直接生效。
        submit(id);
    }

    @Transactional
    public void accept(Long id) {
        transition(id, SENT, ACCEPTED);
    }

    @Transactional
    public void reject(Long id) {
        transition(id, SENT, REJECTED);
    }

    /**
     * 已接受的报价转销售合同（草稿状态，仍需提交/生效）。
     */
    @Transactional
    public Long convert(Long id) {
        SalQuotation quotation = requireVisible(id);
        if (!ACCEPTED.equals(quotation.getStatus())) {
            throw BizException.conflict("只有已接受的报价单可以转合同");
        }
        List<SalQuotationItem> items = loadItems(id);
        ContractRequest request = new ContractRequest(
                quotation.getCustomerId(),
                quotation.getTitle(),
                "PRODUCT",
                LocalDate.now(),
                null,
                null,
                quotation.getCurrency(),
                null,
                quotation.getTaxRate(),
                quotation.getDiscountAmount(),
                quotation.getFreightAmount(),
                quotation.getPaymentTerms(),
                quotation.getDeliveryAddress(),
                null,
                quotation.getRemark(),
                items.stream().map(this::toContractItem).toList(), null);
        Long contractId = contractService.create(request);
        quotation.setStatus(CONVERTED);
        quotation.setContractId(contractId);
        quotation.setConvertedAt(LocalDateTime.now());
        quotationMapper.updateById(quotation);
        contractService.recordChange(contractId, "FROM_QUOTATION", "QUOTATION", id,
                "由报价单 " + quotation.getCode() + " 转入，金额 "
                        + quotation.getTotalAmount() + " 元");
        return contractId;
    }

    private ContractItemRequest toContractItem(SalQuotationItem item) {
        return new ContractItemRequest(item.getProductId(), item.getProductName(), item.getSpec(), item.getUnit(),
                item.getQuantity(), item.getUnitPrice(), item.getTaxRate(), item.getDiscountRate(),
                item.getCostPrice(), null, item.getRemark());
    }

    private void transition(Long id, String from, String to) {
        SalQuotation quotation = requireVisible(id);
        if (!from.equals(quotation.getStatus())) {
            throw BizException.conflict("当前状态不允许该操作");
        }
        quotation.setStatus(to);
        quotationMapper.updateById(quotation);
    }

    private SalQuotation requireVisible(Long id) {
        var wrapper = Wrappers.<SalQuotation>lambdaQuery().eq(SalQuotation::getId, id);
        if (CompanyContext.get() != null) {
            companyService.assertAccess(CompanyContext.get());
            wrapper.eq(SalQuotation::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(SalQuotation::getCompanyId, allowed);
            }
        }
        dataScopeService.apply(wrapper, SalQuotation::getDeptId, SalQuotation::getOwnerId);
        SalQuotation quotation = quotationMapper.selectOne(wrapper);
        if (quotation == null) {
            throw BizException.notFound("报价单不存在或无权访问");
        }
        return quotation;
    }

    private void apply(SalQuotation quotation, QuotationRequest request, Calculated calculated) {
        quotation.setCustomerId(request.customerId());
        quotation.setTitle(request.title());
        quotation.setValidUntil(request.validUntil());
        quotation.setCurrency(StringUtils.hasText(request.currency()) ? request.currency() : "CNY");
        quotation.setTaxRate(nz(request.taxRate()));
        quotation.setDiscountAmount(nz(request.discountAmount()));
        quotation.setFreightAmount(nz(request.freightAmount()));
        quotation.setPaymentTerms(request.paymentTerms());
        quotation.setDeliveryAddress(request.deliveryAddress());
        quotation.setRemark(request.remark());
        quotation.setAmountInclTax(calculated.totalAmount());
        quotation.setAmountExclTax(calculated.amountExclTax());
        quotation.setTaxAmount(calculated.taxAmount());
        quotation.setTotalAmount(calculated.totalAmount());
        quotation.setCostAmount(calculated.costAmount());
        quotation.setGrossProfit(calculated.grossProfit());
    }

    private Calculated calculate(QuotationRequest request) {
        BigDecimal tax = nz(request.taxRate());
        List<SalQuotationItem> items = new ArrayList<>();
        BigDecimal itemsIncl = ZERO;
        BigDecimal costTotal = ZERO;

        int line = 1;
        for (QuotationItemRequest itemRequest : request.items()) {
            BigDecimal quantity = nz(itemRequest.quantity());
            BigDecimal unitPrice = nz(itemRequest.unitPrice());
            BigDecimal discountRate = nz(itemRequest.discountRate());
            BigDecimal taxRate = itemRequest.taxRate() == null ? tax : nz(itemRequest.taxRate());

            BigDecimal amountIncl = quantity.multiply(unitPrice)
                    .multiply(ONE.subtract(discountRate))
                    .setScale(4, RoundingMode.HALF_UP);
            BigDecimal amountExcl = amountIncl.divide(ONE.add(taxRate), 4, RoundingMode.HALF_UP);
            BigDecimal taxAmount = amountIncl.subtract(amountExcl);
            BigDecimal costPrice = nz(itemRequest.costPrice());
            BigDecimal costAmount = quantity.multiply(costPrice).setScale(4, RoundingMode.HALF_UP);

            SalQuotationItem item = new SalQuotationItem();
            item.setLineNo(line++);
            item.setProductId(itemRequest.productId());
            item.setProductName(itemRequest.productName());
            item.setSpec(itemRequest.spec());
            item.setUnit(itemRequest.unit());
            item.setQuantity(quantity);
            item.setUnitPrice(unitPrice);
            item.setTaxRate(taxRate);
            item.setDiscountRate(discountRate);
            item.setAmountInclTax(amountIncl);
            item.setAmountExclTax(amountExcl);
            item.setTaxAmount(taxAmount);
            item.setCostPrice(costPrice);
            item.setCostAmount(costAmount);
            item.setRemark(itemRequest.remark());
            items.add(item);
            itemsIncl = itemsIncl.add(amountIncl);
            costTotal = costTotal.add(costAmount);
        }

        BigDecimal total = itemsIncl.subtract(nz(request.discountAmount())).add(nz(request.freightAmount()))
                .setScale(4, RoundingMode.HALF_UP);
        BigDecimal amountExcl = total.divide(ONE.add(tax), 4, RoundingMode.HALF_UP);
        BigDecimal taxAmount = total.subtract(amountExcl);
        BigDecimal grossProfit = amountExcl.subtract(costTotal).setScale(4, RoundingMode.HALF_UP);
        return new Calculated(items, amountExcl, taxAmount, total, costTotal, grossProfit);
    }

    private void saveItems(Long quotationId, List<SalQuotationItem> items) {
        for (SalQuotationItem item : items) {
            item.setQuotationId(quotationId);
            itemMapper.insert(item);
        }
    }

    private List<SalQuotationItem> loadItems(Long quotationId) {
        return itemMapper.selectList(Wrappers.<SalQuotationItem>lambdaQuery()
                .eq(SalQuotationItem::getQuotationId, quotationId)
                .orderByAsc(SalQuotationItem::getLineNo)
                .orderByAsc(SalQuotationItem::getId));
    }

    private List<QuotationView> toViews(List<SalQuotation> quotations, boolean includeItems) {
        if (quotations.isEmpty()) {
            return List.of();
        }
        Set<Long> customerIds = quotations.stream().map(SalQuotation::getCustomerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> customerNames = customerIds.isEmpty() ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream()
                        .collect(Collectors.toMap(CrmCustomer::getId, CrmCustomer::getName));
        Set<Long> ownerIds = quotations.stream().map(SalQuotation::getOwnerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> ownerNames = ownerIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(ownerIds).stream()
                        .collect(Collectors.toMap(SysUser::getId,
                                user -> StringUtils.hasText(user.getRealName())
                                        ? user.getRealName() : user.getUsername()));
        Set<Long> contractIds = quotations.stream().map(SalQuotation::getContractId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> contractCodes = contractIds.isEmpty() ? Map.of()
                : contractMapper.selectBatchIds(contractIds).stream()
                        .collect(Collectors.toMap(SalContract::getId, SalContract::getCode));

        return quotations.stream().map(quotation -> new QuotationView(
                quotation.getId(), quotation.getCode(), quotation.getCustomerId(),
                customerNames.get(quotation.getCustomerId()), quotation.getTitle(), quotation.getStatus(),
                quotation.getValidUntil(), quotation.getOwnerId(),
                quotation.getOwnerId() == null ? null
                        : (org.springframework.util.StringUtils.hasText(quotation.getEmployeeName())
                            ? quotation.getEmployeeName() : ownerNames.get(quotation.getOwnerId())),
                quotation.getDeptId(), null, quotation.getCurrency(), quotation.getTaxRate(),
                quotation.getAmountExclTax(), quotation.getTaxAmount(), quotation.getAmountInclTax(),
                quotation.getDiscountAmount(), quotation.getFreightAmount(), quotation.getTotalAmount(),
                quotation.getCostAmount(), quotation.getGrossProfit(), quotation.getPaymentTerms(),
                quotation.getDeliveryAddress(), quotation.getRemark(), quotation.getContractId(),
                quotation.getContractId() == null ? null : contractCodes.get(quotation.getContractId()),
                quotation.getConvertedAt(), quotation.getCreatedAt(),
                includeItems ? loadItems(quotation.getId()).stream().map(this::toItemView).toList()
                        : List.of())).toList();
    }

    private QuotationItemView toItemView(SalQuotationItem item) {
        return new QuotationItemView(item.getId(), item.getLineNo(), item.getProductId(), item.getProductName(),
                item.getSpec(), item.getUnit(), item.getQuantity(), item.getUnitPrice(), item.getTaxRate(),
                item.getDiscountRate(), item.getAmountInclTax(), item.getAmountExclTax(), item.getTaxAmount(),
                item.getCostPrice(), item.getCostAmount(), item.getRemark());
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }

    private record Calculated(List<SalQuotationItem> items, BigDecimal amountExclTax, BigDecimal taxAmount,
                              BigDecimal totalAmount, BigDecimal costAmount, BigDecimal grossProfit) {
    }
}
