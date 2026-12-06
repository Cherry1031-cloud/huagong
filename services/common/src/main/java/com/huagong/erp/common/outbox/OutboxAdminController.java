package com.huagong.erp.common.outbox;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.ErrorCodes;
import com.huagong.erp.common.migration.ServiceSchemaAdmin;
import com.huagong.erp.common.tenant.TenantDataSourceFactory;
import com.huagong.erp.common.web.InternalTokenGuard;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Internal outbox backlog/dead-letter summary for alerting. */
@RestController
@RequestMapping("/internal/outbox")
public class OutboxAdminController {

    private final TenantDataSourceFactory factory;
    private final OutboxWriter writer;
    private final ServiceSchemaAdmin admin;
    private final InternalTokenGuard tokenGuard;
    private final String serviceName;

    public OutboxAdminController(TenantDataSourceFactory factory, OutboxWriter writer,
                                 ServiceSchemaAdmin admin, InternalTokenGuard tokenGuard) {
        this.factory = factory;
        this.writer = writer;
        this.admin = admin;
        this.tokenGuard = tokenGuard;
        this.serviceName = factory.properties().requireServiceName();
    }

    @org.springframework.web.bind.annotation.PostMapping("/retry")
    public ResponseEntity<ApiResult<Boolean>> retry(
            @org.springframework.web.bind.annotation.RequestParam long eventId,
            @org.springframework.web.bind.annotation.RequestHeader(
                    value = "X-Tenant-Id", required = false) Long tenantId,
            @org.springframework.web.bind.annotation.RequestHeader(
                    value = "X-Tenant-Isolation", required = false) String isolation,
            @org.springframework.web.bind.annotation.RequestHeader(
                    value = "X-Internal-Token", required = false) String token) {
        if (!tokenGuard.isValid(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResult.fail(ErrorCodes.UNAUTHORIZED, "内部令牌无效"));
        }
        if (tenantId == null) {
            return ResponseEntity.badRequest()
                    .body(ApiResult.fail(ErrorCodes.BAD_REQUEST, "缺少租户标识"));
        }
        JdbcTemplate jdbc = "SCHEMA".equalsIgnoreCase(isolation)
                ? new JdbcTemplate(factory.schemaDataSource(
                        factory.properties().schemaName(tenantId)))
                : new JdbcTemplate(factory.sharedDataSource());
        int updated = jdbc.update("UPDATE `" + writer.table() + "`"
                        + " SET status = 'PENDING', attempts = 0, last_error = NULL"
                        + " WHERE id = ? AND tenant_id = ? AND status = 'FAILED'",
                eventId, tenantId);
        return ResponseEntity.ok(ApiResult.success(updated > 0));
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResult<Map<String, Object>>> summary(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!tokenGuard.isValid(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResult.fail(ErrorCodes.UNAUTHORIZED, "内部令牌无效"));
        }
        Map<String, Long> statuses = new LinkedHashMap<>();
        List<Map<String, Object>> failed = new ArrayList<>();
        collect(new JdbcTemplate(factory.sharedDataSource()), statuses, failed);
        Pattern pattern = Pattern.compile("tenant_\\d+_" + Pattern.quote(serviceName));
        for (String schema : admin.schemas()) {
            if (!pattern.matcher(schema).matches()) {
                continue;
            }
            try {
                collect(new JdbcTemplate(factory.schemaDataSource(schema)), statuses, failed);
            } catch (RuntimeException ignored) {
                // Schema without an outbox table yet.
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("service", serviceName);
        result.put("statuses", statuses);
        result.put("failed", failed.size() > 50 ? failed.subList(0, 50) : failed);
        return ResponseEntity.ok(ApiResult.success(result));
    }

    private void collect(JdbcTemplate jdbc, Map<String, Long> statuses,
                         List<Map<String, Object>> failed) {
        try {
            jdbc.query("SELECT status, COUNT(*) AS total FROM `" + writer.table()
                            + "` GROUP BY status",
                    rs -> {
                        statuses.merge(rs.getString("status"), rs.getLong("total"), Long::sum);
                    });
            jdbc.query("""
                    SELECT id, tenant_id, event_type, attempts, last_error
                    FROM `%s` WHERE status = 'FAILED' ORDER BY id LIMIT 50
                    """.formatted(writer.table()),
                    rs -> {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("id", String.valueOf(rs.getLong("id")));
                        row.put("tenantId", rs.getLong("tenant_id"));
                        row.put("eventType", rs.getString("event_type"));
                        row.put("attempts", rs.getInt("attempts"));
                        row.put("lastError", rs.getString("last_error"));
                        failed.add(row);
                    });
        } catch (RuntimeException ignored) {
            // Outbox table not created in this database yet.
        }
    }
}
