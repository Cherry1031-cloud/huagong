# 报表中心

报表中心分三个阶段交付：

1. **10n-6a 报表目录与参数化查询**：报表定义、分类、权限、参数表单、
   分页查询、Excel 导出。
2. **10n-6b 业务主题报表**：客户销售汇总、销售月度趋势、
   供应商采购汇总、仓库库存汇总；前端提供折线/柱状/饼图切换。
3. **10n-6c 自定义报表**：用户选择数据源、字段和固定筛选条件，
   保存为私有或租户共享报表，可运行、分页与导出。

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

### 图表视图（10n-6b2）

报表中心结果区支持“表格 / 图表”切换，纯前端实现，不新增后端接口：

- 图表类型：折线图、柱状图、饼图
- 维度、数值指标可下拉选择；数值列由结果自动识别
- 进入图表视图时按 200 条/页拉取当前报表参数下的全部数据（上限 5000 条），
  再按维度求和；折线/柱状最多展示 50 项，饼图最多 30 项
- 超出上限或数据被截断时显示“已汇总前 N / 共 M 条”，并展示警告：
  “图表仅汇总前 5000 行，请缩小筛选范围或导出 Excel”
- 本轮不实现 >5000 行的分页/SQL 聚合；该限制由 E2E 固定覆盖
- 使用现有 `useEcharts` 封装，随主题和容器尺寸自动重绘

图表不改变表格分页；参数变化后重新点击查询会重新拉取图表数据。

## 自定义报表（10n-6c）

`sys_custom_report` 保存报表名称、数据源、字段列表、固定筛选条件、共享标记和
所有者。数据源是代码白名单（`CustomReportSourceRegistry`）：

| 数据源 | 可用字段 | 可选受控关联 |
|---|---|---|
| `SALES_CONTRACT` | 合同编号/标题、客户、状态、签约日期、金额、创建时间 | `RECEIVABLE` 收款计划、`ITEMS` 合同明细 |
| `PURCHASE_ORDER` | 采购单号、供应商、下单日期、状态、数量、金额、创建时间 | `RETURN` 采购退货 |
| `INVENTORY_STOCK` | 产品编码/名称、仓库、库存数量、更新时间 | 无 |
| `CRM_CUSTOMER` | 客户编码/名称、状态、电话、信用额度、创建时间 | `CONTRACTS` 合同 |

每个报表最多选择一个受控关联。关联 SQL 由注册表固定，使用 `LEFT JOIN` 且
在 `ON` 中带租户与软删除条件；字段键在主表与关联表之间保持唯一。一对多关联
（如合同 → 收款计划）会按关联行展开，查询与导出结果均按展开后的行返回。

字段和 SQL 表达式全部来自服务端白名单，用户输入只作为绑定参数；筛选运算符按
类型限制（字符串 EQ/CONTAINS，数字与日期 EQ/GTE/LTE）。查询时租户、软删除
过滤固定注入，不跨服务或 Schema。私有报表仅所有者可见，共享报表同租户可见；
修改和删除仅所有者或 `R_SUPER`。

### 计算字段（10n-6c2）

自定义报表可追加最多 10 个计算字段，保存于 `computed_fields_json`（V100）：

- 标识 `[A-Za-z][A-Za-z0-9_]{0,30}`，不得与已选字段或其他计算字段重复
- 表达式支持数字、已选数值字段、此前已定义的计算字段、`+ - * /`、一元负号和括号
- 只允许引用已选且类型为 `NUMBER` 的源字段，以及列表中位于当前字段之前的计算
  字段；顺序求值，不支持前向引用和循环引用
- 除零或空值结果为空白单元格；结果随查询与 Excel 导出返回

表达式在 Java 中解析和求值，不拼入 SQL，避免注入。保存时校验语法与字段白名单，
查询时再次解析（防御历史脏数据）。

报表保存 `join_key`（V101，可为空），字段、筛选和计算字段都基于主表 + 关联表
的可用字段集合校验。前端数据源下方提供“关联数据源”下拉，切换数据源或关联会
清空已选字段、筛选和计算字段。接口：

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/reports/custom/sources` | `report:query` |
| GET | `/api/v1/reports/custom` | `report:query` |
| POST/PUT/DELETE | `/api/v1/reports/custom[/{id}]` | `report:design:manage` |
| POST | `/api/v1/reports/custom/{id}/query` | `report:query` |
| GET | `/api/v1/reports/custom/{id}/export` | `report:query` |

菜单 1151 `/system/reports/custom` 和按钮权限 1261 已授权角色 1、2。

## 迁移与回滚

V97 创建 `sys_report_definition`、3 个明细报表和菜单；V98 增加 4 个汇总主题
报表；V99 增加 `sys_custom_report` 与自定义报表菜单；V100 增加
`computed_fields_json`；V101 增加受控关联 `join_key`。生产执行前按通用流程
做整库备份。回滚 SQL（仅撤销本阶段对象）：

```sql
DELETE FROM sys_role_menu WHERE menu_id IN (1150, 1151, 1261);
DELETE FROM sys_menu WHERE id IN (1150, 1151, 1261);
DELETE FROM sys_report_definition
 WHERE code IN ('SALES_CONTRACT_LIST', 'PURCHASE_ORDER_LIST', 'INVENTORY_STOCK_LIST',
                'SALES_CUSTOMER_SUMMARY', 'SALES_MONTHLY_TREND',
                'PURCHASE_SUPPLIER_SUMMARY', 'INVENTORY_WAREHOUSE_SUMMARY');
DROP TABLE IF EXISTS sys_custom_report;
DROP TABLE IF EXISTS sys_report_definition;
```

`sys_custom_report` 回滚会丢失用户自建报表，执行前先导出或备份。

回滚会删除自定义报表定义；如已产生自定义数据，先导出备份。

## 测试

`ReportTest` 覆盖：目录与参数返回、分页列映射、租户过滤（同编码的租户 2
记录不出现）、未知参数/非法日期拒绝、未知报表 404、Excel 流输出，
以及客户销售汇总与月度趋势的聚合结果。

`CustomReportTest` 覆盖：数据源元数据（含受控关联）、创建/查询/修改/删除、
筛选参数覆盖、租户过滤、Excel 导出、非法字段/运算符拒绝、链式计算字段，
以及合同 → 收款计划一对多关联查询。

## 浏览器 E2E（10n-6d ~ 10n-6f2）

`e2e/tests/reports.spec.ts`（需种子中的报表菜单 9670/9671 与 7 条 tenant2
报表定义）：

- 报表目录：切到“销售合同明细”，图表汇总摘要必须为“图表汇总全部 N 条”
  且 N ≥ 25（种子另有 24 张合同，验证跨页聚合）；切换折线→饼图校验
  ECharts 画布，再切回表格；关键字查询命中 `E2E-CT-001`；导出 Excel 触发下载
- 自定义报表：界面新建（数据源=销售合同、字段=合同编号/金额、筛选
  合同编号=E2E-CT-001、计算字段 半额=totalAmount/2、双倍=totalAmount*2、
  四倍=doubleAmount*2）→ 保存 → 运行命中 `E2E-CT-001`，三列分别为
  64000 / 256000 / 512000 → 删除
- 链式字段前向引用（先定义字段引用后定义字段）通过 API 保存返回 A0400
- 受控关联：界面新建（数据源=销售合同、关联=收款计划、字段=合同编号/计划
  金额/未收金额、筛选 合同编号=E2E-CT-001）→ 运行得到 2 行展开结果，
  未收金额分别为 60 / 0 → 删除（种子为 E2E-CT-001 预置两条收款计划）
- 普通员工看不到报表菜单，`GET /reports/catalog` 返回 A0403

E2E 发现并修复了两个真实缺陷：

1. **报表切换竞态**：先加载默认报表再快速切换时，较慢的旧响应会覆盖新报表
   的列和数据。`report/center` 现在丢弃与当前选中编码不一致的响应。
2. **自定义报表 ID 精度丢失**：`DefinitionView.id/ownerId` 原为 JSON number，
   雪花 ID 超出 JS 安全整数后“运行”请求变成不存在的 ID（A0404）。现统一
   `ToStringSerializer` 输出字符串，创建接口也返回字符串。

执行：

```bash
cd e2e
E2E_REPORTS=1 \
E2E_BASE_URL=http://127.0.0.1:19527 \
E2E_API_URL=http://127.0.0.1:18081/api/v1 \
PW_CHANNEL=chrome \
pnpm exec playwright test tests/reports.spec.ts
```

## 计算函数库与订阅（2026-12-09）

- 计算字段表达式新增函数：
  - `IF(条件, 真值, 假值)`，条件支持 `> < >= <= == !=`
  - `ROUND(x, 小数位)`、`ABS(x)`、`MAX(...)`、`MIN(...)`
  - `YEAR(yyyyMMdd)`、`MONTH(yyyyMMdd)`（日期列为数值时）
- 仍只允许引用白名单字段与已定义计算字段；最大 500 字符
- 报表订阅：`sys_report_subscription`（V143）
  - `GET/POST /api/v1/reports/subscriptions`、`PUT/DELETE /{id}`、`POST /{id}/run`
  - 每分钟检查 Cron（6 段），到点写入站内 `REPORT_READY` 通知给订阅人
  - 前端报表中心“订阅”按钮：新增、立即运行、删除；不发送外部邮件
- 主要主题报表（客户销售、月度趋势、供应商采购、仓库库存）已使用 SQL GROUP BY；
  明细报表仍是分页明细查询

## 多关联（2026-12-09）

- 自定义报表 `joinKey` 支持逗号分隔的多个受控关联，例如 `RECEIVABLE,ITEMS`
- 服务端按白名单依次追加 LEFT JOIN，字段合并后统一校验
- 前端关联数据源改为多选；`joinLabel` 展示为 `收款计划 + 合同明细`
- 测试：`CustomReportTest#multipleJoinsReturnCombinedColumns`
