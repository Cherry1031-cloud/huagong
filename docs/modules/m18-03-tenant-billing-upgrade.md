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

- 金额 =（月费 + 超出用户数 × 单价）× 账期月数（按自然月整月数，跨月不足一月按一月）
- 同一租户账期不可重叠；已支付/已作废账单不可再次支付或作废
- 收款后租户 `expire_at` 自动顺延至账期结束（取较大值），到期租户重新可登录
- 自动续费：租户开启后，到期前 14 天内由每日任务自动生成下一期账单
- 逾期提醒：未支付且已过账期的账单标记 `notified_at`，并向平台租户写入站内通知
- 账单列表返回 `overdue`，前端显示“已逾期”

## 催缴通知（邮件 / 短信）

- 账单生成和逾期标记时，按租户的 `billing_email` / `billing_phone` 发送提醒
- 邮件：HTML 模板使用租户名称、Logo、主题色和账单金额；需要 `SMTP_HOST`、`SMTP_PORT`、`SMTP_USERNAME`、`SMTP_PASSWORD`、`BILLING_MAIL_FROM`
- 短信：通用 Webhook `SMS_WEBHOOK_URL`（POST `{phone, content}`），可选 `SMS_WEBHOOK_TOKEN`
- `BILLING_PORTAL_URL` 用于邮件中的“登录系统处理”按钮
- 发送采用**发件箱 + 重试**：账单/逾期先写入 `sys_dunning_message`，由每分钟任务投递
- 失败按指数退避重试（默认 60s 起，最长 1h），达到 5 次标记 `DEAD`；成功记录 `provider_message_id`
- 短信网关可通过 `POST /api/v1/public/billing/dunning/receipt` 回执送达状态，签名为
  `HMAC-SHA256(SMS_WEBHOOK_TOKEN, "messageId|status")`，请求头 `X-Dunning-Signature`
- 邮件无真实送达回执，SMTP 接受即标记 `DELIVERED`
- 发送失败不回滚账单；未配置渠道或未填写联系方式时自动跳过
- 租户管理表单新增“账单邮箱 / 账单手机”
- 配置：`DUNNING_CRON`、`DUNNING_MAX_ATTEMPTS`、`DUNNING_INITIAL_DELAY_SECONDS`、`DUNNING_BATCH_SIZE`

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
- 增量同步：只新增缺失项，不修改或删除租户已有配置，可重复执行
- 全量同步：更新平台托管菜单的标题/路径/权限/图标/排序/状态/父级，并停用平台已删除的托管菜单；租户自建菜单不受影响
- 菜单增加 `platform_managed` 标记，开通时自动置 1
- 按平台角色编码匹配租户角色，自动补授权
- 接口：
  - `POST /system/tenants/{id}/sync` / `.../sync/full`：单个租户增量/全量
  - `POST /system/tenants/sync` / `.../sync/full`：全部租户增量/全量
- 前端：租户管理行内“同步/全量”，工具栏“同步全部租户/全量同步”

## 验证

`TenantBillingTest`：

- 过期租户登录被拒 → 生成 BASIC/12 人账单（¥119）→ 重复账期被拒 → 收款后登录成功
- 已支付账单不可作废；账单列表金额与状态正确
- 自动续费生成下一期账单且重复执行为 0；逾期账单标记通知时间

`TenantUpgradeTest`：

- 租户创建后新增平台菜单、角色授权、科目、字典、参数、编号规则
- 同步后租户侧全部出现，租户路由包含新菜单
- 全量同步更新平台菜单标题，删除平台菜单后租户菜单被停用
- 再次增量同步增量为 0（幂等）

## 已知限制

- 无在线支付/发票开具，收款为平台管理员手工确认
- 自动续费只生成账单，不自动扣款
- 邮件无真实送达回执；短信回执依赖外部网关回调
- `DEAD` 消息只记录状态，未提供人工重发界面
- 无滞纳金
- 全量同步不覆盖科目/字典/参数的已有值，仅增量补齐
- 计费金额按自然月整月数估算，不按实际天数。

前端截图见 `shots/tenant-billing.png`。
