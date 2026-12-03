# identity-service 设计

日期：2026-12-03

## 职责

- 登录、刷新 Token、退出
- MFA / Passkey
- 用户、角色、菜单、字典、审计
- 租户注册表与隔离模式
- 为网关提供 JWT 公钥/密钥和租户目录

## 登录流程

```text
客户端
  -> POST /api/v1/auth/login
  -> identity 根据 tenantCode/域名查租户
  -> 根据 isolation_mode 路由到租户 Schema/实例
  -> 查用户、校验密码
  -> 如果 MFA 开启：返回 mfaToken，不返回正式 Token
  -> POST /api/v1/auth/mfa/verify
  -> 校验 TOTP/恢复码
  -> 签发 accessToken + refreshToken
```

JWT 至少包含：

```text
sub        userId
tenantId
tenantCode
isolationMode
roles
jti
exp
type       access
```

网关只做签名校验和租户头透传，不查用户表。

## Token

- accessToken 短期
- refreshToken 长期、可撤销
- Redis 存 refreshToken 白名单/黑名单
- 退出时拉黑当前 accessToken 和 refreshToken
- MFA challenge token 单独类型，只能调 MFA 验证接口

## 数据归属

identity 需要访问：

- 控制面：`sys_tenant`、租户 DSN/Secret 引用
- 租户面：`sys_user`、`sys_role`、`sys_menu`、`sys_user_role`、`sys_role_menu`、`sys_user_mfa`、`sys_login_log`

Schema-per-tenant 后，租户面数据在租户自己的 Schema 中，identity 必须通过租户路由访问，不能直接 JOIN 控制面。

## 内部接口

```text
GET /internal/tenants/{code}
GET /internal/tenants/by-domain/{domain}
POST /internal/token/verify
POST /internal/token/revoke
```

只允许网关和其他内部服务访问，使用 `X-Internal-Token` 或 mTLS。

## 迁移顺序

1. identity 只读租户目录（已完成）
2. identity 原生登录，与旧单体双写登录日志
3. 网关把 `/api/v1/auth` 切到 identity
4. 旧单体登录接口转为兼容代理
5. 下线旧登录逻辑

## 不做

- 不在 identity 中直接跨 Schema JOIN
- 不让网关查业务数据库
- 不在 identity 中保存业务数据
