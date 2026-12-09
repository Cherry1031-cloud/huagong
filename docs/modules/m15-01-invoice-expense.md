# M15-01 发票登记与费用报销

## 发票登记

### 数据表

`fin_invoice`：方向（销售/采购）、发票类型（专票/普票/其他）、发票代码/号码、
往来单位（快照名称）、开票日期、不含税金额、税率、税额、价税合计、
可选关联合同/采购订单、状态（正常/作废）、备注。

### 规则

- 价税合计由用户录入，不含税金额 = 价税合计 / (1 + 税率)，税额为差额
- 发票号码在同一方向内不可重复
- 销售发票往来单位必须是客户，可关联该客户的合同
- 采购发票往来单位必须是供应商，可关联该供应商的采购订单
- 作废后不能修改；已作废发票保留记录
- 发票仅作为税务登记，不重复生成应收/应付（应收应付在合同/采购环节已形成）

### 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/finance/invoices` | `fin:invoice:query` |
| GET | `/api/v1/finance/invoices/{id}` | `fin:invoice:query` |
| POST/PUT/DELETE | `/api/v1/finance/invoices[/{id}]` | `fin:invoice:create/update/delete` |
| POST | `/api/v1/finance/invoices/{id}/void` | `fin:invoice:update` |

## 费用报销

### 数据表

- `fin_expense`：编号（`BX` + 6 位）、申请人/部门、报销事由、费用日期、
  报销金额、状态、收款人、备注、提交/审批/付款时间
- `fin_expense_item`：费用日期、类别（差旅/餐饮/交通/办公/招待/其他）、金额、说明

### 状态流转

```
DRAFT --submit--> SUBMITTED --approve--> APPROVED --pay--> PAID
                        \--reject--> REJECTED --submit--> SUBMITTED
```

- 未配置匹配的审批流时，提交后自动通过（便于小团队直接使用）
- 审批通过后才能登记付款；驳回后可修改明细重新提交
- 只有草稿可编辑/删除
- 列表按数据权限过滤：普通员工仅见本人/本部门，财务与管理员可见全部

### 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/finance/expenses` | `fin:expense:query` |
| GET | `/api/v1/finance/expenses/{id}` | `fin:expense:query` |
| POST/PUT/DELETE | `/api/v1/finance/expenses[/{id}]` | `fin:expense:create/update/delete` |
| POST | `/api/v1/finance/expenses/{id}/submit` | `fin:expense:submit` |
| POST | `/api/v1/finance/expenses/{id}/pay` | `fin:expense:pay` |

### 审批集成

- 新业务类型 `EXPENSE_REIMBURSEMENT`，审批流页面可配置角色与金额门槛
- 审批通过/驳回通过 Spring 事件回写报销单状态
- 审批中心、审批流下拉框已加入“费用报销审批”

## 前端

- 财务 → 发票管理：销售/采购发票页签、登记/编辑、作废、删除、日期筛选
- 财务 → 费用报销：列表、新增/编辑、提交、付款、详情
- 发票弹窗按方向切换客户/供应商与关联单据，实时预览不含税金额与税额
- 报销弹窗支持多行费用明细与合计

## 验证

- `InvoiceTest`
  - 销售专票 106 / 6% → 不含税 100、税额 6
  - 同方向重复发票号 → `A0409`
  - 作废后状态 `VOID`；采购普票 113 / 13% → 不含税 100、税额 13
  - 非法方向 → `A0400`
- `ExpenseTest`
  - 报销 100 + 50，提交后生成 `EXPENSE_REIMBURSEMENT` 审批，金额 150
  - 审批通过 → `APPROVED`，付款 → `PAID`
  - 驳回 → `REJECTED`，不能付款（`A0409`），可重新提交
- 浏览器验证
  - 发票页显示发票号/类型/税率/价税合计
  - 报销单提交（无审批流自动通过）→ 付款 → `已付款`
- 后端全量 **103 个测试通过**；前端 `vue-tsc`、`pnpm build` 通过

## 已知限制

- 发票与应收/应付不自动核销，仅记录关联合同/采购单
- 无红字发票、进项/销项认证、发票查验接口
- 费用报销通过后不生成总账凭证或应付账款，仅记录付款状态
- 多币种、总账、银行对账、期末损益结转仍在 M15-02 待办

## 费用生成应付、红字发票与手工核销（2026-12-09）

- 费用报销审批通过（或未配置审批流直接提交通过）自动生成 `fin_payable`：
  `source_type=EXPENSE`、`expense_id`、账期 30 天，金额为报销总额
- 应付付款全额结清时自动把报销单状态置为 `PAID`，付款凭证沿用应付付款
- 红字发票：`POST /api/v1/finance/invoices/{id}/red?reason=`
  - 生成 `invoice_type=RED`、金额与税额均为负数的发票，`red_of_id` 指向原票
  - 自动生成红字冲销凭证（借方/贷方对调）
  - 同一张发票只能红冲一次；已作废发票不能再红冲
- 手工核销：`POST /api/v1/finance/invoices/{id}/matching`（向应收发票指定收款）
  - 校验收款属于同一合同、未核销余额与发票未核销金额
  - `GET /{id}/matching/receipts` 返回可选收款及可用金额
  - 前端发票“核销”弹窗支持自动核销、手工指定、清除
- 迁移：V137（应付关联报销）、V138（应付供应商可空）、V139（红票关联）
