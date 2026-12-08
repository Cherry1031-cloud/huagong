package com.huagong.erp.approval;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Operations view and manual replay for persisted decision callbacks. */
@RestController
@RequestMapping("/api/v1/approval/decision-callbacks")
public class DecisionCallbackAdminController {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public DecisionCallbackAdminController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
    }

    @GetMapping
    public ApiResult<PageResult<CallbackView>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status) {
        requireAdmin();
        int current = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), 200);
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", pageSize)
                .addValue("offset", (current - 1) * pageSize);
        String where = " WHERE tenant_id = :tenantId";
        if (StringUtils.hasText(status)) {
            where += " AND status = :status";
            params.addValue("status", status.trim().toUpperCase());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM appr_decision_callback" + where,
                params, Long.class);
        List<CallbackView> records = named.query("""
                SELECT * FROM appr_decision_callback
                """ + where + " ORDER BY updated_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> new CallbackView(
                        String.valueOf(rs.getLong("id")),
                        String.valueOf(rs.getLong("instance_id")),
                        rs.getString("biz_type"),
                        rs.getObject("biz_id") == null ? null
                                : String.valueOf(rs.getLong("biz_id")),
                        rs.getString("biz_no"),
                        rs.getInt("approved") == 1,
                        rs.getString("status"),
                        rs.getInt("attempts"),
                        rs.getObject("next_attempt_at", LocalDateTime.class),
                        rs.getString("last_error"),
                        rs.getObject("updated_at", LocalDateTime.class)));
        return ApiResult.success(new PageResult<>(records, total == null ? 0 : total,
                current, pageSize));
    }

    @GetMapping("/summary")
    public ApiResult<Map<String, Object>> summary() {
        requireAdmin();
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("PENDING", 0L);
        counts.put("SENDING", 0L);
        counts.put("SENT", 0L);
        counts.put("FAILED", 0L);
        jdbc.query("""
                SELECT status, COUNT(*) AS total
                FROM appr_decision_callback
                WHERE tenant_id = ?
                GROUP BY status
                """, rs -> {
            counts.put(rs.getString("status"), rs.getLong("total"));
        }, TenantContext.tenantId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("counts", counts);
        result.put("failed", counts.get("FAILED"));
        result.put("pending", counts.get("PENDING") + counts.get("SENDING"));
        result.put("healthy", counts.get("FAILED") == 0);
        return ApiResult.success(result);
    }

    @PostMapping("/{id}/retry")
    public ApiResult<Void> retry(@PathVariable long id) {
        requireAdmin();
        int updated = jdbc.update("""
                UPDATE appr_decision_callback
                   SET status = 'PENDING', attempts = 0, next_attempt_at = NOW(3),
                       last_error = NULL, updated_at = NOW(3)
                 WHERE id = ? AND tenant_id = ? AND status = 'FAILED'
                """, id, TenantContext.tenantId());
        if (updated == 0) {
            throw com.huagong.erp.common.api.BizException.conflict("只有 FAILED 回调可以重放");
        }
        return ApiResult.success();
    }

    private void requireAdmin() {
        if (!TenantContext.require().roles().contains("R_SUPER")) {
            throw com.huagong.erp.common.api.BizException.forbidden("只有管理员可以管理回调");
        }
    }

    public record CallbackView(String id, String instanceId, String bizType, String bizId,
                               String bizNo, boolean approved, String status, int attempts,
                               LocalDateTime nextAttemptAt, String lastError,
                               LocalDateTime updatedAt) {
    }
}
