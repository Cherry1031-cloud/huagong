# M0-08 前端基座与系统页面

## 后端动态路由

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/v1/route/getConstantRoutes` | 公开；登录/403/404/500 |
| GET | `/api/v1/route/getUserRoutes` | 按当前用户菜单生成路由树 + `home` |
| GET | `/api/v1/route/isRouteExist` | 动态路由存在性检查 |

映射规则：

- `sys_menu` 的 `M/C` 转路由，`F`（按钮）只进 `buttons` 权限，不做路由
- `name = route_name`、`path`、`component`、`meta.title/icon/order/hideInMenu/keepAlive/constant`
- `super admin` 返回全部启用菜单；其他用户按角色-菜单关联
- **顶级单层路由的 component 必须是 `layout.base$view.xxx`**（V4 已修正首页）

## 首页路由（V3/V4）

- `V3__home_menu.sql` 增加 `home` 菜单（`/home`，`view.home`）
- `V4__fix_home_route_component.sql` 修正为 `layout.base$view.home`
- 根路由 `/` 默认重定向 `/home`，登录后不再落到 not-found/403

## 前端接入

- `.env`：`VITE_AUTH_ROUTE_MODE=dynamic`、`VITE_SERVICE_BASE_URL=http://localhost:8080/api/v1`
- 登录页：默认 `admin / Admin@123`，移除 Soybean 演示账号
- 品牌：登录标题、侧边栏 logo、页脚改为山东宇硕化工有限公司
- 密码规则：8-64 位，至少字母 + 数字（支持 `@` 等特殊字符）
- Token 存储：`SOY_token` / `SOY_refreshToken`，401 自动刷新（9999）与登出（8888）
- 登录“记住我”默认开启：刷新令牌 30 天，关闭后 7 天；访问令牌 2 小时并自动续期

## 已实现页面

| 路由 | 页面 | 能力 |
|---|---|---|
| `/home` | 工作台 | 欢迎、统计占位、快捷入口、进度 |
| `/system/user` | 用户管理 | 列表/搜索/分页、新增、编辑、删除（部门/岗位/角色下拉） |
| `/system/role` | 角色管理 | 列表/搜索/分页、新增、编辑、删除、数据范围 |
| `/system/menu` | 菜单管理 | 菜单/按钮树形只读展示 |

页面数据全部走真实后端（`/api/v1/system/*`），不再是 Mock。

## 验证

- 后端 **40 个测试**通过（新增 `RouteControllerTest`）
- 前端 `pnpm typecheck` 通过
- 真实浏览器验证：登录 → 首页 → 用户/角色/菜单页面，数据与顶部/侧边栏正常
- 截图：`shots/home-erp.png`、`shots/system-user.png`、`shots/system-role.png`、`shots/system-menu.png`、`shots/user-modal.png`

## M0-08b 已补齐

- `V5__system_pages_menu.sql`：部门/字典/审计菜单及按钮权限
- 部门管理：树形列表、新增、编辑、删除、上级部门选择
- 字典管理：字典类型分页、字典项列表、类型/字典项 CRUD
- 审计日志：审计日志与登录日志双 Tab、筛选、分页
- 角色：菜单权限树形勾选保存；自定义数据范围部门勾选
- 菜单：新增/编辑/删除，父级菜单树、类型/组件/权限等字段
- 用户：重置密码、启用/停用按钮

## 待办

- 个人中心 / 修改密码
- 角色菜单树按类型（目录/菜单/按钮）分组展示优化
