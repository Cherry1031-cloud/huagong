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

## 观察指标

- 每租户连接池使用
- 每租户慢查询
- Schema 迁移失败数
- 单租户数据量/表大小
- 租户路由错误数
