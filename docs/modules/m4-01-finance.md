# M4-01 应收应付

## 数据表

### fin_payable

采购订单入库后自动生成：采购订单 id/编号、供应商、应付金额、已付金额、到期日、
状态（`UNPAID` / `PARTIAL` / `PAID`）、备注。`tenant_id + purchase_order_id` 唯一。

到期日取采购订单预计到货日；未填则按下单日 + 30 天。

### fin_payment_record

付款记录：应付账款 id、金额、付款日期、方式（`BANK` / `CASH` / `OTHER`）、备注、登记时间。

### 应收账款

不新建表，直接汇总销售合同的 `sal_payment_plan`（收款计划），
合并合同编号/主题与客户名称展示。

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/finance/receivables` | `fin:receivable:query` |
| POST | `/api/v1/finance/receivables/{id}/receive` | `fin:receivable:receive` |
| GET | `/api/v1/finance/payables` | `fin:payable:query` |
| GET | `/api/v1/finance/payables/{id}/payments` | `fin:payable:query` |
| POST | `/api/v1/finance/payables/{id}/payments` | `fin:payable:pay` |

## 规则

### 应收

- 列表支持按合同编号/主题/客户名称搜索
- 状态：`PAID` 已收款；未收清且计划日期已过 → `OVERDUE`；部分收款 → `PARTIAL`；否则 `PENDING`
- 收款金额不能超过未收金额；复用销售合同的收款计划逻辑（部分收款、全额转已收）

### 应付

- 采购入库成功后自动生成应付，金额 = 采购订单总额
- 付款金额不能超过未付金额；全额付清转 `PAID`，否则 `PARTIAL`
- 已付清再次付款返回 `A0409`
- 展示状态：应付到期日早于今天且未付清 → `OVERDUE`（库中状态仍为 `UNPAID`/`PARTIAL`）
- 付款记录保留历史，可在应付列表查看

### 权限

- 财务菜单授予角色 1/2/7（超级管理员/管理员/财务）
- 应收页面不套用销售数据权限（财务角色数据范围为 ALL）

## 前端

- 财务管理 → 应收管理：合同/客户/期次/计划日期/金额/已收/未收/状态，收款弹窗
- 财务管理 → 应付管理：采购订单/供应商/应付/已付/未付/到期日/状态，
  付款弹窗（金额、日期、方式）与付款记录抽屉
- 组件 key：`view.finance_receivable` / `view.finance_payable`

## 验证

- `FinanceTest`（2 个用例）
  - 采购 4 × 50 入库 → 应付 200/未付 200；付 50 → `PARTIAL`；超付 `A0400`；
    再付 150 → `PAID`；付款记录 2 条；重复付款 `A0409`
  - 合同 1000 激活生成 3 期收款计划；应收列表按客户搜索 3 条；
    首期收款 100 → 已收 100 / 未收 200；超收 `A0400`
- 后端全量测试 **69 个通过**
- 前端 `vue-tsc` 通过
- 浏览器实测：应收首期收款 100 → 部分收款；应付付款 100 → 部分付款；
  付款记录显示 100 元银行转账
- 截图：`shots/finance-receivable.png`、`shots/finance-payable.png`、
  `shots/finance-payment-records.png`

## 已知限制

- 应收仅覆盖合同收款计划，未覆盖手工应收单、坏账与核销
- 应付仅覆盖采购订单，未覆盖费用报销、其他应付
- 未生成会计凭证/总账，未对接开票
- 付款记录不可冲销/退款
