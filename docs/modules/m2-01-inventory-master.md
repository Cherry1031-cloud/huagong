# M2-01 产品与仓库主数据

## 数据表

### inv_product

编号（`PRODUCT` 规则，CP + 5 位流水）、名称、规格、分类、单位、条码、
采购价、销售价、安全库存、状态、备注。

### inv_warehouse

编码（手工，租户内唯一）、名称、地址、负责人、电话、状态、备注。

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/inventory/products` | `inv:product:query` |
| POST/PUT/DELETE | `/api/v1/inventory/products[/{id}]` | `inv:product:create/update/delete` |
| GET | `/api/v1/inventory/warehouses` | `inv:warehouse:query` |
| POST/PUT/DELETE | `/api/v1/inventory/warehouses[/{id}]` | `inv:warehouse:create/update/delete` |

## 规则

- 产品编码自动生成：`CP00001`、`CP00002`…（NEVER 重置）
- 仓库编码手工填写，唯一
- 价格/安全库存非负
- 有库存记录的产品/仓库禁止删除，有业务单据的仓库禁止删除（返回 `A0409`，请改为停用）
- V11 新增库存菜单与权限；V12 对齐前端组件 key
- 权限授予角色 1~6（管理员/销售/采购/库管）

## 前端

- 库存管理 → 产品列表：搜索、分页、新增/编辑/删除
- 库存管理 → 仓库管理：搜索、分页、新增/编辑/删除
- 截图：`shots/inventory-product.png`、`shots/inventory-product-created.png`、`shots/inventory-warehouse.png`

## 验证

- `InventoryMasterDataTest`：产品编号 CP 前缀、CRUD；仓库 CRUD、编码重复冲突
- 后端 **53 个测试**通过；前端 typecheck / lint 通过
- 浏览器实测：新增产品 `库存产品_64907`，仓库页面正常

## 后续（M2-02）

- 入库/出库单与明细
- 库存余额与流水
- 库存查询页
- 删除保护（有库存的仓库/产品禁止删除）

## 库位温区与隔离区（V136，2026-12-09）

- 库位新增 `temperature_zone`：`NORMAL` 常温、`COLD` 冷藏、`FROZEN` 冷冻、
  `CONTROLLED` 控温
- 库位新增 `isolation_type`：`NONE`、`HAZMAT` 危化隔离、`QUARANTINE` 待检隔离、
  `RECALL` 召回隔离
- 产品新增 `storage_zone`（空=不限）与 `hazard_flag`（危化品）
- 出入库、调拨、盘点确认时校验：
  - 产品温区要求必须与库位温区一致
  - 危化品只能放在 `HAZMAT` 库位
  - 待检隔离库位只能存放危化/待隔离产品
- 错误提示包含产品名、要求温区、库位名与实际温区
- 列表与表单展示温区/隔离区/危化标识
