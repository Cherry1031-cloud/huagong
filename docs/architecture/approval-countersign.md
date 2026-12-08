# 审批会签（Phase 10n-5e）

在金额条件分支之上，为每个审批步骤增加审批方式：

```text
sys_approval_flow_step.approval_mode   ANY | ALL   （默认 ANY）
sys_approval_task.approval_mode        ANY | ALL   （任务快照）
```

## 语义

### ANY（或签，保持旧行为）

- 进入步骤时创建一个角色任务（`approver_id` 为空）
- 任意持有该角色的人（或 `R_SUPER`）都可以通过/驳回
- 一人决定即完成该步骤

### ALL（会签）

- 进入步骤时为**当前租户内所有持有该角色的启用用户**各创建一个任务，
  任务预置 `approver_id`
- 每个任务都必须通过，步骤才进入下一步骤
- 任一任务驳回，整个实例立即驳回，其余待办任务标记为 `CANCELLED`
- 发起时校验所有适用的会签步骤都至少有一名可审批用户，否则拒绝发起
- 运行中若该角色已无人（成员被停用/删除），进入步骤时退化为一个角色任务
  并记录 WARN，避免实例永久卡死

### 共同规则

- `total_steps` 仍是适用步骤数，会签步骤只计一次
- `current_step` 是适用步骤中的位置；决定时按位置取步骤，再按步骤号取任务
  （修复了有金额条件跳过步骤时按 `current_step` 直接比较 `step_no` 的错误）
- 待办任务使用 `SELECT ... FOR UPDATE` 串行化：并发会签时只有一个事务能推进
  实例，不会出现“两人都看到剩余任务、结果无人推进”
- `R_SUPER` 可以处理任意待办任务（会签时视为代该任务审批人处理）
- 视图中的 `canApprove` 改为基于当前待办任务与审批人/角色判断

## API / 前端

流程保存接口 `FlowStepRequest` 增加 `approvalMode`（`ANY|ALL`，校验非法值）。
审批流设计器每步增加“或签/会签”下拉，流程列表展示
`角色［会签］（条件摘要）`。实例详情/列表的任务视图增加 `approvalMode`。

## 测试

`ApprovalTest#countersignStepRequiresEveryEligibleUser`：

- 创建会签角色与两名用户，采购订单发起后生成两个预分配任务
- 无关用户审批返回 A0403
- 第一人通过后实例仍 PENDING，第一人 `canApprove=false`，第二人=true
- 第二人通过后实例 APPROVED，订单 CONFIRMED
- 第二张单据第一人驳回后实例 REJECTED，另一任务变为 CANCELLED，订单回到 DRAFT

浏览器 E2E `approval-flow.spec.ts`：设计器中选择角色 → 会签 → 金额 ≥ 100，
保存后列表展示 `［会签］` 与 `金额 ≥ 100.00`，随后删除。

```bash
cd e2e
E2E_APPROVAL_FLOW=1 \
E2E_BASE_URL=http://127.0.0.1:19527 \
PW_CHANNEL=chrome \
pnpm exec playwright test tests/approval-flow.spec.ts
```

## 验证（10n-5e）

```text
backend 全量 186 / 0 fail / 0 skip（ApprovalTest 7，含会签用例）
frontend vue-tsc / vite build 通过
kubectl kustomize 通过
E2E approval-flow.spec.ts 1/1（真实 MySQL/Redis + 浏览器）
E2E designer / permission / roles / session 20/20（回归）
```

## 未完成

- 仍不支持会签中的“任意一人（ANY）”与“全部（ALL）”以外的比例/或签人数
- 会签成员在发起时快照，之后新加的同角色用户不会自动补任务
- 条件仍只支持金额，不支持任意表单字段表达式
- 新 approval-service 已在 10n-7a/7b 接入条件与会签，但兼容路由、设计器和
  视图字段仍未对齐，见 `docs/architecture/approval-service-parity.md`
- E2E 只验证设计器保存与列表摘要，不构造真实会签单据（引擎行为由
  `ApprovalTest` 覆盖）
