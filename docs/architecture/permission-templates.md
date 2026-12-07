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
MENU / BUTTON            item_value = 菜单/按钮权限码（也兼容数字菜单 ID）
MOBILE                   item_value = 移动端菜单权限码或菜单 ID；只匹配
                         route_name=mobile 根菜单下的菜单
DATA_SCOPE               item_value = ALL / DEPT_AND_CHILD / DEPT / SELF / CUSTOM
DEPT                     item_value = 部门 ID（CUSTOM 范围时写入 sys_role_dept）
COMPANY                  item_value = 公司 ID（写入 sys_role_company）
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
  CUSTOM 时替换 `sys_role_dept`；模板含 COMPANY 项时替换
  `sys_role_company`；同时记录 `sys_role_template`
- 权限码解析不到菜单时拒绝应用（避免静默丢失权限）；MOBILE 项解析到桌面
  菜单时同样拒绝
- 应用在租户数据源的本地事务中执行

## 角色公司范围（10n-3g）

`sys_role_company (tenant_id, role_id, company_id)`：

- 角色没有任何行 = 该角色**不限制**公司，用户按 `sys_user_company` 的授权看到公司
- 用户被分配的全部角色都有行时，可见公司 = `sys_user_company` 与这些行并集的
  交集；任一角色没有行则该用户不受角色公司范围限制
- `R_SUPER` 不受限制
- 应用模板时模板不含 COMPANY 项则保留角色现有公司范围，不扩权
- 清空角色公司（提交空列表）表示恢复“不限制”
- 旧单体与 identity 都提供 `PUT /api/v1/system/roles/{id}/companies`
  `{ ids: [] }`，identity 额外写 `ROLE_COMPANIES_ASSIGNED` 审计
- SCHEMA 隔离租户需先执行租户升级（V90）再使用该功能；共享租户随单体
  Flyway 迁移自动获得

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
ROLE_COMPANIES_ASSIGNED（身份角色公司范围变更）
```

查询：

```text
GET /api/v1/system/permission-changes?tenantId=&targetType=&page=&size=
```

前端权限模板页底部展示最近变更记录。审计写入失败只记录日志，不阻断变更。

## 验证（10n-3g）

```text
identity AuthFlowTest 18（含 MOBILE 只授予移动端子树、COMPANY 应用、角色公司审计）
identity 全量 58 / 0 fail / 0 skip
backend 全量 181 / 0 fail / 0 skip
frontend vue-tsc 通过
E2E permission-templates.spec.ts 5/5（含 COMPANY + MOBILE 应用）
E2E roles-users.spec.ts 5/5
E2E session-admin.spec.ts 8/8
```

本轮 E2E 在真实 MySQL/Redis + `frontend-e2e` 上执行。种子新增租户 2 的
两家公司与移动端菜单后，全局公司切换器出现，相关用例改为在页面卡片
（`.card-wrapper`）内断言，避免把全局选择器算作页面控件。

## 未完成

- 用户级模板（`sys_user_template`）未实现，避免与角色覆盖规则冲突
- 旧单体直接改角色/菜单/数据范围/公司范围的变更不在 identity 审计范围内；
  迁移写接口后才能完整追踪
- 旧单体的角色/菜单写接口仍保留；切换到 identity 前不能双写
