# M18-03 租户计费与存量大户升级

## 计费模型

`sys_tenant_bill`：租户、账单号、套餐、用户数、账期、金额、状态、支付时间、备注。

- 状态：`UNPAID` / `PAID` / `VOID`
- 套餐目录（内置）：

| 套餐 | 月费 | 含用户数 | 超出单价 |
|---|---|---|---|
| BASIC | ¥99 | 10 | ¥10/人/月 |
| STANDARD | ¥199 | 50 | ¥10/人/月 |
| PRO | ¥399 | 200 | ¥10/人/月 |

- 金额 =（月费 + 超出用户数 × 单价）× 账期月数
- 同一租户账期不可重叠；已支付/已作废账单不可再次支付或作废
- 收款后租户 `expire_at` 自动顺延至账期结束（取较大值），到期租户重新可登录

## 接口

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `/system/tenants/plans` | `system:tenant:query` | 套餐目录 |
| GET | `/system/tenants/{id}/bills` | `system:tenant:query` | 租户账单分页 |
| POST | `/system/tenants/{id}/bills` | `system:tenant:update` | 生成账单 |
| POST | `/system/tenants/bills/{billId}/pay` | `system:tenant:update` | 收款并顺延到期日 |
| POST | `/system/tenants/bills/{billId}/void` | `system:tenant:update` | 作废未支付账单 |

## 存量租户升级

新增菜单/科目/字典/参数后，存量租户不会自动获得。`TenantUpgradeService` 提供同步：

- 同步范围：菜单（含父子关系）、角色菜单授权、会计科目、字典类型/字典项、系统参数、编号规则
- 只新增缺失项，不修改或删除租户已有配置，可重复执行
- 按平台角色编码匹配租户角色，自动补授权
- 接口：
  - `POST /system/tenants/{id}/sync`：单个租户
  - `POST /system/tenants/sync`：全部租户
- 前端：租户管理行内“同步”，工具栏“同步全部租户”

## 验证

`TenantBillingTest`：

- 过期租户登录被拒 → 生成 BASIC/12 人账单（¥119）→ 重复账期被拒 → 收款后登录成功
- 已支付账单不可作废；账单列表金额与状态正确

`TenantUpgradeTest`：

- 租户创建后新增平台菜单、角色授权、科目、字典、参数、编号规则
- 同步后租户侧全部出现，租户路由包含新菜单
- 再次同步增量为 0（幂等）

## 已知限制

- 无在线支付/发票开具，收款为平台管理员手工确认
- 无自动续费、欠费提醒与滞纳金
- 同步只增不改：平台修改菜单标题/权限、删除菜单不会下发
- 计费金额按自然月数估算，不按实际天数。

前端截图见 `shots/tenant-billing.png`。
