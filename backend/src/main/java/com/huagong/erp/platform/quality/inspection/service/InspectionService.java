package com.huagong.erp.platform.quality.inspection.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.number.service.NumberRuleService;
import com.huagong.erp.platform.quality.inspection.dto.InspectionQuery;
import com.huagong.erp.platform.quality.inspection.dto.InspectionRequest;
import com.huagong.erp.platform.quality.inspection.dto.InspectionView;
import com.huagong.erp.platform.quality.inspection.entity.QcInspection;
import com.huagong.erp.platform.quality.inspection.mapper.QcInspectionMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InspectionService {

    public static final String PENDING = "PENDING";
    public static final String PASSED = "PASSED";
    public static final String FAILED = "FAILED";

    private final QcInspectionMapper mapper;
    private final NumberRuleService numberRuleService;
    private final CompanyService companyService;
    private final SysUserMapper userMapper;
    private final com.huagong.erp.platform.inventory.batch.service.StockBatchService batchService;

    public PageResult<InspectionView> page(InspectionQuery query) {
        var wrapper = Wrappers.<QcInspection>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(QcInspection::getCode, keyword)
                    .or().like(QcInspection::getProductName, keyword)
                    .or().like(QcInspection::getBatchNo, keyword));
        }
        if (StringUtils.hasText(query.getInspectionType())) {
            wrapper.eq(QcInspection::getInspectionType, query.getInspectionType());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(QcInspection::getStatus, query.getStatus());
        }
        if (CompanyContext.get() != null) {
            companyService.assertAccess(CompanyContext.get());
            wrapper.eq(QcInspection::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(QcInspection::getCompanyId, allowed);
            }
        }
        wrapper.orderByDesc(QcInspection::getCreatedAt).orderByDesc(QcInspection::getId);
        Page<QcInspection> page = mapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(),
                page.getCurrent(), page.getSize());
    }

    public InspectionView view(Long id) {
        return toViews(List.of(require(id))).get(0);
    }

    @Transactional
    public Long create(InspectionRequest request) {
        QcInspection entity = new QcInspection();
        entity.setCode(StringUtils.hasText(request.code())
                ? request.code().trim() : numberRuleService.next("QUALITY"));
        apply(entity, request);
        entity.setStatus(PENDING);
        LoginUser current = CurrentUser.require();
        entity.setInspectorId(current.id());
        entity.setCompanyId(companyService.resolveForCreate(request.companyId()));
        mapper.insert(entity);
        syncBatchQuality(entity);
        return entity.getId();
    }

    @Transactional
    public void update(Long id, InspectionRequest request) {
        QcInspection entity = require(id);
        if (StringUtils.hasText(request.code())) {
            entity.setCode(request.code().trim());
        }
        apply(entity, request);
        String status = StringUtils.hasText(request.status()) ? request.status() : entity.getStatus();
        if (PASSED.equals(status) || FAILED.equals(status)) {
            entity.setStatus(status);
            entity.setInspectorId(CurrentUser.require().id());
            entity.setInspectedAt(LocalDateTime.now());
        } else if (PENDING.equals(status)) {
            entity.setStatus(PENDING);
            entity.setInspectedAt(null);
        }
        mapper.updateById(entity);
        syncBatchQuality(entity);
    }

    @Transactional
    public void delete(Long id) {
        QcInspection entity = require(id);
        mapper.deleteById(id);
        if (entity.getProductId() != null && StringUtils.hasText(entity.getBatchNo())) {
            batchService.updateQualityStatus(entity.getProductId(), entity.getBatchNo(), "RELEASED");
        }
    }

    /** Sync inspection conclusion onto existing stock batches so unqualified/hold stock cannot be shipped. */
    private void syncBatchQuality(QcInspection entity) {
        String qualityStatus = switch (entity.getStatus()) {
            case PASSED -> "RELEASED";
            case FAILED -> "REJECTED";
            default -> "HOLD";
        };
        batchService.updateQualityStatus(entity.getProductId(), entity.getBatchNo(), qualityStatus);
    }

    private void apply(QcInspection entity, InspectionRequest request) {
        BigDecimal quantity = request.quantity();
        if (quantity == null || quantity.signum() <= 0) {
            throw BizException.badRequest("检验数量必须大于 0");
        }
        BigDecimal sample = request.sampleSize();
        if (sample == null) {
            sample = suggestSampleSize(quantity);
        }
        if (sample.signum() <= 0 || sample.compareTo(quantity) > 0) {
            throw BizException.badRequest("抽样数量必须大于 0 且不超过检验数量");
        }
        BigDecimal aql = request.aql() == null ? new BigDecimal("1.5") : request.aql();
        if (aql.signum() < 0 || aql.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw BizException.badRequest("AQL 必须在 0 到 100 之间");
        }
        entity.setInspectionType(request.inspectionType());
        entity.setProductId(request.productId());
        entity.setProductName(request.productName());
        entity.setBatchNo(request.batchNo());
        entity.setSupplierId(request.supplierId());
        entity.setPurchaseOrderId(request.purchaseOrderId());
        entity.setQuantity(quantity);
        entity.setSampleSize(sample);
        entity.setAql(aql);
        entity.setAcceptanceNumber(sample.multiply(aql)
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN));
        entity.setConclusion(request.conclusion());
        entity.setRemark(request.remark());
        if (entity.getStatus() == null) {
            entity.setStatus(PENDING);
        }
    }

    /**
     * Simplified sampling rule used when the inspector does not supply a size:
     * ceil(sqrt(lot)), at least 2, never above the lot quantity.
     */
    private BigDecimal suggestSampleSize(BigDecimal quantity) {
        int value = (int) Math.ceil(Math.sqrt(quantity.doubleValue()));
        int sample = Math.min(quantity.intValue(), Math.max(2, value));
        return BigDecimal.valueOf(sample);
    }

    private QcInspection require(Long id) {
        QcInspection entity = mapper.selectById(id);
        if (entity == null) {
            throw BizException.notFound("质检单不存在");
        }
        return entity;
    }

    private List<InspectionView> toViews(List<QcInspection> entities) {
        if (entities.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = entities.stream().map(QcInspection::getInspectorId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> names = userIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId,
                                user -> StringUtils.hasText(user.getRealName())
                                        ? user.getRealName() : user.getUsername()));
        return entities.stream().map(entity -> new InspectionView(
                entity.getId(), entity.getCompanyId(), entity.getCode(),
                entity.getInspectionType(), entity.getProductId(), entity.getProductName(),
                entity.getBatchNo(), entity.getSupplierId(), entity.getPurchaseOrderId(),
                entity.getQuantity(), entity.getSampleSize(), entity.getAql(),
                entity.getAcceptanceNumber(), entity.getStatus(), entity.getInspectorId(),
                names.get(entity.getInspectorId()), entity.getInspectedAt(),
                entity.getConclusion(), entity.getRemark(), entity.getCreatedAt())).toList();
    }
}
