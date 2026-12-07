# Kubernetes / 阿里云 ACK 部署约定

目标架构见 `docs/architecture/target-platform.md`，决策见
`docs/adr/0003-microservices-schema-per-tenant.md`。

## 集群

- 阿里云 ACK 托管版
- 命名空间：`huagong-dev`、`huagong-test`、`huagong-prod`
- 入口：ALB Ingress Controller
- 镜像仓库：ACR，每个服务独立仓库
- 数据库：RDS MySQL（多可用区），不部署在 K8s
- 缓存：云 Redis
- 文件：OSS

## 每个服务的标准资源

```text
Deployment      副本数、滚动更新、探针、资源限制
Service         ClusterIP
HPA             CPU/QPS 扩缩容
PDB             最小可用副本
ConfigMap       非敏感配置
Secret          数据库密码、JWT 公钥、第三方密钥
ServiceAccount  RBAC
NetworkPolicy   只允许网关/必要服务访问
```

## 镜像命名

```text
registry.cn-beijing.aliyuncs.com/huagong/gateway:<git-sha>
registry.cn-beijing.aliyuncs.com/huagong/identity:<git-sha>
registry.cn-beijing.aliyuncs.com/huagong/crm:<git-sha>
...
```

一个服务一个镜像，一个服务一个版本，不再整体重打。

## 发布

- CI：测试 → 构建镜像 → 扫描 → 推送 ACR
- CD：Argo CD 同步环境仓库
- 生产：滚动更新 + 金丝雀
- 回滚：按服务回滚到上一个镜像 tag

## identity 原生登录启用前置条件

原生登录已实现但默认关闭（`IDENTITY_NATIVE_AUTH_ENABLED=false`、
`GATEWAY_AUTH_NATIVE_ENABLED=false`）。正式切换前，identity Deployment 需要补齐：

```text
JWT_SECRET          与 gateway/backend 相同的密钥（见 huagong-secrets/jwt-secret）
MFA_SECRET_KEYS     与 backend 相同的 TOTP 密钥轮换列表
REDIS_HOST/PORT     云 Redis，多副本共享 refresh 黑名单与登录限流
```

同时确认 NetworkPolicy 允许 identity 访问 Redis 端口，再打开两个开关。
其余 `/api/v1/auth/**`（getUserInfo、profile、MFA 绑定、WebAuthn）仍由
identity 代理到 backend，可整段回滚。

## 租户 Schema

- 每个租户一个 database（`tenant_<tenantId>`）
- 迁移任务按租户执行；迁移脚本已打入 identity 镜像
- 新租户开通时自动建库、执行迁移、初始化数据
- 备份按租户或按实例策略
- 大客户可切换到独立 RDS 实例；控制面只改 DSN 引用

### 开通启用前置条件

`IDENTITY_TENANT_PROVISIONING_ENABLED` 默认 false。开启前：

```text
IDENTITY_TENANT_PROVISIONING_ENABLED=true
TENANT_DB_URL_TEMPLATE=jdbc:mysql://<rds-host>:3306/%s?...
TENANT_DB_USERNAME / TENANT_DB_PASSWORD   需要 CREATE/DROP DATABASE 权限
TENANT_BACKUP_RETENTION_DAYS=7
```

- identity 镜像必须从仓库根目录构建（包含 `backend/.../db/migration`），
  CI 已按此处理
- 数据库账号需要对新建租户 Schema 具备 DDL/DML 权限；建议限定到
  `tenant_%` 前缀
- 租户备份是同实例内 Schema 快照，整实例/异地备份仍由 `deploy/backup.sh`
  负责
- 当前 NetworkPolicy 只允许 gateway 访问 identity；若由旧单体调用
  `/internal/tenants/**`，需要增加 backend → identity:8080 的入站规则

### 升级与存量迁移

Phase 3a 的开关默认全部关闭：

```text
IDENTITY_TENANT_UPGRADE_ENABLED=false
IDENTITY_SHARED_MIGRATION_ENABLED=false
IDENTITY_SHARED_MIGRATION_APPLY_ENABLED=false
TENANT_SHARED_SOURCE_SCHEMA=          # 空=SELECT DATABASE()
```

- 控制面账号需要 `sys_tenant_migration` 的建表权限（identity 启动时
  `CREATE TABLE IF NOT EXISTS`），或由 DBA 预先建表
- 存量迁移期间租户库账号需要共享库的 SELECT 权限，用于跨 Schema
  `INSERT ... SELECT`
- 升级作业建议用 K8s CronJob 调用
  `POST /internal/tenants/upgrade`，失败租户留在台账中等待重试
- 存量迁移默认 dry-run；实际执行前需停写并打开两个开关，切换/回滚细节见
  `docs/architecture/tenant-schema-routing.md`

## 业务服务（Phase 4+）

- 每个服务独立镜像、独立 Deployment/Service/HPA/PDB/NetworkPolicy
- 构建上下文为仓库根目录（依赖 `services/common`）
- 默认只接收网关流量；事件消费打开后，sales → finance/inventory、
  purchase → inventory 的 8080 已在 NetworkPolicy 放行
- 事件路由默认空：`SALES_OUTBOX_ROUTES`、`PURCHASE_OUTBOX_ROUTES`，启用前先
  部署消费方并验证 `/internal/events`

已拆分：

```text
crm        deploy/k8s/base/crm.yaml         GATEWAY_CRM_ENABLED=false
sales      deploy/k8s/base/sales.yaml       GATEWAY_SALES_ENABLED=false
inventory  deploy/k8s/base/inventory.yaml   GATEWAY_INVENTORY_ENABLED=false
purchase   deploy/k8s/base/purchase.yaml    GATEWAY_PURCHASE_ENABLED=false
finance    deploy/k8s/base/finance.yaml     GATEWAY_FINANCE_ENABLED=false
hr         deploy/k8s/base/hr.yaml          GATEWAY_HR_ENABLED=false
approval   deploy/k8s/base/approval.yaml    GATEWAY_APPROVAL_ENABLED=false
quality    deploy/k8s/base/quality.yaml     GATEWAY_QUALITY_ENABLED=false
manufacturing deploy/k8s/base/manufacturing.yaml GATEWAY_MANUFACTURING_ENABLED=false
```

CRM 运行所需 Secret：

```text
identity-db-url/username/password    共享库（SHARED 租户）
tenant-db-url-template               如 jdbc:mysql://rds/%s?...
tenant-db-username/password          租户库账号（SCHEMA 租户）
identity-internal-token              服务级迁移接口
redis-host/port/password             identity 会话与网关键权（必填）
```

网关会话开关默认关闭；打开前先确认 Redis 可达，生产保持
`GATEWAY_SESSION_FAIL_OPEN=false`。NetworkPolicy 已放行 gateway/identity →
Redis 6379。

在线用户对外 API 另用 `GATEWAY_SESSIONS_ENABLED=false`（默认关闭）控制
`/api/v1/system/sessions` 是否切到 identity；权限模板用
`GATEWAY_PERMISSIONS_ENABLED=false` 控制
`/api/v1/system/permission-templates`、`/api/v1/system/roles` 与
`/api/v1/system/permission-changes`。网关拒绝外部 `/internal/**`。

服务级迁移开关（默认关闭）：

```text
CRM_MIGRATION_ENABLED=false
CRM_MIGRATION_APPLY_ENABLED=false
SALES_MIGRATION_ENABLED=false
SALES_MIGRATION_APPLY_ENABLED=false
INVENTORY_MIGRATION_ENABLED=false
INVENTORY_MIGRATION_APPLY_ENABLED=false
PURCHASE_MIGRATION_ENABLED=false
PURCHASE_MIGRATION_APPLY_ENABLED=false
FINANCE_MIGRATION_ENABLED=false
FINANCE_MIGRATION_APPLY_ENABLED=false
HR_MIGRATION_ENABLED=false
HR_MIGRATION_APPLY_ENABLED=false
APPROVAL_MIGRATION_ENABLED=false
APPROVAL_MIGRATION_APPLY_ENABLED=false
```

## 待办

- [ ] ACK 集群与 ALB Ingress 创建
- [ ] ACR 仓库与拉取密钥
- [ ] RDS MySQL / Redis / OSS 申请
- [ ] 域名、证书、WAF
- [ ] 环境仓库与 Argo CD
- [x] gateway/identity Deployment/Service/HPA/PDB
- [ ] 其余服务的 Deployment/Service/HPA 模板
- [ ] 租户 Schema 迁移 Job 模板
- [ ] NetworkPolicy
- [ ] HPA 指标从 CPU 扩展到 QPS
- [ ] 监控与日志接入
