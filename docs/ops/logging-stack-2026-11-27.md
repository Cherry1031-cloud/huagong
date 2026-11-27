# 集中日志接入记录（2026-11-27）

## 目标

把后端 `erp.log` 采集到 Loki，并在 Grafana 中与 Prometheus 指标并列查询，
补上此前“日志只在容器/卷里”的运维缺口。

## 组件

| 组件 | 配置 | 说明 |
|---|---|---|
| Loki | `deploy/monitoring/loki-config.yml` | 单节点文件存储，保留 31 天（744h） |
| Promtail | `deploy/monitoring/promtail-config.yml` | 读取 `huagong-erp_backend-logs` 卷中的 `*.log`（含轮转文件） |
| Grafana | `deploy/monitoring/grafana-datasource.yml` | 预置 Prometheus + Loki 数据源 |
| 日志卷 | `huagong-erp_backend-logs` | 生产后端挂载到 `/app/logs` |

## 启动

```bash
cd deploy
docker volume create huagong-erp_backend-logs   # 生产栈已启动时可省略
docker compose -f docker-compose.monitoring.yml up -d
```

## 验证

1. 向日志卷写入测试日志
2. 启动 Loki + Promtail
3. 通过 Loki API 按标签查询：

```bash
curl -sS --get http://localhost:3100/loki/api/v1/query_range \
  --data-urlencode 'query={job="huagong-backend"}' \
  --data-urlencode 'limit=10'
```

2026-11-27 本机执行结果：返回 1 条流，内容包含
`loki ingestion check`，说明文件采集与推送链路正常。

Grafana 启动后 `/api/datasources` 返回 `Prometheus` 与 `Loki` 两个数据源。

## 查询示例

```logql
{job="huagong-backend"} |= "traceId"
{job="huagong-backend"} |= "ERROR" | json
```

后端日志行格式包含 `traceId`，可与响应头 `X-Trace-Id` 对应。

轮转文件保持 `.log` 明文（不再 gzip），Promtail 可直接采集；Logback 以 50MB/天滚动，
总大小上限 2GB，Loki 保留 31 天。

## 限制

- 日志保留 31 天，历史归档未接入对象存储
- 未配置日志告警规则（如连续 ERROR 触发 Alertmanager）
- 未接入 OpenTelemetry 链路追踪
- Promtail 依赖后端日志卷；后端若改为仅 stdout，需要改用 Docker 日志采集
