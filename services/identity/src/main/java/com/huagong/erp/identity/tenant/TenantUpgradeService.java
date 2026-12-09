package com.huagong.erp.identity.tenant;

import com.huagong.erp.identity.TenantDescriptor;
import com.huagong.erp.identity.TenantRepository;
import com.huagong.erp.identity.auth.AuthException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Upgrades every SCHEMA tenant to the latest migration set, one tenant at a
 * time. Failures pause the tenant (status=0, which blocks login everywhere)
 * and are recorded in the ledger; rerunning the job retries them. The job is
 * idempotent: tenants already at the latest version are skipped.
 */
@Service
public class TenantUpgradeService {

    private static final Logger log = LoggerFactory.getLogger(TenantUpgradeService.class);

    private final TenantRepository tenants;
    private final TenantMigrationLedger ledger;
    private final TenantSchemaMigrator migrator;
    private final TenantMigrationProperties properties;
    private final ConcurrentHashMap<Long, ReentrantLock> locks = new ConcurrentHashMap<>();

    public TenantUpgradeService(TenantRepository tenants,
                                TenantMigrationLedger ledger,
                                TenantSchemaMigrator migrator,
                                TenantMigrationProperties properties) {
        this.tenants = tenants;
        this.ledger = ledger;
        this.migrator = migrator;
        this.properties = properties;
    }

    public TenantUpgradeResult upgradeOne(String code, boolean repair) {
        requireUpgradeEnabled();
        TenantDescriptor tenant = tenants.findByCode(code)
                .orElseThrow(() -> AuthException.notFound("租户不存在"));
        return upgradeTenant(tenant, repair);
    }

    /**
     * @param codes optional filter; empty/null scans all SCHEMA tenants.
     *              A filter keeps tests and targeted operations isolated.
     */
    public TenantUpgradeResult.Run upgradeAll(List<String> codes, boolean repair) {
        requireUpgradeEnabled();
        List<TenantUpgradeResult> results = new ArrayList<>();
        if (codes != null && !codes.isEmpty()) {
            for (String code : codes) {
                TenantDescriptor tenant = tenants.findByCode(code).orElse(null);
                if (tenant == null) {
                    results.add(new TenantUpgradeResult(code, TenantUpgradeResult.FAILED,
                            null, null, 0, 0, "租户不存在"));
                    continue;
                }
                results.add(runOne(tenant, repair));
            }
        } else {
            for (TenantDescriptor tenant : tenants.findAll()) {
                if (isIndependent(tenant.isolationMode())) {
                    results.add(runOne(tenant, repair));
                }
            }
        }
        int upgraded = count(results, TenantUpgradeResult.UPGRADED);
        int skipped = count(results, TenantUpgradeResult.SKIPPED);
        int failed = count(results, TenantUpgradeResult.FAILED);
        return new TenantUpgradeResult.Run(results.size(), upgraded, skipped, failed, results);
    }

    public TenantMigrationStatusView status(String code) {
        TenantDescriptor tenant = tenants.findByCode(code)
                .orElseThrow(() -> AuthException.notFound("租户不存在"));
        return toStatus(tenant);
    }

    public List<TenantMigrationStatusView> statuses() {
        return tenants.findAll().stream().map(this::toStatus).toList();
    }

    private TenantUpgradeResult runOne(TenantDescriptor tenant, boolean repair) {
        try {
            return upgradeTenant(tenant, repair);
        } catch (TenantProvisioningException | AuthException ex) {
            return new TenantUpgradeResult(tenant.code(), TenantUpgradeResult.FAILED,
                    null, null, 0, 0, ex.getMessage());
        }
    }

    private TenantUpgradeResult upgradeTenant(TenantDescriptor tenant, boolean repair) {
        if (!isIndependent(tenant.isolationMode())
                || tenant.dbName() == null || tenant.dbName().isBlank()) {
            throw AuthException.conflict("只有 SCHEMA/DATABASE 租户支持升级");
        }
        String schema = tenant.dbName();
        ReentrantLock lock = locks.computeIfAbsent(tenant.id(), ignored -> new ReentrantLock());
        lock.lock();
        try {
            TenantMigrationRecord before = ledger.find(tenant.id()).orElse(null);
            ledger.markRunning(tenant.id(), tenant.code(), schema,
                    before == null ? null : before.targetVersion());

            if (repair) {
                migrator.repair(schema);
            }

            int pending = 0;
            int failedMigrations = 0;
            String fromVersion = null;
            try {
                TenantSchemaMigrator.SchemaState state = migrator.inspect(schema);
                pending = state.pendingMigrations();
                failedMigrations = state.failedMigrations();
                fromVersion = state.currentVersion();
                ledger.setTargetVersion(tenant.id(), state.latestVersion());
                if (failedMigrations > 0) {
                    throw new IllegalStateException(
                            "存在失败的迁移记录，请使用 repair=true 后重试");
                }
                if (pending == 0) {
                    ledger.markSuccess(tenant.id(), state.currentVersion(), state.latestVersion());
                    resumeIfPaused(tenant);
                    return new TenantUpgradeResult(tenant.code(), TenantUpgradeResult.SKIPPED,
                            fromVersion, state.currentVersion(), 0, 0, "已是最新版本");
                }
                TenantSchemaMigrator.MigrationOutcome outcome = migrator.migrate(schema);
                ledger.markSuccess(tenant.id(), outcome.version(), state.latestVersion());
                resumeIfPaused(tenant);
                log.info("tenant {} upgraded from {} to {} ({} migrations)",
                        tenant.code(), fromVersion, outcome.version(), outcome.executedMigrations());
                return new TenantUpgradeResult(tenant.code(), TenantUpgradeResult.UPGRADED,
                        fromVersion, outcome.version(), pending, outcome.executedMigrations(), "升级成功");
            } catch (RuntimeException ex) {
                pauseTenant(tenant);
                ledger.markFailed(tenant.id(), tenant.code(), schema, ex.getMessage(),
                        pending + failedMigrations);
                throw new TenantProvisioningException("upgrade",
                        "租户升级失败，已暂停该租户登录（" + tenant.code() + "）", ex);
            }
        } finally {
            lock.unlock();
        }
    }

    private void pauseTenant(TenantDescriptor tenant) {
        TenantDescriptor current = tenants.findById(tenant.id()).orElse(tenant);
        if (current.status() == 1) {
            tenants.updateStatus(tenant.id(), 0);
            ledger.markPaused(tenant.id(), true);
            log.error("tenant {} paused after failed schema upgrade", tenant.code());
        }
        // If the tenant is already disabled, leave paused_by_migration as is:
        // it may be true from an earlier failed attempt and must survive a
        // second failure so a later successful retry can reactivate it.
    }

    private void resumeIfPaused(TenantDescriptor tenant) {
        TenantMigrationRecord record = ledger.find(tenant.id()).orElse(null);
        if (record != null && record.pausedByMigration()) {
            tenants.updateStatus(tenant.id(), 1);
            ledger.markPaused(tenant.id(), false);
            log.info("tenant {} resumed after successful schema upgrade", tenant.code());
        }
    }

    private boolean isIndependent(String mode) {
        return "SCHEMA".equals(mode) || "DATABASE".equals(mode);
    }

    private TenantMigrationStatusView toStatus(TenantDescriptor tenant) {
        TenantMigrationRecord record = ledger.find(tenant.id()).orElse(null);
        String liveVersion = null;
        Integer livePending = null;
        Integer liveFailed = null;
        String liveError = null;
        if (isIndependent(tenant.isolationMode())
                && tenant.dbName() != null && !tenant.dbName().isBlank()) {
            try {
                TenantSchemaMigrator.SchemaState state = migrator.inspect(tenant.dbName());
                liveVersion = state.currentVersion();
                livePending = state.pendingMigrations();
                liveFailed = state.failedMigrations();
            } catch (RuntimeException ex) {
                liveError = ex.getMessage();
            }
        }
        return new TenantMigrationStatusView(
                tenant.id(), tenant.code(), tenant.name(), tenant.isolationMode(), tenant.dbName(),
                tenant.status(),
                record == null ? null : record.status(),
                record == null ? null : record.currentVersion(),
                record == null ? null : record.targetVersion(),
                record == null ? 0 : record.pendingCount(),
                record == null ? 0 : record.attempts(),
                record == null ? null : record.lastError(),
                record != null && record.pausedByMigration(),
                record == null ? null : record.lastStartedAt(),
                record == null ? null : record.lastFinishedAt(),
                liveVersion, livePending, liveFailed, liveError);
    }

    private void requireUpgradeEnabled() {
        if (!properties.upgradeEnabled()) {
            throw AuthException.forbidden("租户 Schema 升级未启用");
        }
    }

    private static int count(List<TenantUpgradeResult> results, String status) {
        return (int) results.stream().filter(result -> status.equals(result.status())).count();
    }
}
