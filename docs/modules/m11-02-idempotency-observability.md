# M11-02 幂等、限流与可观测

## 接口幂等

- 客户端在写请求（POST/PUT/PATCH/DELETE）携带 `Idempotency-Key` 请求头
- 后端在 Redis 中以 `用户 + Key` 做 SETNX，TTL 120 秒
- 相同 Key 在 TTL 内重复到达 → 返回 `A0409` “重复请求，请勿重复提交”
- 业务失败（非 `0000`）时自动释放 Key，允许修正参数后重试
- 登录/刷新接口不参与幂等
- Redis 不可用时退化为单实例内存兜底
- 前端请求层自动生成 Key：`method + url + body + 5 秒时间窗` 的哈希，
  同一页面 5 秒内的相同提交会被拦截；不同业务/不同参数不受影响

## 登录 IP 限流

- 同一 IP 每分钟失败登录达到 30 次后，后续登录返回 `A0409` “登录尝试过于频繁”
- 与“同账号 5 次失败锁定 15 分钟”互补：IP 限制防撞库/密码喷洒，账号锁定防单账号爆破
- 计数存 Redis，60 秒窗口；Redis 不可用退化为内存
- 命中限流仍写登录日志

## 日志

- `logback-spring.xml`：控制台 + 滚动文件
  - 路径：`LOG_PATH`（默认 `./logs`，容器内 `/app/logs`）
  - 文件：`erp.log`，按天+50MB 滚动，保留 30 天，总量上限 2GB
  - 格式包含 `traceId`，与响应头 `X-Trace-Id` 对应
- Docker 生产环境挂载 `backend-logs` 卷，可由 Vector/Filebeat/Promtail 采集
- 部署文档说明日志位置与采集建议

## 告警规则

`deploy/monitoring/alerts.yml`：

- `BackendDown`：后端 2 分钟不可达（critical）
- `High5xxRate`：5 分钟 5xx 比例 > 5%
- `JvmHeapHigh`：堆内存使用率 > 90% 持续 10 分钟
- `DbPoolSaturated`：Hikari 连接池使用率 > 90% 持续 5 分钟

Prometheus 已加载规则文件；Alertmanager/通知渠道需按环境接入。

## 验证

- `IdempotencyTest`
  - 同一 Key 两次创建 → 第一次 `0000`、第二次 `A0409`，仅落一条单据
  - 业务校验失败后同 Key 重试 → 成功（Key 已释放）
  - 不带 Key 的两次请求 → 均成功
- `LoginRateLimitTest`：同一 IP 失败达到阈值后拒绝，其他 IP 不受影响
- 后端全量测试 **80 个通过**
- 前端 `vue-tsc`、`pnpm build` 通过

## 已知限制

- 幂等 Key 目前由前端按“方法+URL+Body+5 秒窗口”生成，不是用户级业务幂等号；
  真正的业务幂等（如收款单号）仍依赖单据唯一约束
- IP 限流依赖真实客户端 IP；经代理部署时需确保 nginx/网关正确传递
  `X-Forwarded-For` 并配置 `server.forward-headers-strategy`
- 未内置 Alertmanager、通知渠道与静默策略
- 日志为单机文件 + stdout，未内置 Loki/ELK 采集端
- 未做链路追踪（OpenTelemetry）
