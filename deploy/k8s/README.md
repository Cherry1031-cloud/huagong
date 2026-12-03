# Kubernetes / 阿里云 ACK 部署约定

目标架构见 `docs/architecture/target-platform.md`，决策见
`docs/adr/0003-microservices-schema-per-tenant.md`。

## 集群

- 阿里云 ACK 托管版
- 命名空间：`huagong-dev`、`huagong-test`、`huagong-prod`
- 入口：ALB Ingress Controller
- 镜像仓库：ACR，每个服务独立仓库
- 数据库：RDS MySQL（多可用区），不部署在 K8s
- 缓存：云 Redis
- 文件：OSS

## 每个服务的标准资源

```text
Deployment      副本数、滚动更新、探针、资源限制
Service         ClusterIP
HPA             CPU/QPS 扩缩容
PDB             最小可用副本
ConfigMap       非敏感配置
Secret          数据库密码、JWT 公钥、第三方密钥
ServiceAccount  RBAC
NetworkPolicy   只允许网关/必要服务访问
```

## 镜像命名

```text
registry.cn-beijing.aliyuncs.com/huagong/gateway:<git-sha>
registry.cn-beijing.aliyuncs.com/huagong/identity:<git-sha>
registry.cn-beijing.aliyuncs.com/huagong/crm:<git-sha>
...
```

一个服务一个镜像，一个服务一个版本，不再整体重打。

## 发布

- CI：测试 → 构建镜像 → 扫描 → 推送 ACR
- CD：Argo CD 同步环境仓库
- 生产：滚动更新 + 金丝雀
- 回滚：按服务回滚到上一个镜像 tag

## 租户 Schema

- 每个租户一个 database
- 迁移任务按租户执行
- 新租户开通时自动建库、执行迁移、初始化数据
- 备份按租户或按实例策略
- 大客户可切换到独立 RDS 实例；控制面只改 DSN 引用

## 待办

- [ ] ACK 集群与 ALB Ingress 创建
- [ ] ACR 仓库与拉取密钥
- [ ] RDS MySQL / Redis / OSS 申请
- [ ] 域名、证书、WAF
- [ ] 环境仓库与 Argo CD
- [x] gateway/identity Deployment/Service/HPA/PDB
- [ ] 其余服务的 Deployment/Service/HPA 模板
- [ ] 租户 Schema 迁移 Job 模板
- [ ] NetworkPolicy
- [ ] HPA 指标从 CPU 扩展到 QPS
- [ ] 监控与日志接入
