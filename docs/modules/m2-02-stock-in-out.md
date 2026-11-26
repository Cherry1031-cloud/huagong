# M2-02 入库、出库与库存

## 数据表

### inv_inventory

`tenant_id + product_id + warehouse_id` 唯一，记录当前库存数量 `quantity`。
出入库确认时以原子 SQL 增减，避免并发丢失更新。

### inv_inventory_transaction

库存流水：产品、仓库、业务类型（`STOCK_IN` / `STOCK_OUT`）、业务单据 id/编号、
方向（`IN` / `OUT`）、数量、变动前/后数量、单价、发生时间。

### inv_stock_in / inv_stock_in_item

入库单头 + 明细：编号（`RK` + 6 位）、仓库、业务日期、状态（`DRAFT` / `CONFIRMED`）、
数量/金额合计、备注；明细记录产品、单位、数量、单价、金额、备注。

### inv_stock_out / inv_stock_out_item

出库单结构与入库单一致，编号前缀 `CK`。

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/inventory/stock-ins` | `inv:stockin:query` |
| GET | `/api/v1/inventory/stock-ins/{id}` | `inv:stockin:query` |
| POST/PUT/DELETE | `/api/v1/inventory/stock-ins[/{id}]` | `inv:stockin:create/update/delete` |
| POST | `/api/v1/inventory/stock-ins/{id}/confirm` | `inv:stockin:confirm` |
| GET | `/api/v1/inventory/stock-outs` | `inv:stockout:query` |
| GET | `/api/v1/inventory/stock-outs/{id}` | `inv:stockout:query` |
| POST/PUT/DELETE | `/api/v1/inventory/stock-outs[/{id}]` | `inv:stockout:create/update/delete` |
| POST | `/api/v1/inventory/stock-outs/{id}/confirm` | `inv:stockout:confirm` |
| GET | `/api/v1/inventory/stocks` | `inv:stock:query` |
| GET | `/api/v1/inventory/transactions` | `inv:stock:query` |

## 规则

- 编号：入库 `RK000001`、出库 `CK000001`（NEVER 重置，行锁取号）
- 入库单价为空时默认产品采购价；出库单价为空时默认销售价
- 金额 = 数量 × 单价（4 位小数），单据合计随明细重算
- 仅 `DRAFT` 可编辑/删除/确认；确认后单据锁定
- 确认入库：库存 `+` 并写流水；确认出库：库存 `-` 并写流水
- 出库使用 `quantity >= ?` 条件更新，库存不足返回 `A0409` 并回滚整单
- 流水记录变动前/后数量，库存页可按产品+仓库下钻
- 库存查询支持按产品名称/编号/规格模糊匹配，产品与仓库为全局主数据（不做数据权限过滤）

## 前端

- 库存管理 → 入库单 / 出库单：共用 `components/custom/stock-document-page.vue`
  - 列表：编号/备注搜索、仓库、状态筛选、分页
  - 新增/编辑：仓库、业务日期、备注、多行明细（产品下拉、数量、单价、备注）
  - 操作：详情抽屉、编辑、确认（二次确认）、删除
- 库存管理 → 库存查询：产品/仓库筛选、数量展示、库存流水抽屉（分页）
- 组件 key：`view.inventory_stockin` / `view.inventory_stockout` / `view.inventory_stock`

## 验证

- `InventoryStockTest`（3 个用例）
  - 入库 100 确认 → 库存 100，流水方向 IN、前后数量 0→100
  - 出库 30 确认 → 库存 70
  - 超量出库返回 `A0409`，库存不变
  - 草稿修改后确认；已确认单据禁止再改
- 后端全量测试通过（**56 个**）
- 前端 `vue-tsc` 通过
- 浏览器实测：UI 新增入库单 `RK000003`（数量 5）并确认 → 库存 10；
  新增出库单 `CK000001`（数量 2）并确认 → 库存 8；流水抽屉展示两笔入库
- 截图：`shots/stock-in.png`、`shots/stock-in-confirmed.png`、`shots/stock-balance.png`、
  `shots/stock-transactions.png`、`shots/stock-out.png`

## 已知限制

- 产品/仓库删除尚未校验库存引用（后续补删除保护）
- 入库/出库不支持关联采购单/销售合同（M3 采购、后续销售出库联动）
- 调拨、盘点见 M2-03；批次/保质期见 M2-04
