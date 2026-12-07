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
- access/refresh 携带 `sid`（会话 id）；MFA challenge token 不带 sid
- Redis 存 refreshToken 黑名单与会话注册表
- 退出时删除会话并拉黑当前 accessToken 和 refreshToken
- MFA challenge token 单独类型，只能调 MFA 验证接口

## 会话模型（2026-12-06，Phase 10n-1/10n-2）

Redis：

```text
huagong:session:{tenantId}:{sessionId}      hash：userId, username, ip, ua,
                                            loginAt, lastSeenAt, refreshJti, expiresAt
huagong:session:user:{tenantId}:{userId}    set<sessionId>（按用户踢下线）
huagong:session:tenant:{tenantId}           set<sessionId>（在线列表）
```

- TTL 与 refresh token 一致：默认 7 天，记住我 30 天；刷新时续期并更新
  `refreshJti`、`lastSeenAt`
- 登录成功（含 MFA 二次验证）创建会话并签发带 `sid` 的 access/refresh
- 刷新时校验会话存在且 `refreshJti` 匹配；旧 refresh 已轮换/失效则拒绝
- 退出删除会话并拉黑两个 token
- 旧 token 无 `sid`：过渡期放行，刷新时自动补建新会话；后续网关强制校验可
  收紧
- `identity.redis-enabled=false` 时退化为单实例内存会话（仅开发/测试）

内部接口（`X-Internal-Token`）：

```text
GET  /internal/sessions?tenantId=
POST /internal/sessions/{sessionId}/kick?tenantId=
POST /internal/sessions/kick-user?tenantId=&userId=
```

- 踢下线删除 Redis 会话并拉黑 refresh JTI

## 会话过期独立扫描（Phase 10n-2g）

- Redis ZSET `huagong:session:expiry`，member=`tenantId:sessionId`，
  score=会话过期时间；登录/刷新写入或更新，退出/踢人删除
- `SessionExpiryScanner` 默认每 60 秒扫描（`SESSION_EXPIRY_SCAN_MS`）
- Lua 脚本原子 `ZRANGEBYSCORE + ZREM` 领取到期成员，多副本只有一个实例处理
- 领取后若会话已刷新（`expiresAt` 在未来）则重新入队，不写审计
- 真正过期：写 `SESSION_EXPIRED` 审计，删除 hash、user/tenant 索引和会话
- 会话已退出/被踢（hash 不存在）时不重复写审计
- 处理异常会将成员重新入队；Redis 故障只记录日志，不影响登录
- 无 Redis 时退化为内存扫描

## 网关键权（2026-12-06，Phase 10n-2b）

网关在解析 JWT 后、透传租户头前检查：

```text
sid 存在：Redis huagong:session:{tenantId}:{sid} 必须存在，否则 401 A0403
sid 缺失：strict-sid=false 时过渡放行；true 时 401
Redis 异常：fail-open=false 时返回 503 / 8888；true 时放行（仅开发/应急）
```

开关（默认关闭）：

```text
GATEWAY_SESSION_CHECK_ENABLED=false
GATEWAY_SESSION_STRICT_SID=false
GATEWAY_SESSION_FAIL_OPEN=false
GATEWAY_SESSION_CACHE_MS=1000
```

- 结果本地缓存 1 秒，踢下线最多 1 秒后生效
- gateway 侧有真实 Redis Testcontainers：会话命中/缺失、缓存过期后踢出生效、
  两个副本共享同一 Redis、Redis 不可达时的 503 与 fail-open 行为
- Redis 地址/密码通过 `REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD` 注入，
  NetworkPolicy 放行 gateway/identity → Redis 6379
- 上线顺序：先部署带会话的 identity 与关闭开关的 gateway → 打开
  `SESSION_CHECK`（strict=false）观察 401/503 → 旧 token 退出后打开
  `STRICT_SID` → 生产保持 `FAIL_OPEN=false`

## 在线用户对外 API（Phase 10n-2d）

```text
GET  /api/v1/system/sessions?tenantId=&current=&size=
POST /api/v1/system/sessions/{sessionId}/kick
POST /api/v1/system/sessions/kick-user?tenantId=&userId=&reason=
```

- identity 自己解析 `Authorization` JWT（access 类型、未被撤销、sid 会话存在），
  不信任 `X-User-Id`/`X-User-Roles` 请求头
- 授权规则：
  - 租户 1 + `R_SUPER`：平台超管，可跨租户，`tenantId` 生效
  - 其他租户 + `R_SUPER`：租户超管，强制使用 JWT 的 tenantId；列表传其他租户被
    忽略，踢人传其他租户返回 403
  - 其他角色：403；未登录：A0401
- 踢人删除 Redis 会话、拉黑 refresh JTI，并写 `sys_session_audit`
- 列表不返回 token、refreshJti、密码等字段
- 网关开关 `GATEWAY_SESSIONS_ENABLED=false`（默认关闭）；关闭时
  `/api/v1/system/sessions` 继续走旧单体；网关拒绝外部访问 `/internal/**`

## 前端在线用户页面（Phase 10n-2e）

- 菜单：后端迁移 `V86__system_online_sessions_menu.sql` 新增
  `/system/sessions`（`view.manage_session`，权限码
  `system:session:query` / `system:session:kick`），仅授予 `R_SUPER`
- 页面：`frontend/src/views/manage/session/index.vue`
  - 平台超管显示租户筛选；租户超管不显示，固定本租户
  - 列表：用户、租户、IP、UA、登录/最近活跃/过期时间
  - 单会话踢出、按用户踢出、跨租户必填原因、二次确认、30 秒自动刷新
  - 网关 HTTP 401 与业务码 A0401/A0403 分别提示
- 安全前提：踢下线立即生效需要**同时**打开
  `GATEWAY_SESSION_CHECK_ENABLED=true` 与 `GATEWAY_SESSIONS_ENABLED=true`。
  只开 sessions 只能查到/删除 Redis 会话，旧 access token 仍可用到过期。
  启用顺序：先 check，再 sessions；回滚反向。

## 会话审计（Phase 10n-2f）

控制库表 `sys_session_audit`：

```text
id, tenant_id, session_id, user_id, action, actor_id,
reason, ip, ua, created_at
索引： (tenant_id, created_at)、(user_id, created_at)
```

已记录动作：

```text
LOGIN_SUCCESS / LOGIN_FAILURE
MFA_SUCCESS / MFA_FAILURE
REFRESH / SESSION_EXPIRED
LOGOUT / KICK / KICK_USER
```

- 登录、MFA、刷新、退出、会话失效、踢人/按用户踢人都会写审计
- 审计写入失败只记录日志，不阻断登录/退出/踢人
- 不记录 token、refreshJti、密码
- `SESSION_EXPIRED`：刷新时发现会话不存在且 token 未被撤销时记录；同时有
  独立过期扫描（见下）
- 清理任务：`SESSION_AUDIT_RETENTION_DAYS`（默认 90 天）与
  `SESSION_AUDIT_CLEANUP_CRON`（默认每天 03:30）
- 从 10n-2d 旧表升级时，启动后会检查列并自动补 `actor_id`、`ip`、`ua`；
  旧 `operator_id/operator_tenant_id` 保留为冗余列（不再写入）

尚未实现：权限模板/变更追踪；前端页面尚未接入审计查询。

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
GET  /internal/sessions?tenantId=
POST /internal/sessions/{sessionId}/kick?tenantId=
POST /internal/sessions/kick-user?tenantId=&userId=
```

只允许网关和其他内部服务访问，使用 `X-Internal-Token` 或 mTLS。

## 原生登录实现（2026-12-03）

已实现并通过测试，但默认关闭：

- `POST /api/v1/auth/login` 密码登录，按 `tenantCode` 路由到租户数据源
- `POST /api/v1/auth/mfa/verify` TOTP（RFC 6238，±1 窗口）或恢复码
- `POST /api/v1/auth/refreshToken` 轮换 refresh token，旧 token 立即拉黑
- `POST /api/v1/auth/logout` 拉黑 access + refresh token
- 登录限流：IP 失败窗口 + 账号连续失败锁定；Redis Key 与旧单体一致
- 登录日志写入租户 Schema 的 `sys_login_log`
- Token 与旧单体同构：相同 `JWT_SECRET`、issuer、claim 名称

开关：

```text
identity.native-auth-enabled  (env IDENTITY_NATIVE_AUTH_ENABLED)  默认 false
gateway.auth-native.enabled   (env GATEWAY_AUTH_NATIVE_ENABLED)   默认 false
gateway.auth-native.uri       (env IDENTITY_SERVICE_URI)          默认 http://identity:8080
```

未实现的原生路径（getUserInfo、profile、MFA 绑定、WebAuthn）在开关打开后
仍由 `AuthFacadeController` 代理到旧单体，因此网关可以整段切换
`/api/v1/auth/**`。回滚只需关闭两个开关。

启用前必须保证 identity 与 gateway/旧单体使用相同 `JWT_SECRET`，并配置
`MFA_SECRET_KEYS` 和可用的 Redis（多副本共享撤销/限流状态）。

## 租户 Schema 开通（2026-12-03）

Phase 2 为 identity 增加了独立 Schema 开通能力，默认关闭
（`IDENTITY_TENANT_PROVISIONING_ENABLED=false`）：

- 新租户：建库 → 每租户 Flyway → 从平台租户复制菜单/角色/字典/编号规则/
  会计科目 → 创建指定管理员 → 激活
- 失败：删库并删除未激活的 `sys_tenant` 行
- 备份/恢复：实例内 `tenant_<id>__bak_*` 快照，恢复前自动 safety 快照
- 存量 SHARED 租户不变；尚未提供 SHARED→SCHEMA 迁移工具

细节见 `docs/architecture/tenant-schema-routing.md`。

## 租户升级与存量迁移（2026-12-03，Phase 3a）

- 升级作业：扫描 SCHEMA 租户逐租户 Flyway 升级，`sys_tenant_migration`
  台账记录版本/状态/尝试次数；失败租户暂停登录，重试成功自动恢复；支持
  `repair` 清理失败历史
- 存量迁移：SHARED → SCHEMA，预检（dry-run 默认）→ 建库迁移 → 按 tenant_id
  复制 → 行数/金额/关键表校验 → 切换 isolation_mode/db_name；失败回滚 SHARED
- 所有开关默认关闭，内部接口需要 `X-Internal-Token`

细节见 `docs/architecture/tenant-schema-routing.md`。

## 迁移顺序

1. identity 只读租户目录（已完成）
2. identity 原生登录（已实现，开关默认关闭；登录日志由实际处理登录的服务写入）
3. 网关把 `/api/v1/auth` 切到 identity（开关已就绪，默认关闭）
4. 旧单体登录接口转为兼容代理
5. 下线旧登录逻辑

## 不做

- 不在 identity 中直接跨 Schema JOIN
- 不让网关查业务数据库
- 不在 identity 中保存业务数据
