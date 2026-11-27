# M12-01 通用审批流

## 数据表

### sys_approval_flow / sys_approval_flow_step

审批流程：业务类型（`PURCHASE_ORDER` / `PAYABLE_PAYMENT`）、名称、金额阈值、启停、
备注；步骤按顺序记录审批角色（`role_code`）。

### sys_approval_instance

审批实例：流程 id、业务类型/业务 id/单号、标题、金额、申请人、payload（付款参数）、
状态（`PENDING` / `APPROVED` / `REJECTED`）、当前步骤、总步骤、完成时间。

### sys_approval_task

审批任务：实例 id、步骤号、审批角色、状态、审批人、意见、处理时间。

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/approval-flows` | `approval:flow:query` |
| POST/PUT/DELETE | `/api/v1/approval-flows[/{id}]` | `approval:flow:create/update/delete` |
| GET | `/api/v1/approvals` | `approval:query` |
| GET | `/api/v1/approvals/{id}` | `approval:query` |
| POST | `/api/v1/approvals/{id}/approve` | `approval:act` |
| POST | `/api/v1/approvals/{id}/reject` | `approval:act` |
| POST | `/api/v1/approvals/batch-decide` | `approval:act` |

## 规则

- 按业务类型匹配启用流程：`min_amount ≤ 业务金额`，取金额阈值最高的一条
- 无匹配流程时业务直接执行，保持原有行为
- 同一业务存在待审批实例时，重复发起返回 `A0409`
- 审批人：当前步骤角色成员；`R_SUPER` 可审批任意步骤
- 审批中心支持勾选多条可审批单据批量通过/驳回，单次最多 50 条，任一失败整批回滚
- 多步骤：任一步通过后生成下一步任务；最后一步通过实例转 `APPROVED`
- 驳回：实例转 `REJECTED`，业务回退（采购订单回到草稿）
- 审批完成通过 Spring 事件回调业务，审批与业务在同一事务内完成
- 可通过 `APPROVAL_ENABLED=false` 全局关闭审批（测试环境默认关闭）

## 业务接入

### 采购订单

- 确认时发起 `PURCHASE_ORDER` 审批；有流程则状态改为 `PENDING_APPROVAL`
- 审批通过 → `CONFIRMED`；驳回 → `DRAFT`，审批意见写入备注
- 审批中的订单不可取消

### 应付付款

- 付款时发起 `PAYABLE_PAYMENT` 审批，付款参数以 JSON 存入实例 payload
- 审批通过后自动执行付款并写付款记录；驳回则不变更
- 付款审批期间重复付款返回 `A0409`

### 通知中心

- 扫描审批中实例生成 `APPROVAL_PENDING` 通知，点击跳转审批中心
- 每个实例只保留一条通知

## 前端

- 审批中心 → 待办审批：按标题/单号、业务类型、状态筛选；详情抽屉展示审批记录；
  可通过/驳回并填写意见
- 审批中心 → 审批流程：流程 CRUD，多步骤角色选择，启停与金额阈值
- 采购订单状态新增“待审批”；付款提交后提示“已提交付款审批”
- 组件 key：`view.approval_center` / `view.approval_flow`

## 验证

- `ApprovalTest`
  - 两级采购审批：确认后 `PENDING_APPROVAL`，一级通过仍待审批，二级通过转 `CONFIRMED`
  - 驳回采购订单回到 `DRAFT`
  - 付款审批：提交后付款状态 `PENDING_APPROVAL`、应付未变化；审批通过后已付 50、`PARTIAL`；
    审批期间重复付款 `A0409`
- 批量审批：两条采购订单一次通过，均转为 `CONFIRMED`
- 后端全量测试 **171 个通过**
- 前端 `vue-tsc`、`pnpm build` 通过
- 浏览器实测：CG000003 提交审批 → 审批中心通过 → 采购订单变“已确认”
- 截图：`shots/approval-center.png`、`shots/approval-approved.png`、`shots/approval-flow.png`

## 已知限制

- 审批按角色匹配，同角色任一人即可处理；未实现指定审批人、转交、加签、会签
- 仅支持金额阈值条件，未支持部门/客户等级/折扣率等组合条件
- 审批中的采购订单只支持等待结果，不支持撤回/取消审批
- 流程配置修改不影响已发起实例
- 暂未接入销售折扣、应收收款、费用报销审批（M12-02）
- 无审批 SLA、超时提醒与升级
- 测试环境通过 `app.approval.enabled=false` 隔离审批，避免历史流程影响测试
