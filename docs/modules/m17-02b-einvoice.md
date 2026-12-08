# M17-02b-1 电子发票台账

## 数据表

`fin_einvoice`：源发票、电子发票号（`EI` + 8 位）、购方名称/税号、
销方名称/税号、币种、不含税/税额/价税合计、本位币合计、状态
（已开具/已作废）、开具时间/人、备注。

- 仅销售发票可开具电子发票
- 源发票已作废时不能开具
- 同一源发票同时只能存在一张未作废电子发票；作废后可重新开具
- 金额取源发票原币与本位币金额，保持多币种口径

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/finance/einvoices` | `fin:einvoice:query` |
| GET | `/api/v1/finance/einvoices/{id}` | `fin:einvoice:query` |
| POST | `/api/v1/finance/einvoices/issue` | `fin:einvoice:issue` |
| POST | `/api/v1/finance/einvoices/{id}/void` | `fin:einvoice:void` |

开具请求：

```json
{
  "invoiceId": 123,
  "buyerName": "某某公司",
  "buyerTaxNo": "91310000XXXX",
  "sellerName": "山东宇硕测试公司",
  "sellerTaxNo": "91310000YYYY",
  "remark": ""
}
```

## 前端

- 财务 → 电子发票：列表、按状态/关键字筛选
- 开具弹窗选择已登记的正常销售发票，自动带出购方名称
- 详情抽屉展示购方/销方、金额、本位币金额、开具时间
- 已开具电子发票可作废

## 验证

- `EinvoiceTest`
  - 销售发票 113 / 13% → 电子发票不含税 100、税额 13、价税合计 113
  - 同一发票重复开具 → `A0409`
  - 作废后状态 `VOID`，可重新开具
  - 采购发票开具 → `A0400`
- 后端全量 **120 个测试通过**；前端 `vue-tsc`、`pnpm build` 通过

## 已知限制

- 本地台账，不对接税务数字账户/乐企平台，不具税务效力
- 未生成 PDF/OFD/二维码，未做红字确认单
- 银行直连、电商平台集成仍未实现
