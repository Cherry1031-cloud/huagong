package com.huagong.erp.platform.sales.contract.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import com.huagong.erp.platform.approval.service.ApprovalService;
import com.huagong.erp.platform.crm.credit.service.CreditService;
import com.huagong.erp.platform.finance.currency.service.CurrencyService;
import com.huagong.erp.platform.performance.commission.service.CommissionService;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.DataScopeService;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.crm.customer.service.CustomerService;
import com.huagong.erp.platform.dept.entity.SysDept;
import com.huagong.erp.platform.dept.mapper.SysDeptMapper;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.mapper.InvProductMapper;
import com.huagong.erp.platform.number.service.NumberRuleService;
import com.huagong.erp.platform.sales.contract.dto.ContractExportRow;
import com.huagong.erp.platform.sales.contract.dto.ContractItemRequest;
import com.huagong.erp.platform.sales.contract.dto.ContractItemView;
import com.huagong.erp.platform.sales.contract.dto.ContractQuery;
import com.huagong.erp.platform.sales.contract.dto.ContractRequest;
import com.huagong.erp.platform.sales.contract.dto.ContractChangeView;
import com.huagong.erp.platform.sales.contract.dto.ContractView;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.entity.SalContractChange;
import com.huagong.erp.platform.sales.contract.entity.SalContractItem;
import com.huagong.erp.platform.sales.contract.mapper.SalContractChangeMapper;
import com.huagong.erp.platform.sales.contract.mapper.SalContractItemMapper;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.payment.service.PaymentPlanService;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ContractService {

    public static final String DRAFT = "DRAFT";
    public static final String PENDING = "PENDING";
    public static final String ACTIVE = "ACTIVE";
    public static final String PENDING_APPROVAL = "PENDING_APPROVAL";
    public static final String COMPLETED = "COMPLETED";
    public static final String CLOSED = "CLOSED";

    private static final BigDecimal ZERO = new BigDecimal("0.0000");
    private static final BigDecimal ONE = BigDecimal.ONE;

    private final SalContractMapper contractMapper;
    private final SalContractItemMapper itemMapper;
    private final InvProductMapper productMapper;
    private final SalContractChangeMapper changeMapper;
    private final CustomerService customerService;
    private final CrmCustomerMapper customerMapper;
    private final SysUserMapper userMapper;
    private final EmployeeDirectory employeeDirectory;
    private final SysDeptMapper deptMapper;
    private final NumberRuleService numberRuleService;
    private final DataScopeService dataScopeService;
    private final PaymentPlanService paymentPlanService;
    private final CommissionService commissionService;
    private final ApprovalService approvalService;
    private final CreditService creditService;
    private final CurrencyService currencyService;
    private final CompanyService companyService;

    public PageResult<ContractView> page(ContractQuery query) {
        Page<SalContract> page = contractMapper.selectPage(query.toPage(), buildQuery(query));
        return new PageResult<>(toViews(page.getRecords(), false), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public List<ContractExportRow> exportRows(ContractQuery query) {
        List<ContractView> views = toViews(contractMapper.selectList(buildQuery(query)), false);
        return views.stream().map(view -> {
            ContractExportRow row = new ContractExportRow();
            row.setCode(view.code());
            row.setTitle(view.title());
            row.setCustomerName(view.customerName());
            row.setStatusText(statusLabel(view.status()));
            row.setTotalAmount(view.totalAmount());
            row.setAmountExclTax(view.amountExclTax());
            row.setTaxAmount(view.taxAmount());
            row.setCostAmount(view.costAmount());
            row.setGrossProfit(view.grossProfit());
            row.setOwnerName(view.ownerName());
            row.setSignDate(view.signDate() == null ? "" : view.signDate().toString());
            return row;
        }).toList();
    }

    private static String statusLabel(String status) {
        if (status == null) return "";
        return switch (status) {
            case DRAFT -> "草稿";
            case PENDING -> "待生效";
            case ACTIVE -> "生效执行";
            case COMPLETED -> "已完成";
            case CLOSED -> "已关闭";
            default -> status;
        };
    }

    private com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SalContract> buildQuery(
            ContractQuery query) {
        var wrapper = Wrappers.<SalContract>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(SalContract::getCode, keyword).or().like(SalContract::getTitle, keyword));
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(SalContract::getStatus, query.getStatus());
        }
        if (query.getCustomerId() != null) {
            wrapper.eq(SalContract::getCustomerId, query.getCustomerId());
        }
        if (query.getOwnerId() != null) {
            wrapper.eq(SalContract::getOwnerId, query.getOwnerId());
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(SalContract::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(SalContract::getEmployeeDeptId, query.getDeptId());
        }
        if (CompanyContext.get() != null) {
            companyService.assertAccess(CompanyContext.get());
            wrapper.eq(SalContract::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(SalContract::getCompanyId, allowed);
            }
        }
        dataScopeService.apply(wrapper, SalContract::getDeptId, SalContract::getOwnerId);
        wrapper.orderByDesc(SalContract::getCreatedAt).orderByDesc(SalContract::getId);
        return wrapper;
    }

    public ContractView view(Long id) {
        return toViews(List.of(requireVisible(id)), true).get(0);
    }

    @Transactional
    public void recordChange(Long contractId, String changeType, String sourceType,
                             Long sourceId, String summary) {
        SalContractChange change = new SalContractChange();
        change.setTenantId(com.huagong.erp.common.tenant.TenantContext.getOrDefault());
        change.setContractId(contractId);
        change.setChangeType(changeType);
        change.setSourceType(sourceType);
        change.setSourceId(sourceId);
        change.setSummary(summary);
        LoginUser current = CurrentUser.get();
        change.setOperatorId(current == null ? null : current.id());
        change.setCreatedAt(java.time.LocalDateTime.now());
        changeMapper.insert(change);
    }

    public List<ContractChangeView> changes(Long contractId) {
        requireVisible(contractId);
        List<SalContractChange> rows = changeMapper.selectList(
                Wrappers.<SalContractChange>lambdaQuery()
                        .eq(SalContractChange::getContractId, contractId)
                        .orderByDesc(SalContractChange::getId));
        if (rows.isEmpty()) {
            return List.of();
        }
        java.util.Set<Long> userIds = rows.stream().map(SalContractChange::getOperatorId)
                .filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        java.util.Map<Long, String> names = userIds.isEmpty() ? java.util.Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                        .collect(java.util.stream.Collectors.toMap(SysUser::getId,
                                user -> StringUtils.hasText(user.getRealName())
                                        ? user.getRealName() : user.getUsername()));
        return rows.stream().map(row -> new ContractChangeView(row.getId(), row.getChangeType(),
                row.getSourceType(), row.getSourceId(), row.getSummary(),
                row.getOperatorId(), names.get(row.getOperatorId()), row.getCreatedAt())).toList();
    }

    @Transactional
    public Long create(ContractRequest request) {
        customerService.assertVisible(request.customerId());
        LoginUser owner = CurrentUser.require();
        Calculated calculated = calculate(request);

        SalContract contract = new SalContract();
        contract.setCode(numberRuleService.next("CONTRACT"));
        contract.setStatus(DRAFT);
        contract.setOwnerId(owner.id());
        contract.setDeptId(owner.deptId());
        employeeDirectory.fill(contract, owner.id());
        contract.setCompanyId(resolveCompany(request.companyId()));
        apply(contract, request, calculated);
        contractMapper.insert(contract);
        saveItems(contract.getId(), calculated.items());
        return contract.getId();
    }

    @Transactional
    public void update(Long id, ContractRequest request) {
        SalContract contract = requireVisible(id);
        if (!DRAFT.equals(contract.getStatus())) {
            throw BizException.conflict("只有草稿合同可以修改");
        }
        customerService.assertVisible(request.customerId());
        Calculated calculated = calculate(request);
        if (request.companyId() != null) {
            companyService.assertAccess(request.companyId());
            contract.setCompanyId(request.companyId());
        }
        apply(contract, request, calculated);
        contractMapper.updateById(contract);

        itemMapper.delete(Wrappers.<SalContractItem>lambdaQuery().eq(SalContractItem::getContractId, id));
        saveItems(id, calculated.items());
    }

    @Transactional
    public void delete(Long id) {
        SalContract contract = requireVisible(id);
        if (!DRAFT.equals(contract.getStatus())) {
            throw BizException.conflict("只有草稿合同可以删除");
        }
        contractMapper.deleteById(id);
        itemMapper.delete(Wrappers.<SalContractItem>lambdaQuery().eq(SalContractItem::getContractId, id));
    }

    @Transactional
    public void submit(Long id) {
        SalContract contract = requireVisible(id);
        if (!DRAFT.equals(contract.getStatus())) {
            throw BizException.conflict("当前状态不允许该操作");
        }
        contract.setStatus(PENDING);
        contractMapper.updateById(contract);
        // 配置了 CONTRACT 审批流程时进入审批，老板审批通过后自动生效；
        // 未配置审批流时保持 PENDING，由有 sal:contract:approve 权限的老板手动“生效”兜底。
        approvalService.start("CONTRACT", contract.getId(), contract.getCode(),
                "合同审批：" + (contract.getTitle() == null ? contract.getCode() : contract.getTitle()),
                contract.getTotalAmount(), null);
    }

    @Transactional
    public void activate(Long id) {
        SalContract contract = requireVisible(id);
        if (!PENDING.equals(contract.getStatus())) {
            throw BizException.conflict("当前状态不允许该操作");
        }
        // 老板手动生效时关闭待审批的合同提交记录，避免残留待办。
        approvalService.cancel("CONTRACT", contract.getId());
        creditService.assertAvailable(contract.getCustomerId(), contract.getTotalAmount(), contract.getCode());
        BigDecimal discount = contract.getDiscountAmount() == null ? BigDecimal.ZERO : contract.getDiscountAmount();
        if (discount.signum() > 0) {
            Long approvalId = approvalService.start("CONTRACT_DISCOUNT", contract.getId(), contract.getCode(),
                    "合同折扣审批：" + contract.getCode(), discount, null);
            if (approvalId != null) {
                contract.setStatus(PENDING_APPROVAL);
                contractMapper.updateById(contract);
                return;
            }
        }
        contract.setStatus(ACTIVE);
        contractMapper.updateById(contract);
        paymentPlanService.generateDefault(contract);
    }

    @EventListener
    @Transactional
    public void onApprovalDecided(ApprovalDecidedEvent event) {
        if ("CONTRACT".equals(event.bizType())) {
            SalContract contract = contractMapper.selectById(event.bizId());
            if (contract == null || !PENDING.equals(contract.getStatus())) {
                return;
            }
            if (event.approved()) {
                activate(contract.getId());
            } else {
                contract.setStatus(DRAFT);
                if (event.comment() != null) {
                    contract.setRemark(event.comment());
                }
                contractMapper.updateById(contract);
            }
            return;
        }
        if (!"CONTRACT_DISCOUNT".equals(event.bizType())) {
            return;
        }
        SalContract contract = contractMapper.selectById(event.bizId());
        if (contract == null || !PENDING_APPROVAL.equals(contract.getStatus())) {
            return;
        }
        if (event.approved()) {
            try {
                creditService.assertAvailable(contract.getCustomerId(), contract.getTotalAmount(), contract.getCode());
            } catch (BizException e) {
                contract.setStatus(PENDING);
                contract.setRemark(e.getMessage());
                contractMapper.updateById(contract);
                return;
            }
            contract.setStatus(ACTIVE);
            contractMapper.updateById(contract);
            paymentPlanService.generateDefault(contract);
        } else {
            contract.setStatus(PENDING);
            if (event.comment() != null) {
                contract.setRemark(event.comment());
            }
            contractMapper.updateById(contract);
        }
    }

    @Transactional
    public void complete(Long id) {
        SalContract contract = requireVisible(id);
        if (!ACTIVE.equals(contract.getStatus())) {
            throw BizException.conflict("当前状态不允许该操作");
        }
        List<SalContractItem> items = loadItems(id);
        boolean deliveredStarted = items.stream()
                .anyMatch(item -> nz(item.getDeliveredQuantity()).signum() > 0);
        boolean fullyDelivered = items.stream()
                .allMatch(item -> nz(item.getDeliveredQuantity())
                        .compareTo(nz(item.getQuantity())) >= 0);
        if (deliveredStarted && !fullyDelivered) {
            throw BizException.conflict("合同尚未全部出库，不能完成");
        }
        contract.setStatus(COMPLETED);
        contractMapper.updateById(contract);
        commissionService.generateForContract(contract);
    }

    @Transactional
    public void reopen(Long id) {
        SalContract contract = requireVisible(id);
        if (!COMPLETED.equals(contract.getStatus()) && !CLOSED.equals(contract.getStatus())) {
            throw BizException.conflict("只有已完成或已关闭的合同可以重新打开");
        }
        contract.setStatus(ACTIVE);
        contractMapper.updateById(contract);
        recordChange(id, "REOPEN", "CONTRACT", id, "合同重新打开，恢复为生效执行");
    }

    @Transactional
    public void close(Long id) {
        SalContract contract = requireVisible(id);
        if (PENDING_APPROVAL.equals(contract.getStatus())) {
            throw BizException.conflict("审批中的合同不能关闭");
        }
        if (CLOSED.equals(contract.getStatus())) {
            throw BizException.conflict("合同已关闭");
        }
        contract.setStatus(CLOSED);
        contractMapper.updateById(contract);
    }

    private void transition(Long id, String from, String to) {
        SalContract contract = requireVisible(id);
        if (!from.equals(contract.getStatus())) {
            throw BizException.conflict("当前状态不允许该操作");
        }
        contract.setStatus(to);
        contractMapper.updateById(contract);
    }

    private SalContract requireVisible(Long id) {
        var wrapper = Wrappers.<SalContract>lambdaQuery().eq(SalContract::getId, id);
        dataScopeService.apply(wrapper, SalContract::getDeptId, SalContract::getOwnerId);
        SalContract contract = contractMapper.selectOne(wrapper);
        if (contract == null) {
            throw BizException.notFound("合同不存在或无权访问");
        }
        return contract;
    }

    private void apply(SalContract contract, ContractRequest request, Calculated calculated) {
        contract.setCustomerId(request.customerId());
        contract.setTitle(request.title());
        contract.setType(StringUtils.hasText(request.type()) ? request.type() : "PRODUCT");
        contract.setSignDate(request.signDate());
        contract.setStartDate(request.startDate());
        contract.setEndDate(request.endDate());
        String currency = StringUtils.hasText(request.currency())
                ? request.currency().toUpperCase() : CurrencyService.BASE_CURRENCY;
        BigDecimal rate = CurrencyService.BASE_CURRENCY.equals(currency)
                ? BigDecimal.ONE
                : (request.exchangeRate() == null
                        ? currencyService.requireRate(currency) : request.exchangeRate());
        if (rate.signum() <= 0) {
            throw BizException.badRequest("汇率必须大于 0");
        }
        contract.setCurrency(currency);
        contract.setExchangeRate(rate);
        contract.setTaxRate(nz(request.taxRate()));
        contract.setDiscountAmount(nz(request.discountAmount()));
        contract.setFreightAmount(nz(request.freightAmount()));
        contract.setPaymentTerms(request.paymentTerms());
        contract.setDeliveryAddress(request.deliveryAddress());
        contract.setDeliveryDate(request.deliveryDate());
        contract.setRemark(request.remark());
        contract.setAmountInclTax(calculated.totalAmount());
        contract.setAmountExclTax(calculated.amountExclTax());
        contract.setTaxAmount(calculated.taxAmount());
        contract.setTotalAmount(calculated.totalAmount());
        contract.setBaseTotalAmount(calculated.totalAmount().multiply(rate).setScale(4, RoundingMode.HALF_UP));
        contract.setCostAmount(calculated.costAmount());
        contract.setGrossProfit(calculated.grossProfit());
        contract.setBaseGrossProfit(calculated.grossProfit().multiply(rate).setScale(4, RoundingMode.HALF_UP));
    }

    private void saveItems(Long contractId, List<SalContractItem> items) {
        for (SalContractItem item : items) {
            item.setContractId(contractId);
            itemMapper.insert(item);
        }
    }

    private Long resolveCompany(Long requested) {
        if (requested == null) {
            return companyService.resolveForCreate();
        }
        companyService.assertAccess(requested);
        return requested;
    }

    private Long resolveProductId(Long productId, String productName) {
        if (productId != null || !StringUtils.hasText(productName)) {
            return productId;
        }
        List<InvProduct> matches = productMapper.selectList(
                Wrappers.<InvProduct>lambdaQuery().eq(InvProduct::getName, productName));
        return matches.size() == 1 ? matches.get(0).getId() : null;
    }

    private Calculated calculate(ContractRequest request) {
        BigDecimal contractTax = nz(request.taxRate());
        List<SalContractItem> items = new ArrayList<>();
        BigDecimal itemsIncl = ZERO;
        BigDecimal costTotal = ZERO;

        List<ContractItemRequest> requests = request.items() == null ? List.of() : request.items();
        int line = 1;
        for (ContractItemRequest itemRequest : requests) {
            BigDecimal quantity = nz(itemRequest.quantity());
            BigDecimal unitPrice = nz(itemRequest.unitPrice());
            BigDecimal discountRate = nz(itemRequest.discountRate());
            BigDecimal taxRate = itemRequest.taxRate() == null ? contractTax : nz(itemRequest.taxRate());

            BigDecimal amountIncl = quantity.multiply(unitPrice)
                    .multiply(ONE.subtract(discountRate))
                    .setScale(4, RoundingMode.HALF_UP);
            BigDecimal amountExcl = amountIncl.divide(ONE.add(taxRate), 4, RoundingMode.HALF_UP);
            BigDecimal taxAmount = amountIncl.subtract(amountExcl);
            BigDecimal costPrice = nz(itemRequest.costPrice());
            BigDecimal costAmount = quantity.multiply(costPrice).setScale(4, RoundingMode.HALF_UP);

            SalContractItem item = new SalContractItem();
            item.setLineNo(line++);
            item.setProductId(resolveProductId(itemRequest.productId(), itemRequest.productName()));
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
            item.setDeliveryDate(itemRequest.deliveryDate());
            item.setRemark(itemRequest.remark());
            items.add(item);

            itemsIncl = itemsIncl.add(amountIncl);
            costTotal = costTotal.add(costAmount);
        }

        BigDecimal total = itemsIncl.subtract(nz(request.discountAmount())).add(nz(request.freightAmount()))
                .setScale(4, RoundingMode.HALF_UP);
        BigDecimal amountExcl = total.divide(ONE.add(contractTax), 4, RoundingMode.HALF_UP);
        BigDecimal taxAmount = total.subtract(amountExcl);
        BigDecimal grossProfit = amountExcl.subtract(costTotal).setScale(4, RoundingMode.HALF_UP);
        return new Calculated(items, amountExcl, taxAmount, total, costTotal, grossProfit);
    }

    private List<ContractView> toViews(List<SalContract> contracts, boolean includeItems) {
        if (contracts.isEmpty()) {
            return List.of();
        }
        Set<Long> customerIds = contracts.stream().map(SalContract::getCustomerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> customerNames = customerIds.isEmpty()
                ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream()
                        .collect(Collectors.toMap(CrmCustomer::getId, CrmCustomer::getName));
        Set<Long> ownerIds = contracts.stream().map(SalContract::getOwnerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> ownerNames = ownerIds.isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(ownerIds).stream()
                        .collect(Collectors.toMap(SysUser::getId,
                                user -> StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername()));
        Set<Long> deptIds = contracts.stream().map(SalContract::getDeptId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> deptNames = deptIds.isEmpty()
                ? Map.of()
                : deptMapper.selectBatchIds(deptIds).stream()
                        .collect(Collectors.toMap(SysDept::getId, SysDept::getName));

        return contracts.stream().map(contract -> {
            List<ContractItemView> items = includeItems
                    ? loadItems(contract.getId()).stream().map(this::toItemView).toList()
                    : List.of();
            return new ContractView(
                    contract.getId(),
                    contract.getCode(),
                    contract.getCustomerId(),
                    customerNames.get(contract.getCustomerId()),
                    contract.getTitle(),
                    contract.getType(),
                    contract.getStatus(),
                    contract.getSignDate(),
                    contract.getStartDate(),
                    contract.getEndDate(),
                    contract.getOwnerId(),
                    contract.getOwnerId() == null ? null
                            : (org.springframework.util.StringUtils.hasText(contract.getEmployeeName())
                                ? contract.getEmployeeName() : ownerNames.get(contract.getOwnerId())),
                    contract.getEmployeeId(),
                    contract.getEmployeeNo(),
                    contract.getDeptId(),
                    contract.getDeptId() == null ? null : deptNames.get(contract.getDeptId()),
                    contract.getCompanyId(),
                    contract.getCurrency(),
                    contract.getExchangeRate(),
                    contract.getTaxRate(),
                    contract.getAmountExclTax(),
                    contract.getTaxAmount(),
                    contract.getAmountInclTax(),
                    contract.getDiscountAmount(),
                    contract.getFreightAmount(),
                    contract.getTotalAmount(),
                    contract.getBaseTotalAmount(),
                    contract.getCostAmount(),
                    contract.getDeliveredCostAmount(),
                    contract.getGrossProfit(),
                    actualGrossProfit(contract),
                    contract.getBaseGrossProfit(),
                    contract.getPaymentTerms(),
                    contract.getDeliveryAddress(),
                    contract.getDeliveryDate(),
                    contract.getRemark(),
                    contract.getCreatedAt(),
                    items);
        }).toList();
    }

    private List<SalContractItem> loadItems(Long contractId) {
        return itemMapper.selectList(Wrappers.<SalContractItem>lambdaQuery()
                .eq(SalContractItem::getContractId, contractId)
                .orderByAsc(SalContractItem::getLineNo)
                .orderByAsc(SalContractItem::getId));
    }

    private ContractItemView toItemView(SalContractItem item) {
        return new ContractItemView(
                item.getId(),
                item.getLineNo(),
                item.getProductId(),
                item.getProductName(),
                item.getSpec(),
                item.getUnit(),
                item.getQuantity(),
                item.getDeliveredQuantity() == null ? ZERO : item.getDeliveredQuantity(),
                item.getUnitPrice(),
                item.getTaxRate(),
                item.getDiscountRate(),
                item.getAmountInclTax(),
                item.getAmountExclTax(),
                item.getTaxAmount(),
                item.getCostPrice(),
                item.getCostAmount(),
                item.getDeliveryDate(),
                item.getRemark());
    }

    private BigDecimal actualGrossProfit(SalContract contract) {
        BigDecimal deliveredCost = contract.getDeliveredCostAmount();
        if (deliveredCost == null || deliveredCost.signum() <= 0) {
            return contract.getGrossProfit();
        }
        return nz(contract.getAmountExclTax()).subtract(deliveredCost).setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }

    private record Calculated(
            List<SalContractItem> items,
            BigDecimal amountExclTax,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            BigDecimal costAmount,
            BigDecimal grossProfit
    ) {
    }
}
