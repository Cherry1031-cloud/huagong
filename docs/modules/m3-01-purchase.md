# M3-01 供应商与采购订单

## 数据表

### pur_supplier

编号（`SUPPLIER` 规则，`GYS` + 4 位，如 `GYS0001`）、名称、联系人、电话、邮箱、地址、
状态、备注。名称不强制唯一，编号租户内唯一。

### pur_order / pur_order_item

订单头：编号（`PURCHASE_ORDER` 规则，`CG` + 6 位）、供应商、下单日期、预计到货日期、
状态（`DRAFT` / `CONFIRMED` / `RECEIVED` / `CANCELLED`）、数量/金额合计、
关联入库单 `stock_in_id` / `stock_in_code`、备注。

明细：产品、单位、数量、单价（默认产品采购价）、金额、备注。

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/purchase/suppliers` | `pur:supplier:query` |
| POST/PUT/DELETE | `/api/v1/purchase/suppliers[/{id}]` | `pur:supplier:create/update/delete` |
| GET | `/api/v1/purchase/orders` | `pur:order:query` |
| GET | `/api/v1/purchase/orders/{id}` | `pur:order:query` |
| POST/PUT/DELETE | `/api/v1/purchase/orders[/{id}]` | `pur:order:create/update/delete` |
| POST | `/api/v1/purchase/orders/{id}/confirm` | `pur:order:confirm` |
| POST | `/api/v1/purchase/orders/{id}/receive` | `pur:order:receive` |
| POST | `/api/v1/purchase/orders/{id}/cancel` | `pur:order:cancel` |

## 规则

- 供应商编号自动生成，已有采购订单的供应商禁止删除（返回 `A0409`，请改为停用）
- 采购订单状态流转：`DRAFT → CONFIRMED → RECEIVED`；`DRAFT/CONFIRMED → CANCELLED`
- 仅草稿可编辑/删除；仅草稿可确认；仅已确认可入库
- 入库时选择仓库，自动生成并确认一张入库单（`RK`），库存增加、写库存流水；
  订单记录入库单号，重复入库返回 `A0409`
- 入库单备注写入“采购订单 CGxxxxxx”，便于反查
- 菜单仅授予角色 1/2/5（超级管理员/管理员/采购），销售与库管不可见（V17）

## 前端

- 采购管理 → 供应商：搜索、分页、新增/编辑/删除
- 采购管理 → 采购订单：
  - 列表：编号/备注、供应商、状态筛选
  - 新增/编辑：供应商、下单/预计到货日期、多行明细（产品、数量、单价）
  - 操作：详情抽屉、确认、入库（选择仓库）、取消、删除
  - 列表展示关联入库单号
- 组件 key：`view.purchase_supplier` / `view.purchase_order`

## 验证

- `PurchaseOrderTest`（3 个用例）
  - 创建订单 `CG000001`、合计 10 × 20 = 200；确认后入库 → 生成 `RK` 单、库存 10、
    订单状态 `RECEIVED`；重复入库 `A0409`；有订单的供应商禁止删除
  - 确认后取消 → `CANCELLED`，再入库 `A0409`，库存不变
  - 非草稿不可删除；草稿删除后详情返回 `A0404`
- 后端全量测试 **67 个通过**
- 前端 `vue-tsc` 通过
- 浏览器实测：UI 新增供应商 `GYS0001`；创建采购订单 3 件并确认、入库到主仓库，
  生成 `RK000006`，库存 5 → 8
- 截图：`shots/purchase-supplier.png`、`shots/purchase-order.png`、`shots/purchase-stock.png`

## 已知限制

- 不支持部分入库、多次收货；一次入库即完成订单
- 不支持采购退货、采购发票/付款（财务在 M4）
- 采购单价为未税价，税额与价税合计在财务模块补
- 采购入库暂不录入批次（可在入库单中手工补录）
