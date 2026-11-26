# M8-02 全模块导出与工资条打印

## Excel 导出接口

| 方法 | 路径 | 权限 | 内容 |
|---|---|---|---|
| GET | `/api/v1/purchase/suppliers/export` | `pur:supplier:query` | 供应商 |
| GET | `/api/v1/purchase/orders/export` | `pur:order:query` | 采购订单（含供应商、入库单号） |
| GET | `/api/v1/inventory/stock-ins/export` | `inv:stockin:query` | 入库单明细（产品/批号/数量/单价/金额） |
| GET | `/api/v1/inventory/stock-outs/export` | `inv:stockout:query` | 出库单明细 |
| GET | `/api/v1/inventory/transfers/export` | `inv:transfer:query` | 调拨单 |
| GET | `/api/v1/inventory/stocktakes/export` | `inv:stocktake:query` | 盘点单（实盘/差异） |
| GET | `/api/v1/inventory/stocks/export` | `inv:stock:query` | 库存余额（数量/均价/金额） |
| GET | `/api/v1/finance/receivables/export` | `fin:receivable:query` | 应收明细 |
| GET | `/api/v1/finance/payables/export` | `fin:payable:query` | 应付明细 |
| GET | `/api/v1/performance/commissions/export` | `fin:commission:query` | 提成明细 |
| GET | `/api/v1/performance/payrolls/export` | `hr:payroll:query` | 月度工资单 |

- 导出复用列表筛选参数（keyword/status/warehouseId/supplierId/period）
- 文件名带中文并经 URL 编码，Content-Type 为 xlsx
- 金额按 2 位小数、比例按百分比输出
- 使用 EasyExcel 流式写出，无需落临时文件

## 工资条打印

- 新增 `GET /api/v1/performance/payrolls/{id}` 获取工资单详情
- 打印组件新增 `payslip` 类型：月份、员工、状态、基本工资、提成、奖金、扣款、实发工资、签收栏
- 工资单列表每行“打印”，支持浏览器另存 PDF

## 前端

- 供应商、采购订单、出入库、调拨、盘点、库存、应收、应付、提成、工资单列表新增“导出”
- 工资单列表新增“打印”
- 导出使用 JWT 鉴权下载（`downloadFile`）

## 验证

- `ExportTest`：11 个导出接口均返回 xlsx 且内容非空
- `PerformanceTest`：工资单详情接口返回月份、员工、实发金额
- 后端全量测试 **81 个通过**
- 浏览器实测：工资条打印内容正确；供应商导出成功下载 `供应商列表.xlsx`
- 截图：`shots/payslip.png`、`shots/export-buttons.png`

## 已知限制

- 对账单（客户/供应商）尚未实现，拆分为 M8-03
- 导出同步执行，数据量很大时可能超时，后续可改为异步任务
- 库存/工资等导出未限制最大行数
- Excel 未做复杂样式（合并单元格、打印标题）
