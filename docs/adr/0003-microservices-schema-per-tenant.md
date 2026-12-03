# ADR 0003：微服务化与每租户独立 Schema

- 状态：已接受
- 日期：2026-12-03

## 背景

当前系统是 Spring Modulith 模块化单体，所有租户共用一套 MySQL 表，通过
`tenant_id` 区分。业务模块之间大量共享 Mapper、数据库 JOIN 和本地事务。

随着模块增加，出现以下问题：

- 改一个模块经常牵动其他模块，需要整体重新打镜像部署
- 单库单表随租户和业务数据增长，性能和隔离风险上升
- 无法按模块独立扩容、回滚和发布
- 租户之间只有逻辑隔离，没有物理隔离

目标：

1. 支持共享库、独立 Schema、独立数据库三种租户隔离
2. 按业务域拆成多个服务，每个服务独立镜像
3. 使用 Kubernetes 管理，阿里云 ALB 做入口负载均衡
4. 服务之间通过 API/事件通信，禁止跨服务数据库访问

## 决策

### 1. 默认租户隔离：每租户独立 Schema

- 默认：一个 MySQL 实例，每个租户一个 database/schema
- 小租户/试用：可退回共享 Schema + `tenant_id`
- 大客户/独立账套：升级为独立 MySQL 实例
- 控制面保存：`tenant_id -> isolation_mode -> dsn/schema`

不做“一个租户一个 MySQL 分区”：

- MySQL 分区表不能有外键
- 主键/唯一键必须包含分区键，现有 `id` 主键需要改
- 分区不是物理隔离，单库故障仍然影响全部租户
- 租户数量增加后分区维护成本高

大表（日志、凭证、流水）按时间分区，不按租户分区。

### 2. 服务边界

```text
gateway
identity-service
crm-service
sales-service
inventory-service
purchase-service
finance-service
hr-service
approval-service
notification-service
report-service
file-service
```

每个服务：

- 独立代码目录、独立数据库 Schema、独立镜像
- 独立 CI/CD、版本号和回滚
- 只通过 REST/事件访问其他服务
- 禁止跨服务 JOIN 和跨服务事务

跨服务一致性使用 Outbox + Saga/补偿，不引入强分布式事务。

### 3. 部署

- 阿里云 ACK 托管 Kubernetes
- 阿里云 ALB Ingress 做七层入口和 TLS
- RDS MySQL、Redis、OSS 不放进 K8s
- Deployment + Service + HPA + PDB + 探针
- ConfigMap/Secret 管配置
- Helm/Kustomize + Argo CD 做 GitOps
- Prometheus/Grafana/Loki 做指标和日志
- WAF 放在 ALB 前

### 4. 迁移方式

采用 Strangler Fig，不一次性重写：

1. 架构定稿、服务边界、数据归属、API 契约
2. 网关 + identity/tenant 服务
3. file/notification/report 先拆
4. CRM、sales、inventory、purchase、finance、hr 逐个拆
5. 旧单体与新服务双跑、灰度切流
6. 下线旧模块

## 后果

### 正面

- 租户可以按需选择隔离级别
- 单模块发布不再整体重新打镜像
- 可按服务扩容和故障隔离
- 大客户可以独立数据库
- 为 K8s 和 ALB 做好准备

### 代价

- 需要动态数据源路由和每租户 Schema 迁移
- 需要租户开通/升级/备份/恢复流程改造
- 服务拆分后不能再依赖跨模块 JOIN
- 需要 API 契约、事件、Outbox、链路追踪
- 运维复杂度显著上升
- 迁移周期以月计，期间必须保持旧系统可用

## 不做

- 不做一次性大爆炸重写
- 不把 MySQL 放进 K8s
- 不按租户做 MySQL 分区
- 不在第一阶段引入 Service Mesh
- 不在没有 API 契约的情况下拆服务
