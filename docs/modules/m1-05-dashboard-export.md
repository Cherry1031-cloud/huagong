# M1-05 工作台、导出与合同 360°

## 工作台统计

`GET /api/v1/dashboard/summary`（登录即可）

| 字段 | 口径 |
|---|---|
| `customerCount` | 数据范围内客户总数 |
| `newCustomerCount` | 本月新增客户 |
| `contractCount` | 数据范围内合同数 |
| `contractAmount` | 合同含税总额合计 |
| `receivableAmount` | 收款计划未收金额合计 |
| `overdueAmount` | 已过计划日期且未收完的金额 |

- 所有统计应用当前用户数据范围（客户/合同）
- 前端首页四张卡片实时展示，金额保留 2 位

## Excel 导出

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/crm/customers/export` | `crm:customer:query` |
| GET | `/api/v1/sales/contracts/export` | `sal:contract:query` |

- 使用 EasyExcel 4.0.3 输出 `.xlsx`
- 支持与列表相同的筛选条件（关键词、等级/状态）
- 文件名：`客户列表.xlsx` / `合同列表.xlsx`
- 前端通过 `fetch` 携带 JWT 下载 Blob，避免直链丢失 Authorization
- 导出逻辑复用列表的数据范围与筛选

## 合同 360°

合同详情抽屉新增客户电话、客户地址；结合已有的：

- 合同基础信息与金额/税额/成本/毛利
- 合同明细
- 收款计划与收款登记
- 状态操作
- 审计日志（后端）

## 验证

- `CustomerControllerTest`：客户导出返回 xlsx
- `ContractControllerTest`：合同导出返回 xlsx
- `DashboardControllerTest`：统计接口返回完整字段
- 后端 **51 个测试**通过；前端 typecheck / lint 通过
- 浏览器实测：
  - 首页：客户 1、合同总额 1120、待收款 784、逾期 0
  - 客户页点“导出”出现成功提示
  - 合同详情显示客户电话/地址
- 截图：`shots/home-dashboard.png`、`shots/crm-customer-export.png`、`shots/sales-contract-360.png`

## 已知边界

- 导出同步执行，数据量大时需改异步任务
- 工作台统计为实时聚合，客户/合同量级大时建议加缓存或汇总表
- 导出未限制行数
