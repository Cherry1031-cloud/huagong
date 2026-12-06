package com.huagong.erp.quality;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.outbox.OutboxWriter;
import com.huagong.erp.common.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class QualityService {

    private static final List<String> INSPECTION_TYPES =
            List.of("INCOMING", "PROCESS", "OUTGOING");

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final OutboxWriter outbox;
    private final ObjectMapper json;

    public QualityService(JdbcTemplate jdbc, IdGenerator ids, OutboxWriter outbox,
                          ObjectMapper json) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.outbox = outbox;
        this.json = json;
    }

    // -------------------------------------------------------------- inspections

    public PageResult<QualityDtos.InspectionView> inspections(QualityQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (code LIKE :keyword OR product_name LIKE :keyword"
                    + " OR batch_no LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM qc_inspection_lot" + where,
                params, Long.class);
        List<QualityDtos.InspectionView> records = named.query(
                "SELECT * FROM qc_inspection_lot" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> inspectionRow(rs, List.of()));
        return new PageResult<>(records, total == null ? 0 : total,
                query.getPage(), query.getSize());
    }

    public QualityDtos.InspectionView inspection(long id) {
        List<QualityDtos.InspectionItemView> items = jdbc.query(
                "SELECT * FROM qc_inspection_item WHERE tenant_id = ? AND lot_id = ?"
                        + " ORDER BY id",
                (rs, rowNum) -> new QualityDtos.InspectionItemView(
                        String.valueOf(rs.getLong("id")), rs.getString("item_name"),
                        rs.getString("standard"), rs.getString("result_value"),
                        rs.getString("conclusion"), rs.getString("remark")),
                TenantContext.tenantId(), id);
        return jdbc.query("SELECT * FROM qc_inspection_lot"
                        + " WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL",
                (rs, rowNum) -> inspectionRow(rs, items),
                id, TenantContext.tenantId()).stream().findFirst()
                .orElseThrow(() -> BizException.notFound("质检单不存在"));
    }

    @Transactional
    public long createInspection(QualityDtos.InspectionRequest request) {
        String type = request.inspectionType().trim().toUpperCase(Locale.ROOT);
        if (!INSPECTION_TYPES.contains(type)) {
            throw BizException.badRequest("质检类型必须为 INCOMING/PROCESS/OUTGOING");
        }
        long id = ids.next();
        jdbc.update("""
                INSERT INTO qc_inspection_lot
                    (id, tenant_id, code, inspection_type, product_id, product_name,
                     batch_no, supplier_id, purchase_order_id, quantity, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?)
                """, id, TenantContext.tenantId(), "QC" + id, type, request.productId(),
                request.productName(), request.batchNo(), request.supplierId(),
                request.purchaseOrderId(), nz(request.quantity()), request.remark());
        event("INSPECTION", id, "inspection.created", Map.of(
                "id", String.valueOf(id), "type", type));
        return id;
    }

    @Transactional
    public void saveInspectionItems(long id, QualityDtos.InspectionItemsRequest request) {
        requirePendingInspection(id);
        for (QualityDtos.InspectionItemRequest item : request.items()) {
            String conclusion = item.conclusion().trim().toUpperCase(Locale.ROOT);
            if (!"PASS".equals(conclusion) && !"FAIL".equals(conclusion)) {
                throw BizException.badRequest("质检项结论必须为 PASS/FAIL");
            }
        }
        jdbc.update("DELETE FROM qc_inspection_item WHERE tenant_id = ? AND lot_id = ?",
                TenantContext.tenantId(), id);
        for (QualityDtos.InspectionItemRequest item : request.items()) {
            jdbc.update("""
                    INSERT INTO qc_inspection_item
                        (id, tenant_id, lot_id, item_name, standard, result_value,
                         conclusion, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), id, item.itemName(),
                    item.standard(), item.resultValue(),
                    item.conclusion().trim().toUpperCase(Locale.ROOT), item.remark());
        }
        jdbc.update("UPDATE qc_inspection_lot SET conclusion = ?, updated_at = NOW(3)"
                + " WHERE id = ? AND tenant_id = ?", request.conclusion(), id,
                TenantContext.tenantId());
    }

    @Transactional
    public void completeInspection(long id) {
        requirePendingInspection(id);
        List<String> conclusions = jdbc.queryForList(
                "SELECT conclusion FROM qc_inspection_item WHERE tenant_id = ? AND lot_id = ?",
                String.class, TenantContext.tenantId(), id);
        if (conclusions.isEmpty()) {
            throw BizException.badRequest("请先录入质检项");
        }
        String status = conclusions.stream().anyMatch("FAIL"::equals) ? "FAILED" : "PASSED";
        int updated = jdbc.update("""
                UPDATE qc_inspection_lot SET status = ?, inspector_id = ?,
                    inspected_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = 'PENDING'
                """, status, TenantContext.userId(), id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.conflict("质检单状态已变化，请刷新");
        }
        event("INSPECTION", id, "inspection.completed", Map.of(
                "id", String.valueOf(id), "status", status));
    }

    private void requirePendingInspection(long id) {
        List<String> status = jdbc.queryForList(
                "SELECT status FROM qc_inspection_lot"
                        + " WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL",
                String.class, id, TenantContext.tenantId());
        if (status.isEmpty()) {
            throw BizException.notFound("质检单不存在");
        }
        if (!"PENDING".equals(status.get(0))) {
            throw BizException.conflict("质检单已完结");
        }
    }

    // --------------------------------------------------------------------- COA

    public PageResult<QualityDtos.CoaView> coas(QualityQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (code LIKE :keyword OR product_name LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM qc_coa" + where,
                params, Long.class);
        List<QualityDtos.CoaView> records = named.query("SELECT * FROM qc_coa" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> coaRow(rs));
        return new PageResult<>(records, total == null ? 0 : total,
                query.getPage(), query.getSize());
    }

    public QualityDtos.CoaView coa(long id) {
        return jdbc.query("SELECT * FROM qc_coa"
                        + " WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL",
                (rs, rowNum) -> coaRow(rs), id, TenantContext.tenantId())
                .stream().findFirst()
                .orElseThrow(() -> BizException.notFound("COA 不存在"));
    }

    @Transactional
    public long createCoa(QualityDtos.CoaRequest request) {
        List<InspectionRecord> lots = jdbc.query(
                "SELECT id, status, product_name, batch_no FROM qc_inspection_lot"
                        + " WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL",
                (rs, rowNum) -> new InspectionRecord(rs.getLong("id"),
                        rs.getString("status"), rs.getString("product_name"),
                        rs.getString("batch_no")),
                request.lotId(), TenantContext.tenantId());
        if (lots.isEmpty()) {
            throw BizException.notFound("质检单不存在");
        }
        InspectionRecord lot = lots.get(0);
        if (!"PASSED".equals(lot.status())) {
            throw BizException.conflict("只有质检合格的单据可以出具 COA");
        }
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM qc_coa"
                        + " WHERE tenant_id = ? AND code = ?",
                Integer.class, TenantContext.tenantId(), request.code());
        if (existing != null && existing > 0) {
            throw BizException.conflict("COA 编号已存在");
        }
        long id = ids.next();
        jdbc.update("""
                INSERT INTO qc_coa
                    (id, tenant_id, lot_id, code, product_name, batch_no, content, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT')
                """, id, TenantContext.tenantId(), lot.id(), request.code(),
                lot.productName(), lot.batchNo(), request.content());
        event("COA", id, "coa.created", Map.of(
                "id", String.valueOf(id), "lotId", String.valueOf(lot.id())));
        return id;
    }

    @Transactional
    public void issueCoa(long id) {
        int updated = jdbc.update("""
                UPDATE qc_coa SET status = 'ISSUED', issued_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = 'DRAFT' AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.conflict("COA 状态不允许签发");
        }
        event("COA", id, "coa.issued", Map.of("id", String.valueOf(id)));
    }

    // -------------------------------------------------------------------- MSDS

    public PageResult<QualityDtos.MsdsView> msdsList(QualityQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND product_name LIKE :keyword");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM qc_msds" + where,
                params, Long.class);
        List<QualityDtos.MsdsView> records = named.query("SELECT * FROM qc_msds" + where
                        + " ORDER BY product_name, version DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> msdsRow(rs));
        return new PageResult<>(records, total == null ? 0 : total,
                query.getPage(), query.getSize());
    }

    @Transactional
    public long createMsds(QualityDtos.MsdsRequest request) {
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM qc_msds"
                        + " WHERE tenant_id = ? AND product_name = ? AND version = ?",
                Integer.class, TenantContext.tenantId(), request.productName(),
                request.version());
        if (existing != null && existing > 0) {
            throw BizException.conflict("该产品版本的 MSDS 已存在");
        }
        long id = ids.next();
        jdbc.update("""
                INSERT INTO qc_msds
                    (id, tenant_id, product_id, product_name, version, content, status)
                VALUES (?, ?, ?, ?, ?, ?, 'DRAFT')
                """, id, TenantContext.tenantId(), request.productId(),
                request.productName(), request.version(), request.content());
        event("MSDS", id, "msds.created", Map.of("id", String.valueOf(id)));
        return id;
    }

    @Transactional
    public void updateMsds(long id, QualityDtos.MsdsRequest request) {
        int updated = jdbc.update("""
                UPDATE qc_msds SET product_id = ?, product_name = ?, version = ?,
                    content = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = 'DRAFT' AND deleted_at IS NULL
                """, request.productId(), request.productName(), request.version(),
                request.content(), id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.conflict("只有草稿 MSDS 可以修改");
        }
    }

    @Transactional
    public void publishMsds(long id) {
        int updated = jdbc.update("""
                UPDATE qc_msds SET status = 'PUBLISHED', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = 'DRAFT' AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.conflict("MSDS 状态不允许发布");
        }
        event("MSDS", id, "msds.published", Map.of("id", String.valueOf(id)));
    }

    // --------------------------------------------------- hazardous credentials

    public PageResult<QualityDtos.HazardCredentialView> hazardCredentials(QualityQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (holder_name LIKE :keyword OR license_no LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        if (query.getExpiringDays() != null) {
            where.append(" AND valid_to IS NOT NULL AND valid_to <= :deadline");
            params.addValue("deadline", LocalDate.now().plusDays(
                    Math.max(query.getExpiringDays(), 0)));
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM qc_hazard_credential" + where,
                params, Long.class);
        LocalDate today = LocalDate.now();
        List<QualityDtos.HazardCredentialView> records = named.query(
                "SELECT * FROM qc_hazard_credential" + where
                        + " ORDER BY valid_to, id LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> {
                    LocalDate validTo = rs.getObject("valid_to", LocalDate.class);
                    long days = validTo == null ? -1
                            : java.time.temporal.ChronoUnit.DAYS.between(today, validTo);
                    return new QualityDtos.HazardCredentialView(
                            String.valueOf(rs.getLong("id")), rs.getString("holder_name"),
                            rs.getString("credential_type"), rs.getString("license_no"),
                            rs.getObject("valid_from", LocalDate.class), validTo,
                            rs.getString("status"), days, days >= 0 && days <= 30,
                            rs.getString("remark"),
                            rs.getObject("created_at", LocalDateTime.class));
                });
        return new PageResult<>(records, total == null ? 0 : total,
                query.getPage(), query.getSize());
    }

    @Transactional
    public long createHazardCredential(QualityDtos.HazardCredentialRequest request) {
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM qc_hazard_credential"
                        + " WHERE tenant_id = ? AND license_no = ?",
                Integer.class, TenantContext.tenantId(), request.licenseNo());
        if (existing != null && existing > 0) {
            throw BizException.conflict("危化品资质证书编号已存在");
        }
        long id = ids.next();
        jdbc.update("""
                INSERT INTO qc_hazard_credential
                    (id, tenant_id, holder_name, credential_type, license_no,
                     valid_from, valid_to, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), request.holderName(),
                request.credentialType(), request.licenseNo(), request.validFrom(),
                request.validTo(), StringUtils.hasText(request.status())
                        ? request.status() : "VALID", request.remark());
        event("HAZARD_CREDENTIAL", id, "hazard_credential.created", Map.of(
                "id", String.valueOf(id), "licenseNo", request.licenseNo()));
        return id;
    }

    @Transactional
    public void updateHazardCredential(long id,
                                       QualityDtos.HazardCredentialRequest request) {
        int updated = jdbc.update("""
                UPDATE qc_hazard_credential SET holder_name = ?, credential_type = ?,
                    license_no = ?, valid_from = ?, valid_to = ?, status = ?, remark = ?,
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.holderName(), request.credentialType(), request.licenseNo(),
                request.validFrom(), request.validTo(),
                StringUtils.hasText(request.status()) ? request.status() : "VALID",
                request.remark(), id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("危化品资质不存在");
        }
    }

    // ----------------------------------------------------------------- helpers

    private QualityDtos.InspectionView inspectionRow(java.sql.ResultSet rs,
                                                     List<QualityDtos.InspectionItemView> items)
            throws java.sql.SQLException {
        return new QualityDtos.InspectionView(
                String.valueOf(rs.getLong("id")), rs.getString("code"),
                rs.getString("inspection_type"),
                rs.getObject("product_id") == null ? null
                        : String.valueOf(rs.getLong("product_id")),
                rs.getString("product_name"), rs.getString("batch_no"),
                rs.getObject("supplier_id") == null ? null
                        : String.valueOf(rs.getLong("supplier_id")),
                rs.getObject("purchase_order_id") == null ? null
                        : String.valueOf(rs.getLong("purchase_order_id")),
                rs.getBigDecimal("quantity"), rs.getString("status"),
                rs.getObject("inspector_id") == null ? null
                        : String.valueOf(rs.getLong("inspector_id")),
                rs.getObject("inspected_at", LocalDateTime.class),
                rs.getString("conclusion"), rs.getString("remark"),
                rs.getObject("created_at", LocalDateTime.class), items);
    }

    private QualityDtos.CoaView coaRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new QualityDtos.CoaView(
                String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("lot_id")),
                rs.getString("code"), rs.getString("product_name"),
                rs.getString("batch_no"), rs.getString("content"), rs.getString("status"),
                rs.getObject("issued_at", LocalDateTime.class),
                rs.getObject("created_at", LocalDateTime.class));
    }

    private QualityDtos.MsdsView msdsRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new QualityDtos.MsdsView(
                String.valueOf(rs.getLong("id")),
                rs.getObject("product_id") == null ? null
                        : String.valueOf(rs.getLong("product_id")),
                rs.getString("product_name"), rs.getString("version"),
                rs.getString("content"), rs.getString("status"),
                rs.getObject("created_at", LocalDateTime.class),
                rs.getObject("updated_at", LocalDateTime.class));
    }

    private MapSqlParameterSource params(QualityQuery query) {
        return new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
    }

    private void event(String aggregateType, long id, String eventType, Map<?, ?> payload) {
        outbox.append(aggregateType, String.valueOf(id), eventType,
                json.writeValueAsString(payload));
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private record InspectionRecord(long id, String status, String productName,
                                    String batchNo) {
    }
}
