# 微服务目录

目标架构见 `docs/architecture/target-platform.md`，决策见
`docs/adr/0003-microservices-schema-per-tenant.md`。

当前阶段只搭骨架，不接管现有生产流量：

| 服务 | 状态 |
|---|---|
| gateway | JWT 校验 + 反向代理（`/api/v1/auth` 可切到 identity，默认关闭） |
| identity | 租户目录 + 原生登录 + 租户 Schema 开通/备份（两个开关默认关闭） |
| crm / sales / inventory / purchase / finance / hr | 待拆 |
| approval / notification / report / file | 待拆 |

## 约定

- Java 17 + Spring Boot 4.2
- 每个服务独立 Maven 项目、独立镜像
- 端口统一 8080
- 健康检查：`/actuator/health/liveness`、`/actuator/health/readiness`
- 配置通过环境变量/ConfigMap/Secret
- 不跨服务访问数据库
- API 契约使用 OpenAPI，事件使用 Outbox

## 构建

```bash
mvn -f services/gateway/pom.xml -DskipTests package
mvn -f services/identity/pom.xml -DskipTests package
```

## 原生登录开关

identity 已实现密码登录、TOTP/恢复码、access/refresh token、refresh 轮换与
撤销、登录限流和登录日志，但默认不接管流量：

```text
identity: IDENTITY_NATIVE_AUTH_ENABLED=false
gateway:  GATEWAY_AUTH_NATIVE_ENABLED=false
```

开启顺序：

1. identity 设置 `IDENTITY_NATIVE_AUTH_ENABLED=true`
2. identity 设置与 gateway/旧单体一致的 `JWT_SECRET`、`MFA_SECRET_KEYS`
3. identity 配置 `REDIS_HOST`/`REDIS_PORT`（多副本共享黑名单与限流状态）
4. 验证 identity 健康检查
5. gateway 设置 `GATEWAY_AUTH_NATIVE_ENABLED=true`、
   `IDENTITY_SERVICE_URI=http://identity.huagong.svc.cluster.local`

identity 只接管 `/login`、`/mfa/verify`、`/refreshToken`、`/logout`；其余
`/api/v1/auth/**`（getUserInfo、profile、MFA 管理、WebAuthn）仍由 identity
代理到旧单体，因此可以整段切换、逐步回滚。任一步只需把对应开关改回
`false` 即可恢复旧路径。

## 租户 Schema 开通（Phase 2）

新租户可以开通为独立 MySQL Schema，默认关闭，SHARED 老租户完全不受影响：

```text
identity: IDENTITY_TENANT_PROVISIONING_ENABLED=false
```

开启后 identity 的内部接口（`X-Internal-Token` 保护，不经过网关公开路由）：

```text
POST /internal/tenants/provision      {code,name,adminUsername,adminPassword,expireAt?,remark?}
GET  /internal/tenants/{code}/backups
POST /internal/tenants/{code}/backup
POST /internal/tenants/{code}/restore {backup}
```

开通流程：

1. 控制面写入 `sys_tenant`（`status=0`、`isolation_mode=SCHEMA`、`db_name`）
2. `CREATE DATABASE tenant_<id>`
3. 用打包进 identity 镜像的 Flyway 迁移建表（当前复用旧单体的
   `backend/src/main/resources/db/migration`）
4. 清空迁移种子数据，从平台租户（tenant 1）复制部门、岗位、菜单、角色、字典、
   配置、编号规则、会计科目、提成规则，并创建调用方指定的管理员
5. 校验管理员/R_SUPER/菜单/角色/编号规则/会计科目/默认公司
6. `status=1` 激活

任一步失败会关闭连接池、删除新 Schema、删除未激活的 `sys_tenant` 记录。

备份/恢复：

- 备份 = 同一 MySQL 实例内的 `tenant_<id>__bak_<时间戳>` Schema 全表快照
- 恢复前自动创建 safety 快照；恢复失败会回滚到 safety，回滚也失败则停用租户
- 备份保留天数由 `TENANT_BACKUP_RETENTION_DAYS` 控制
- 只覆盖租户级误操作；整实例/异地备份仍使用 `deploy/backup.sh`

运行要求：

- `TENANT_DB_USERNAME` 需要 `CREATE/DROP DATABASE` 以及 `tenant_%` 的
  DDL/DML 权限（建库、迁移、备份复制都用该账号）；控制面 `DB_USERNAME`
  只需要 `sys_tenant` 的读写权限
- `TENANT_DB_URL_TEMPLATE`、`TENANT_DB_USERNAME`、`TENANT_DB_PASSWORD` 指向
  RDS MySQL
- 镜像构建上下文改为仓库根目录（需要把迁移脚本打进镜像）

## 当前限制

- gateway 目前把 `/api/**` 转发到旧单体，`/api/v1/auth` 可按开关切到 identity
- identity 尚未实现 MFA 绑定、WebAuthn、getUserInfo/profile
- 租户 Schema 开通只支持新租户；存量 SHARED 租户迁移与 DATABASE 隔离未实现
- 租户 Schema 备份是实例内快照，不是异地备份
- 生产仍由现有单体提供服务
