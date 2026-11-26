# M1-04 收款计划与收款登记

## 数据表

### sal_payment_plan

| 字段 | 说明 |
|---|---|
| `contract_id` | 合同 |
| `seq` | 期次 |
| `plan_date` | 计划收款日期 |
| `ratio` | 比例（%） |
| `amount` | 计划金额 |
| `received_amount` | 已收金额 |
| `status` | PENDING / PARTIAL / PAID（OVERDUE 为展示态） |
| `remark` | 备注 |

## 自动生成

合同 `PENDING → ACTIVE`（生效）时，若尚无收款计划：

- 比例 30% / 60% / 10%
- 金额 = 合同总额 × 比例，最后一期用总额减去前两期（避免舍入差）
- 计划日期 = 签订日期（为空取今天）+ 0 / 30 / 60 天
- 初始状态 `PENDING`

示例：合同总额 1120 → 336 / 672 / 112。

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/sales/contracts/{contractId}/payment-plans` | `sal:payment:query` |
| POST | `/api/v1/sales/contracts/{contractId}/payment-plans` | `sal:payment:create` |
| PUT | `/api/v1/sales/payment-plans/{id}` | `sal:payment:update` |
| DELETE | `/api/v1/sales/payment-plans/{id}` | `sal:payment:delete` |
| POST | `/api/v1/sales/payment-plans/{id}/receive` | `sal:payment:receive` |

## 规则

- 计划金额合计不能超过合同总额
- 计划金额不能小于已收金额；已有收款不能删除
- 收款金额不能超过未收金额
- 收款后：未收完 → `PARTIAL`；收完 → `PAID`
- `OVERDUE` 为读取时派生：未收完且计划日期早于今天
- 合同/收款计划均按合同数据范围校验
- V10 按钮权限已授予角色 1~4

## 前端

- 合同详情抽屉新增“收款计划”表格：期次、日期、比例、金额、已收、状态
- 未收完的计划提供“收款”按钮，弹出收款登记
- 生效合同自动出现三期计划，登记后状态即时更新
- 截图：`shots/sales-payment-plans.png`、`shots/sales-payment-received.png`

## 验证

- `ContractControllerTest`：生效生成 3 期计划、金额 336/672/112、部分收款 → PARTIAL、全额收款 → PAID
- 后端 **48 个测试**通过；前端 typecheck / lint 通过
- 浏览器实测：合同生效 → 计划生成 → 收款登记 → 已收款

## 待办（M4）

- 收款单与财务账户联动
- 预收款抵扣
- 逾期提醒与账龄
- 收款计划手工编辑界面
