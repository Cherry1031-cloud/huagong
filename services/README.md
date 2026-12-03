# 微服务目录

目标架构见 `docs/architecture/target-platform.md`，决策见
`docs/adr/0003-microservices-schema-per-tenant.md`。

当前阶段只搭骨架，不接管现有生产流量：

| 服务 | 状态 |
|---|---|
| gateway | JWT 校验 + 反向代理（当前转发旧单体） |
| identity | 租户目录 + auth 过渡代理 |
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

## 当前限制

- gateway 目前把 `/api/**` 全部转发到旧单体，后续再按前缀切服务
- identity 的 `/api/v1/auth/**` 目前代理到旧单体，原生登录后续替换
- 租户 Schema 路由还未接入
- 生产仍由现有单体提供服务
