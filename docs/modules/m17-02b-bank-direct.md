# M17-02b-3 银企直连（通用网关）

## 数据表

- `fin_bank_channel`：渠道名称、银行账户、接口类型、接口地址、App Key/Secret、
  启停、最近同步时间、备注
- `fin_bank_statement` 新增 `external_id`，并按 `(tenant, bank_account, external_id)` 唯一，
  用于同步去重

## 通用网关协议

请求：

```
POST {apiUrl}
Content-Type: application/json
X-App-Key: {appKey}
X-Signature: HMAC-SHA256(appSecret, body)

{"appKey":"...","accountNo":"...","from":"2026-11-20","to":"2026-11-27"}
```

响应：

```json
{
  "data": {
    "transactions": [
      {
        "externalId": "TXN-001",
        "transactionDate": "2026-11-27",
        "direction": "IN",
        "amount": 500,
        "counterparty": "客户A",
        "summary": "回款"
      }
    ]
  }
}
```

- 也支持直接返回 `transactions` 数组或裸数组
- 方向支持 `IN/OUT` 或“收入/支出”
- `externalId` 必填；缺失、日期/方向/金额非法的记录跳过
- 已存在的 `externalId` 自动跳过，重复同步不产生重复流水
- 渠道停用时拒绝同步

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/finance/bank-channels` | `fin:channel:query` |
| POST/PUT/DELETE | `/api/v1/finance/bank-channels[/{id}]` | `fin:channel:save` |
| POST | `/api/v1/finance/bank-channels/{id}/sync` | `fin:channel:sync` |

## 前端

- 财务 → 银企直连：渠道列表、新增/编辑/删除
- “同步”按钮拉取最近 7 天流水，提示新增/跳过条数
- 同步后的流水进入银行对账页，可继续自动/手动匹配凭证

## 验证

- `BankChannelTest` 使用本地 HTTP 服务模拟银行网关
  - 首次同步导入 2 条流水
  - 再次同步导入 0、跳过 2（幂等）
  - 最近同步时间更新
  - 停用渠道同步 → `A0409`
- 后端全量 **128 个测试通过**；前端 `vue-tsc`、`pnpm build` 通过

## 已知限制

- 提供通用网关协议，未内置具体银行 SDK；实际对接需银行网关适配该协议
- 只拉取流水，不发起付款指令、不查询余额
- 同步窗口固定为最近 7 天，未做定时任务与失败重试
- 签名使用 HMAC-SHA256 Hex，具体银行有其他签名规范时需适配
