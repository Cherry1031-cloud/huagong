# M0 平台基座 + M1 客户/合同 —— 实施规格

> 决策基线：Soybean Admin（Naive UI）+ Spring Boot + MySQL 8.0；业务蓝图模仿智邦国际 ERP。
> 目标：先跑通"登录 → 权限 → 客户 → 合同 → 收款计划"，为库存、采购、财务、提成工资打地基。

---

## 1. 范围与非目标

**M0 范围**
- 登录/登出/刷新令牌、当前用户、动态菜单
- 用户、角色、菜单、部门、岗位
- 字典、参数、编号规则、附件、审计日志、登录日志
- 数据范围（全部/本部门/本部门及下级/本人/自定义）
- 统一响应、异常、分页、导入导出、基础打印

**M1 范围**
- 客户档案（单位/个人）、联系人、跟进记录
- 合同（含明细）、金额计算、收款计划、合同状态
- 客户/合同列表、详情、导出、工作台卡片

**非目标（后续模块）**
- 库存、采购、财务收付款、发票、审批流引擎、打印模板设计器
- 多租户开通、移动端、提成工资（M5）

---

## 2. 工程结构

```
huagong/
├── frontend/          # Soybean Admin (example 分支)，Vue3 + Naive UI
├── backend/           # Spring Boot 3.x + Java 21 + Maven
│   ├── src/main/java/com/huagong/erp/
│   │   ├── common/        # 统一响应、异常、分页、工具、审计切面
│   │   ├── platform/      # 认证、RBAC、组织、字典、文件、编号
│   │   ├── crm/           # 客户、联系人、跟进
│   │   └── sales/         # 合同、明细、收款计划
│   └── src/main/resources/db/migration/   # Flyway
├── deploy/            # docker-compose、nginx、初始化脚本
├── docs/
└── tools/
```

---

## 3. 技术基线

| 项 | 选型 |
|---|---|
| 后端 | Java 17（本机 17.0.20.1）、Spring Boot 3.5.x、Spring Security 6、JWT（jjwt） |
| ORM | MyBatis-Plus（复杂报表用 XML） |
| 数据库 | MySQL 8.0，Flyway 迁移 |
| 缓存 | Redis（令牌黑名单、字典缓存；可选） |
| 文档 | springdoc-openapi / Knife4j |
| Excel | EasyExcel（导入导出） |
| 对象存储 | 本地磁盘（M0）→ MinIO（后续） |
| 前端 | Soybean Admin example 分支（Vue3 + Vite + TS + Pinia + Naive UI） |
| 测试 | JUnit 5 + Testcontainers(MySQL)；前端 Vitest + Playwright 冒烟 |
| 部署 | docker-compose：mysql + redis + backend + nginx(frontend) |

**约定**
- API 前缀 `/api/v1`；统一响应 `{ code, msg, data, traceId }`，HTTP 恒为 200
- 业务码：`0000` 成功、`8888` 登录失效（前端登出）、`9999` token 过期（前端刷新）
- 所有表带 `tenant_id`（当前固定 1，为未来多租户预留）、`created_at/updated_at/deleted_at/version`
- 金额 `DECIMAL(18,4)`；数量 `DECIMAL(18,4)`；税率 `DECIMAL(8,4)`
- 软删除 + 乐观锁；审计日志记录 before/after（敏感字段脱敏）

---

## 4. 数据模型

### 4.1 M0 平台表（`sys_`）

| 表 | 关键字段 |
|---|---|
| `sys_user` | username, password_hash, real_name, phone, email, dept_id, post_id, status, last_login_at |
| `sys_role` | code, name, data_scope(ALL/DEPT/DEPT_AND_CHILD/SELF/CUSTOM), status |
| `sys_menu` | parent_id, name, type(M目录/C菜单/F按钮), path, component, permission, icon, sort, visible |
| `sys_user_role` | user_id, role_id |
| `sys_role_menu` | role_id, menu_id |
| `sys_role_dept` | role_id, dept_id（CUSTOM 数据范围） |
| `sys_dept` | parent_id, name, code, leader, phone, sort, status |
| `sys_post` | code, name, sort, status |
| `sys_dict_type` | type, name, status |
| `sys_dict_item` | type, label, value, sort, color, status |
| `sys_config` | config_key, config_value, remark |
| `sys_file` | bucket, object_key, original_name, size, content_type, sha256, uploader_id |
| `sys_audit_log` | module, action, method, path, target_id, before_json, after_json, operator_id, ip, ua |
| `sys_login_log` | username, ip, ua, success, message |
| `sys_number_rule` | code, name, prefix, date_pattern, seq_length, reset_cycle, current_seq |

### 4.2 M1 业务表（`crm_` / `sal_`）

| 表 | 关键字段 |
|---|---|
| `crm_customer` | code, name, short_name, type(COMPANY/PERSON), category, level, source, industry, region, owner_id, dept_id, phone, email, tax_no, address, credit_limit, status, remark, custom_fields(JSON) |
| `crm_contact` | customer_id, name, gender, title, phone, mobile, email, wechat, is_primary, remark |
| `crm_follow_up` | customer_id, contact_id, type, content, next_time, owner_id |
| `sal_contract` | code, customer_id, title, type, status(DRAFT/PENDING/ACTIVE/COMPLETED/CLOSED), sign_date, start_date, end_date, owner_id, dept_id, currency, tax_rate, amount_excl_tax, tax_amount, amount_incl_tax, discount_amount, freight_amount, total_amount, cost_amount, gross_profit, payment_terms, delivery_address, delivery_date, remark, custom_fields(JSON) |
| `sal_contract_item` | contract_id, line_no, product_id(可空), product_name, spec, unit, quantity, unit_price, tax_rate, discount_rate, amount_incl_tax, amount_excl_tax, tax_amount, cost_price, cost_amount, delivery_date, remark |
| `sal_payment_plan` | contract_id, seq, plan_date, ratio, amount, received_amount, status(PENDING/PARTIAL/PAID/OVERDUE), remark |

> `cost_price / cost_amount / gross_profit` 现在预留，M5 按毛利提成时直接取数。

---

## 5. API 清单

### M0（对齐 Soybean Admin 的接口契约）
```
POST   /api/v1/auth/login                 # { userName, password } -> { token, refreshToken }
POST   /api/v1/auth/refreshToken          # { refreshToken }
POST   /api/v1/auth/logout
GET    /api/v1/auth/getUserInfo           # { userId, userName, roles, buttons }
GET    /api/v1/route/getUserRoutes        # 动态菜单/路由
GET    /api/v1/route/getConstantRoutes
GET    /api/v1/route/isRouteExist

CRUD   /api/v1/system/users
CRUD   /api/v1/system/roles
CRUD   /api/v1/system/menus
CRUD   /api/v1/system/depts
CRUD   /api/v1/system/posts
CRUD   /api/v1/system/dict-types
CRUD   /api/v1/system/dict-items
CRUD   /api/v1/system/configs
CRUD   /api/v1/system/number-rules
GET    /api/v1/system/audit-logs
GET    /api/v1/system/login-logs
POST   /api/v1/files/upload
GET    /api/v1/files/{id}
```

### M1
```
GET    /api/v1/crm/customers
POST   /api/v1/crm/customers
GET    /api/v1/crm/customers/{id}
PUT    /api/v1/crm/customers/{id}
DELETE /api/v1/crm/customers/{id}
POST   /api/v1/crm/customers/import
GET    /api/v1/crm/customers/export
CRUD   /api/v1/crm/customers/{id}/contacts
GET    /api/v1/crm/follow-ups
POST   /api/v1/crm/follow-ups

GET    /api/v1/sales/contracts
POST   /api/v1/sales/contracts
GET    /api/v1/sales/contracts/{id}
PUT    /api/v1/sales/contracts/{id}
DELETE /api/v1/sales/contracts/{id}
POST   /api/v1/sales/contracts/{id}/activate
POST   /api/v1/sales/contracts/{id}/close
GET    /api/v1/sales/contracts/export
CRUD   /api/v1/sales/contracts/{id}/payment-plans
```

---

## 6. 页面清单

| 模块 | 路由 | 说明 |
|---|---|---|
| 登录 | `/login` | 账号密码 + 验证码（可开关） |
| 首页 | `/home` | 角色工作台卡片（客户数、合同额、待收款） |
| 系统 | `/system/user` | 列表、新增/编辑、重置密码、分配角色 |
| 系统 | `/system/role` | 列表、菜单权限树、数据范围 |
| 系统 | `/system/menu` | 树表、按钮权限 |
| 系统 | `/system/dept` | 部门树 |
| 系统 | `/system/dict` | 字典类型 + 字典项 |
| 系统 | `/system/audit` | 审计日志/登录日志 |
| 客户 | `/crm/customer` | 列表、检索、导入导出、批量分配 |
| 客户 | `/crm/customer/:id` | 详情：基本信息、联系人、跟进、合同 |
| 合同 | `/sales/contract` | 列表、状态筛选、导出 |
| 合同 | `/sales/contract/edit` | 新增/编辑：基本信息、明细、收款计划、汇总 |

---

## 7. 业务规则

1. **编号**：客户 `KH-YYYYMMDD-0001`，合同 `HT-YYYYMMDD-0001`；按日重置，数据库行锁保证并发唯一。
2. **合同金额**：
   - 行含税金额 = 数量 × 含税单价 × (1 - 折扣率)
   - 合同含税总额 = Σ行含税金额 - 优惠总额 + 运费
   - 未税金额 = 含税金额 / (1 + 税率)；税额 = 含税 - 未税
   - 成本金额 = Σ(数量 × 成本单价)；毛利 = 未税收入 - 成本
3. **收款计划**：默认 30% / 60% / 10%，可手工调整；比例合计必须 100%，金额合计等于合同总额。
4. **合同状态**：草稿 → 待生效 → 生效执行 → 已完成 → 已关闭；删除仅草稿可删。
5. **数据范围**：客户/合同按 `owner_id` 或 `dept_id` 过滤；`ALL` 不过滤。
6. **软删除**：删除进回收站；恢复需权限；审计留痕。
7. **并发**：更新带 `version` 乐观锁；重复提交用幂等键（前端 requestId）。

---

## 8. 验收标准（Definition of Done）

- [ ] `docker compose up` 后，前端、后端、MySQL 全部启动
- [ ] 种子账号登录成功，刷新页面保持登录，退出后令牌失效
- [ ] 不同角色看到的菜单/按钮不同；越权接口返回 403
- [ ] 数据范围生效：销售只能看到本人/本部门客户与合同
- [ ] 客户新增/编辑/删除/导入/导出可用，编号自动生成且不重复
- [ ] 合同明细金额、税额、总额、成本、毛利计算正确（单元测试覆盖）
- [ ] 收款计划自动生成，比例校验生效
- [ ] 审计日志可查到上述操作的 before/after
- [ ] 后端单测 + 集成测试通过；前端登录/客户/合同冒烟通过

---

## 9. 任务拆分

| Key | 任务 | 依赖 |
|---|---|---|
| M0-01 | 初始化 monorepo、前后端工程与本地环境 | — |
| M0-02 | 后端基座：统一响应/异常/日志/配置/OpenAPI | M0-01 |
| M0-03 | 数据库基座与 Flyway 迁移（sys_*） | M0-02 |
| M0-04 | 认证登录与 JWT（登录/刷新/登出/getUserInfo） | M0-03 |
| M0-05 | RBAC 权限与数据范围 | M0-04 |
| M0-06 | 组织/用户/角色/菜单管理 | M0-05 |
| M0-07 | 字典/编号/附件/审计日志 | M0-03 |
| M0-08 | 前端基座：Soybean Admin 接入、登录、动态路由 | M0-04 |
| M1-01 | 客户档案与联系人 | M0-06, M0-08 |
| M1-02 | 客户跟进记录 | M1-01 |
| M1-03 | 合同与明细（含金额/毛利计算） | M1-01 |
| M1-04 | 收款计划与合同状态流转 | M1-03 |
| M1-05 | 列表/详情/导出/工作台卡片 | M1-03, M1-04 |

> 每个任务在 GitHub Issues 中单独跟踪，完成一个验收一个，不合并成大提交。
