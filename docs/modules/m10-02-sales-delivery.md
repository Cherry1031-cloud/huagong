# M10-02 销售出库与成本联动

## 数据表

- `sal_delivery`：编号（`XC` + 6 位）、合同、仓库、出库日期、状态、
  数量/金额/成本合计、备注
- `sal_delivery_item`：合同明细、产品、单位、数量、单价、金额、
  单位成本、成本金额、备注

合同侧新增：

- `sal_contract_item.delivered_quantity`：已出库数量
- `sal_contract.delivered_cost_amount`：累计实际出库成本

## 规则

- 只有生效执行中的合同可以出库
- 出库数量不能超过合同明细未出库数量
- 合同明细缺少产品 ID 时不能出库
- 草稿可编辑/删除；确认时按当前移动加权成本出库
- 确认后：
  - 扣减库存并写 `SALES_DELIVERY` 流水
  - 回写合同明细已出库数量
  - 累计合同实际出库成本
- 受月结期间锁定约束
- 合同详情展示已出库成本与实际毛利 = 未税金额 - 已出库成本

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/sales/deliveries` | `sal:delivery:query` |
| GET | `/api/v1/sales/deliveries/{id}` | `sal:delivery:query` |
| POST/PUT/DELETE | `/api/v1/sales/deliveries[/{id}]` | `sal:delivery:create/update/delete` |
| POST | `/api/v1/sales/deliveries/{id}/confirm` | `sal:delivery:confirm` |

## 前端

- 销售管理 → 销售出库：列表、新增/编辑、确认出库、删除、详情
- 选择合同后自动带出可出库明细与未出库数量
- 合同详情新增“已出库成本”“实际毛利”和明细“已出库”列

## 验证

- `DeliveryTest`
  - 库存 10、合同 10 件、成本 60
  - 出库 4 → 库存 6、实际成本 240、实际毛利 760
  - 出库 7 → `A0409`
  - 再出库 6 → 库存 0、实际成本 600、实际毛利 400
- 后端全量 **137 个测试通过**；前端 `vue-tsc`、`pnpm build` 通过

## 已知限制

- 合同一旦发生出库，完成前必须全部出库；提成按实际出库成本计算毛利
- 从未出库的合同仍允许直接完成，提成沿用计划毛利
- 销售退货未回写出库成本（退货成本单独记录，提成冲回单独计算）
- 销售出库已自动生成成本结转凭证
- 未实现按批次指定出库（由库存成本服务按移动加权处理）
