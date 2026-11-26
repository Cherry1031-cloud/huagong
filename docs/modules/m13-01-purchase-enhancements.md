# M13-01 采购分批入库与退货

## 分批入库

- `pur_order_item` 新增 `received_quantity`
- 采购订单状态新增 `PARTIALLY_RECEIVED`
- 入库接口支持按明细指定数量：

```json
{
  "warehouseId": 1,
  "items": [{ "orderItemId": 100, "quantity": 4 }]
}
```

- 不传明细时按全部剩余数量入库（兼容原行为）
- 每次入库生成并确认一张入库单，库存按实际入库数量增加
- 应付按本次入库金额累计：首次生成应付，后续累加总额并重算付款状态
- 全部入库后订单转 `RECEIVED`，否则 `PARTIALLY_RECEIVED`
- 已部分入库的订单不可取消

## 采购退货

### 数据表

- `pur_return`：编号（`CT` + 6 位）、供应商、可选关联采购订单、仓库、退货日期、
  状态、数量/金额合计、备注
- `pur_return_item`：产品、单位、数量、单价、金额、备注

### 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/purchase/returns` | `pur:return:query` |
| GET | `/api/v1/purchase/returns/{id}` | `pur:return:query` |
| POST/PUT/DELETE | `/api/v1/purchase/returns[/{id}]` | `pur:return:create/update/delete` |
| POST | `/api/v1/purchase/returns/{id}/confirm` | `pur:return:confirm` |

### 规则

- 仅草稿可编辑/删除/确认
- 确认时按成本价出库，写库存流水（业务类型 `PURCHASE_RETURN`）
- 关联采购订单时冲减对应应付账款总额；冲减后总额不能小于已付金额，否则拒绝
- 未关联订单的退货只影响库存，不调整应付
- 受月结期间锁定约束
- 库存不足返回 `A0409` 并整单回滚

## 前端

- 采购订单入库弹窗支持逐行填写本次入库数量，显示未入库数量
- 订单列表新增“部分入库”状态，可继续分批入库
- 采购管理 → 采购退货：列表、新增/编辑、选择供应商/订单/仓库、明细、确认、删除、详情

## 验证

- `PurchasePartialReceiptTest`
  - 订单 10 件，先入库 4 → `PARTIALLY_RECEIVED`、库存 4、应付 200
  - 超量入库 7 → `A0409`
  - 再入库 6 → `RECEIVED`、库存 10、应付 500
- `PurchaseReturnTest`
  - 退货 2 件 → 库存 8、应付 400
  - 超量退货 → `A0409`，库存/应付不变
  - 不关联订单退货 → 库存减少、应付不变
- 后端全量测试 **91 个通过**
- 前端 `vue-tsc`、`pnpm build` 通过

## 已知限制

- 退货未校验“累计退货数量不超过该订单已入库数量”，仅校验当前库存
- 退货不生成红字应付/发票，只冲减应付余额
- 未实现退货审批、退款与换货
- 采购对账使用 M8-03 供应商对账单，不单独建对账批次
