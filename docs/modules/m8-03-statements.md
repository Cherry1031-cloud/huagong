# M8-03 对账单

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/finance/statements/customers/{customerId}?from&to` | `fin:receivable:query` |
| GET | `/api/v1/finance/statements/suppliers/{supplierId}?from&to` | `fin:payable:query` |

- 客户对账单：按客户汇总收款计划（含期初应收），支持计划日期区间
- 供应商对账单：按供应商汇总应付账款（含期初应付），支持到期日区间
- 返回明细行（单号/项目/日期/金额/已收已付/未结/状态）与合计
- 金额口径：客户为应收/已收/未收；供应商为应付/已付/未付

## 前端

- 财务管理 → 对账单
- 切换客户应收 / 供应商应付，选择往来单位与日期区间，查询后展示明细与合计
- “打印 / 另存 PDF”生成独立 A4 对账单，含公司抬头、往来单位、期间与签章栏
- 菜单权限 `fin:statement:query`，授予超管/管理员/财务

## 验证

- `StatementTest`
  - 客户合同 1000、收 100 → 对账单应收 1000、已收 100、未结 900，3 行明细
  - 采购 200、付 50 → 供应商对账单应付 200、已付 50、未付 150
- 后端全量测试 **88 个通过**
- 前端 `vue-tsc`、`pnpm build` 通过
- 浏览器实测：客户对账单展示 `OLD-HT-001` 1000/200/800，打印 HTML 正确
- 截图：`shots/statement-customer.png`
