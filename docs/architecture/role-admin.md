# identity 角色 CRUD 与用户角色分配（Phase 10n-3e）

身份服务现在拥有角色管理写路径，旧 RBAC 写开关关闭后仍可管理角色。

## API（`/api/v1/system/roles`）

```text
GET    /api/v1/system/roles?current=&size=&keyword=&status=
GET    /api/v1/system/roles/all
GET    /api/v1/system/roles/menu-tree
GET    /api/v1/system/roles/{id}
POST   /api/v1/system/roles
PUT    /api/v1/system/roles/{id}
DELETE /api/v1/system/roles/{id}
PUT    /api/v1/system/roles/{id}/menus          { ids }
PUT    /api/v1/system/roles/{id}/data-scope     { dataScope, deptIds }
GET    /api/v1/system/roles/users/{userId}      角色 ID 列表
PUT    /api/v1/system/roles/users/{userId}      { roleIds }
```

- 契约与旧单体一致（分页、`RoleView.menuIds/deptIds`、菜单树字段）
- `R_SUPER` 角色不能修改/删除；已分配给用户的角色不能删除
- 角色、菜单、数据范围、用户角色变更写入 `sys_permission_change`
- 用户角色变更在下次登录/刷新后进入 JWT

## 前端

- `VITE_IDENTITY_ROLE_ASSIGNMENT=Y`：用户页保存后调用 identity 的
  `/system/roles/users/{userId}`，不再把 `roleIds` 交给旧单体
- 角色页在 `GATEWAY_PERMISSIONS_ENABLED=true` 时自动请求 identity
- `VITE_LEGACY_RBAC_WRITE_ENABLED=N`：角色/菜单页只读

## 切换顺序

1. 部署 identity 新版本
2. 打开 `GATEWAY_PERMISSIONS_ENABLED=true`（`/system/roles/**` 切到 identity）
3. 验证角色 CRUD、菜单授权、数据范围、用户角色分配
4. 后端 `LEGACY_RBAC_WRITE_ENABLED=false`
5. 前端以 `VITE_LEGACY_RBAC_WRITE_ENABLED=N` 重新发布
6. `VITE_IDENTITY_ROLE_ASSIGNMENT=Y` 后用户页角色分配走 identity

回滚：先恢复前端开关，再恢复后端写开关；identity 写入的角色/授权如需回滚，
按 `sys_permission_change` 的 before_json 或数据库备份恢复。

## 未完成

- 角色页/用户页未做浏览器 E2E
- 旧单体用户 CRUD 仍在 backend；仅角色分配切到 identity
- COMPANY/MOBILE 模板项应用
