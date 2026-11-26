# M7-03 期初应收应付导入

## 数据模型

复用既有应收/应付结构，增加来源标识，避免伪造合同/采购单：

### sal_payment_plan

- `contract_id` 允许为空
- 新增 `source_type`（`CONTRACT` / `OPENING`）
- 新增 `customer_id`、`source_no`（原合同编号）

### fin_payable

- `purchase_order_id` 允许为空
- 新增 `source_type`（`PURCHASE` / `OPENING`）

## 导入接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/import/templates/opening-receivables` | `fin:receivable:receive` |
| POST | `/api/v1/import/opening-receivables` | `fin:receivable:receive` |
| GET | `/api/v1/import/templates/opening-payables` | `fin:payable:pay` |
| POST | `/api/v1/import/opening-payables` | `fin:payable:pay` |

### 期初应收模板

| 客户编码 | 客户名称 | 原合同编号 | 应收金额* | 已收金额 | 到期日期 | 备注 |
|---|---|---|---|---|---|---|

### 期初应付模板

| 供应商编码 | 供应商名称 | 原采购单号 | 应付金额* | 已付金额 | 到期日期 | 备注 |
|---|---|---|---|---|---|---|

- 客户/供应商编码优先，名称兜底；名称重复时要求填编码
- 金额必须大于 0；已收/已付不能大于应收/应付
- 日期 `yyyy-MM-dd`，为空时应收按当天、应付按当天 +30 天
- 原合同/采购单号为空时，期初应付自动生成 `QC-时间戳-行号`

## 规则

- 先全量校验、后统一入库，失败不落库
- 期初应收写入收款计划，`source_type=OPENING`、期次 1，状态按已收金额推为
  `PENDING` / `PARTIAL` / `PAID`
- 期初应付写入应付账款，状态按已付金额推为 `UNPAID` / `PARTIAL` / `PAID`
- 期初记录复用现有收款/付款流程，可直接在应收/应付页面继续收款、付款
- 应收列表按客户搜索包含期初应收；合同列展示原合同编号（或“期初应收”）
- 工作台待收款、逾期与账龄统计包含期初应收；逾期通知包含期初应收
- 期初应付在应付列表、付款记录中与采购应付一致展示

## 前端

- 应收管理、应付管理工具栏新增“导入”（期初应收 / 期初应付）
- 导入成功后自动刷新列表
- 组件：通用 `excel-import.vue`

## 验证

- `OpeningBusinessImportTest`
  - 导入 2 条期初应收（100 已收 30、200 已收 200）→ 列表 2 条，
    分别 `PARTIAL` / `PAID`；再收 70 → `PAID`
  - 客户不存在 → 整批失败、错误行提示
  - 导入期初应付 300 已付 100 → `PARTIAL`；再付 200 → `PAID`
- 后端全量测试 **83 个通过**
- 前端 `vue-tsc`、`pnpm build` 通过
- 浏览器实测：应收导入 `OLD-HT-001` 1000/已收 200；应付导入 `OLD-CG-001` 800/已付 300
- 截图：`shots/opening-receivable.png`、`shots/opening-payable.png`

## 已知限制

- 未导入“未结合同”主体，仅导入其应收余额与原合同编号
- 不导入历史收款/付款流水，期初已收/已付金额只体现余额
- 期初导入不做防重复校验，重复导入会重复计余额
- 期初应付未进入工作台采购/应付指标（当前工作台仅统计应收）
- 月结不区分期初记录，期初余额调整需通过收款/付款或后续冲销功能
