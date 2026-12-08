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

## 已完成：会签 ALL（Phase 10n-7b）

- identity 新增内部接口 `GET /internal/identity/roles/{code}/members`
  （`X-Internal-Token` + `X-Tenant-Id`），返回角色名与启用成员，停用用户排除
- approval-service 通过 `RoleMemberClient` 调用该接口；`APPROVAL_IDENTITY_URL`
  为空或调用失败时记录 WARN 并按“无成员”处理
- 发起时校验所有适用 ALL 步骤都有成员，否则 A0409 拒绝发起
- 进入 ALL 步骤时为每名成员预分配一个 `approver_id` 任务；成员在运行中消失
  时退化为一个角色任务，避免实例卡死
- `approve` 对当前步骤待办任务 `FOR UPDATE` 串行化；仍有待办则不推进，
  全部通过才进入下一步或整单通过
- 任一任务驳回则整单驳回，其余待办标记 `CANCELLED`
- `mine=true` 同时覆盖预分配任务和未分配的角色/用户任务；R_SUPER 可代处理
- 任务视图增加 `approvalMode` 与 `approverId`

## 仍未对齐

- 单体兼容路由：`/api/v1/approval-flows`、`/api/v1/approvals` 尚未在
  approval-service 暴露，网关仍只按 `/api/v1/approval/` 路由
- 审批流设计器仍直连单体；`bizType + min_amount` 流程选择未迁入
- 申请人/审批人姓名、`canApprove`、批量审批等单体视图字段尚未对齐
- 条件/会签尚未补浏览器 E2E

## 测试

`ApprovalApiTest#amountAndExpressionConditionsSelectApplicableSteps`：

- 金额 ≤100 / >100 两步，提交 200 只生成第二步任务，通过后整单通过
- 提交 50 生成第一步任务
- 表达式 `payload.method = BANK` 匹配时发起成功，`CASH` 时返回 A0409

`ApprovalApiTest#countersignRequiresEveryMemberAndRejectsEmptyRole`：

- 会签角色两名成员各生成一个预分配任务，第一人通过后实例仍 PENDING
- 第二人通过后实例 APPROVED；另一实例第一人驳回后实例 REJECTED、其余任务取消
- 会签角色无成员时发起返回 A0409

`AuthFlowTest#roleDirectoryReturnsOnlyEnabledMembers`：内部接口返回角色和
两名启用成员，停用用户被排除，错误 token 返回 401。
