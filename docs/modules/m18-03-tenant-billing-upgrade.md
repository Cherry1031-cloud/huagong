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
- 平台超级管理员可在账单弹窗的“催缴记录”中查看发件箱状态、最近错误与投递回执，并对 `PENDING`/`DEAD` 消息一键重试
- 租户管理表单新增“账单邮箱 / 账单手机”
- 配置：`DUNNING_CRON`、`DUNNING_MAX_ATTEMPTS`、`DUNNING_INITIAL_DELAY_SECONDS`、`DUNNING_BATCH_SIZE`

## 在线支付

- `sys_tenant_payment_order`：账单、订单号、渠道、金额、状态、支付地址、渠道交易号、回调原文
- 渠道通过 `PAYMENT_CHANNEL` 选择：
  - `mock`：开发/测试，返回模拟支付页地址，回调使用 `PAYMENT_SECRET` 签名
  - `generic`：通用 HTTP 网关，向 `PAYMENT_GATEWAY_URL` POST `{merchantId, orderNo, amount, subject, notifyUrl}`，期望返回 `{payUrl}`
- 租户管理员调用 `POST /api/v1/billing/bills/{billId}/payment-order` 获取本租户支付地址
- 平台超级管理员也可为任意租户的未支付账单生成支付链接，前端在账单行点击“支付链接”并复制给客户
- 租户超级管理员拥有独立“账单中心”（`/billing/my`）：查看本租户账单、在线支付、复制支付链接并刷新结果
- 账单中心菜单（视图 `billing_my`、路由名 `billing-my`）由 `V65` 创建、`V66` 修正路由名；新租户开通时自动复制，存量租户执行一次菜单同步即可获得
- 渠道回调 `POST /api/v1/public/payment/callback/{channel}`，请求头 `X-Payment-Signature` 为
  `HMAC-SHA256(PAYMENT_SECRET, "orderNo|tradeNo|amount")`
- 回调校验渠道、签名、订单金额；成功后订单与账单置为已支付并顺延租户到期日；重复回调幂等
- 同一账单 30 分钟内重复发起支付时复用未支付订单，避免生成大量重复订单
- 真实支付宝/微信等渠道需要按厂商协议实现适配器，目前提供的是通用 HTTP 适配器与 mock 渠道

## 自动扣款

- 租户需同时开启“自动续费”和“自动扣款”，并填写渠道侧“支付客户号”（签约/代扣标识）
- 调度任务每 15 分钟扫描已开启自动扣款的租户的未支付账单，创建 `AUTO` 支付订单并调用渠道扣款
- 同一账单只保留一个自动扣款订单，失败按指数退避重试（15 分钟起，最长 6 小时），默认 3 次后停止
- 扣款返回 `PENDING` 时保留订单，等待渠道回调完成；回调成功后账单与到期日按正常支付逻辑处理
- 多实例部署使用 Redis 锁避免重复扣款；单次最多处理 `PAYMENT_AUTO_CHARGE_BATCH_SIZE` 张账单
- 渠道契约：
  - `mock`：直接返回成功，便于演示与测试
  - `generic`：`POST PAYMENT_CHARGE_URL`，请求体 `{merchantId, customerId, orderNo, amount, subject, notifyUrl}`，
    返回 `{status: SUCCESS|PENDING|FAILED, tradeNo, message}`
- 配置：`PAYMENT_CHARGE_URL`、`PAYMENT_AUTO_CHARGE_CRON`、`PAYMENT_AUTO_CHARGE_MAX_ATTEMPTS`、`PAYMENT_AUTO_CHARGE_BATCH_SIZE`
- 限制：真实扣款仍需渠道侧完成签约并下发客户号/令牌；未配置扣款地址时不会发起扣款

## 接口

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `/system/tenants/plans` | `system:tenant:query` | 套餐目录 |
| GET | `/system/tenants/{id}/bills` | `system:tenant:query` | 租户账单分页 |
| POST | `/system/tenants/{id}/bills` | `system:tenant:update` | 生成账单 |
| POST | `/system/tenants/bills/{billId}/pay` | `system:tenant:update` | 收款并顺延到期日 |
| POST | `/system/tenants/bills/{billId}/void` | `system:tenant:update` | 作废未支付账单 |
| GET | `/system/tenants/{id}/dunning` | `system:tenant:query` | 催缴发件箱分页（可按 `billId` 过滤） |
| POST | `/system/tenants/dunning/{messageId}/retry` | `system:tenant:update` | 失败/终止消息重新入队 |
| GET | `/billing/my/bills` | 租户超级管理员（`billing:self:query`） | 本租户账单分页 |
| POST | `/billing/bills/{billId}/payment-order` | 租户管理员 / 平台超管 | 创建在线支付订单并返回支付地址 |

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
- 催缴发件箱可按租户分页查看，`DEAD` 消息重试后回到 `PENDING` 且错误清空

`TenantPaymentTest`：

- 平台超管与租户管理员均可为账单创建支付订单，支付地址包含订单号
- 租户管理员通过 `/billing/my/bills` 只能看到本租户账单
- 正确签名的回调将账单置为已支付，重复回调幂等，错误签名被拒
- 开启自动扣款的租户，未支付账单被自动扣款一次并置为已支付；重复调度不再扣款
- 未开启自动扣款的租户不会被扣款；自动扣款未开启自动续费时被拒绝

`e2e/tests/billing.spec.ts`：

- 平台账号在租户页生成账单 → 看到催缴记录入口 → 打开支付链接弹窗并复制地址 → 手工收款
- 租户管理员登录后进入“账单中心”，看到未支付账单并打开支付链接

`TenantUpgradeTest`：

- 租户创建后新增平台菜单、角色授权、科目、字典、参数、编号规则
- 同步后租户侧全部出现，租户路由包含新菜单
- 全量同步更新平台菜单标题，删除平台菜单后租户菜单被停用
- 再次增量同步增量为 0（幂等）

## 已知限制

- 在线支付已提供 mock/通用 HTTP 适配器，支付宝/微信等真实渠道需按厂商协议补充
- 自动扣款已提供 mock/通用 HTTP 契约，真实扣款仍需渠道侧完成签约并下发客户号/令牌
- 发票开具仍不在线
- 邮件无真实送达回执；短信回执依赖外部网关回调
- 无滞纳金
- 全量同步不覆盖科目/字典/参数的已有值，仅增量补齐
- 计费金额按自然月整月数估算，不按实际天数。

前端截图见 `shots/tenant-billing.png`。
