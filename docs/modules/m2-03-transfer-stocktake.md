# M2-03 调拨与盘点

## 数据表

### inv_transfer / inv_transfer_item

调拨单头：编号（`TRANSFER` 规则，`DB` + 6 位）、调出仓库、调入仓库、业务日期、
状态（`DRAFT` / `CONFIRMED`）、数量/金额合计、备注。

明细：产品、单位、数量、单价（默认采购价）、金额、备注。

### inv_stocktake / inv_stocktake_item

盘点单头：编号（`STOCKTAKE` 规则，`PD` + 6 位）、仓库、业务日期、状态、
实盘数量合计 `total_quantity`、差异合计 `diff_quantity`、备注。

明细：产品、单位、账面数量 `book_qty`、实盘数量 `actual_qty`、差异 `diff_qty`、单价、备注。

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/inventory/transfers` | `inv:transfer:query` |
| GET | `/api/v1/inventory/transfers/{id}` | `inv:transfer:query` |
| POST/PUT/DELETE | `/api/v1/inventory/transfers[/{id}]` | `inv:transfer:create/update/delete` |
| POST | `/api/v1/inventory/transfers/{id}/confirm` | `inv:transfer:confirm` |
| GET | `/api/v1/inventory/stocktakes` | `inv:stocktake:query` |
| GET | `/api/v1/inventory/stocktakes/{id}` | `inv:stocktake:query` |
| POST/PUT/DELETE | `/api/v1/inventory/stocktakes[/{id}]` | `inv:stocktake:create/update/delete` |
| POST | `/api/v1/inventory/stocktakes/{id}/confirm` | `inv:stocktake:confirm` |

## 规则

### 调拨

- 调出/调入仓库不能相同；仅草稿可编辑/删除/确认
- 单据编号 `DB000001` 起（NEVER 重置）
- 单价为空默认产品采购价，金额 = 数量 × 单价
- 确认：逐行扣减调出仓（库存不足返回 `A0409`）、增加调入仓，同一事务内完成
- 流水业务类型 `STOCK_TRANSFER`，调出记 `OUT`、调入记 `IN`，共享同一单据编号

### 盘点

- 仅草稿可编辑/删除/确认
- 创建/编辑时按当前库存快照账面数量；未传明细时自动载入仓库全部库存
- 实盘数量 ≥ 0，差异 = 实盘 − 账面
- 确认时按行做“库存仍等于账面数量”的原子条件更新（`quantity = book_qty`），
  任一产品库存已变化则返回 `A0409` 并整单回滚
- 差异为 0 的行不生成流水，但仍校验库存未变化
- 差异调整流水业务类型 `STOCKTAKE`，盘盈记 `IN`、盘亏记 `OUT`

## 前端

- 库存管理 → 调拨单：列表、调出仓库/状态筛选、新增/编辑明细、详情、确认、删除
- 库存管理 → 盘点单：列表、仓库/状态筛选、新增时选择仓库自动载入库存、
  逐行填写实盘数量并实时显示差异、详情、确认、删除
- 组件：`components/custom/stock-transfer-page.vue`、`components/custom/stocktake-page.vue`
- 组件 key：`view.inventory_transfer` / `view.inventory_stocktake`

## 验证

- `InventoryTransferStocktakeTest`（4 个用例）
  - 调拨 4：调出仓 10 → 6，调入仓 0 → 4，流水一出一进
  - 同仓调拨返回 `A0400`；超库存调拨返回 `A0409` 且两仓库存不变
  - 盘点快照载入全部库存；盘亏 3 后库存 10 → 7，流水 `STOCKTAKE/OUT`；
    再盘盈 2 → 9，流水 `STOCKTAKE/IN`
  - 盘点期间库存变化后确认返回 `A0409`，库存不变
- 后端全量测试 **60 个通过**
- 前端 `vue-tsc` 通过
- 浏览器实测：UI 创建 `DB000001`（主仓库 → 分仓，2）确认后库存 6/2；
  UI 创建 `PD000001`（实盘 5，差异 -1）确认后主仓库库存 5
- 截图：`shots/transfer-list.png`、`shots/transfer-confirmed.png`、
  `shots/stocktake-confirmed.png`、`shots/stock-after-stocktake.png`

## 已知限制

- 盘点一次最多载入 200 行库存（前端分页上限）
- 盘点仅支持整仓盘点，不支持按分类/产品筛选后盘点
- 调拨/盘点不生成财务凭证（M4 财务）
- 批次与效期管理见 M2-04（批次数量随调拨/盘点同步维护）

## 序列号调拨与盘点（V135，2026-12-09）

- 调拨明细新增序列号列表，数量必须与序列号个数一致
- 确认调拨时校验序列号在调出仓且为在库，随后随单转移到调入仓
  （`inv_serial_number.transfer_id` 记录来源调拨单）
- 盘点明细可录入实盘序列号，数量须与实盘数量一致：
  - 实盘缺失的序列号 → 标记 `OUTBOUND`，`stocktake_id` 记录来源（盘亏）
  - 实盘多出的序列号 → 新增或恢复为 `IN_STOCK`（盘盈）
- 盘点差异本身沿用原有 `STOCKTAKE` 审批流；审批通过后才执行数量与序列号调整
- 序列号追溯同时可看到调拨/盘点后的仓库与状态

## 已知限制

- 序列号调拨只更新仓库，不单独记录库位序列号位置
- 盘点序列号仅按产品+仓库对比，不按批次拆分
