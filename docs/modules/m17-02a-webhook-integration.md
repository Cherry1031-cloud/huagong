# M17-02a 企业微信/钉钉 Webhook 通知

## 数据表

`sys_webhook`：名称、渠道、Webhook 地址、签名密钥、订阅事件、启用状态、备注。

渠道：

- `WECHAT_WORK`：企业微信群机器人
- `DINGTALK`：钉钉群机器人（支持加签）
- `GENERIC`：通用 JSON Webhook

## 推送格式

- 企业微信/钉钉：`{"msgtype":"text","text":{"content":"标题\n内容"}}`
- 通用：`{"event":"...","title":"...","content":"...","timestamp":...}`
- 钉钉配置密钥时按官方规则追加 `timestamp` 与 HMAC-SHA256 `sign` 参数
- 请求超时：连接 3 秒、请求 5 秒；单个渠道失败只记录日志，不影响审批主流程

## 事件

- `APPROVAL_PENDING`：审批流程启动时推送待办
- `TEST`：页面“测试”按钮手动触发
- `ALL`：订阅全部事件

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/system/webhooks` | `system:webhook:query` |
| POST/PUT/DELETE | `/api/v1/system/webhooks[/{id}]` | `system:webhook:create/update/delete` |
| POST | `/api/v1/system/webhooks/{id}/test` | `system:webhook:test` |

## 前端

- 系统管理 → 通知集成：列表、新增/编辑、删除、测试
- 渠道、地址、密钥、订阅事件、启停可配置
- 测试成功提示“测试消息已发送”，失败返回具体错误

## 验证

- `WebhookTest` 使用本地 `HttpServer` 接收请求
  - 测试消息推送成功，内容包含 `TEST` 与“测试通知”
  - 费用报销提交启动审批后，自动推送 `APPROVAL_PENDING`，内容包含“待审批”与金额
- 浏览器验证
  - 通知集成列表显示测试机器人
  - 点击“测试”提示“测试消息已发送”
  - 本地接收端收到 `{"event":"TEST","title":"山东宇硕化工有限公司 测试消息",...}`
- 后端全量 **114 个测试通过**；前端 `vue-tsc`、`pnpm build` 通过

## 已知限制

- 仅推送审批待办事件，逾期应收/低库存等通知尚未接入
- 不支持企业微信/钉钉应用消息、通讯录同步、审批回写
- 未做发送失败重试与投递记录
- 电子发票、银行直连、电商平台集成仍待 M17-02b
