package com.huagong.erp.platform.inventory.serial.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.inventory.serial.entity.InvSerialNumber;
import com.huagong.erp.platform.inventory.serial.mapper.InvSerialNumberMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class SerialNumberService {

    public static final String IN_STOCK = "IN_STOCK";
    public static final String OUTBOUND = "OUTBOUND";
    private static final Pattern VALID = Pattern.compile("^[A-Za-z0-9._-]{1,100}$");

    private final InvSerialNumberMapper mapper;
    private final JdbcTemplate jdbc;
    private final CompanyService companyService;

    public String normalize(List<String> serialNos, BigDecimal quantity) {
        if (serialNos == null || serialNos.isEmpty()) {
            return null;
        }
        if (quantity == null || quantity.stripTrailingZeros().scale() > 0) {
            throw BizException.badRequest("序列号管理的产品数量必须为整数");
        }
        if (quantity.intValueExact() != serialNos.size()) {
            throw BizException.badRequest("序列号数量必须与数量一致");
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String raw : serialNos) {
            if (!StringUtils.hasText(raw)) {
                throw BizException.badRequest("序列号不能为空");
            }
            String value = raw.trim();
            if (!VALID.matcher(value).matches()) {
                throw BizException.badRequest("序列号格式不正确：" + value);
            }
            if (!unique.add(value)) {
                throw BizException.badRequest("序列号重复：" + value);
            }
        }
        return String.join(",", unique);
    }

    public static List<String> split(String text) {
        if (!StringUtils.hasText(text)) {
            return List.of();
        }
        return List.of(text.split(","));
    }

    @Transactional
    public void inbound(Long companyId, Long productId, Long warehouseId, String batchNo,
                        Long stockInId, List<String> serialNos) {
        if (serialNos == null || serialNos.isEmpty()) {
            return;
        }
        long tenant = TenantContext.getOrDefault();
        for (String serialNo : serialNos) {
            Long count = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM inv_serial_number
                    WHERE tenant_id = ? AND product_id = ? AND serial_no = ? AND deleted_at IS NULL
                    """, Long.class, tenant, productId, serialNo);
            if (count != null && count > 0) {
                throw BizException.conflict("序列号已存在：" + serialNo);
            }
            InvSerialNumber row = new InvSerialNumber();
            row.setCompanyId(companyId);
            row.setProductId(productId);
            row.setWarehouseId(warehouseId);
            row.setSerialNo(serialNo);
            row.setBatchNo(StringUtils.hasText(batchNo) ? batchNo : null);
            row.setStatus(IN_STOCK);
            row.setStockInId(stockInId);
            row.setInboundAt(LocalDateTime.now());
            mapper.insert(row);
        }
    }

    @Transactional
    public void outbound(Long productId, Long warehouseId, Long stockOutId, Long customerId,
                         List<String> serialNos) {
        if (serialNos == null || serialNos.isEmpty()) {
            return;
        }
        for (String serialNo : serialNos) {
            InvSerialNumber row = mapper.selectOne(Wrappers.<InvSerialNumber>lambdaQuery()
                    .eq(InvSerialNumber::getProductId, productId)
                    .eq(InvSerialNumber::getSerialNo, serialNo));
            if (row == null) {
                throw BizException.notFound("序列号不存在：" + serialNo);
            }
            if (!warehouseId.equals(row.getWarehouseId())) {
                throw BizException.badRequest("序列号不属于当前仓库：" + serialNo);
            }
            if (!IN_STOCK.equals(row.getStatus())) {
                throw BizException.conflict("序列号已出库：" + serialNo);
            }
            row.setStatus(OUTBOUND);
            row.setStockOutId(stockOutId);
            row.setCustomerId(customerId);
            row.setOutboundAt(LocalDateTime.now());
            mapper.updateById(row);
        }
    }

    /**
     * Marks the oldest in-stock serials as outbound for documents that do not
     * capture serial numbers per line (sales delivery, purchase return).
     */
    @Transactional
    public int outboundAuto(Long productId, Long warehouseId, Long bizId, Long customerId,
                            BigDecimal quantity) {
        int wanted = wholeUnits(quantity);
        if (wanted <= 0) {
            return 0;
        }
        List<InvSerialNumber> rows = mapper.selectList(Wrappers.<InvSerialNumber>lambdaQuery()
                .eq(InvSerialNumber::getProductId, productId)
                .eq(InvSerialNumber::getWarehouseId, warehouseId)
                .eq(InvSerialNumber::getStatus, IN_STOCK)
                .orderByAsc(InvSerialNumber::getInboundAt)
                .orderByAsc(InvSerialNumber::getId)
                .last("limit " + wanted));
        for (InvSerialNumber row : rows) {
            row.setStatus(OUTBOUND);
            row.setStockOutId(bizId);
            row.setCustomerId(customerId);
            row.setOutboundAt(LocalDateTime.now());
            mapper.updateById(row);
        }
        return rows.size();
    }

    /**
     * Returns up to {@code quantity} previously outbound serials to stock for a
     * sales return; used when the return line does not name serials.
     */
    @Transactional
    public int returnAuto(Long productId, Long warehouseId, Long customerId, BigDecimal quantity) {
        int wanted = wholeUnits(quantity);
        if (wanted <= 0) {
            return 0;
        }
        var query = Wrappers.<InvSerialNumber>lambdaQuery()
                .eq(InvSerialNumber::getProductId, productId)
                .eq(InvSerialNumber::getStatus, OUTBOUND)
                .orderByDesc(InvSerialNumber::getOutboundAt)
                .orderByDesc(InvSerialNumber::getId)
                .last("limit " + wanted);
        if (customerId != null) {
            query.eq(InvSerialNumber::getCustomerId, customerId);
        }
        List<InvSerialNumber> rows = mapper.selectList(query);
        for (InvSerialNumber row : rows) {
            row.setStatus(IN_STOCK);
            row.setWarehouseId(warehouseId);
            row.setInboundAt(LocalDateTime.now());
            row.setOutboundAt(null);
            row.setStockOutId(null);
            row.setCustomerId(null);
            mapper.updateById(row);
        }
        return rows.size();
    }

    private static int wholeUnits(BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0) {
            return 0;
        }
        BigDecimal truncated = quantity.setScale(0, java.math.RoundingMode.DOWN);
        return truncated.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0
                ? Integer.MAX_VALUE : truncated.intValue();
    }

    /**
     * Move serial numbers from one warehouse to another together with the
     * transfer document; serials must still be in stock at the source.
     */
    @Transactional
    public void transfer(Long productId, Long fromWarehouseId, Long toWarehouseId,
                         Long transferId, List<String> serialNos) {
        if (serialNos == null || serialNos.isEmpty()) {
            return;
        }
        for (String serialNo : serialNos) {
            InvSerialNumber row = mapper.selectOne(Wrappers.<InvSerialNumber>lambdaQuery()
                    .eq(InvSerialNumber::getProductId, productId)
                    .eq(InvSerialNumber::getSerialNo, serialNo));
            if (row == null) {
                throw BizException.notFound("序列号不存在：" + serialNo);
            }
            if (!IN_STOCK.equals(row.getStatus())) {
                throw BizException.conflict("序列号不在库：" + serialNo);
            }
            if (!fromWarehouseId.equals(row.getWarehouseId())) {
                throw BizException.badRequest("序列号不属于调出仓库：" + serialNo);
            }
            row.setWarehouseId(toWarehouseId);
            row.setTransferId(transferId);
            mapper.updateById(row);
        }
    }

    /**
     * Stocktake serial reconciliation: extra serials are added in stock, missing
     * serials are marked outbound with the stocktake as source.
     */
    @Transactional
    public void stocktakeReconcile(Long companyId, Long productId, Long warehouseId,
                                   Long stocktakeId, String batchNo, List<String> actualSerials) {
        if (actualSerials == null) {
            return;
        }
        List<InvSerialNumber> systemRows = mapper.selectList(
                Wrappers.<InvSerialNumber>lambdaQuery()
                        .eq(InvSerialNumber::getProductId, productId)
                        .eq(InvSerialNumber::getWarehouseId, warehouseId)
                        .eq(InvSerialNumber::getStatus, IN_STOCK));
        java.util.Set<String> actual = new LinkedHashSet<>(actualSerials);
        java.util.Set<String> system = systemRows.stream()
                .map(InvSerialNumber::getSerialNo).collect(java.util.stream.Collectors.toSet());
        for (InvSerialNumber row : systemRows) {
            if (!actual.contains(row.getSerialNo())) {
                row.setStatus(OUTBOUND);
                row.setStocktakeId(stocktakeId);
                row.setOutboundAt(LocalDateTime.now());
                mapper.updateById(row);
            }
        }
        for (String serialNo : actual) {
            if (system.contains(serialNo)) {
                continue;
            }
            InvSerialNumber existing = mapper.selectOne(Wrappers.<InvSerialNumber>lambdaQuery()
                    .eq(InvSerialNumber::getProductId, productId)
                    .eq(InvSerialNumber::getSerialNo, serialNo)
                    .last("limit 1"));
            if (existing != null) {
                existing.setCompanyId(companyId);
                existing.setWarehouseId(warehouseId);
                existing.setStatus(IN_STOCK);
                existing.setStocktakeId(stocktakeId);
                existing.setInboundAt(LocalDateTime.now());
                existing.setOutboundAt(null);
                if (StringUtils.hasText(batchNo)) {
                    existing.setBatchNo(batchNo);
                }
                mapper.updateById(existing);
                continue;
            }
            InvSerialNumber row = new InvSerialNumber();
            row.setCompanyId(companyId);
            row.setProductId(productId);
            row.setWarehouseId(warehouseId);
            row.setSerialNo(serialNo);
            row.setBatchNo(StringUtils.hasText(batchNo) ? batchNo : null);
            row.setStatus(IN_STOCK);
            row.setStocktakeId(stocktakeId);
            row.setInboundAt(LocalDateTime.now());
            mapper.insert(row);
        }
    }

    public SerialTrace trace(String serialNo, Long productId) {
        if (!StringUtils.hasText(serialNo)) {
            throw BizException.badRequest("序列号不能为空");
        }
        long tenant = TenantContext.getOrDefault();
        List<Object> args = new ArrayList<>();
        args.add(tenant);
        args.add(serialNo.trim());
        StringBuilder sql = new StringBuilder("""
                SELECT s.serial_no, s.status, s.batch_no, s.inbound_at, s.outbound_at,
                       p.code AS product_code, p.name AS product_name,
                       w.code AS warehouse_code, w.name AS warehouse_name,
                       si.code AS stock_in_code, si.biz_date AS stock_in_date,
                       so.code AS stock_out_code, so.biz_date AS stock_out_date,
                       cu.name AS customer_name
                FROM inv_serial_number s
                JOIN inv_product p ON p.id = s.product_id AND p.tenant_id = s.tenant_id
                JOIN inv_warehouse w ON w.id = s.warehouse_id AND w.tenant_id = s.tenant_id
                LEFT JOIN inv_stock_in si ON si.id = s.stock_in_id AND si.tenant_id = s.tenant_id
                LEFT JOIN inv_stock_out so ON so.id = s.stock_out_id AND so.tenant_id = s.tenant_id
                LEFT JOIN crm_customer cu ON cu.id = s.customer_id AND cu.tenant_id = s.tenant_id
                WHERE s.tenant_id = ? AND s.serial_no = ? AND s.deleted_at IS NULL
                """);
        if (productId != null) {
            sql.append(" AND s.product_id = ?");
            args.add(productId);
        }
        Set<Long> companies = visibleCompanies();
        if (companies != null) {
            if (companies.isEmpty()) {
                throw BizException.notFound("未找到该序列号");
            }
            sql.append(" AND s.company_id IN (")
                    .append(String.join(",", companies.stream().map(id -> "?").toList()))
                    .append(")");
            args.addAll(companies);
        }
        List<SerialTrace> rows = jdbc.query(sql.toString(), (rs, rowNum) -> new SerialTrace(
                rs.getString("serial_no"), rs.getString("status"), rs.getString("batch_no"),
                rs.getString("product_code"), rs.getString("product_name"),
                rs.getString("warehouse_code"), rs.getString("warehouse_name"),
                rs.getString("stock_in_code"), rs.getObject("stock_in_date", LocalDate.class),
                rs.getString("stock_out_code"), rs.getObject("stock_out_date", LocalDate.class),
                rs.getString("customer_name"),
                rs.getObject("inbound_at", LocalDateTime.class),
                rs.getObject("outbound_at", LocalDateTime.class)), args.toArray());
        if (rows.isEmpty()) {
            throw BizException.notFound("未找到该序列号");
        }
        return rows.get(0);
    }

    private Set<Long> visibleCompanies() {
        if (CompanyContext.get() != null) {
            return Set.of(CompanyContext.get());
        }
        return companyService.seesAllCompanies() ? null : companyService.accessibleCompanyIds();
    }

    public record SerialTrace(String serialNo, String status, String batchNo,
                              String productCode, String productName,
                              String warehouseCode, String warehouseName,
                              String stockInCode, LocalDate stockInDate,
                              String stockOutCode, LocalDate stockOutDate,
                              String customerName, LocalDateTime inboundAt,
                              LocalDateTime outboundAt) {
    }
}
