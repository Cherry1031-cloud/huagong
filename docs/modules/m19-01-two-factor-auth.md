# M19-01 两步验证（TOTP）

## 目标

在密码之外增加 TOTP 动态验证码，降低密码泄露、撞库和共享账号的风险；提供恢复码与管理员重置，避免用户丢失设备后永久无法登录。

## 数据模型

`sys_user_mfa`（租户隔离）：

| 字段 | 说明 |
|---|---|
| `user_id` | 用户，租户内唯一 |
| `secret` | Base32 TOTP 密钥，AES-256-GCM 加密存储 |
| `enabled` | 是否已确认启用 |
| `recovery_codes` | 未使用恢复码的 SHA-256 哈希，逗号分隔 |
| `confirmed_at` | 启用时间 |

密钥加密使用独立的 `MFA_SECRET_KEY`，不与 `JWT_SECRET` 复用。支持 `MFA_SECRET_KEYS`（逗号分隔）做多版本轮换：第一把用于加密，全部用于解密，旧密钥保留期间用户无需重新绑定。

## 登录流程

1. `POST /auth/login` 用户名密码正确后：
   - 未启用 2FA：返回 `token` + `refreshToken`（原行为）。
   - 已启用 2FA：返回 `{ "mfaRequired": true, "mfaToken": "..." }`，不签发访问令牌，不更新最后登录时间。
2. `POST /auth/mfa/verify` 提交 `mfaToken` + 动态码/恢复码：
   - 成功：签发访问与刷新令牌，`mfaToken` 立即加入黑名单（一次性）。
   - 失败：计入 MFA 失败次数，连续 5 次锁定 15 分钟；写入登录日志。
3. `mfaToken` 类型为 `mfa`，有效期 5 分钟，JWT 过滤器拒绝将其作为访问令牌使用。

## WebAuthn / Passkey

除 TOTP 外，用户可注册 Passkey（指纹、面容、安全密钥）并用于无密码登录。

- 表 `sys_user_webauthn`：credentialId、注册响应 JSON、签名计数、transports
- 注册（需登录）：
  - `POST /auth/webauthn/register/options`：返回 challengeId 与 PublicKeyCredentialCreationOptions
  - `POST /auth/webauthn/register`：校验 attestation 并保存凭据
- 登录（免登录）：
  - `POST /auth/webauthn/login/options`：按用户名/租户返回 allowCredentials
  - `POST /auth/webauthn/login`：校验 assertion，更新签名计数并签发令牌
- challenge 存 Redis，5 分钟有效且一次性消费
- 签名计数随每次断言更新，防止凭据克隆
- 配置：`WEBAUTHN_RP_ID`、`WEBAUTHN_RP_NAME`、`WEBAUTHN_ORIGIN`（生产必须与访问域名一致）
- 个人中心支持添加/删除 Passkey；登录页提供“使用 Passkey 登录”
- Playwright 使用 Chrome 虚拟认证器覆盖“注册 → 退出 → Passkey 登录”

## 接口

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/auth/mfa/verify` | 公开（需 mfaToken） | 完成二次验证 |
| GET | `/auth/mfa` | 登录用户 | 查询启用状态与剩余恢复码 |
| POST | `/auth/mfa/setup` | 登录用户 | 生成密钥、二维码与 otpauth URI |
| POST | `/auth/mfa/enable` | 登录用户 | 密码 + 动态码确认，返回 10 个恢复码 |
| POST | `/auth/mfa/disable` | 登录用户 | 密码 + 动态码关闭 |
| POST | `/auth/mfa/recovery-codes` | 登录用户 | 动态码验证后重新生成恢复码 |
| DELETE | `/system/users/{id}/mfa` | `system:user:update` | 管理员重置丢失设备 |

## 安全设计

- TOTP：RFC 6238，HMAC-SHA1，6 位，30 秒周期，±1 个时间窗。
- 恢复码：10 个 8 位字符，使用一次即作废，仅以 SHA-256 哈希落库。
- 恢复码与 TOTP 密钥只在生成/绑定响应中返回一次。
- 二维码由后端生成 PNG（ZXing），不依赖第三方二维码服务。
- 启用与关闭 2FA 都必须同时验证当前密码与动态码，避免会话被劫持后攻击者绑定自己的验证器。
- 启用时返回恢复码；关闭时清空密钥与恢复码。
- 管理员重置记录审计日志（`reset-mfa`）。
- 租户可开启“强制两步验证”：未绑定用户仍可登录并访问个人中心，但业务接口返回 `A0411`，前端自动跳转个人中心引导绑定。
- 强制策略只放行 `/auth/**`、`/route/**`、`/public/**`，避免未绑定用户绕过限制。

## 前端

- 登录页：密码通过后切换到动态码步骤，支持 6 位动态码或 `XXXX-XXXX` 恢复码，可返回重新输入账号。
- 个人中心：启用（扫码/手动密钥 + 动态码 + 当前密码确认）、恢复码一次性展示与复制、重新生成恢复码、关闭 2FA。
- 用户管理：列表新增“重置2FA”，用于用户丢失设备后的恢复。

## 验证

`MfaTest`（5 个用例）：

1. 启用后登录返回 `mfaRequired`，`mfaToken` 不能访问业务接口，验证后成功登录；
2. 恢复码可登录且只能用一次；用户可自行关闭 2FA 后恢复密码单因素登录；
3. 未绑定直接启用、错误动态码均被拒绝；
4. 管理员可重置丢失设备的 2FA；
5. 强制 2FA 租户在绑定前业务接口返回 `A0411`，绑定后恢复。

`MfaCipherTest` 覆盖新旧密钥并行解密与旧密钥停用后的拒绝。

`WebAuthnTest` 覆盖注册 options 与未注册 Passkey 的登录拒绝。

Playwright 使用 Chrome 虚拟认证器覆盖“注册 Passkey → 退出 → 无密码登录”，并保留“密码 → 动态码 → 首页”用例；后端全量 163 个测试通过。

## 已知限制

- 不含短信/邮件验证码；Passkey 作为独立无密码登录方式，未与 TOTP 强制策略联动。
- 启用 2FA 不会主动吊销此前签发的刷新令牌；如需强制下线需结合令牌黑名单扩展。
- Passkey 需要 HTTPS（或 localhost），HTTP 部署无法使用。
- 强制策略在每次请求校验，多一次 MFA 记录查询（后续可缓存）。
- 密钥轮换通过 `MFA_SECRET_KEYS` 支持多版本并行；旧密钥全部移除后旧绑定才失效。
