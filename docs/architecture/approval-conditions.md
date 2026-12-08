# 审批流金额条件分支（Phase 10n-5d）

当前审批流设计器（单体 `/approval/flow`）在顺序步骤基础上增加了按金额的条件
分支：

```text
sys_approval_flow_step
  condition_operator   ALWAYS | GT | GTE | LT | LTE | EQ | NE
  condition_amount     DECIMAL(18,2)
  condition_expression VARCHAR(500)
```

## 语义

- 每个步骤只对满足金额条件的实例生效；`ALWAYS` 为无条件
- 流程仍按业务类型 + `min_amount` 选择
- 发起时过滤适用步骤：无步骤命中则拒绝发起（避免静默跳过审批）
- `total_steps` = 适用步骤数，`current_step` = 适用步骤中的位置
- 审批通过后进入下一个适用步骤；没有后续步骤则整单通过
- 条件金额必填（非 ALWAYS），运算符非法或角色不存在会在保存时拒绝

## 任意字段表达式（10n-5f）

步骤可配置一条标量表达式，优先级高于金额运算符/阈值：

```text
amount >= 1000
bizType = PURCHASE_ORDER
bizNo contains CG
payload.method = BANK
```

- 字段白名单：`amount`、`bizType`、`bizNo`、`payload.<key>`
  - `payload` 只暴露 JSON 对象中的标量字段（字符串/数字/布尔）
  - key 只允许字母开头、字母/数字/下划线，最长 50
- 运算符：`>`、`>=`、`<`、`<=`、`=`、`==`、`!=`、`contains`
- 值可带单/双引号；数字优先按数值比较，否则忽略大小写按字符串比较
- payload 字段缺失视为条件不满足
- 保存时校验表达式语法/字段/金额值；非法表达式返回 A0400
- 没有 `payload` 或 payload 非 JSON 对象的业务仅能使用 `amount/bizType/bizNo`

## 前端

审批流设计器逐步配置：

- 条件运算符下拉（总是/≥/>/≤/</=/≠）
- 条件金额输入
- 表达式输入（如 `payload.method = BANK`）
- 流程列表展示每个步骤的条件摘要

## 测试

`ApprovalTest#stepConditionsRouteByAmount`：
- 两步条件（<100 / ≥100）
- 金额 200 的采购订单只进入第二步，`totalSteps=1`，通过后订单确认

## 未完成

- 表达式仅单条件，不支持 AND/OR、括号或嵌套字段
- 仅标量 payload 字段；数组/对象不参与条件
- 未对 payload 业务字段做统一 schema 校验（调用方应只传白名单内字段）
- 会签（ALL）已在 10n-5e 实现，见 `docs/architecture/approval-countersign.md`
- 新 approval-service 已在 10n-7a 接入金额/表达式条件，但会签、兼容路由和
  设计器仍未对齐，见 `docs/architecture/approval-service-parity.md`
- 条件分支尚无浏览器 E2E
