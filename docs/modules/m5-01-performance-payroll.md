# M5-01 绩效提成与工资

## 数据表

### fin_commission_rule

阶梯提成规则：名称、毛利下限/上限（上限为空表示以上）、提成比例（0-1）、状态、备注。
预置三档：1 万以内 3%、1-5 万 5%、5 万以上 8%。

### fin_commission

合同完成时按毛利自动生成：合同 id/编号/主题、销售人员、合同毛利、适用比例、
提成金额、所属月份（`YYYY-MM`）、状态、说明。`tenant_id + contract_id` 唯一。

### hr_salary_config

员工基本工资配置：员工 id、基本工资、状态、备注。`tenant_id + user_id` 唯一。
删除为物理删除，便于重新配置。

### hr_payroll

月度工资单：月份、员工、基本工资、提成、奖金、扣款、实发工资、状态
（`DRAFT` / `PAID`）、备注。`tenant_id + period + user_id` 唯一。

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/performance/commission-rules` | `fin:rule:query` |
| POST/PUT/DELETE | `/api/v1/performance/commission-rules[/{id}]` | `fin:rule:create/update/delete` |
| GET | `/api/v1/performance/commissions` | `fin:commission:query` |
| GET | `/api/v1/performance/salary-configs` | `hr:salary:query` |
| POST/PUT/DELETE | `/api/v1/performance/salary-configs[/{id}]` | `hr:salary:create/update/delete` |
| GET | `/api/v1/performance/payrolls` | `hr:payroll:query` |
| POST | `/api/v1/performance/payrolls/generate` | `hr:payroll:generate` |
| PUT | `/api/v1/performance/payrolls/{id}` | `hr:payroll:update` |
| POST | `/api/v1/performance/payrolls/{id}/pay` | `hr:payroll:pay` |

## 规则

- 合同状态变为 `COMPLETED` 时，按合同毛利匹配第一条启用规则（下限 ≤ 毛利 < 上限），
  生成一条提成记录；同一合同只生成一次；毛利 ≤ 0 或无负责人不生成
- 提成金额 = 毛利 × 比例，保留 4 位小数；所属月份取合同完成当月
- 修改规则只影响之后完成的合同（提成记录保存当时比例快照）
- 工资单生成：按启用中的薪资配置逐人计算，提成取同员工、同月份的提成合计；
  已存在的草稿工资单会更新基本工资/提成/实发，已发放的工资单跳过
- 实发工资 = 基本工资 + 提成 + 奖金 − 扣款
- 已发放工资单不可调整、不可重复发放
- 绩效菜单授予角色 1/2/7（超级管理员/管理员/财务）

## 前端

- 绩效工资 → 提成规则：阶梯规则 CRUD，比例按百分比输入
- 绩效工资 → 提成明细：按合同/月份查询，展示毛利、比例、提成、月份、状态
- 绩效工资 → 员工薪资：员工选择、基本工资配置、启停用
- 绩效工资 → 工资单：按月份查询、一键生成、调整奖金/扣款、发放
- 组件 key：`view.performance_commission_rule`、`view.performance_commission`、
  `view.performance_salary`、`view.performance_payroll`

## 验证

- `PerformanceTest`
  - 合同毛利 400 完成 → 提成 12（3%）、月份当前、负责人 admin
  - 同员工重复薪资配置返回 `A0409`
  - 生成工资单：基本 5000 + 提成 12 = 5012；调整奖金 100、扣款 50 → 5062；
    发放后状态 `PAID`；再次生成跳过；已发放工资单调整返回 `A0409`
- 后端全量测试 **70 个通过**
- 前端 `vue-tsc` 通过
- 浏览器实测：合同完成自动生成提成 12；工资单生成 5012 → 调整 5062 → 发放成功
- 截图：`shots/performance-commission.png`、`shots/performance-rule.png`、
  `shots/performance-salary.png`、`shots/performance-payroll.png`、
  `shots/performance-payroll-paid.png`

## 已知限制

- 提成规则为全局阶梯，尚未支持按员工/部门/产品配置不同比例
- 提成以合同完成时点生成，未处理退货、坏账、合同关闭后的冲回
- 工资单未包含社保、公积金、个税计算与工资条导出
- 提成状态暂不随工资单发放联动更新
- 工资单生成仅覆盖已配置薪资的员工
