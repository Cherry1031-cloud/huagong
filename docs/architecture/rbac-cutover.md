# 旧 RBAC 写接口下线（权限模板切换）

权限模板应用会覆盖角色菜单、数据范围和自定义部门。旧单体的角色/菜单写接口
仍能修改同一批表，切换期间必须停写，否则权限会被悄悄覆盖，且变更不会进入
identity 的权限变更审计。

## 开关

后端：

```text
LEGACY_RBAC_WRITE_ENABLED=true    默认；保持旧行为
LEGACY_RBAC_WRITE_ENABLED=false   旧角色/菜单写接口返回 403
```

前端：

```text
VITE_LEGACY_RBAC_WRITE_ENABLED=Y  默认；角色/菜单页面可编辑
VITE_LEGACY_RBAC_WRITE_ENABLED=N  角色/菜单页面按钮置灰只读
```

两个开关必须同时切换，避免出现页面可点但接口 403 的状态。

受影响的后端接口：

```text
POST/PUT/DELETE /api/v1/system/roles/**
PUT  /api/v1/system/roles/{id}/menus
PUT  /api/v1/system/roles/{id}/data-scope
POST/PUT/DELETE /api/v1/system/menus/**
```

读接口不受影响。

## 切换顺序

1. 按 `permission-templates.md` 完成 V87 → identity → 网关开关 → V88/V89
2. 权限模板 E2E 通过
3. 后端设置 `LEGACY_RBAC_WRITE_ENABLED=false` 并重启
4. 前端以 `VITE_LEGACY_RBAC_WRITE_ENABLED=N` 重新构建/发布
5. 验证旧角色/菜单写接口返回 403，模板应用/审计正常

回滚：先恢复前端可编辑，再恢复后端开关；已通过模板写入的权限不会自动回滚，
需要按模板重新应用或从备份恢复。

## identity 角色 CRUD（10n-3e）

`/api/v1/system/roles/**` 已由 identity 提供与旧单体一致的 CRUD、菜单/数据范围
授权和用户角色分配，详见 `role-admin.md`。网关 `GATEWAY_PERMISSIONS_ENABLED=true`
时该前缀切到 identity；用户页通过 `VITE_IDENTITY_ROLE_ASSIGNMENT=Y` 调用
identity 的用户角色接口。

因此停写顺序为：先打开 permissions 网关、验证 identity 角色 CRUD，再关闭旧
RBAC 写开关。旧写开关关闭后，后端的用户角色 `roleIds` 写入也会被拒绝。

## 尚未完成

- 角色页/用户页浏览器 E2E
- 旧单体用户 CRUD 仍在 backend
- COMPANY/MOBILE 模板项未应用
