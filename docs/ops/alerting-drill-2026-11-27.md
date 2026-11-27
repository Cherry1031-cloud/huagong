# 告警投递演练（2026-11-27）

## 目标

验证 Prometheus 告警规则触发后，Alertmanager 能按路由把通知投递到 webhook，而不只是“规则可触发”。

## 组件

| 组件 | 配置 | 说明 |
|---|---|---|
| Prometheus | `deploy/monitoring/prometheus.yml` | 已配置 `alerting.alertmanagers` 指向 `alertmanager:9093` |
| 告警规则 | `deploy/monitoring/alerts.yml` | 后端不可达、5xx、JVM 堆、连接池 |
| Alertmanager | `deploy/monitoring/alertmanager.yml` | 单路由到 `alert-sink`，5s 分组等待，4h 重复 |
| Webhook 接收端 | `deploy/monitoring/alert-sink.py` | 演练用接收器，按行打印 payload 到 stdout |

## 执行

```bash
# 需要 Docker Desktop / Docker Engine + Compose v2
bash ops/alert-drill.sh
```

脚本会：

1. 启动 `alert-sink` 与 `alertmanager`
2. 等待 `http://localhost:9093/-/ready`
3. 通过 Alertmanager v2 API 注入 `HuagongDrill-<timestamp>` 告警
4. 在 `docker compose logs alert-sink` 中等待该告警名出现（最长 60 秒）

## 结果

- 2026-11-27 本机执行：`PASS: webhook sink received HuagongDrill-1795781566`
- CI `Security → Alert rule firing tests` 同时执行：
  - `promtool test rules`
  - `amtool check-config`
  - `ops/alert-drill.sh` 真实投递

## 接入真实通知渠道

`alertmanager.yml` 的 `receivers` 增加邮件、企业微信或钉钉 webhook，并把 `route.receiver`
改为对应名称即可。示例：

```yaml
receivers:
  - name: webhook
    webhook_configs:
      - url: http://alert-sink:8081/alerts
      - url: https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=...
        send_resolved: true
```

企业微信/钉钉的 payload 与 Alertmanager 默认格式不同，生产上建议在前面加一层转换服务，
或使用厂商提供的 Alertmanager 适配器。

## 限制

- `alert-sink` 只用于演练，不是告警平台；生产需替换为真实通知渠道并配置值班轮换
- 当前只有 Prometheus 指标告警，未包含日志告警与业务异常告警
- 未接入 Alertmanager 集群/高可用，单实例重启期间通知可能延迟
