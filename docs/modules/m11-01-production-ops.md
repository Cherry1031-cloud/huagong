# M11-01 生产部署与运维基座

## 交付内容

### 容器化与部署

- `backend/Dockerfile`：多阶段构建（JDK 17 构建 → JRE 17 运行），非 root 用户、
  JVM 参数、健康检查、文件目录 volume
- `frontend/Dockerfile`：Node 22 构建 → Nginx 1.27 运行，健康检查
- `frontend/docker/nginx.conf`：SPA 回退、`/api/` 反向代理到 backend、静态资源缓存、
  禁止外网访问 `/actuator/`
- `frontend/docker/https.conf.example`：nginx 直接终止 TLS 示例
- `deploy/docker-compose.prod.yml`：MySQL/Redis/后端/前端，健康依赖、数据卷、
  MySQL/Redis 不对外暴露
- `deploy/env.prod.example`：数据库密码、JWT 密钥、HTTP 端口
- 生产前端 API 地址改为同源 `/api/v1`（`frontend/.env.prod`）

### 安全

- Token 黑名单迁移到 Redis（带内存兜底），多实例共享登出/刷新失效
- 登录失败计数与锁定迁移到 Redis（带内存兜底），多实例共享锁定状态
- 登录日志（成功/失败/IP/UA）与审计日志此前已具备
- Actuator 暴露 `health`、`info`、`metrics`、`prometheus`；
  仅内网访问 Prometheus，nginx 对外拒绝 actuator
- CORS 仅允许本地开发源；生产同源经 nginx，无跨域暴露

### 备份与恢复

- `deploy/backup.sh`：mysqldump（单事务、存储过程/触发器）+ 上传文件归档，保留 14 天
- `deploy/restore-db.sh`：带二次确认的数据库恢复
- 文件恢复命令写入部署文档
- 建议每日 cron + 季度恢复演练

### 监控

- Prometheus 抓取配置 `deploy/monitoring/prometheus.yml`
- Grafana 数据源自动配置与 `docker-compose.monitoring.yml`
- 部署文档列出建议告警项（健康、5xx、JVM、连接池、磁盘、备份）

### CI

- 工作流文件：`.github/workflows/ci.yml`（源文件同步于 `ci/github-actions-ci.yml`）
  - 后端：MySQL 8 + Redis 7 服务，Java 17，运行全量测试
  - 前端：Node 22 + pnpm，`typecheck` + 生产构建
- push / PR 自动触发
- 首次运行（2026-11-27）：后端测试与前端 typecheck/build 均通过

### 文档

- `docs/ops/deployment.md`：首次部署、HTTPS、备份恢复、监控、升级、安全清单
- README 更新为当前功能与阶段

## 验证

- 后端全量 **77 个测试通过**（Redis 真连本机 6380）
- 前端 `pnpm typecheck`、`pnpm build` 通过
- GitHub Actions 首次运行通过（后端测试 + 前端构建）
- `docker compose config` 校验通过
- 运行中后端：
  - `/actuator/health` 返回 `UP`
  - `/actuator/prometheus` 输出 JVM/应用指标
  - Redis 中存在 `huagong:auth:blacklist:*`、`huagong:auth:fail:*` 键
- 后端 Docker 镜像多阶段构建通过（约 686MB）；前端生产构建通过，前端 Dockerfile 通过 `docker build --check`

## 已知限制

- 未实现接口幂等键与登录/IP 限流（M11-02）
- 无集中日志、链路追踪与告警规则（仅提供 Prometheus/Grafana 基座）
- 数据库单实例，未做主从/读写分离与自动故障切换
- 无数据库迁移自动回滚，回滚依赖备份恢复
- 未集成镜像漏洞扫描、SBOM、签名与镜像仓库
- Kubernetes/多副本编排未实现

## 工艺路线、排产、委外、成本与批次（V2 服务迁移，2026-12-09）

- 工艺路线：`mfg_routing` + `mfg_routing_step`，支持工序号/工作中心/准备与单件工时
- 排产：`PUT /api/v1/manufacturing/work-orders/{id}/schedule` 设置计划起止与优先级
- 委外：`mfg_outsourcing`，按工单登记工序、供应商、数量、单价与状态流转
- 成本归集：工单材料/人工/制造费用与合计成本，手工归集接口
- 批次：`mfg_batch_link` 记录来源批次→成品批次，工单保存来源/成品批次
- BOM 明细新增 `sub_bom_id` 以支持多级 BOM（当前仅存储，未递归展开）
- 测试：`ManufacturingApiTest` 4/4

## 多级 BOM（2026-12-09）

- `GET /api/v1/manufacturing/boms/{id}/exploded?quantity=` 递归展开子 BOM（最多 5 层）
- 工单下达使用展开后的物料清单，子 BOM 用量按父级数量折算
- 测试：`ManufacturingApiTest#explodedBomIncludesSubBomComponents`

## 单体生产模块（V152，2026-12-09）

- 单体新增 `mfg_*` 表与 `/api/v1/manufacturing` 接口：BOM（多级展开/启用）、
  工单（下达/开始/领料/完工/取消）、排产、成本归集、委外、工艺路线
- 完工填写来源/成品批次后同时写 `mfg_batch_link` 与库存 `inv_batch_link`
- 前端“生产管理 → 生产工单”页面：工单与 BOM 页签、新建工单、下达/开始/完工/
  排产/成本、BOM 新建/启用
- 测试：`ManufacturingWorkOrderTest` 2/2（含库存批次直连与多级 BOM）
