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

### 未实现

- 存量 SHARED 租户迁移到 SCHEMA（需要全表按 tenant_id 复制与双写切换）
- DATABASE 独立实例（需要 DSN/Secret 引用）
- 租户 Schema 升级作业与迁移版本台账

## 观察指标

- 每租户连接池使用
- 每租户慢查询
- Schema 迁移失败数
- 单租户数据量/表大小
- 租户路由错误数
