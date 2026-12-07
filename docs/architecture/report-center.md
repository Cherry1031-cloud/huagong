# 报表中心

报表中心分三个阶段交付：

1. **10n-6a 报表目录与参数化查询**：报表定义、分类、权限、参数表单、
   分页查询、Excel 导出。
2. **10n-6b 业务主题报表**（本次）：客户销售汇总、销售月度趋势、
   供应商采购汇总、仓库库存汇总。
3. 10n-6c 自定义报表：用户配置字段、筛选和保存视图。

## 模型

`sys_report_definition` 存放在租户库，字段：

| 字段 | 说明 |
|---|---|
| `code` | 报表编码，租户内唯一，API 路径使用 |
| `category` | 目录分组（销售/采购/库存…） |
| `handler_key` | 代码注册的处理器标识 |
| `param_schema` | JSON 参数定义：`key/label/type/required` |
| `permission` | 预留权限码，当前统一 `report:query` |
| `status` / `deleted_at` | 停用与软删除 |

处理器实现 `ReportHandler`（`platform/report/handler`），只接受
`param_schema` 白名单参数，SQL 显式带 `tenant_id = ?`，不跨服务、不跨 Schema
JOIN。查询返回 `rows`（按列顺序的二维数组）、`total`、`columns`。

## API

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/v1/reports/catalog` | 按分类返回启用报表与参数 |
| POST | `/api/v1/reports/{code}/query` | `{params, page, size}`，分页查询 |
| GET | `/api/v1/reports/{code}/export` | 按相同参数导出 Excel（上限 10000 行） |

全部接口要求 `report:query`。菜单 `1150` 指向 `/system/reports`，授权给角色
1（超级管理员）和 2（管理员）；其他角色需在角色管理中显式授权。

参数校验：未知参数、必填缺失、日期格式、数字格式在服务端拒绝；分页大小限制
1–200，导出行数上限 10000。

## 迁移与回滚

V97 创建 `sys_report_definition`、3 个明细报表和菜单；V98 增加 4 个汇总主题
报表。生产执行前按通用流程做整库备份。回滚 SQL（仅撤销本阶段对象）：

```sql
DELETE FROM sys_role_menu WHERE menu_id = 1150;
DELETE FROM sys_menu WHERE id = 1150;
DELETE FROM sys_report_definition
 WHERE code IN ('SALES_CONTRACT_LIST', 'PURCHASE_ORDER_LIST', 'INVENTORY_STOCK_LIST',
                'SALES_CUSTOMER_SUMMARY', 'SALES_MONTHLY_TREND',
                'PURCHASE_SUPPLIER_SUMMARY', 'INVENTORY_WAREHOUSE_SUMMARY');
DROP TABLE IF EXISTS sys_report_definition;
```

回滚会删除自定义报表定义；如已产生自定义数据，先导出备份。

## 测试

`ReportTest` 覆盖：目录与参数返回、分页列映射、租户过滤（同编码的租户 2
记录不出现）、未知参数/非法日期拒绝、未知报表 404、Excel 流输出，
以及客户销售汇总与月度趋势的聚合结果。
