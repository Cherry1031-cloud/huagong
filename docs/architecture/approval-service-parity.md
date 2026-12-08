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

## 已完成：单体兼容路由（Phase 10n-7c）

- approval-service 暴露 `/api/v1/approval-flows` 与 `/api/v1/approvals`，
  请求/响应形状与单体一致：流程列表/详情/新增/修改/删除，实例列表/详情/
  通过/驳回/批量审批
- 流程定义补齐 `min_amount`；`enabled` 映射为定义状态；roleCode 映射为
  `approverType=ROLE` 的 `approverRef`
- 实例视图补齐 `applicantName`、`canApprove`、`totalSteps`、任务
  `approverName`；姓名通过新的 identity 内部接口
  `GET /internal/identity/users?ids=` 解析，失败时降级为空
- 批量审批按实例逐个找到当前用户可处理的待办任务再调用既有 task 审批
- 网关 `approval` 路由增加 `/api/v1/approval-flows`、`/api/v1/approvals`
  前缀；打开 `GATEWAY_APPROVAL_ENABLED` 即可让现有设计器/审批页直连
  approval-service

## 已完成：浏览器 E2E（Phase 10n-7d）

`deploy/docker-compose.auth-test.yml` 增加：

- `approval`：独立服务，共享 E2E 库，identity 角色/用户目录可达
- `gateway-approval`：`GATEWAY_APPROVAL_ENABLED=true`，审批前缀路由到
  approval-service，其余仍回单体
- `frontend-approval`：独立前端实例，API 指向 `gateway-approval`

`e2e/tests/approval-service.spec.ts` 走真实浏览器：

1. 设计器创建流程（R_SALES、或签）
2. 通过 API 由 `approval-service` 原生入口提交实例
3. 审批中心打开实例并通过，状态变为“已通过”
4. 回到设计器删除流程

E2E 期间修复：R_SUPER 原先只能代处理预分配任务，不能处理未分配的 ROLE
任务；已改为 R_SUPER 直接放行，与单体一致。

approval-service 的 V1–V4 表在 E2E 共享库中需要先手动执行一次（见
`docs/ops/session-e2e.md`）；服务启动时的自动迁移只覆盖服务级 Schema。

## 已完成：按业务类型发起（Phase 10n-7f）

- approval-service 新增 `POST /api/v1/approval/instances/by-biz`：
  按 `bizType + enabled + min_amount <= amount` 选择阈值最高的流程；
  无匹配返回 `data:null`（业务据此直接执行）；同一业务已有 PENDING 时 A0409
- 单体 `ApprovalService.start` 增加远程开关：
  - `APPROVAL_REMOTE_ENABLED=false`（默认）：继续走本地引擎
  - `true`：调用 `APPROVAL_SERVICE_URL/api/v1/approval/instances/by-biz`，
    业务调用方（采购/付款/收款/费用/折扣/请假）无需改动
- 远程实例最终通过/驳回时，approval-service 回调
  `APPROVAL_CALLBACK_URL/internal/approval/decisions`；单体校验
  `APPROVAL_CALLBACK_TOKEN` 后重新发布 `ApprovalDecidedEvent`，驱动业务单据
  状态流转。回调失败只记录 ERROR，不推翻已提交的审批决定
- 单体安全配置放行 `/internal/**`，由各内部接口自行校验内部 token

## 已完成：回调持久化与重试（Phase 10n-7g）

`appr_decision_callback`（V4）保存最终决策回调：

```text
tenant_id, instance_id(UNIQUE), biz_type, biz_id, biz_no, approved, comment,
payload, status(PENDING/SENDING/SENT/FAILED), attempts, next_attempt_at,
last_error
```

- 审批通过/驳回在**同一事务**写入回调行，不再直接同步调用单体；单体不可用
  也不会回滚已提交的审批决定
- `DecisionCallbackJob` 每 15 秒扫描到期回调：`UPDATE ... WHERE status='PENDING'`
  抢占为 `SENDING`，成功后 `SENT`，失败按指数退避（1、2、4…最长 24 小时）
  重试，达到 `approval.callback.max-attempts`（默认 20）后置 `FAILED`
- 与 OutboxRelay 一致：SHARED 行在共享库，SCHEMA 行在
  `tenant_<id>_approval`，通过 information_schema 发现逐个库处理
- 进程崩溃遗留的 `SENDING` 行超过 10 分钟会回收为 `PENDING`
- 语义为 at-least-once；单体 `/internal/approval/decisions` 需按业务幂等处理
- 配置：`approval.callback.max-attempts`、`approval.callback.batch-size`、
  `approval.callback.retry-ms`

测试 `ApprovalApiTest#decisionCallbacksRetryUntilDelivered`：首次回调失败后行
保持 PENDING、attempts=1；恢复后再次投递变为 SENT、attempts=2。

## 已完成：远程全链路 E2E（Phase 10n-7h）

compose 增加 `backend-remote`（`APPROVAL_REMOTE_ENABLED=true`）并将
`gateway-approval` 的上游指向它；approval 实例配置
`APPROVAL_CALLBACK_URL=http://backend-remote:8080`。种子补充 tenant2 的
供应商/产品/采购单编号规则。

`e2e/tests/approval-remote.spec.ts`：

1. 设计器/API 创建 `PURCHASE_ORDER` 流程
2. 创建供应商、产品、采购订单并确认 → 单体远程发起，订单进入
   `PENDING_APPROVAL`
3. 审批中心通过
4. 轮询采购订单，持久化回调投递后变为 `CONFIRMED`
5. 删除测试流程

E2E 期间修复两个真实缺陷：

- 回调请求未带 `X-Tenant-Id`，单体按默认租户 1 处理，找不到 tenant2 单据；
  `DecisionCallbackJob` 现把行内 `tenant_id` 传给 notifier
- 单体内部回调未设置 `TenantContext`，MyBatis 租户过滤仍用默认值；回调
  controller 现按 `X-Tenant-Id` 设置并在 finally 清理

## 已完成：回调接收幂等（Phase 10n-7i）

回调请求携带 `instanceId`，单体新增 `sys_approval_callback_receipt`
（V102，主键 `tenant_id + instance_id`）：

- 收到回调先 `INSERT IGNORE` 回执；插入 0 行视为重复投递，直接返回成功，
  **不重复发布** `ApprovalDecidedEvent`
- 首次投递才发布事件并驱动业务单据状态
- 兼容旧请求：没有 `instanceId` 时不写回执、照常发布（用于历史调用方）
- at-least-once 的重复投递因此不会重复触发业务状态流转

测试 `ApprovalTest#internalDecisionCallbackRequiresToken`：同一 `instanceId`
连续投递两次均返回 0000，回执表只有一行。

## 已完成：FAILED 回调运维入口（Phase 10n-7j）

approval-service 新增管理接口（要求 R_SUPER）：

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/v1/approval/decision-callbacks` | 分页查看，可按 status 过滤 |
| GET | `/api/v1/approval/decision-callbacks/summary` | PENDING/SENDING/SENT/FAILED 计数与 healthy |
| POST | `/api/v1/approval/decision-callbacks/{id}/retry` | FAILED 重置为 PENDING、attempts=0 |

- 后端 V103 增加菜单 1152 `/system/approval-callbacks` 与按钮权限 1262
- 前端页面展示各状态数量、失败原因，失败行支持一键重放；重放后 15 秒调度
  周期内重新投递
- `summary` 可作为监控探针；生产告警仍需在 Prometheus/日志侧配置
  `failed > 0` 或 `pending` 长时间不下降

### Prometheus 指标与告警（Phase 10n-8）

`DecisionCallbackMetrics` 在每次回调调度后刷新以下 Gauge：

```text
approval_callback_failed    FAILED 数量
approval_callback_pending   PENDING 数量
approval_callback_sending   SENDING 数量
```

指标覆盖 SHARED 库与所有 `tenant_<id>_approval` Schema，可由
`/actuator/prometheus` 抓取。告警规则示例：
`deploy/prometheus/approval-callback-alerts.yml`

- `approval_callback_failed > 0` 持续 5 分钟
- `approval_callback_pending > 0` 且 30 分钟窗口内未下降，持续 5 分钟

本轮不接真实通知渠道；Alertmanager 路由由部署环境配置。

## 仍未对齐

- FAILED 告警尚未接入 Prometheus/通知渠道，仅提供 summary 与日志
- 移动端审批仍走单体
- E2E 只覆盖或签；会签由 approval-service 集成测试覆盖，尚未加入浏览器用例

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

`ApprovalApiTest#legacyRoutesExposeFlowsAndInstances`：

- 通过 `/api/v1/approval-flows` 新建流程，列表返回 `minAmount`/`enabled`/
  `roleCode`
- 提交实例后 `/api/v1/approvals` 返回申请人姓名、`canApprove`、`totalSteps`
- 兼容路由通过实例审批；批量驳回返回处理条数且实例状态变为 REJECTED

`AuthFlowTest#userDirectoryReturnsNamesAndRejectsBadToken`：内部用户目录返回
显示名，错误 token 返回 401。

## 浏览器 E2E（10n-7d / 7e）

- `approval-service.spec.ts`：设计器经独立网关创建流程，服务原生入口提交实例，
  审批中心通过并回写状态，最后删除流程
- 会签用例：R_SALES 两名成员（tenant_admin + plain_user）生成两个任务；
  第一次通过后实例仍“审批中”，第二次通过后“已通过”
- E2E 同时暴露并验证了网关查询参数双重编码修复：中文关键字经
  `/api/v1/approval-flows`、`/api/v1/approvals` 过滤能正确命中
- E2E 发现 R_SUPER 无法代处理未分配角色任务的权限缺陷，已修复并由
  approval-service 集成测试覆盖
- 回调运维页用例：种子预置一条 FAILED 回调，页面按“失败”过滤后显示
  last_error，点击重放并确认后行从 FAILED 列表消失（种子重放前需重新应用）

`approval-service.spec.ts`：设计器创建流程 → 原生入口提交实例 → 审批中心
通过 → 删除流程；会签用例覆盖两次通过，2/2 通过（真实 MySQL、identity、
独立网关与前端）。

`ApprovalApiTest#bizTypeStartSelectsHighestMinAmountFlow`：同一 bizType 下
0/100 两个阈值流程，金额 150 选 100 阈值、金额 50 选 0 阈值；无匹配返回空；
同业务重复发起返回 A0409。

`ApprovalTest#internalDecisionCallbackRequiresToken`：无内部 token 返回 401，
正确 token 返回 0000。

`ApprovalApiTest#failedCallbacksCanBeInspectedAndReplayed`：FAILED 行可按状态
查询、summary 计数为 1；重放后变为 PENDING、attempts=0、last_error 清空；
非 R_SUPER 访问返回 A0403。
