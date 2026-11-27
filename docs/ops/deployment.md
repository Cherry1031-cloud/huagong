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

默认 nginx 只监听 80，建议使用 Caddy/Traefik 或云负载均衡终止 TLS。
如需 nginx 直接终止 TLS：

1. 将 `frontend/docker/https.conf.example` 复制为 `frontend/docker/nginx.conf`，修改域名；
2. 将证书放到 `frontend/docker/certs/`；
3. 在 `docker-compose.prod.yml` 的 frontend 服务增加：

```yaml
    volumes:
      - ../frontend/docker/certs:/etc/nginx/certs:ro
    ports:
      - "80:80"
      - "443:443"
```

4. 重新构建并启动 frontend。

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
docker compose -f docker-compose.monitoring.yml up -d
```

- Prometheus：`http://服务器IP:9090`
- Grafana：`http://服务器IP:3000`（默认 admin/admin，请修改）

建议告警：服务健康、HTTP 5xx、JVM 内存、数据库连接池、磁盘空间、备份失败。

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
- 推荐用 Vector/Filebeat/Promtail 采集该卷或容器 stdout 到 Loki/ELK
- HTTP 响应头 `X-Trace-Id` 与日志中的 `traceId` 一致，便于排查

## 告警与幂等

- Prometheus 已加载 `deploy/monitoring/alerts.yml`：后端不可达、5xx 比例、JVM 堆、连接池
- 需自行接入 Alertmanager 与通知渠道（邮件/企业微信/钉钉）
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
- 无集中日志、链路追踪与自动告警规则
- 无自动备份校验与异地容灾
- 未内置接口限流/WAF；如需公网暴露建议前置网关
- 数据库为单实例，未做主从/读写分离
