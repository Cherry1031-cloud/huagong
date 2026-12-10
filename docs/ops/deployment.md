# 生产部署与运维

## 前置条件

- Docker 24+、Docker Compose v2
- 一台 Linux 服务器（建议 4C8G 起），开放 80/443
- 域名与 TLS 证书（正式对外时）

## 首次部署

```bash
cd deploy
cp env.prod.example .env.prod
# 修改 .env.prod：MySQL root 密码、应用账号密码、JWT_SECRET、MFA_SECRET_KEY
# 两个密钥各生成一次，不要相同：openssl rand -base64 48
# prod profile 启动时会校验，仍使用开发默认密钥将拒绝启动
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
```

- 前端：`http://服务器IP/`（`HTTP_PORT` 可改）
- 后端健康检查：容器内 `http://backend:8080/actuator/health`
- 首次登录 `admin / Admin@123`，**立即在个人中心修改密码**
- 生产前必须修改 `JWT_SECRET`，否则重启后 Token 全部失效（这是预期行为）

## HTTPS

前端镜像以非 root 用户运行，容器内 nginx 监听 **8080**（`HTTP_PORT` 映射到该端口）。请在镜像外终止 TLS：

- Caddy / Traefik / 云负载均衡 → `http://frontend:8080`
- 若必须在同一台机器直接终止 TLS，使用独立的反向代理容器或宿主机 nginx 监听 80/443，再转发到 `127.0.0.1:${HTTP_PORT}`。
- 后端已启用 `server.forward-headers-strategy=native`。反向代理必须传递
  `X-Forwarded-Proto`、`X-Forwarded-For`；否则 HTTPS 下的登录等 POST 会因为
  Spring 认为跨域而返回 `403 Invalid CORS request`。

不再建议在应用镜像内直接监听 443。

## 数据备份与恢复

```bash
cd deploy
./backup.sh                 # 备份数据库 + 上传文件，保留 14 天
./restore-db.sh backups/db-20260101-030000.sql.gz
```

建议宿主机 crontab 每日凌晨执行：

```cron
0 3 * * * cd /opt/huagong/deploy && ./backup.sh >> backups/backup.log 2>&1
```

文件恢复：

```bash
docker compose -f docker-compose.prod.yml --env-file .env.prod exec -T backend \
  tar xzf - -C /app/data < backups/files-YYYYmmdd-HHMMSS.tar.gz
```

**每季度至少做一次恢复演练**，确认备份可用。

## 监控

- 后端暴露 `/actuator/health`、`/actuator/prometheus`；nginx 已禁止外网访问 actuator
- 可选 Prometheus + Grafana：

```bash
cd deploy
# 监控栈读取生产后端的日志卷，需先启动生产栈（或手动创建卷）
docker volume create huagong-erp_backend-logs
docker compose -f docker-compose.monitoring.yml up -d
```

- Prometheus：`http://服务器IP:9090`
- Alertmanager：`http://服务器IP:9093`
- Loki：`http://服务器IP:3100`
- Grafana：`http://服务器IP:3000`（默认 admin/admin，请修改；已预置 Prometheus 与 Loki 数据源）

Promtail 从 `huagong-erp_backend-logs` 卷读取后端 `erp.log`，保留 31 天。Grafana Explore 查询示例：

```logql
{job="huagong-backend"} |= "traceId"
```

内置告警：服务健康、HTTP 5xx、JVM 内存、数据库连接池。Alertmanager 默认投递到演练用
`alert-sink`，生产请把 `deploy/monitoring/alertmanager.yml` 的 receiver 换成邮件/企业微信/钉钉。
投递链路可用 `bash ops/alert-drill.sh` 验证，记录见 `docs/ops/alerting-drill-2026-11-27.md`。

## 升级

```bash
cd /opt/huagong
git pull
cd deploy
./backup.sh
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
```

Flyway 启动时自动执行数据库迁移。回滚需使用备份恢复（当前不提供自动降级迁移）。

## 日志

```bash
docker compose -f docker-compose.prod.yml --env-file .env.prod logs -f backend
docker compose -f docker-compose.prod.yml --env-file .env.prod logs -f frontend
```

- 后端同时写入容器内 `/app/logs/erp.log`（挂载 `backend-logs` 卷），按天/50MB 滚动，
  保留 30 天，日志包含 `traceId`
- 已内置 Loki + Promtail 采集该卷（见 `docs/ops/logging-stack-2026-11-27.md`），也可替换为 Vector/Filebeat/ELK
- HTTP 响应头 `X-Trace-Id` 与日志中的 `traceId` 一致，便于排查

## 告警与幂等

- Prometheus 已加载 `deploy/monitoring/alerts.yml`：后端不可达、5xx 比例、JVM 堆、连接池
- Alertmanager 路由与 webhook 投递已内置；CI 会执行 `promtool`、`amtool check-config` 和真实投递演练
- 生产环境需将 receiver 替换为邮件/企业微信/钉钉，并配置值班轮换
- 写接口支持 `Idempotency-Key` 请求头，Redis 120 秒内重复提交返回 `A0409`
- 前端自动为写请求生成幂等键（方法+URL+Body+5 秒窗口）
- 同一 IP 每分钟失败登录 30 次会被临时限流；同账号 5 次失败锁定 15 分钟

## 安全清单

- [ ] 修改 `MYSQL_ROOT_PASSWORD`、`MYSQL_PASSWORD`、`JWT_SECRET`、admin 密码
- [ ] 启用 HTTPS，关闭不必要的端口（MySQL/Redis 不对外暴露）
- [ ] 配置每日备份并完成一次恢复演练
- [ ] 配置健康/5xx/磁盘告警
- [ ] 定期升级基础镜像与依赖
- [ ] 限制 actuator 访问来源（nginx 已 deny，监控走内网）

## 当前运维限制

- 单机 Docker Compose，无 Kubernetes/多副本编排
- 已内置 Loki + Promtail 集中日志；链路追踪仍未接入，指标告警未接入真实值班通知渠道
- 无自动备份校验与异地容灾
- 未内置接口限流/WAF；如需公网暴露建议前置网关
- 数据库为单实例，未做主从/读写分离

## 安全加固（2026-12-09）

- Webhook SSRF：创建/更新与发送前校验主机解析结果，拒绝回环、私网、
  链路本地（含 169.254.169.254 云元数据）、组播与 IPv6 ULA；
  测试环境可用 `app.webhook.allow-private=true` 放行本地 mock（生产禁止）
- 密码策略：8-64 位、字母+数字、拒绝常见弱口令（`PasswordPolicy`）
- 首次登录/管理员重置密码：`sys_user.must_change_password=1`，
  除 `/api/v1/auth/**`、`/api/v1/public/**` 外的接口返回 `A0412`，
  修改密码后自动清除；登录后个人中心提示
- 前端错误上报：`POST /api/v1/system/frontend-errors`（登录用户），
  Vue 错误、window error、unhandledrejection 均上报，前端限流 10 条/分钟；
  管理端 `GET /api/v1/system/frontend-errors` 需 `system:error:query`
- 迁移：V141（强制改密）、V142（前端错误日志）
