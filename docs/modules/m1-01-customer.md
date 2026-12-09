# M1-01 客户档案与联系人

## 数据表

### crm_customer

| 字段 | 说明 |
|---|---|
| `code` | 客户编号，租户内唯一，由编号规则 `CUSTOMER` 生成（KH + 日期 + 流水） |
| `name` / `short_name` | 客户名称 / 简称 |
| `type` | `COMPANY` 单位 / `PERSON` 个人 |
| `category` / `level` / `source` / `industry` / `region` | 分类、等级、来源、行业、区域 |
| `intent_level` | 意向等级，字典 `customer_intent`：HIGH/MEDIUM/LOW/DEAL/LOST（V105） |
| `owner_id` / `dept_id` | 负责人 / 所属部门，创建时取当前用户 |
| `phone` / `email` / `tax_no` / `address` | 联系方式与开票信息 |
| `credit_limit` | 信用额度 |
| `status` | 1 正常 / 0 停用 |

### crm_contact

联系人：`customer_id`、姓名、性别、职务、电话、手机、邮箱、微信、是否主联系人、备注。删除客户时联系人一并软删除。

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/crm/customers` | `crm:customer:query` |
| GET | `/api/v1/crm/customers/{id}` | `crm:customer:query` |
| POST | `/api/v1/crm/customers` | `crm:customer:create` |
| PUT | `/api/v1/crm/customers/{id}` | `crm:customer:update` |
| DELETE | `/api/v1/crm/customers/{id}` | `crm:customer:delete` |
| GET | `/api/v1/crm/customers/{id}/contacts` | `crm:customer:query` |
| POST | `/api/v1/crm/customers/{id}/contacts` | `crm:contact:create` |
| PUT | `/api/v1/crm/customers/{id}/contacts/{contactId}` | `crm:contact:update` |
| DELETE | `/api/v1/crm/customers/{id}/contacts/{contactId}` | `crm:contact:delete` |

## 关键规则

- **编号**：创建时调用 `NumberRuleService.next("CUSTOMER")`，如 `KH202611260001`
- **归属**：负责人 = 当前用户，部门 = 当前用户部门
- **数据范围**：通过 `DataScopeService` 应用到列表与详情
  - `SELF` 只看本人客户
  - `DEPT` / `DEPT_AND_CHILD` 看本部门（及下级）
  - `CUSTOM` 看配置部门
  - `ALL` 全部
- **主联系人**：设置新的主联系人时自动清除旧主联系人
- **删除**：客户软删除，联系人同步软删除
- **V7 菜单**：客户管理 → 客户列表，权限授予角色 1~4

## 前端

- 页面：`src/views/crm/customer/index.vue`
- 列表：关键词、等级、状态筛选，分页，新增/编辑/删除
- 详情抽屉：客户资料 + 联系人表格 + 联系人新增/编辑/删除
- 客户表单：名称、简称、类型、等级、意向、来源、行业、区域、电话、邮箱、税号、地址、信用额度、状态、备注
- 菜单：客户管理 → 客户列表（`view.crm_customer`）

## 客户合并与公海（V128）

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/crm/customers/duplicates?name=` | `crm:customer:query` |
| GET | `/api/v1/crm/customers/{id}/merge-preview?targetId=` | `crm:customer:query` |
| POST | `/api/v1/crm/customers/{id}/merge/{targetId}` | `crm:customer:update` |
| GET | `/api/v1/crm/customers/pool` | `crm:customer:pool` |
| POST | `/api/v1/crm/customers/{id}/pool` | `crm:customer:update` |
| POST | `/api/v1/crm/customers/{id}/claim` | `crm:customer:pool` |
| POST | `/api/v1/crm/customers/{id}/assign` | `crm:customer:pool:manage` |
| POST | `/api/v1/crm/customers/{id}/recycle` | `crm:customer:pool:manage` |
| GET | `/api/v1/crm/customers/{id}/pool-logs` | `crm:customer:query` |

规则（采用合理默认，已与产品口径对齐）：

- **同名提示**：新增/改名保存前调用查重；同名时提示并允许“仍然保存”或“去合并”。
  查重只比对未入池客户，避免公海客户反复打断录入。
- **合并**：源客户不得已有合同或报价；联系人、跟进记录、客户附件转移到目标客户，
  源客户软删除。预览接口返回各自数量，前端确认后才执行。
- **入池**：负责人与部门清空，`pool_status=POOL`，记录入池时间与原因；
  列表默认只显示 `OWNED` 客户。
- **领取**：拥有 `crm:customer:pool` 的用户可领取，条件更新保证并发下只有一人成功。
- **分配/回收**：需要 `crm:customer:pool:manage`（默认授予超级管理员、管理员、
  集团身份、销售经理）。分配可指定接收人；回收把负责人清空回公海。
- **留痕**：`crm_customer_pool_log` 记录 RELEASE/CLAIM/ASSIGN/RECYCLE、
  原/新负责人、操作人、原因与时间，前端“记录”可查。

## 验证

- `CustomerControllerTest`：客户 CRUD、编号、分页、联系人主联系人切换、删除
- 数据范围：sales01 仅见本人客户；sales_mgr 见本部门；admin 见全部
- 后端 **44 个测试**通过；前端 typecheck / lint 通过
- 浏览器实测：新增客户 `KH202611260001`，详情抽屉与联系人区域正常

## 待办（M1-05）

- 行业/区域接入字典（当前为自由文本）
