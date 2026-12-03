# 目标平台架构

日期：2026-12-03  
决策：ADR 0003

## 总览

```text
                         阿里云 ALB / WAF
                                |
                         ACK Ingress
                                |
                         gateway-service
                                |
        +-------+-------+-------+-------+-------+-------+
        |       |       |       |       |       |       |
     identity  crm    sales  inventory purchase finance  hr
        |       |       |       |       |       |       |
        +-------+-------+-------+-------+-------+-------+
                                |
                   RDS MySQL / Redis / OSS
```

审批、通知、报表、文件作为独立服务，异步消费业务事件。

## 租户隔离

| 模式 | 存储 | 适用 |
|---|---|---|
| SHARED | 共享 schema + tenant_id | 试用、小客户 |
| SCHEMA | 每租户独立 schema | 默认 |
| DATABASE | 每租户独立 MySQL 实例 | 大客户、独立账套 |

控制面表：

```text
sys_tenant
  id, code, name, isolation_mode, db_name, db_dsn_secret_ref, status
```

租户解析：

1. 登录时根据租户编码/域名定位租户
2. JWT 写入 tenant_id、tenant_code、isolation_mode
3. 网关校验并透传
4. 数据访问层按租户路由到对应 schema/实例
5. 服务账户只拥有对应租户 schema 的权限

## 数据归属

| 服务 | 拥有的数据 |
|---|---|
| identity | 用户、角色、菜单、租户、字典、审计、登录日志 |
| crm | 客户、联系人、线索、跟进 |
| sales | 报价、合同、发货、退货、售后 |
| inventory | 产品、仓库、库位、库存、批次、序列号 |
| purchase | 供应商、采购订单、采购退货 |
| finance | 应收、应付、发票、凭证、银行、费用 |
| hr | 员工、合同、考勤、请假、工资、提成 |
| approval | 审批流、审批实例、待办 |
| notification | 站内信、邮件、短信、Webhook |
| report | 只读报表模型 |
| file | 附件元数据与对象存储 |

其他服务不能直接读表，只能调 API 或消费事件。

## 服务通信

- 同步：REST + OpenAPI，内部 mTLS 或服务网格后续再加
- 异步：领域事件，Outbox 表 + 消息队列
- 幂等：所有写接口支持 Idempotency-Key
- 超时/重试/熔断：网关和客户端统一配置
- 分布式一致性：Saga/补偿，不做 XA

## Kubernetes

- 命名空间：`huagong-dev`、`huagong-test`、`huagong-prod`
- 每个服务：Deployment、Service、HPA、PDB、ConfigMap、Secret
- 入口：ALB Ingress，TLS 终止在 ALB
- 数据库：RDS MySQL，多可用区
- 缓存：Redis 云实例
- 文件：OSS
- 镜像：ACR，每个服务独立仓库/标签
- 发布：滚动更新 + 金丝雀
- GitOps：Argo CD 监听环境仓库

## 可观测性

- Prometheus + Grafana：服务指标、JVM、HTTP、数据库连接池
- Loki：结构化日志，traceId 贯穿
- Tempo/OpenTelemetry：后续接入链路追踪
- Alertmanager：真实邮件/企业微信/钉钉
- 每个服务暴露 `/actuator/health`、`/actuator/prometheus`

## 迁移阶段

### Phase 0：架构定稿（1–2 周）

- 服务边界、数据归属、API 契约
- 租户 Schema 命名、开通/备份/恢复方案
- K8s/ALB/RDS 网络与权限设计
- 现有单体 API 清单和依赖图

### Phase 1：平台底座（4–6 周）

- gateway-service
- identity/tenant-service
- 租户 Schema 动态路由
- ACK 开发集群、ALB Ingress、ACR、CI 模板

### Phase 2：低风险服务（4–6 周）

- file-service
- notification-service
- report-service
- 旧单体通过 API 调用新服务

### Phase 3：核心业务拆分（8–16 周）

按 CRM → sales → inventory → purchase → finance → hr 顺序，每个服务：

1. 建独立 schema
2. 迁数据和接口
3. 双写/双读校验
4. 灰度切流
5. 下线旧模块

### Phase 4：生产切换

- 全链路压测
- 备份恢复演练
- 灰度租户
- 回滚预案
- 旧单体只读保留一段时间

## 关键风险

- 跨模块 JOIN 和本地事务是最大拆分层碍
- 租户 Schema 迁移需要版本编排
- 服务拆分后报表需要读模型
- 运维复杂度上升，需要团队具备 K8s 能力
- 迁移期间不能停业务
