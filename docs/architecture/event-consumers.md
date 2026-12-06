# 跨服务事件消费（Outbox → 内部 HTTP）

本文件描述 Phase 10i/10j 落地的事件链路。目标是让已拆分的服务在业务单据
生效后自动联动，而不是只有 CRUD。

## 链路

```text
业务写入 + <service>_outbox 同一事务
   → OutboxRelay（默认 5s，可配置）
   → HttpOutboxSink 按 event_type 路由
   → POST /internal/events（带内部令牌与租户头）
   → 消费方 <service>_event_inbox 幂等落库 + 业务写入
```

- SHARED 租户：生产方共享库 outbox，消费方共享库 inbox
- SCHEMA 租户：各服务自己的 `tenant_<id>_<service>` 库内 outbox/inbox
- 不跨库、不跨 Schema JOIN；租户身份通过 `X-Tenant-Id` /
  `X-Tenant-Isolation` 传递，内部令牌通过 `X-Internal-Token`

## 事件信封

```json
{
  "sourceService": "sales",
  "eventId": 500001,
  "eventType": "contract.confirmed",
  "aggregateType": "CONTRACT",
  "aggregateId": "9101",
  "payload": "{\"id\":\"9101\",\"code\":\"HT-1\",\"customerId\":\"5001\",\"totalAmount\":1000}",
  "occurredAt": "2026-12-06T20:00:00"
}
```

`payload` 保留原 outbox JSON 字符串，消费方自行解析。

## 幂等与事务

- 消费方表 `<service>_event_inbox`，唯一键
  `(tenant_id, source_service, source_event_id)`
- `INSERT IGNORE` 成功才执行业务；重复事件返回 `data=false`，不重复入账
- 业务写入与 inbox 行在同一事务提交；失败时一起回滚，生产方重试后仍可处理
- 首次访问懒建表（与 outbox/自定义字段一致），备份/克隆按
  `information_schema` 会包含

## 重试与死信

- 消费方返回业务码非 `0000` → sink 抛错 → outbox 保持 `PENDING` 并累加
  `attempts`
- 达到 `service.outbox.max-attempts` 后置 `FAILED`（死信）
- 运维接口（均需 `X-Internal-Token`）：
  - `GET /internal/outbox/summary`：各状态计数与 FAILED 明细
  - `POST /internal/outbox/retry?eventId=...`：将当前租户的 FAILED 事件重置为
    `PENDING`（Header：`X-Tenant-Id`、`X-Tenant-Isolation`）

## 业务补偿队列

消费失败（库存不足、商品/仓库不存在等）除了 outbox 重试，还会写一条运维补偿
记录，便于人工处理：

- 表 `<service>_event_compensation`，唯一键
  `(tenant_id, source_service, source_event_id)`；失败时 `status=OPEN` 并累加
  `attempts`、记录 `last_error`
- 失败记录使用独立事务（`REQUIRES_NEW`）写入，不会随 inbox 回滚消失
- 同一事件重试成功后自动置 `RESOLVED`
- 运维接口（需 `X-Internal-Token`）：
  - `GET /internal/compensations?status=OPEN&page=1&size=20`
  - `POST /internal/compensations/{id}/resolve`（人工确认已线下处理）
- 推荐处置：先修复主数据/补足库存，再调用 outbox retry 重放；若已线下处理，
  直接 resolve 并保留记录

当前补偿是“运维队列 + 重放”，不会自动生成业务补偿单（如红字出库/差异单）。

## 路由配置

生产方按事件类型配置目标；未配置的事件继续写日志（默认不联动）：

```text
# sales
SALES_OUTBOX_ROUTES=contract.confirmed=http://finance:8080/internal/events;delivery.confirmed=http://inventory:8080/internal/events|http://finance:8080/internal/events;return.confirmed=http://inventory:8080/internal/events

# purchase
PURCHASE_OUTBOX_ROUTES=purchase_order.received=http://inventory:8080/internal/events|http://finance:8080/internal/events;purchase_return.confirmed=http://inventory:8080/internal/events
```

多个目标用 `|` 分隔。所有目标成功才算发布成功；消费方幂等保证重试安全。

## 已实现订阅

| 生产方事件 | 消费方 | 动作 |
|---|---|---|
| `contract.confirmed` | finance | 生成应收单（sourceType=CONTRACT，按 sourceId 去重） |
| `purchase_order.received` | inventory | 生成并确认采购入库单 |
| `purchase_order.received` | finance | 按到货行金额生成暂估应付（sourceId=事件 id，可多次部分到货） |
| `delivery.confirmed` | inventory | 生成并确认销售出库单 |
| `delivery.confirmed` | finance | 发货确认收入/成本凭证：借 1122 / 贷 6001、借 6401 / 贷 1405 |
| `return.confirmed` | inventory | 生成并确认销售退货入库单 |
| `purchase_return.confirmed` | inventory | 生成并确认采购退货出库单 |

Finance 内部自动凭证（同步，不经 HTTP）：

| 触发 | 凭证 |
|---|---|
| 退款 `refund.paid` | 借 6001 主营业务收入 / 贷 1001 库存现金 |
| 暂估应付创建 | 借 1405 库存商品 / 贷 2203 暂估应付账款 |
| 暂估应付核销 | 借 2203 暂估应付账款 / 贷 1405 库存商品（冲回暂估入库） |
| 采购发票创建（IN 且有采购订单） | 借 1405 库存商品 / 贷 2202 应付账款；并按发票金额自动冲暂估 |
| 销售发货确认（收入确认点） | 借 1122 应收账款 / 贷 6001 主营业务收入；借 6401 主营业务成本 / 贷 1405 库存商品 |

发票冲暂估顺序：先记实际发票入账凭证，再按采购订单未关闭的暂估应付逐笔
核销（每笔核销生成冲回凭证）。发票金额小于暂估余额时，剩余暂估保持 OPEN，
待后续发票或人工调整。

收入确认选择“发货确认”。发货事件携带 `customerId`、`totalAmount`、
`totalCost`；finance 生成一张借贷平衡的凭证（收入与成本两组分录）。合同确认
时生成的应收单仍是业务子台账，GL 应收以发货凭证为准；两者对账与税额拆分
（收入含税/未税）尚未实现。

默认科目表新增 `2203 暂估应付账款`；已有租户在访问科目列表时会自动补齐缺失
科目。

## 未实现 / 已知限制

- 仍是无 Broker 的 HTTP 投递：至少一次语义，依赖消费方幂等；没有分区、顺序
  保证或消费位点
- 处理失败没有消费方侧重试队列，重试由生产方 outbox 驱动；失败重试会阻塞
  同批后续事件之外的顺序（不同事件类型之间无顺序保证）
- 补偿队列只记录失败事件并支持重放/人工解决，不自动生成红字或差异业务单
- 采购到货自动生成暂估应付、销售退货自动生成红字应收、库存不足导致出库失败
  后的补偿流程尚未实现
- 事件路由靠静态配置，没有服务发现/订阅中心
- 生产前需要验证 NetworkPolicy 允许生产方 → 消费方 8080，并先部署消费方、
  再打开生产方路由
