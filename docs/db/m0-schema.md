# M0 平台数据库结构

> 迁移脚本：`backend/src/main/resources/db/migration/V1__platform_schema.sql`、`V2__platform_seed.sql`
> 数据库：MySQL 8.0，`utf8mb4_0900_ai_ci`

## 约定

- 所有业务表带 `tenant_id`（当前固定 1）、`created_at`、`updated_at`、`deleted_at`、`version`
- 软删除：`deleted_at IS NULL` 为有效；删除写当前时间
- 乐观锁：`version` 自增校验
- 主键：`BIGINT`，由应用侧雪花算法生成；JSON 输出为字符串，避免 JS 精度丢失
- 金额/数量：`DECIMAL(18,4)`；税率 `DECIMAL(8,4)`
- 菜单类型：`M` 目录、`C` 菜单、`F` 按钮
- 数据范围：`ALL` / `DEPT` / `DEPT_AND_CHILD` / `SELF` / `CUSTOM`

## 表清单

| 表 | 用途 |
|---|---|
| `sys_dept` | 部门树 |
| `sys_post` | 岗位 |
| `sys_user` | 用户 |
| `sys_role` | 角色（含数据范围） |
| `sys_menu` | 菜单/按钮/路由 |
| `sys_user_role` | 用户-角色 |
| `sys_role_menu` | 角色-菜单 |
| `sys_role_dept` | 角色-自定义数据范围部门 |
| `sys_dict_type` | 字典类型 |
| `sys_dict_item` | 字典项 |
| `sys_config` | 系统参数 |
| `sys_file` | 附件元数据 |
| `sys_audit_log` | 操作审计（before/after JSON） |
| `sys_login_log` | 登录日志 |
| `sys_number_rule` | 编号规则与流水 |

## ER 图

```mermaid
erDiagram
    SYS_DEPT ||--o{ SYS_DEPT : parent
    SYS_DEPT ||--o{ SYS_USER : has
    SYS_POST ||--o{ SYS_USER : has
    SYS_USER ||--o{ SYS_USER_ROLE : has
    SYS_ROLE ||--o{ SYS_USER_ROLE : has
    SYS_ROLE ||--o{ SYS_ROLE_MENU : has
    SYS_MENU ||--o{ SYS_ROLE_MENU : has
    SYS_ROLE ||--o{ SYS_ROLE_DEPT : scope
    SYS_DEPT ||--o{ SYS_ROLE_DEPT : scope
    SYS_DICT_TYPE ||--o{ SYS_DICT_ITEM : type
```

## 关键字段

### sys_menu

| 字段 | 说明 |
|---|---|
| `parent_id` | 0 为根 |
| `route_name` | 前端路由名，租户内唯一（如 `system_user`） |
| `title` | 菜单标题 |
| `type` | M/C/F |
| `path` / `component` | 路由路径 / 组件 key（如 `view.manage_user`） |
| `permission` | 权限标识（如 `system:user:create`） |
| `visible` / `keep_alive` / `constant` | 前端 meta 开关 |
| `sort` | 同级排序 |

### sys_number_rule

| 字段 | 说明 |
|---|---|
| `code` | 业务类型（CUSTOMER / CONTRACT / RECEIPT ...） |
| `prefix` | 前缀（KH / HT / SK ...） |
| `date_pattern` | 日期段格式 |
| `seq_length` | 流水号位数 |
| `reset_cycle` | DAILY / MONTHLY / YEARLY / NEVER |
| `current_seq` / `current_period` | 当前流水与周期，生成时行锁更新 |

## 种子数据

| 数据 | 数量 |
|---|---:|
| 部门 | 6 |
| 岗位 | 7 |
| 角色 | 7 |
| 用户 | 3 |
| 菜单 | 16（3 页面 + 12 按钮 + 1 目录） |
| 角色菜单 | 32 |
| 字典类型/字典项 | 8 / 28 |
| 系统参数 | 3 |
| 编号规则 | 5 |

开发账号（**仅本地演示，上线前必须改密**）：

| 用户名 | 密码 | 角色 | 部门 |
|---|---|---|---|
| `admin` | `Admin@123` | 超级管理员 | 总经办 |
| `sales_mgr` | `Admin@123` | 销售经理 | 销售部 |
| `sales01` | `Admin@123` | 销售代表 | 销售部 |

## 重置本地库

```bash
cd deploy
docker compose down -v      # 会删除本地 MySQL 数据卷
docker compose up -d mysql redis
# 重启后端，Flyway 会重新执行 V1/V2
```
