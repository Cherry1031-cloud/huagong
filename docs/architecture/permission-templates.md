# 权限模板（Phase 10n-3a/3b/3c）

权限模板是“可复用的权限包”，不新增第二套鉴权体系：模板应用到角色后，仍然
写入现有的 `sys_role_menu`、`sys_role.data_scope`、`sys_role_dept`。用户权限
继续通过角色获得。

## 数据模型（租户库）

```text
sys_permission_template       id, tenant_id, code, name, scope_type, status, remark
sys_permission_template_item  id, tenant_id, template_id, item_type, item_value
sys_role_template             tenant_id, role_id, template_id, applied_at
```

`item_type`：

```text
MENU / BUTTON / MOBILE   item_value = 菜单/按钮权限码（也兼容数字菜单 ID）
DATA_SCOPE               item_value = ALL / DEPT_AND_CHILD / DEPT / SELF / CUSTOM
DEPT                     item_value = 部门 ID（CUSTOM 范围时写入 sys_role_dept）
COMPANY                  item_value = 公司 ID（当前只存储，不应用）
```

## API（identity）

```text
GET    /api/v1/system/permission-templates?tenantId=&keyword=&status=
GET    /api/v1/system/permission-templates/{id}
POST   /api/v1/system/permission-templates
PUT    /api/v1/system/permission-templates/{id}
DELETE /api/v1/system/permission-templates/{id}
POST   /api/v1/system/permission-templates/{id}/apply   { roleId }
GET    /api/v1/system/permission-templates/roles/{roleId}
```

- identity 自行解析 JWT；`R_SUPER` 或权限码 `system:permission-template:manage`
  可管理
- 平台超管可指定 tenantId；租户超管强制本租户
- 应用到角色是**覆盖**语义：替换该角色的 `sys_role_menu`，更新 `data_scope`，
  CUSTOM 时替换 `sys_role_dept`；同时记录 `sys_role_template`
- 权限码解析不到菜单时拒绝应用（避免静默丢失权限）
- 应用在租户数据源的本地事务中执行

## 会话管理的权限码

`SessionAuthorizationService` 不再只认 `R_SUPER`：

```text
system:session:query   查看在线用户
system:session:kick    踢下线
```

`R_SUPER` 仍然直接通过；其他角色需要模板授予对应菜单/按钮权限码。

## 网关

```text
GATEWAY_PERMISSIONS_ENABLED=false      默认关闭
PERMISSIONS_SERVICE_URI=http://identity:8080
```

关闭时 `/api/v1/system/permission-templates` 继续走旧单体（无该接口）。

## 上线顺序（避免菜单先于网关出现）

V88 会创建“权限模板”菜单；如果此时 `GATEWAY_PERMISSIONS_ENABLED=false`，
菜单可见但页面请求落到旧单体会报错。推荐拆成两步迁移：

1. 部署 backend，设置 `SPRING_FLYWAY_TARGET=87`：只建模板表，不建菜单
2. 部署 identity，打开 `GATEWAY_PERMISSIONS_ENABLED=true`，验证
   `/api/v1/system/permission-templates`
3. 去掉 target 重新部署 backend，执行 V88（菜单）与 V89（审计）
4. 菜单出现后立即验证页面

切换前必须停用旧单体“角色管理”的写接口，或把角色/菜单 API 整体切到
identity；否则两边会互相覆盖，审计也会漏记。开关与顺序见
`docs/architecture/rbac-cutover.md`（`LEGACY_RBAC_WRITE_ENABLED=false`，
前端 `VITE_LEGACY_RBAC_WRITE_ENABLED=N`）。

## 权限变更审计（10n-4）

租户库表 `sys_permission_change`：

```text
id, tenant_id, target_type, target_id, actor_id, action,
before_json, after_json, ip, ua, created_at
索引：(tenant_id, created_at)、(tenant_id, target_type, target_id)
```

identity 记录：

```text
TEMPLATE_CREATED / TEMPLATE_UPDATED / TEMPLATE_DELETED
TEMPLATE_APPLIED（target_type=ROLE，after 含 templateId/menuCount/dataScope/deptCount）
```

查询：

```text
GET /api/v1/system/permission-changes?tenantId=&targetType=&page=&size=
```

前端权限模板页底部展示最近变更记录。审计写入失败只记录日志，不阻断变更。

## 未完成

- 用户级模板（`sys_user_template`）未实现，避免与角色覆盖规则冲突
- COMPANY/MOBILE 项只存储，未应用到角色/移动端菜单
- 旧单体直接改角色/菜单/数据范围的变更不在 identity 审计范围内；迁移写接口
  后才能完整追踪
- 旧单体的角色/菜单写接口仍保留；切换到 identity 前不能双写
