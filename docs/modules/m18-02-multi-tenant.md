# M18-02 多租户隔离与租户开通

## 租户模型

`sys_tenant`：编码（唯一）、名称、套餐、用户上限、Logo、独立域名、状态、到期日、备注。

- 初始租户 `default`（id=1）为平台租户
- 租户编码只允许小写字母、数字、下划线、中划线
- 租户到期或停用后无法登录
- 只有平台租户（tenant=1）的 `R_SUPER` 可以管理租户

## 套餐与配额

- 套餐：BASIC / STANDARD / PRO（仅记录，计费未实现）
- `max_users`：租户用户上限，创建用户时校验，超限返回 `A0409`

## 白标品牌

- `logo_url` / `theme_color` / `domain`：租户 Logo、主题色与独立域名
- 公开接口 `GET /api/v1/public/tenant/branding`（免登录）按以下顺序解析：
  1. `tenantCode` 参数（登录页输入租户编码时）
  2. 请求 `X-Forwarded-Host` / `Host` 与租户 `domain` 匹配
  3. 平台租户 `default`
- 停用或到期租户不会用于品牌解析
- 前端启动及登录时加载品牌，应用于登录页、侧边栏 Logo、系统名称、浏览器标题与主色
- Logo 为空时回退为内置“山东宇硕化工有限公司”图标与名称；主题色为空时使用用户主题设置

## 数据隔离

- MyBatis-Plus `TenantLineInnerInterceptor` 自动为所有业务表追加
  `tenant_id = 当前租户` 条件，并在插入时写入租户
- `sys_tenant` 表不参与租户过滤
- JWT 携带 `tenantId`，JwtAuthenticationFilter 在每次请求设置
  `TenantContext`，请求结束清理
- 登录、刷新令牌均按租户上下文查询用户
- 所有查询、更新、删除天然隔离，跨租户不可见

## 登录

登录请求新增可选 `tenantCode`：

```json
{ "userName": "admin", "password": "Admin@123", "tenantCode": "acme" }
```

- 不传时使用 `default`
- 登录页新增“租户编码（默认 default）”输入
- 登录失败锁定键为 `租户编码:用户名`

## 租户开通

新增租户时自动复制平台基础数据：

- 部门、岗位
- 菜单（父子关系重映射）
- 角色、角色菜单授权、角色数据权限
- 字典类型/字典项、系统参数
- 编号规则（序号清零）
- 会计科目、提成规则
- 管理员账号与 `R_SUPER` 角色

新租户管理员可直接使用租户编码 + 账号密码登录。

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/system/tenants` | `system:tenant:query` |
| POST | `/api/v1/system/tenants` | `system:tenant:create` |
| PUT | `/api/v1/system/tenants/{id}` | `system:tenant:update` |

## 前端

- 系统管理 → 租户管理：列表、新增、编辑
- 新增时可设置租户编码、名称、到期日、管理员账号/密码
- 登录页支持填写租户编码

## 验证

- `TenantTest`
  - 创建租户并自动初始化菜单/角色/管理员
  - 新租户管理员登录成功，客户列表为空
  - 新租户创建客户后，平台租户查询不到
  - 新租户菜单路由正常返回
  - 重复租户编码 → `A0409`
  - 按域名/租户编码解析白标品牌，未知域名回退 `default`
  - 停用租户令牌被拒绝
- 后端全量 **148 个测试通过**；前端 `vue-tsc`、`pnpm build` 与 Playwright E2E 通过

## 已知限制

- 未提供租户删除/归档，停用即可
- 未做租户级计费；套餐/用户配额已落库并生效
- 白标已应用 Logo/名称/标题/主色；邮件模板与登录页背景图尚未按租户换肤
- 文件存储未按租户分目录（数据库记录已隔离）
- Redis 登录限流按 IP，不区分租户
- 每次请求校验租户状态与到期日，存在一次额外查询（后续可加缓存）
