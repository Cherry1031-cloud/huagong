# approval-service 与单体审批引擎对齐

单体审批引擎（`backend/platform/approval`）与新 approval-service
（`services/approval`）长期存在分叉。本文件记录逐阶段收敛情况。

## 已完成：条件分支与表达式（Phase 10n-7a）

approval-service 的 V2 迁移为步骤和实例补齐条件字段：

```text
appr_definition.min_amount
appr_definition_step.approval_mode            ANY | ALL（当前仅接受 ANY）
appr_definition_step.condition_operator       ALWAYS | GT | GTE | LT | LTE | EQ | NE
appr_definition_step.condition_amount
appr_definition_step.condition_expression
appr_instance.amount
appr_instance.payload
```

行为与单体一致：

- 发起时按 `amount`、`bizType`、`bizNo`、`payload.<key>` 过滤适用步骤
- 没有适用步骤拒绝发起（A0409），不再静默使用第一步
- 表达式优先于金额运算符/阈值；字段、运算符、值规则与单体相同
- 通过时重新计算适用步骤，按当前位置进入下一个适用步骤；没有后续步骤则整单通过
- 实例保存金额和 payload，供后续步骤与视图使用
- 保存流程时校验运算符、金额必填与表达式语法；非法输入返回 A0400
- `ALL`（会签）当前显式拒绝，避免在未实现成员解析时产生错误语义

## 仍未对齐

- 会签 ALL：需要从 identity 获取角色启用成员，并预分配任务
- identity 内部角色成员接口与 approval-service 客户端
- 单体兼容路由：`/api/v1/approval-flows`、`/api/v1/approvals` 尚未在
  approval-service 暴露，网关仍只按 `/api/v1/approval/` 路由
- 审批流设计器仍直连单体；`bizType + min_amount` 流程选择未迁入
- 申请人/审批人姓名、`canApprove`、批量审批等单体视图字段尚未对齐
- 条件分支尚未补浏览器 E2E

## 测试

`ApprovalApiTest#amountAndExpressionConditionsSelectApplicableSteps`：

- 金额 ≤100 / >100 两步，提交 200 只生成第二步任务，通过后整单通过
- 提交 50 生成第一步任务
- 表达式 `payload.method = BANK` 匹配时发起成功，`CASH` 时返回 A0409

现有两步顺序审批、驳回、撤销、租户隔离、SCHEMA 迁移用例继续通过。
