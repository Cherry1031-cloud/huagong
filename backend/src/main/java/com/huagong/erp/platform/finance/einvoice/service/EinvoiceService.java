package com.huagong.erp.platform.finance.einvoice.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.finance.einvoice.dto.EinvoiceIssueRequest;
import com.huagong.erp.platform.finance.einvoice.dto.EinvoiceQuery;
import com.huagong.erp.platform.finance.einvoice.dto.EinvoiceView;
import com.huagong.erp.platform.finance.einvoice.entity.FinEinvoice;
import com.huagong.erp.platform.finance.einvoice.mapper.FinEinvoiceMapper;
import com.huagong.erp.platform.finance.invoice.entity.FinInvoice;
import com.huagong.erp.platform.finance.invoice.mapper.FinInvoiceMapper;
import com.huagong.erp.platform.number.service.NumberRuleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class EinvoiceService {

    public static final String ISSUED = "ISSUED";
    public static final String VOID = "VOID";

    private final FinEinvoiceMapper einvoiceMapper;
    private final FinInvoiceMapper invoiceMapper;
    private final NumberRuleService numberRuleService;

    public PageResult<EinvoiceView> page(EinvoiceQuery query) {
        var wrapper = Wrappers.<FinEinvoice>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(FinEinvoice::getEinvoiceNo, keyword)
                    .or().like(FinEinvoice::getInvoiceNo, keyword)
                    .or().like(FinEinvoice::getBuyerName, keyword));
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(FinEinvoice::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(FinEinvoice::getIssuedAt).orderByDesc(FinEinvoice::getId);
        Page<FinEinvoice> page = einvoiceMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords().stream().map(this::toView).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    public EinvoiceView view(Long id) {
        return toView(require(id));
    }

    @Transactional
    public Long issue(EinvoiceIssueRequest request) {
        FinInvoice invoice = invoiceMapper.selectById(request.invoiceId());
        if (invoice == null) {
            throw BizException.notFound("源发票不存在");
        }
        if (!"SALES".equals(invoice.getDirection())) {
            throw BizException.badRequest("只有销售发票可以开具电子发票");
        }
        if ("VOID".equals(invoice.getStatus())) {
            throw BizException.conflict("源发票已作废，不能开具电子发票");
        }
        Long existing = einvoiceMapper.selectCount(Wrappers.<FinEinvoice>lambdaQuery()
                .eq(FinEinvoice::getInvoiceId, invoice.getId())
                .eq(FinEinvoice::getStatus, ISSUED));
        if (existing != null && existing > 0) {
            throw BizException.conflict("该发票已开具电子发票");
        }
        LoginUser user = CurrentUser.get();
        FinEinvoice einvoice = new FinEinvoice();
        einvoice.setInvoiceId(invoice.getId());
        einvoice.setInvoiceNo(invoice.getInvoiceNo());
        einvoice.setEinvoiceNo(numberRuleService.next("EINVOICE"));
        einvoice.setBuyerName(request.buyerName());
        einvoice.setBuyerTaxNo(request.buyerTaxNo());
        einvoice.setSellerName(request.sellerName());
        einvoice.setSellerTaxNo(request.sellerTaxNo());
        einvoice.setCurrency(invoice.getCurrency() == null ? "CNY" : invoice.getCurrency());
        einvoice.setAmountExclTax(nz(invoice.getAmountExclTax()));
        einvoice.setTaxAmount(nz(invoice.getTaxAmount()));
        einvoice.setTotalAmount(nz(invoice.getTotalAmount()));
        einvoice.setBaseTotalAmount(nz(invoice.getBaseTotalAmount()));
        einvoice.setStatus(ISSUED);
        einvoice.setIssuedAt(LocalDateTime.now());
        einvoice.setIssuedBy(user == null ? null : user.id());
        einvoice.setRemark(request.remark());
        einvoiceMapper.insert(einvoice);
        return einvoice.getId();
    }

    @Transactional
    public void voidInvoice(Long id) {
        FinEinvoice einvoice = require(id);
        if (VOID.equals(einvoice.getStatus())) {
            throw BizException.conflict("电子发票已作废");
        }
        einvoice.setStatus(VOID);
        einvoiceMapper.updateById(einvoice);
    }

    private FinEinvoice require(Long id) {
        FinEinvoice einvoice = einvoiceMapper.selectById(id);
        if (einvoice == null) {
            throw BizException.notFound("电子发票不存在");
        }
        return einvoice;
    }

    private EinvoiceView toView(FinEinvoice item) {
        return new EinvoiceView(item.getId(), item.getInvoiceId(), item.getInvoiceNo(),
                item.getEinvoiceNo(), item.getBuyerName(), item.getBuyerTaxNo(),
                item.getSellerName(), item.getSellerTaxNo(), item.getCurrency(),
                item.getAmountExclTax(), item.getTaxAmount(), item.getTotalAmount(),
                item.getBaseTotalAmount(), item.getStatus(), item.getIssuedAt(),
                item.getRemark(), item.getCreatedAt());
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
