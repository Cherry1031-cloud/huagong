# 微服务目录

目标架构见 `docs/architecture/target-platform.md`，决策见
`docs/adr/0003-microservices-schema-per-tenant.md`。

当前阶段只搭骨架，不接管现有生产流量：

| 服务 | 状态 |
|---|---|
| gateway | JWT 校验 + 反向代理（`/api/v1/auth` 可切到 identity，默认关闭） |
| identity | 租户目录 + 原生登录（开关默认关闭，其余 auth 路径仍代理旧单体） |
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

## 当前限制

- gateway 目前把 `/api/**` 转发到旧单体，`/api/v1/auth` 可按开关切到 identity
- identity 尚未实现 MFA 绑定、WebAuthn、getUserInfo/profile
- 租户 Schema 路由还未接入 identity 的数据访问（SHARED 可用）
- 生产仍由现有单体提供服务
