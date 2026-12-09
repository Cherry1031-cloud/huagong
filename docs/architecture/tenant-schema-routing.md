# 每租户独立 Schema 路由设计

日期：2026-12-03

## 模式

```text
SHARED    共享 schema + tenant_id
SCHEMA    每租户一个 schema，共享 MySQL 实例
DATABASE  每租户一个独立 MySQL 实例
```

控制面：

```text
sys_tenant
  id, code, isolation_mode, db_name, db_secret_ref, status
```

## 路由键

每个请求先解析租户：

1. 登录请求：tenantCode/域名
2. 已登录请求：JWT 的 tenantId
3. 内部任务：显式 tenantId

写入 `TenantContext`，数据源路由只读取该上下文。

## 数据源

```text
TenantDataSourceRegistry
  - 按 tenantId 缓存 HikariDataSource
  - SCHEMA: jdbc:mysql://host:3306/<db_name>
  - DATABASE: 使用 Secret 中的 DSN
  - SHARED: 默认数据源
```

使用 Spring `AbstractRoutingDataSource` 或显式 `DataSource` 选择。

约束：

- 一个事务只能属于一个租户
- 定时任务按租户逐个执行，不能跨租户事务
- 平台级查询走控制面数据源
- 禁止跨 Schema JOIN

## Schema 迁移

每个租户 Schema 独立执行 Flyway：

```text
tenant_<id> / <db_name>
  flyway_schema_history
  sys_user, crm_customer, sal_contract, ...
```

开通租户：

1. 写 `sys_tenant`
2. 创建 Schema
3. 执行全部迁移
4. 初始化管理员、菜单、角色、字典、编号规则、会计科目
5. 标记 ACTIVE

升级：

1. 平台发布新迁移
2. 后台任务逐租户执行
3. 失败租户标记，暂停登录或只读
4. 记录每个租户迁移版本

## 备份与恢复

- SCHEMA：按租户 dump 或整实例 dump
- DATABASE：按实例备份
- 恢复以租户为单位，不能覆盖其他租户

## 切换步骤

1. 新租户直接创建为 SCHEMA
2. 老租户保留 SHARED
3. 大客户按需迁移到 DATABASE
4. 迁移工具：建新库 → 全量复制 → 增量同步 → 校验 → 切 DSN → 回滚窗口

## 实现（2026-12-03，Phase 2）

### 开关与接口

```text
identity.provisioning.enabled = false      # 默认关闭
POST /internal/tenants/provision           # 新租户开通
GET  /internal/tenants/{code}/backups
POST /internal/tenants/{code}/backup
POST /internal/tenants/{code}/restore
```

内部接口需要 `X-Internal-Token`，不在网关 `/api/**` 转发范围内。关闭时仅返回
“未启用”，生产继续由旧单体创建 SHARED 租户。

### Schema 命名与开通

- Schema 名固定为 `tenant_<tenantId>`，不拼接用户输入
- 控制面先写 `sys_tenant`：`status=0`、`isolation_mode=SCHEMA`、`db_name=tenant_<id>`
- 每个 Schema 独立执行 Flyway，`flyway_schema_history` 留在租户 Schema 内
- 迁移脚本当前来源于旧单体，`services/identity/pom.xml` 在构建时把它们复制到
  `db/tenant-migration`；identity Dockerfile 因此使用仓库根目录作为构建上下文
- 迁移完成后清空种子行，再从平台租户（tenant 1）复制：部门、岗位、菜单（过滤
  `platform_only`）、角色、角色菜单/数据权限、字典、参数、编号规则、会计科目、
  提成规则、默认公司和管理员
- 管理员账号/密码由调用方提供，不复制平台演示账号，不使用默认密码
- 校验通过后 `status=1`；登录在激活前会因租户非 ACTIVE 被拒绝

### 失败回滚

开通失败时依次：关闭该租户连接池 → `DROP DATABASE` → 删除未激活的
`sys_tenant` 行。不会触碰其他 Schema，也不会回退平台租户数据。

### 备份与恢复

- 备份：创建 `tenant_<id>__bak_<yyyyMMddHHmmssSSS>` Schema，逐表用
  `SHOW CREATE TABLE` 重建（保留 V84 的时间分区）后 `INSERT ... SELECT`
- 恢复：先做 safety 快照 → 租户置为停用 → 删库重建 → 从备份表复制 →
  恢复成功置为启用；失败则从 safety 恢复，safety 也失败时保持停用并保留快照
- 备份是逐表复制，不保证跨表时间点一致；大批量备份应安排在低峰期
- 恢复前必须关闭 `TenantDataSourceRegistry` 中该 Schema 的连接池
- 限制：实例内快照，不替代整实例/异地备份；不含视图/触发器（当前迁移没有）

### 权限与路由

- 租户库账号（`TENANT_DB_USERNAME`）需要 `CREATE/DROP DATABASE`（或按前缀
  授权的等价权限）和 `tenant_%` 的 DDL/DML；建库、迁移、备份复制均使用该账号
- 控制面账号（`DB_USERNAME`）只需要 `sys_tenant` 读写，不需要实例级 DDL
- `TenantDataSourceRegistry` 仍是唯一租户数据入口：SHARED 返回控制面数据源，
  SCHEMA 返回按 `db_name` 缓存的 Hikari 池，恢复前可 `evict`
- 约束保持：一个事务只属于一个租户，禁止跨 Schema JOIN

## 实现（2026-12-03，Phase 3a）

### 开关

```text
identity.migration.upgrade-enabled       默认 false
identity.migration.shared-enabled        默认 false（dry-run 也要求开启）
identity.migration.shared-apply-enabled  默认 false（实际迁移额外要求）
identity.migration.source-schema         空=SELECT DATABASE()
```

### 迁移台账

identity 启动时执行 `CREATE TABLE IF NOT EXISTS sys_tenant_migration`（控制面）：

```text
tenant_id, tenant_code, db_name, status
current_version, target_version, pending_count
attempts, last_error, paused_by_migration
last_started_at, last_finished_at, updated_at
```

状态接口同时返回实时 `liveVersion / livePending / liveFailed`。Flyway 的
失败迁移不会出现在 pending 中，因此存在 failed 记录时升级会明确失败，必须
带 `repair=true` 后才能重试。

状态为 `RUNNING / SUCCESS / FAILED`，每次执行 attempts+1。升级失败时：

1. 台账记 FAILED 和错误
2. 若租户原本是启用状态，则 `sys_tenant.status=0` 暂停登录（旧单体每次请求
   都会校验租户状态），并标记 `paused_by_migration=1`
3. 重试成功或检测到已是最新版本时自动恢复 `status=1` 并清除标记

`upgradeAll` 逐租户执行，单个失败不影响后续租户；重复触发会跳过已是最新
版本的租户，失败租户可再次触发。迁移在中途失败时 Flyway 会留下失败记录，
重试可带 `repair=true` 先清理失败历史；repair 不会回滚已经执行的 DDL，
部分 DDL 需要人工清理。

同一租户的开通、升级、存量迁移不要并发执行；进程内按租户加锁，但多副本
之间没有分布式锁，Flyway 自身会串行化同一 Schema 的迁移。

### 升级接口

```text
GET  /internal/tenants/migrations              全部租户台账 + 实时版本
GET  /internal/tenants/{code}/migration        单租户（含 pending/failed）
POST /internal/tenants/{code}/upgrade?repair=false
POST /internal/tenants/upgrade?codes=a,b&repair=false   codes 为空=全部 SCHEMA
```

### 存量 SHARED → SCHEMA 迁移

```text
POST /internal/tenants/{code}/shared-migration  {dryRun:true}   默认 dry-run
```

流程：

1. 预检：源库迁移版本、租户是否 SHARED、租户是否至少有一个用户、关键表是否
   存在、目标 Schema 是否残留、逐表行数与 DECIMAL 汇总
2. `status=0` 暂停租户
3. 删除残留目标 Schema → 建库 → Flyway 全量迁移 → 清空迁移种子行
4. 按 `tenant_id` 从共享库复制所有含 `tenant_id` 的表
   （排除 `sys_tenant_bill`、`sys_tenant_payment_order`、`sys_dunning_message`、
   `sys_tenant_migration`）
5. 校验：逐表行数一致 + 所有 DECIMAL 列汇总一致；关键表（用户/角色/菜单/
   客户/合同/凭证/发票/库存）存在
6. 校验通过后原子切换 `isolation_mode=SCHEMA, db_name=tenant_<id>`
7. 任一步失败：删目标 Schema、恢复 `isolation_mode=SHARED, db_name=NULL`、
   恢复原 status；共享库数据从未被修改

注意事项：

- 复制使用租户库账号做跨 Schema `INSERT ... SELECT`，该账号在迁移期间需要
  共享库的 SELECT 权限；这是受控迁移操作，不是运行时 JOIN
- 切换前暂停登录，但后台任务/已连接会话不会被强制中断；实际执行需维护窗口
- 共享库中的旧行保留，不做删除；未实现双写和增量同步，切换窗口内的写入
  需要停写保证
- 默认只做 dry-run；实际执行需要同时打开 `shared-enabled` 和
  `shared-apply-enabled`

### 未实现

- SHARED → SCHEMA 的双写/增量同步与自动回滚窗口
- DATABASE 独立实例（需要 DSN/Secret 引用）

## 服务级租户 Schema（Phase 4+）

业务服务拆分后，每个服务拥有自己的租户 Schema，避免多个服务共享一个库：

```text
identity/平台租户数据   tenant_<id>        （身份、用户、菜单等）
crm                    tenant_<id>_crm
sales                  tenant_<id>_sales
...
```

- Schema 名由 `tenant_<id>_<service>` 推导，不拼接用户输入
- SCHEMA 租户：服务使用 `TenantDataSourceFactory` 按请求头
  `X-Tenant-Isolation=SCHEMA` 路由到自己的 Schema，事务只属于一个租户
- SHARED 租户：服务退回共享库，读写单体已有表，仍按 `tenant_id` 过滤；
  迁移期间与单体双跑
- 网关注入 `X-Tenant-Id`、`X-Tenant-Code`、`X-Tenant-Isolation`、
  `X-User-Id`、`X-User-Roles`；服务不反查用户表
- 每个服务自带 Flyway 迁移，接口为 `/internal/service-migration/**`：
  - `status`：当前/最新版本、pending/failed
  - `upgrade`：默认 dry-run；`apply=true` 需要服务开关
  - `backup` / `backups` / `restore`：实例内 Schema 快照，升级前自动备份，
    失败回滚到备份
- 每个服务写自己的 `<service>_outbox`；SHARED 行在共享库，SCHEMA 行在
  各租户服务 Schema，中继通过 `information_schema` 枚举并发布
- 禁止跨服务表访问；跨域字段通过 API/事件读模型补齐（当前 CRM 的信用
  已用金额、用户/部门名称尚未接入）

## 观察指标

- 每租户连接池使用
- 每租户慢查询
- Schema 迁移失败数
- 单租户数据量/表大小
- 租户路由错误数

## DATABASE 隔离接入（2026-12-09）

- DATABASE 与 SCHEMA 在 MySQL 中都是独立 database，本轮把 DATABASE 走同一套
  物理库路径：
  - 开通：`ProvisionTenantRequest.isolationMode=DATABASE`，创建 `tenant_<id>` 库、
    执行租户迁移、种子并写 `sys_tenant.isolation_mode='DATABASE'`
  - 路由：`TenantDataSourceFactory` 对 SCHEMA/DATABASE 都按租户库创建连接池；
    identity `TenantDataSourceRegistry` 同样接受 DATABASE
  - 运维：备份/恢复、升级、状态扫描接受 SCHEMA 与 DATABASE
- 集成测试：`TenantSchemaProvisioningTest#provisionsDatabaseIsolationTenantAndRoutesToItsDatabase`
  使用 Testcontainers MySQL 开通 DATABASE 租户并查询其独立库数据
- 说明：业务服务仍通过 `X-Tenant-Id`/`X-Tenant-Isolation` 头切库，未新增外部依赖

- 备份/恢复：DATABASE 租户使用同一 backup/restore 接口，测试
  `TenantSchemaProvisioningTest#backsUpAndRestoresDatabaseIsolationTenant`
