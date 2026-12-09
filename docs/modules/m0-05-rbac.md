# M0-05 RBAC 权限与数据范围

## 权限校验

在 Controller 方法（或类）上加：

```java
@RequiresPermission("system:user:create")
@PostMapping
public Result<Void> create(...) { ... }
```

规则：

- 多个权限码为 **any-of**：命中任意一个即通过
- `R_SUPER` 角色直接放行
- 权限来源：`sys_menu.permission`，通过 `sys_user_role → sys_role_menu` 关联
- 拒绝时抛 `AccessDeniedException`，统一返回 `A0403`（HTTP 200）
- 未登录请求由 Security 入口返回 `8888`

## 数据范围

有效范围按角色取**最宽**：

```
ALL > DEPT_AND_CHILD > DEPT > CUSTOM > SELF
```

| 范围 | 生成的 SQL 条件 |
|---|---|
| `ALL` | 不追加条件 |
| `DEPT` | `dept_column = 当前部门` |
| `DEPT_AND_CHILD` | `dept_column in (本部门及所有下级)` |
| `SELF` | `owner_column = 当前用户` |
| `CUSTOM` | `dept_column in (sys_role_dept 配置的部门)` |

### 使用方式

在 Mapper 的 select 方法上标注：

```java
@Select("select * from sys_user where deleted_at is null order by id")
@DataScope(deptColumn = "dept_id", ownerColumn = "id")
List<SysUser> selectScopedList();
```

拦截器会自动在 `where` 后追加条件，或插入到 `order by / limit / group by / having` 之前。

### 安全约定

- **没有登录上下文时按“无数据”处理**（fail-closed），不是返回全部
- 列名必须匹配 `[A-Za-z_][A-Za-z0-9_.]*`，否则抛异常
- 只内联经过校验的数字 ID，不拼接用户输入
- 适用于**简单单表 select**；复杂多表查询请在 Service 层显式构建条件（M1 的客户/合同会这样处理）

## 示例：M1 客户列表

```java
Page<Customer> page = customerMapper.selectPage(param.toPage(),
        Wrappers.<Customer>lambdaQuery()
                .like(StringUtils.hasText(param.getKeyword()), Customer::getName, param.getKeyword())
                .orderByDesc(Customer::getCreatedAt));
```

复杂场景可复用条件构造器：

```java
String condition = DataScopeCondition.build(
        CurrentUser.require(), "c.dept_id", "c.owner_id", Set.of());
```

## 测试覆盖

| 测试 | 覆盖 |
|---|---|
| `DataScopeConditionTest` | 5 种范围 + 非法列名 |
| `DataScopeInterceptorTest` | 匿名无数据、ALL、DEPT_AND_CHILD、SELF |
| `PermissionAspectTest` | 超管放行、无权限拒绝 A0403、匿名 8888 |
| `AuthControllerTest` | 不同角色返回不同角色/按钮 |

当前后端共 **28 个测试**通过。

## 用户级权限覆盖（V133，2026-12-09）

- 表 `sys_user_permission`：`user_id + permission + effect(GRANT|DENY)`
- 生效集合 = 角色菜单权限 ∪ 用户 GRANT − 用户 DENY；DENY 优先
- 每次请求由 `JwtAuthenticationFilter` 重新查询，修改后立即生效
- 菜单树同样排除被 DENY 的权限，并补入被 GRANT 的菜单
- 接口：
  - `GET /api/v1/system/users/permission-catalog` 全部权限编码
  - `GET /api/v1/system/users/{id}/permissions` 生效/授予/拒绝
  - `PUT /api/v1/system/users/{id}/permissions` 替换用户覆盖
  - 权限码 `system:user:permission`
- 前端：用户管理 → 单独授权，按权限编码选择“跟随角色/额外授予/拒绝”

## 字段与个人信息脱敏

- `crm:contact:sensitive` 控制联系人手机/邮箱/微信与客户电话/邮箱/税号明文
- 无该权限且非客户负责人时，列表与详情返回脱敏值（`139****5678`、`p***@example.com`）
- 默认授予超管、管理员、集团身份、销售经理；销售本人负责的客户仍可见明文
- 按钮级权限：后端注解强制；前端 `usePermission()` 读取 `/auth/getUserInfo`
  的 `buttons`，客户与质检页面已按权限隐藏新增/编辑/删除/转移/合并等按钮

## 测试

`UserPermissionTest`：用户 DENY 覆盖角色权限并返回 A0403；联系人敏感字段脱敏。
