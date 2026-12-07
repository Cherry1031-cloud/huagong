# 审批流金额条件分支（Phase 10n-5d）

当前审批流设计器（单体 `/approval/flow`）在顺序步骤基础上增加了按金额的条件
分支：

```text
sys_approval_flow_step
  condition_operator  ALWAYS | GT | GTE | LT | LTE | EQ | NE
  condition_amount    DECIMAL(18,2)
```

## 语义

- 每个步骤只对满足金额条件的实例生效；`ALWAYS` 为无条件
- 流程仍按业务类型 + `min_amount` 选择
- 发起时过滤适用步骤：无步骤命中则拒绝发起（避免静默跳过审批）
- `total_steps` = 适用步骤数，`current_step` = 适用步骤中的位置
- 审批通过后进入下一个适用步骤；没有后续步骤则整单通过
- 条件金额必填（非 ALWAYS），运算符非法或角色不存在会在保存时拒绝

## 前端

审批流设计器逐步配置：

- 条件运算符下拉（总是/≥/>/≤/</=/≠）
- 条件金额输入
- 流程列表展示每个步骤的条件摘要

## 测试

`ApprovalTest#stepConditionsRouteByAmount`：
- 两步条件（<100 / ≥100）
- 金额 200 的采购订单只进入第二步，`totalSteps=1`，通过后订单确认

## 未完成

- 仅支持金额条件，不支持表单字段/部门/角色等任意表达式
- 会签（ALL）已在 10n-5e 实现，见 `docs/architecture/approval-countersign.md`
- 新 approval-service 仍是顺序步骤引擎，尚未接入条件分支和该设计器页面
- 条件分支尚无浏览器 E2E
