# M1-07 产品价格台账

## 目标

按批次查看同一产品的采购价与销售价，并汇总年度加权均价。

## 数据来源

- 采购：`inv_stock_in_item`（`batch_no`、`unit_price`、`amount`）+
  `inv_stock_in.biz_date/code`
- 销售：`inv_stock_out_item`（`batch_no`、`unit_price`、`amount`）+
  `inv_stock_out.biz_date/code`
- 数量与金额来自单据明细，不重新按合同/订单推算

## 接口

`GET /api/v1/reports/product-price-ledger?productId=&year=`

- `productId` 为空表示全部产品
- `year` 默认当前年
- 返回 `summary`（采购/销售数量、金额、加权均价）与 `entries`（逐笔明细）
- 权限：`report:query`；按当前租户隔离

## 页面

- 系统管理 → 产品价格台账（`/report/product-price`）
- 产品、年度筛选；六个汇总卡片；明细表
- V111 菜单

## 口径

- 加权均价 = 金额合计 ÷ 数量合计
- 同一产品不同批次、不同日期的价格分别保留
- 退货/调拨单据暂不纳入价格台账

## 待办

- 将采购退货、销售退货按负数纳入
- 按客户/供应商、业务员筛选
- 价格趋势图
