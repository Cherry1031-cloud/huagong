# M0-06 组织 / 用户 / 角色 / 菜单管理

> 本模块先完成后端 API；前端页面与动态路由在 M0-08 一起接入。

## 接口

### 部门 `/api/v1/system/depts`

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `/tree` | `system:dept:query` | 部门树 |
| POST | `` | `system:dept:create` | 新增，返回字符串 ID |
| PUT | `/{id}` | `system:dept:update` | 修改（禁止移动到自己的下级） |
| DELETE | `/{id}` | `system:dept:delete` | 删除（有下级/用户时拒绝） |

### 岗位 `/api/v1/system/posts`

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `` | `system:post:query` |
| POST | `` | `system:post:create` |
| PUT | `/{id}` | `system:post:update` |
| DELETE | `/{id}` | `system:post:delete` |

### 用户 `/api/v1/system/users`

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `` | `system:user:query` | 分页：`current/size/keyword/status/deptId` |
| GET | `/{id}` | `system:user:query` | 详情（含部门/岗位名称、角色） |
| POST | `` | `system:user:create` | 创建（BCrypt 密码，分配角色） |
| PUT | `/{id}` | `system:user:update` | 修改资料/状态/角色 |
| DELETE | `/{id}` | `system:user:delete` | 软删除（不能删自己/内置 admin） |
| PUT | `/{id}/status` | `system:user:update` | 启用/停用（不能停用自己） |
| PUT | `/{id}/password` | `system:user:update` | 重置密码（8-64 位） |
| GET | `/{id}/roles` | `system:user:query` | 角色 ID 列表 |

### 角色 `/api/v1/system/roles`

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `` | `system:role:query` | 分页 |
| GET | `/all` | `system:role:query` | 全部启用角色 |
| GET | `/{id}` | `system:role:query` | 角色 + 菜单 ID + 自定义部门 ID |
| POST | `` | `system:role:create` | 新增 |
| PUT | `/{id}` | `system:role:update` | 修改（编码唯一） |
| DELETE | `/{id}` | `system:role:delete` | 删除（超级管理员/已分配用户时拒绝） |
| PUT | `/{id}/menus` | `system:role:update` | 分配菜单/按钮 |
| PUT | `/{id}/data-scope` | `system:role:update` | 设置数据范围与自定义部门 |

### 菜单 `/api/v1/system/menus`

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `/tree` | `system:menu:query` | 菜单树（含按钮） |
| POST | `` | `system:menu:create` | 新增（路由名唯一） |
| PUT | `/{id}` | `system:menu:update` | 修改（禁止移动到自己的下级） |
| DELETE | `/{id}` | `system:menu:delete` | 删除（有下级时拒绝） |

## 关键规则

- 所有写操作使用 `@Transactional`
- 唯一性：部门编码、岗位编码、用户名、角色编码、菜单路由名
- 删除保护：部门有下级/用户、岗位有用户、角色已分配用户、菜单有下级
- 内置保护：`admin` 用户、`R_SUPER` 角色、当前登录用户
- ID 在 JSON 中统一序列化为**字符串**（雪花 ID 超出 JS 安全整数范围）
- 分页返回 `{ records, total, current, size }`
- 所有接口返回 `{ code, msg, data, traceId }`，HTTP 200

## 测试

`SystemManageControllerTest`（4 个用例，`@Transactional` 回滚）：

- 部门新增/修改/删除 + 树查询
- 用户创建/分页/重置密码/停用后登录失败/删除
- 角色创建/分配菜单/自定义数据范围/删除，菜单创建/树查询/删除
- 销售账号访问用户管理返回 `A0403`

后端当前共 **32 个测试**通过。

## 待办

- 前端页面 `/system/user`、`/system/role`、`/system/menu`、`/system/dept`
- 与 M0-08 的动态路由、按钮权限一起接入
