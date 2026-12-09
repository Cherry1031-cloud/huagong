package com.huagong.erp.platform.quality.document;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.number.service.NumberRuleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/quality")
@RequiredArgsConstructor
public class QualityDocumentController {

    private final JdbcTemplate jdbc;
    private final NumberRuleService numberRuleService;

    public record CoaRequest(@NotNull Long lotId, @Size(max = 20000) String content) {
    }

    public record MsdsRequest(
            Long productId,
            @NotBlank @Size(max = 200) String productName,
            @NotBlank @Size(max = 20) String docVersion,
            @NotBlank @Size(max = 20000) String content,
            @Size(max = 20) String status
    ) {
    }

    @GetMapping("/coa")
    @RequiresPermission("qua:coa:query")
    public Result<PageResult<Map<String, Object>>> coaPage(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "20") int size) {
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ? AND deleted_at IS NULL");
        java.util.List<Object> args = new java.util.ArrayList<>();
        args.add(TenantContext.getOrDefault());
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (code LIKE ? OR product_name LIKE ? OR batch_no LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
            args.add(like);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM qc_coa" + where,
                Long.class, args.toArray());
        args.add(Math.min(Math.max(size, 1), 200));
        args.add((Math.max(current, 1) - 1) * Math.min(Math.max(size, 1), 200));
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, code, lot_id, product_name, batch_no, status, issued_at, created_at
                  FROM qc_coa
                """ + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?", args.toArray());
        return Result.success(new PageResult<>(rows, total == null ? 0 : total,
                Math.max(current, 1), Math.min(Math.max(size, 1), 200)));
    }

    @GetMapping("/coa/{id}")
    @RequiresPermission("qua:coa:query")
    public Result<Map<String, Object>> coa(@PathVariable Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT * FROM qc_coa WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, TenantContext.getOrDefault());
        if (rows.isEmpty()) {
            throw BizException.notFound("COA 不存在");
        }
        return Result.success(rows.get(0));
    }

    @PostMapping("/coa")
    @AuditLog(module = "quality", action = "coa-create")
    @RequiresPermission("qua:coa:manage")
    @Transactional
    public Result<String> createCoa(@Valid @RequestBody CoaRequest request) {
        List<Map<String, Object>> lots = jdbc.queryForList("""
                SELECT code, product_name, batch_no, quantity, sample_size, aql,
                       acceptance_number, status, conclusion
                  FROM qc_inspection WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.lotId(), TenantContext.getOrDefault());
        if (lots.isEmpty()) {
            throw BizException.notFound("质检单不存在");
        }
        Map<String, Object> lot = lots.get(0);
        String code = numberRuleService.next("COA");
        String content = request.content() == null || request.content().isBlank()
                ? defaultCoaContent(lot, code) : request.content();
        Long id = com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();
        jdbc.update("""
                INSERT INTO qc_coa (id, tenant_id, code, lot_id, product_name, batch_no, content)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.getOrDefault(), code, request.lotId(),
                lot.get("product_name"), lot.get("batch_no"), content);
        return Result.success(String.valueOf(id));
    }

    @PostMapping("/coa/{id}/issue")
    @AuditLog(module = "quality", action = "coa-issue")
    @RequiresPermission("qua:coa:manage")
    public Result<Void> issueCoa(@PathVariable Long id) {
        int updated = jdbc.update("""
                UPDATE qc_coa SET status = 'ISSUED', issued_at = NOW(3)
                 WHERE id = ? AND tenant_id = ? AND status = 'DRAFT' AND deleted_at IS NULL
                """, id, TenantContext.getOrDefault());
        if (updated == 0) {
            throw BizException.conflict("COA 不存在或已签发");
        }
        return Result.success();
    }

    @DeleteMapping("/coa/{id}")
    @AuditLog(module = "quality", action = "coa-delete")
    @RequiresPermission("qua:coa:manage")
    public Result<Void> deleteCoa(@PathVariable Long id) {
        jdbc.update("UPDATE qc_coa SET deleted_at = NOW(3) WHERE id = ? AND tenant_id = ?",
                id, TenantContext.getOrDefault());
        return Result.success();
    }

    @GetMapping("/msds")
    @RequiresPermission("qua:msds:query")
    public Result<List<Map<String, Object>>> msdsList(
            @RequestParam(required = false) String keyword) {
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ? AND deleted_at IS NULL");
        java.util.List<Object> args = new java.util.ArrayList<>();
        args.add(TenantContext.getOrDefault());
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (product_name LIKE ? OR doc_version LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
        }
        return Result.success(jdbc.queryForList("""
                SELECT id, product_id, product_name, doc_version, content, status, created_at
                  FROM qc_msds
                """ + where + " ORDER BY product_name, created_at DESC", args.toArray()));
    }

    @PostMapping("/msds")
    @AuditLog(module = "quality", action = "msds-create")
    @RequiresPermission("qua:msds:manage")
    public Result<String> createMsds(@Valid @RequestBody MsdsRequest request) {
        Long id = com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();
        jdbc.update("""
                INSERT INTO qc_msds (id, tenant_id, product_id, product_name, doc_version,
                    content, status)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.getOrDefault(), request.productId(),
                request.productName(), request.docVersion(), request.content(),
                request.status() == null ? "ACTIVE" : request.status());
        return Result.success(String.valueOf(id));
    }

    @PutMapping("/msds/{id}")
    @AuditLog(module = "quality", action = "msds-update")
    @RequiresPermission("qua:msds:manage")
    public Result<Void> updateMsds(@PathVariable Long id, @Valid @RequestBody MsdsRequest request) {
        int updated = jdbc.update("""
                UPDATE qc_msds SET product_id = ?, product_name = ?, doc_version = ?,
                    content = ?, status = ?
                 WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.productId(), request.productName(), request.docVersion(),
                request.content(), request.status() == null ? "ACTIVE" : request.status(),
                id, TenantContext.getOrDefault());
        if (updated == 0) {
            throw BizException.notFound("MSDS 不存在");
        }
        return Result.success();
    }

    @DeleteMapping("/msds/{id}")
    @AuditLog(module = "quality", action = "msds-delete")
    @RequiresPermission("qua:msds:manage")
    public Result<Void> deleteMsds(@PathVariable Long id) {
        jdbc.update("UPDATE qc_msds SET deleted_at = NOW(3) WHERE id = ? AND tenant_id = ?",
                id, TenantContext.getOrDefault());
        return Result.success();
    }

    private String defaultCoaContent(Map<String, Object> lot, String code) {
        return """
                <h2>Certificate of Analysis</h2>
                <p>COA 编号：%s</p>
                <p>产品：%s</p>
                <p>批次：%s</p>
                <p>检验数量：%s，抽样：%s，AQL：%s，允收数：%s</p>
                <p>检验结果：%s</p>
                <p>结论：%s</p>
                <p>签发时间：%s</p>
                """.formatted(code, lot.get("product_name"), lot.get("batch_no"),
                lot.get("quantity"), lot.get("sample_size"), lot.get("aql"),
                lot.get("acceptance_number"), lot.get("status"),
                lot.get("conclusion"), LocalDateTime.now()).trim();
    }
}
