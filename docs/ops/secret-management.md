# 密钥与配置管理

## 密钥清单

| 变量 | 用途 | 生产要求 |
|---|---|---|
| `JWT_SECRET` | 签发/校验访问令牌与刷新令牌 | 必填，≥32 字节，独立随机值 |
| `MFA_SECRET_KEY` | AES-256-GCM 加密用户 TOTP 密钥 | 必填，与 `JWT_SECRET` 不同 |
| `MFA_SECRET_KEYS` | 轮换用多密钥列表，第一把加密、全部解密 | 可选；设置后优先于 `MFA_SECRET_KEY` |
| `DB_PASSWORD` | 应用数据库账号密码 | 必填，或使用 IAM/证书认证 |
| `REDIS_PASSWORD` | Redis 访问密码 | 建议必填；无密码时依赖网络隔离 |
| `MYSQL_ROOT_PASSWORD` | Compose 中 MySQL root | 仅部署环境使用 |
| `MYSQL_PASSWORD` | Compose 中应用数据库账号 | 仅部署环境使用 |
| `SMTP_PASSWORD` | 催缴邮件 SMTP 密码 | 启用邮件时必填 |
| `SMS_WEBHOOK_TOKEN` | 短信网关 Bearer Token | 启用短信时必填 |
| `PAYMENT_SECRET` | 支付回调 HMAC 密钥 | 启用在线支付时必填 |

生成方式：

```bash
openssl rand -base64 48
```

## 存放方式

- 本仓库不存放任何生产密钥；`deploy/.env.prod` 只存在于服务器，权限 `chmod 600`。
- 后端支持从工作目录 `.env` 读取（`spring.config.import`），仅用于本地开发，且已被 `.gitignore` 排除。
- 容器/K8s 环境优先使用平台 Secret（K8s Secret、Docker secret、Vault、云 KMS），不要写进镜像或 Compose 文件。
- 密钥不得出现在日志、前端打包产物、Git 历史与工单截图中。

## 启动校验

`ProductionSecretCheck` 在 `prod` profile 下启动时执行：

1. `JWT_SECRET` 为空或等于开发默认值 → 拒绝启动；
2. `MFA_SECRET_KEY` 为空或等于开发默认值 → 拒绝启动；
3. 数据库/Redis 密码为空 → 记录警告（允许 IAM/网络隔离场景）。

生产 Compose 已设置 `SPRING_PROFILES_ACTIVE=prod`，因此缺失密钥会直接启动失败，而不是带默认值上线。

## 轮换

### JWT_SECRET

- 轮换后所有已签发的访问/刷新令牌立即失效，用户需要重新登录。
- 建议在维护窗口执行：更新密钥 → 滚动重启后端 → 通知用户重新登录。
- 当前为单密钥实现，不支持新旧密钥并行校验；如需零中断轮换，需要扩展为多密钥（kid）方案。

### MFA_SECRET_KEY / MFA_SECRET_KEYS

- TOTP 密钥以 MFA 密钥加密存储。支持 `MFA_SECRET_KEYS="新密钥,旧密钥"`：
  - 第一把用于加密新密钥；
  - 全部密钥参与解密，因此轮换期间旧绑定仍可登录。
- 轮换步骤：
  1. 配置 `MFA_SECRET_KEYS=新密钥,旧密钥` 并重启；
  2. 确认所有用户完成一次登录/改绑后，再移除旧密钥；
  3. 旧密钥移除后，仍由旧密钥加密的绑定将无法解密，需要重新绑定。
- 不要把 MFA 密钥与 `JWT_SECRET` 复用：前者泄露会导致所有 TOTP 密钥可解密。

### 数据库 / Redis 密码

- 先在数据侧修改密码，再更新应用配置并滚动重启；确认健康检查通过后删除旧凭据。
- 备份文件包含业务数据，需加密存储并限制访问。

## 上线检查单

- [ ] `JWT_SECRET`、`MFA_SECRET_KEY` 为独立随机值，长度 ≥32 字节
- [ ] `deploy/.env.prod` 权限 600，不在 Git 中
- [ ] 使用 `SPRING_PROFILES_ACTIVE=prod` 启动，确认未因默认密钥被拒绝
- [ ] 数据库与 Redis 不暴露公网端口
- [ ] 备份文件加密，恢复演练可用
- [ ] 密钥轮换预案已写入值班手册
