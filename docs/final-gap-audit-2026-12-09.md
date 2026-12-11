# 最终缺口调研（2026-12-09）

本文件基于代码、迁移、页面、测试与文档逐项核对，不以前一版 roadmap 的描述为准。
结论：绝大多数原“剩余项”已在 V128–V151 与 manufacturing V2 中落地；真实缺口集中在
“生产单体/前端页面、行内按钮权限全量、Android 真机适配验证、组合环境 E2E”。

## 基线（本轮执行）

| 项 | 命令 | 结果 |
|---|---|---|
| 后端 | `cd backend && ./mvnw test` | 260 tests, 0 failures |
| 前端 | `pnpm typecheck && pnpm build` | 通过 |
| E2E | `E2E_API_URL=http://localhost:8080/api/v1 PW_CHANNEL=chrome pnpm test` | 15 passed, 0 failed, 33 env-gated skipped |
| Android | `gradle --offline assembleRelease` | BUILD SUCCESSFUL |

## 模块核对

### CRM
- 已完成：合并后端 `POST /crm/customers/{id}/merge`、合并预览、前端合并入口与同名提示；
  公海 `pool/claim/assign/recycle`、留痕表 `crm_customer_pool_log`（V128）。
- 证据：`CustomerController`、`views/crm/customer/index.vue`、`CustomerControllerTest`。
- 缺口：无。

### 通知
- 已完成：共享提醒按 R_STOCK/R_PURCHASE/R_SALES 等角色投递；共享通知已读按人
  （V129 `sys_notification_read`）；SSE `/notifications/stream`；销售退货待处理；
  员工合同到期；前端 SSE + 60 秒轮询兜底。
- 证据：`NotificationService`、`NotificationStreamHub`、`notification-bell.vue`、
  `NotificationTest` 3/3。
- 缺口：无（邮件/APNs/FCM 明确不做）。

### 附件与打印
- 已完成：客户/合同/发票/费用/采购订单/供应商/售后/采购退货/质检/员工附件；
  业务权限映射与统一导出/下载/打印审计；售后/质检/报价/供应商对账单模板；
  PDF 水印与批量 ZIP。
- 证据：`FileService`、`AccessAuditAspect`、`PdfRenderService`、V130/V131/V132。
- 缺口：无（PDF 邮件发送不做）。

### 权限
- 已完成：用户级 GRANT/DENY（V133）、字段级 VISIBLE/MASK/HIDE（V145）、
  字段权限设置页（V150）、联系人/客户敏感字段脱敏、导出/下载/打印审计。
- 部分：按钮级后端注解全覆盖；前端“新增”按钮已覆盖客户/质检/采购/销售/财务/
  库存/人资列表，行内编辑/删除/审批等按钮仍未逐页接 `usePermission`。
- 证据：`UserPermissionTest` 3/3、`FieldPermissionService`、`use-permission.ts`。
- 真实缺口：行内按钮权限全量。

### 导入
- 已完成：客户/供应商/产品按编号查重 SKIP/UPDATE、期初库存查重、错误行/跳过数。
- 证据：`DataImportService`、`DataImportTest` 5/5。
- 缺口：期初应收/应付未按编号查重（可延后，不影响主数据导入）。

### 报价
- 已完成：QUOTATION 审批、报价 PDF 模板、转合同写 `sal_contract_change`（V134）。
- 证据：`QuotationService`、`QuotationTest` 3/3。
- 缺口：无。

### App
- 已完成：采购订单/销售出库/费用报销草稿页；离线写队列（持久化、按序重放、失败提示、
  手动重试）；审批/发票详情附件下载；崩溃上报；深色模式；首页离线队列提示。
- 证据：`DocumentScreens.kt`、`InvoiceScreen.kt`、`OfflineQueue.kt`、`CrashReporter.kt`。
- 缺口：横屏/系统字号仅依赖 Compose 默认响应式，未真机专项验证；真机测试按约定留给用户。

### 序列号
- 已完成：入库/出库/调拨/盘点/全链路追溯（V122/V135）。
- 证据：`SerialNumberService`、`InventoryTransferStocktakeTest` 5/5。
- 缺口：无。

### 特殊仓储
- 已完成：库位温区/隔离区、产品存储要求/危化标识、出入库/调拨/盘点兼容校验（V136）。
- 证据：`StorageCompatibilityService`、`InventoryStockTest` 10/10。
- 缺口：无。

### 生产
- 已完成（微服务）：工艺路线/工序、排产/优先级、委外、成本归集、多级 BOM、
  工单批次关联；`ManufacturingApiTest` 5/5。
- 已完成（单体，本轮）：V152 生产表 + BOM/工单/排产/委外/成本/批次接口；
  完工自动写 `mfg_batch_link` 与库存 `inv_batch_link`；前端“生产管理 → 生产工单”页面。
- 证据：V152、`ManufacturingWorkOrderTest` 2/2（含库存批次直连）。
- 缺口：无。

### 库存成本
- 已完成：批次成本（V147）、售后换货自动出入库（V126）、维修工时/备件/费用（V148）。
- 证据：`InventoryBatchTest` 4/4、`AfterSaleExchangeTest` 2/2。
- 缺口：库位级成本未做（需求允许“至少批次成本”）。

### 财务
- 已完成：费用审批生成应付、红票（V139）、个税年度累计（V140）、手工核销、
  外币应付/汇兑（V149）、所有者权益、期初按公司隔离（V151）。
- 证据：`ExpenseTest` 3/3、`InvoiceTest` 4/4、`InvoiceMatchTest` 3/3、
  `MultiCurrencyTest` 3/3、`IncomeTaxServiceTest` 2/2、`OpeningBalanceTest` 2/2。
- 缺口：无。

### 人资
- 已完成：入职/转正/调岗/离职、合同到期通知、员工附件、薪资调整历史、
  组织架构版本（V144）。
- 证据：`EmployeeEnhancementTest` 4/4。
- 缺口：无。

### 质量
- 已完成：来料/过程/出货检、AQL 简化抽样、COA 生成/签发、MSDS、附件、打印、
  网页操作弹窗（V132/V146）。
- 证据：`InspectionControllerTest` 3/3。
- 缺口：无。

### 报表
- 已完成：多关联（受控白名单）、计算函数 IF/ROUND/ABS/MAX/MIN/YEAR/MONTH、
  主题报表 SQL GROUP BY、站内订阅定时通知（V143）。
- 证据：`ComputedExpressionTest` 2/2、`ReportSubscriptionTest` 1/1、
  `CustomReportTest` 多关联用例。
- 缺口：多数据源组合仍限白名单来源（安全约束，不是未实现）。

### 平台与安全
- 已完成：回收站批量恢复/保留期（V127）、Webhook SSRF、密码复杂度、首次登录
  强制改密（V141）、前端错误日志（V142）。
- 证据：`WebhookSsrfTest`、`AuthControllerTest` 8/8。
- 缺口：无。

### 多公司与租户
- 已完成：财务期初按公司（V151）、库存/财务/工资/单据公司隔离；DATABASE 模式
  开通/路由/备份/恢复/升级；Testcontainers 测试。
- 证据：`TenantSchemaProvisioningTest`（含 DATABASE 开通与备份恢复）。
- 缺口：无。

### 质量保障
- 已完成：新增功能均有后端集成/单元测试；前端 typecheck/build；关键 E2E。
- 缺口：组合环境 E2E 33 项由环境开关跳过（approval-service/gateway/identity 种子），
  不是失败；本轮单体环境无法执行。

## 真实待办（代码可完成）

1. ~~生产单体/前端页面与库存批次直连~~ 已完成（V152，`ManufacturingWorkOrderTest` 2/2）。
2. ~~行内按钮权限全量接入~~ 已完成：所有列表行内写操作按 update/delete/action 权限禁用。
3. ~~组合环境 E2E~~ 已完成：approval-service/gateway/identity + 种子全量 **48/48 通过**。
   期初应收/应付导入查重已完成（`1e1fb91`，OpeningBusinessImportTest 4/4）。
4. Android 真机/横屏/字号验证（真机由用户完成；APK 1.4.0 已构建）。

## 明确不做（外部/部署/暂缓）

支付渠道正式账号、银企直连、发票查验、短信/邮件/企业微信/APNs/FCM 正式通道、
应用商店、WAF/渗透、异地备份、云资源、Phase 11 生产切换、扫码、iOS/鸿蒙、
PDF 邮件发送。

## 2026-12-11 豆包审计复核与修复

本轮逐条复核外部审计，确认并修复以下真实问题（未改动 `TenantProvisionService` 从平台租户复制基础数据的有意 `tenant_id=1` 查询）：

- 多租户：清理业务 mapper/service 中硬编码 `tenant_id=1`；覆盖库存、批次、库存流水、期间、提成、工资、用户角色、角色菜单/数据权限、审计日志。`TenantIsolationTest` 验证新租户角色分配与库存不串租户。
- 权限：回收站补权限（V165）；附件/自定义字段增加业务记录公司+数据范围校验；供应商/产品等无归属字段的附件按权限控制；未知业务类型不再默认放行。
- 越权：售后/线索/采购订单/发票/凭证/应付/应收/费用详情改用 `requireVisible`；`X-Company-Id` 在认证后校验公司归属；审批列表/详情按申请人/任务/数据范围过滤。
- 财务：应付改为只按采购发票生成（V166）；费用报销单一路径（审批记费用/应付，付款记应付/银行）；采购发票红冲/作废同步应付；损益结转按公司；期初余额唯一键含公司（V167）；银行对账加期初与公司过滤；导出与分页共用数据范围。
- 库存：销售出库/采购退货按 FEFO 扣批次、自动出库序列号、按库位扣减；销售退货回补退货批次与序列号；销售退货按已出库数量校验；盘点按库位账面数；库位删除校验库存/草稿引用。
- 并发与事务：核心确认/收货/收付款加行锁并检查 `updateById` 结果；远程审批回调事务化；业务监听器补事务；Android 写请求补幂等头。
- 平台：报表订阅逐租户执行；OpenAPI 设置租户上下文；生产启动强制默认密码变更/停用演示账号；生产 compose 关闭 legacy RBAC/swagger。
- 生产：V168 工单增加仓库，领料/完工产生库存流水并写批次；前端工单表单增加仓库选择。

验证：后端 275 tests 0 failures；前端 typecheck/build；Android assembleDebug。

真实剩余（未完成/受限）：
1. 没有多线程并发压力测试；并发正确性依赖行锁与状态校验，已有重复确认的顺序测试。
2. approval-service 远程回调仅做单体内事务修复，未跑组合环境端到端。
3. 前端没有单元测试框架；负向测试集中在后端集成测试。
4. 未补数据库外键：现有软删除、多租户和跨公司共享表下，外键会阻断合法软删与历史数据迁移；继续以应用校验+唯一键为准。
5. 销售出库金额未分摊合同级折扣/运费；退货成本仍取合同/产品成本价而非原出库移动加权成本。
6. 银行流水去重按“日期+方向+金额+对方+摘要”，Excel 模板没有外部流水号，属于尽力去重。
