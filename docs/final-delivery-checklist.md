# 最终交付清单（2026-12-09）

本清单把本轮“代码可完成”的剩余项逐条列出，并记录真实状态、迁移号与提交号。
状态图例：✅ 完成并验证；🟡 部分完成；⬜ 未完成。

> 维护规则：每完成一项先更新本文件再提交；不允许把未运行过的测试标为通过。
> 中断恢复时以本文件为准。

## 基线（开始前）

- [x] backend 全量测试：228 tests, 0 failures（2026-12-09 基线）
- [x] frontend typecheck：通过（2026-12-09 全量）
- [x] frontend build：`pnpm build` 成功
- [x] E2E：15 passed, 0 failed, 33 env-gated skipped（历史基线；最终组合环境 48/48 见第 18 项）
- [x] Android assembleRelease：成功，`android-native/app/build/outputs/apk/release/app-release.apk`（1.0.0 / code 1）

## 1. 客户经营

- [x] 前端客户合并入口（选目标客户、展示并入联系人/跟进数、确认）
- [x] 新增/改名同名提示（继续保存 / 去合并）
- [x] 客户公海（负责人置空、领取/分配/回收、操作留痕）
- [x] 规则文档（`docs/modules/m1-01-customer.md`）
- 迁移 V128；测试 `CustomerControllerTest` 6/6

## 2. 通知

- [x] 低库存/批次/采购共享通知按角色投递（无角色成员时回退共享）
- [x] 已读按人隔离（`sys_notification_read`，V129）
- [x] 站内实时推送（SSE `/notifications/stream`，保留 60 秒轮询兜底）
- [x] 销售退货待处理进入通知中心
- 测试 `NotificationTest` 3/3；文档 `docs/modules/m9-01-notification-center.md`

## 3. 附件与打印

- [x] 附件面板：客户/合同/发票/费用/采购订单/供应商/售后/采购退货/质检已接入
- [x] 质检最小页面（单体 `qc_inspection`，V132）
- [x] 上传/下载业务权限校验（V130 + 业务模块权限映射）
- [x] 导出/下载/打印统一审计（`AccessAuditAspect`）
- [x] 售后单、质检单、报价单、供应商对账单打印模板（V131）
- [x] PDF 批量归档（ZIP）与可选水印
- 测试：`AttachmentTest` 2/2、`DesignerTest` 5/5、`InspectionControllerTest` 2/2

## 4. 权限

- [x] 用户级权限覆盖（GRANT/DENY，V133，用户管理“单独授权”）
- [x] 字段级权限：`sys_field_permission` 按角色/用户配置 VISIBLE/MASK/HIDE（V145）
- [x] 按钮级权限：后端注解全覆盖；前端新增按钮按权限隐藏，行内编辑/删除/确认/核销/审批/收付款等操作按 update/delete/action 权限禁用（只读详情/打印保持可用）
- [x] 联系人等个人信息脱敏
- 测试 `UserPermissionTest` 2/2；文档 `docs/modules/m0-05-rbac.md`

## 5. 导入

- [x] 客户/供应商/产品按编号查重，SKIP/UPDATE，错误行报告
- [x] 期初库存按仓库+产品+批次查重（SKIP/UPDATE）
- [x] 期初应收/应付按合同号/采购单号查重（SKIP/UPDATE，`1e1fb91`）
- 测试 `DataImportTest` 5/5、`OpeningBusinessImportTest` 4/4

## 6. 报价

- [x] 报价单审批流（QUOTATION，未配置流程时直接发送）
- [x] 报价单 PDF 模板（V131）
- [x] 报价转合同回写合同变更记录（V134）
- 测试 `QuotationTest` 3/3；文档 `docs/modules/m14-03-quotation-price.md`

## 7. 原生 App

- [x] 采购订单/销售出库/费用报销草稿录入（“单据”页）
- [x] 离线操作队列（持久化、按序重放、失败提示与手动重试）
- [x] 审批详情与发票详情附件查看/下载（Android）
- [x] 未处理异常上报站内错误日志
- [🟡] 深色模式已支持；横屏/系统字号依赖 Compose 响应式布局，未做真机专项验证
- [x] release APK 构建成功（1.4.0 / code 104，`release/android-native/app-release-1.4.0.apk`）

## 8. 序列号

- [x] 采购入库/销售出库选择或录入序列号（V122）
- [x] 调拨序列号随单转移（V135）
- [x] 盘点按序列号盘盈/盘亏，差异沿用盘点审批（V135）
- [x] 入库→出库→客户追溯（V122）
- 测试 `InventoryTransferStocktakeTest` 5/5

## 9. 特殊仓储

- [x] 库位温区/隔离区属性（V136）
- [x] 出入库/调拨/盘点兼容校验
- [x] 列表/详情展示与明确错误提示
- 测试 `InventoryStockTest` 10/10；文档 `docs/modules/m2-01-inventory-master.md`

## 10. 生产

- [x] BOM/工单/领料/完工最小闭环（manufacturing 服务）
- [x] 工序/工艺路线、排产（优先级/计划时间）
- [x] 委外登记与状态流转
- [x] 工单成本归集（材料/人工/制造费用）
- [x] 完工按来源/成品批次自动写 `mfg_batch_link` 与库存 `inv_batch_link`（V152）
- [x] BOM 多级递归展开（最多 5 层，工单下达使用展开清单）
- [x] 单体生产模块与前端“生产管理 → 生产工单”页面（V152）
- 测试 `ManufacturingApiTest` 4/4

## 11. 库存成本

- [x] 批次成本核算（V147，与移动加权并行；库位级成本未做）
- [✅] 售后换货自动生成出入库（V126）
- [x] 维修工时/备件/费用（V148，自动汇总额）
- 测试 `InventoryBatchTest` 4/4、`AfterSaleExchangeTest` 2/2

## 12. 财务

- [x] 费用报销审批通过生成应付，付款结清回写报销单（V137/V138）
- [x] 红字发票（V139，负数金额 + 冲销凭证）
- [x] 个税年度累计预扣与专项附加扣除（V140）
- [x] 发票核销手工指定收款（可用收款列表 + 校验）
- [x] 采购/应付外币与汇兑损益（V149：采购发票生成外币应付，付款差额入财务费用）
- [✅] 所有者权益变动表
- 测试：`ExpenseTest` 3/3、`InvoiceTest` 4/4、`InvoiceMatchTest` 3/3、`IncomeTaxServiceTest` 2/2、`MultiCurrencyTest` 3/3

## 13. 人资

- [x] 员工档案/合同/异动
- [x] 入职/转正流程（ONBOARD/REGULAR 留痕）
- [x] 员工合同到期提醒（通知中心）
- [x] 员工附件（EMPLOYEE）
- [x] 薪资调整历史（V144）
- [x] 组织架构版本快照（V144）
- [x] 员工与系统用户关联（V155）：员工可选择登录账号，前后端校验唯一性；员工列表显示账号，用户列表显示员工档案
- [x] 销售链员工快照（V156）：客户、线索、跟进、报价、合同、收款、售后、采购订单/退货、销售退货、销售出库、库存出入库/调拨/盘点、费用、审批、工资单、发票、提成；员工业务概览；V163 KPI 评分/系数/绩效工资；V164 员工目标/确认/锁定/审批中心；全业务列表员工/部门筛选写入员工姓名/工号/部门；列表优先显示员工姓名
- 测试 `EmployeeEnhancementTest` 6/6；文档 `docs/modules/m16-03-hr-employee.md`

## 14. 质量

- [x] 单体最小质检模块：来料/过程/出货检、AQL 抽样建议、打印/附件（V132）
- [x] COA/MSDS 单体接入（V146）：从质检单生成 COA、签发、MSDS 维护
- 测试 `InspectionControllerTest` 3/3；文档 `docs/modules/m22-01-quality-inspection.md`

## 15. 报表

- [x] 自定义报表多关联（逗号分隔 joinKey，多选 UI；仍限白名单数据源）
- [x] 计算字段函数库（IF/ROUND/ABS/MAX/MIN/YEAR/MONTH）
- [x] 主要主题报表 SQL GROUP BY（明细报表保持分页）
- [x] 报表订阅站内定时生成（V143）
- 测试 `ComputedExpressionTest` 2/2、`ReportSubscriptionTest` 1/1

## 16. 平台与安全

- [✅] 回收站批量恢复/保留期（V127）
- [x] Webhook SSRF 校验（私网/回环/云元数据/ULA）
- [x] 密码复杂度 + 首次登录强制改密（V141）
- [x] 前端错误上报站内错误日志（V142）
- 测试：`WebhookSsrfTest` 1/1、`AuthControllerTest` 8/8

## 17. 多公司与租户

- [x] 财务期初余额按公司隔离（V151）；批量导入按当前公司写入
- [x] DATABASE 租户隔离：TenantContext、DataSource 路由、开通/迁移/备份/恢复/升级
- [x] Testcontainers MySQL 独立库开通、查询、备份恢复测试（`TenantSchemaProvisioningTest` 8/8）

## 18. 质量保障

- [x] 本轮新增后端功能均有集成/单元测试
- [x] 前端 typecheck/build 通过
- [x] 关键流程 E2E：组合环境 **48 passed / 48**（2026-12-09，干净数据库 + mock 支付 + localhost WebAuthn）
- [x] 后端全量：266 tests, 0 failures（2026-12-09）
- [x] README/backlog/roadmap/migration-status/模块文档已同步本轮能力
- [🟡] Android 真机测试（由用户执行；APK 1.4.0 / code 104 已构建）

## 19. 界面可用性修复（2026-12-09）

- [x] 租户管理列表压缩列宽，租户编码/名称合并，次要操作收进“更多”，操作列不再被右侧裁切
- [x] 合同列表调整列宽与 `scroll-x`，草稿行的编辑/删除/打印按钮完整可见
- [x] 全站 29 张表格按列宽总和修正 `scroll-x`，避免操作列被裁切
- [x] 在线用户、权限模板、审批回调：仅 identity/approval 服务提供接口，单体后端无对应控制器，
      点击返回 A0404 “资源不存在”；V154 隐藏菜单，保留代码供组合部署启用
- [x] 银企直连：后端通用网关能力已存在，但需外部银行网关且不在本期范围；V154 隐藏菜单
- [x] 主数据变更后下拉即时/重新激活刷新：公司抬头监听公司变更事件；合同、报价、
      价格策略、销售退货、售后、采购订单/退货、财务发票/应付、库存、报表等页签
      在 `onActivated` 时重新拉取客户/供应商/产品/仓库/公司选项
- [x] 合同新增/编辑时强制刷新客户、公司、币种选项，避免依赖页面缓存
- [x] 前端 typecheck/build 通过；后端 266/266 通过

## 明确不做（外部依赖/部署/暂缓）

支付、银企直连、发票查验、短信/邮件/企业微信/APNs/FCM 正式通道、
应用商店、WAF/渗透、异地备份、云资源、Phase 11 生产切换、扫码、iOS/鸿蒙、
PDF 邮件发送。

## 执行日志

- 2026-12-09：创建清单，开始基线验证。

## 20. 豆包审计修复（2026-12-11）

- [x] 多租户硬编码 `tenant_id=1` 清理：库存/批次/库存流水、角色/用户角色/角色菜单/角色数据权限、期间/提成/工资、审计日志改为当前租户；新增 `TenantIsolationTest`（新租户→建用户→分角色→库存出入库→跨租户不可见）
- [x] 回收站权限：V165 新增 `system:recycle:restore/delete`，列表/恢复/彻底删除全部 `@RequiresPermission`
- [x] 附件/自定义字段：新增 `BizRecordGuard`，按业务记录做公司+数据范围校验；附件业务权限补齐 QUALITY/PAYMENT/OTHER，未知类型不再默认放行；自定义字段 values 读写补权限与归属校验
- [x] 水平越权：售后、线索、采购订单、发票、凭证、应付、收款计划、费用统一 `requireVisible`（公司+数据范围），负向测试见 `SecurityRegressionTest`
- [x] `X-Company-Id`：在后置过滤器中校验公司归属（平台超管也校验公司属于当前租户），伪造公司头返回 A0403
- [x] 应付唯一口径：改为“只按采购发票生成应付”；V166 将唯一键从 `purchase_order_id` 移到 `invoice_id`，一张采购单可多张发票；采购退货按多笔应付逐笔冲减
- [x] 费用报销单一路径：审批通过记“借费用/贷应付”（EXPENSE_ACCRUAL），报销页付款记“借应付/贷银行”（EXPENSE_PAYMENT），应付接口拒绝费用来源；`ExpenseTest` 覆盖重复付款
- [x] 采购发票红冲/作废同步应付；先红冲再作废被拒绝，红字发票作废可恢复应付
- [x] 库存子账：销售出库/采购退货按 FEFO 扣批次、自动出库序列号、按库位顺序扣减库位库存；销售退货回补退货批次、自动归还序列号；`InventorySubledgerConsistencyTest` 覆盖
- [x] 销售退货按“已出库数量”校验；未出库数量不可退
- [x] 期初余额：V167 唯一键加入 `company_id`，资产负债表期初按公司过滤；`MultiCompanyFinanceTest` 覆盖两家公司同科目同年度
- [x] 损益结转按公司：只查当前公司已过账凭证，同期第二家公司可独立结转；结转凭证按单据公司入账
- [x] 并发：出库/入库/调拨/盘点/采购收货/销售出库/收款/付款/费用付款加行锁并检查 `updateById` 结果；Android `ApiClient` 写请求补 `Idempotency-Key`
- [x] 远程审批回调：`/internal/approval/decisions` 加事务，业务监听器补 `@Transactional`，盘点 `postConfirm` 自调用注解移除，回调回执与业务写入同事务
- [x] 导出：应收/应收计划、应付、工资、采购订单、库存单据导出与分页接口共用公司+数据范围过滤
- [x] 报表订阅定时任务逐租户设置 `TenantContext`；OpenAPI 按 API Key 所属租户设置上下文
- [x] 审批列表/详情按申请人、审批任务或数据范围过滤
- [x] 生产工单：V168 增加 `warehouse_id`，领料扣库存、完工按成本入成品库存并写批次；前端新增“生产仓库”选择
- [x] 库位：无库存行上架不再 500；删除有库存/草稿单据引用的库位被拒绝；指定库位盘点按库位账面数计算
- [x] 银行对账：账面余额加入期初、按公司过滤凭证；流水导入按日期/方向/金额/对方/摘要去重
- [x] 渠道订单转合同按产品名称匹配产品 ID，可继续出库
- [x] 生产 profile：启动时检测 V2 默认密码，`admin` 强制改密、`sales_mgr`/`sales01` 停用；`.env.prod` 修正 json5；生产 compose 关闭 legacy RBAC 与 swagger；开发 compose 端口绑定 127.0.0.1
- [x] 验证：后端 **275 tests, 0 failures**；前端 typecheck/build 通过；Android `assembleDebug` 通过
- [ ] 真实剩余：多线程并发压力测试、approval-service 回调端到端、前端单元测试框架、数据库外键（评估后不补，见 gap audit）、销售出库金额未分摊合同级折扣/运费、退货成本仍取合同/产品成本价

## 21. 表单标签显示修复（2026-12-11）

- [x] 新增/编辑供应商弹窗：加宽弹窗到 720px、标签宽度 90→110，“供应商名称”不再换行截断
- [x] 全站 34 个使用 `label-width="90"` 的表单统一改为 110，避免五字标签（如“紧急联系人”“公积金基数”）在 16px 字号下换行
- [x] `pnpm typecheck`、`pnpm build` 通过；提交 `f3158869`
- [x] 入库/出库、调拨、盘点顶部表单由 5/6/4 列压缩为 3 列，仓库/库位/日期下拉不再窄到只显示“TES…”；售后费用 4 列改为 2 列
- [x] 上述表单标签统一 110px；`pnpm typecheck`、`pnpm build` 通过；提交 `44e67c2a`
- [x] 审批流程步骤编辑器改为带边框的独立步骤块，条件控件 `flex-wrap` 自适应换行，“第 1 步”不再被压成竖排；测试 payload 标签改为顶部布局
- [x] `pnpm typecheck`、`pnpm build` 通过；提交 `e3ab4ea8`
- [x] 报价明细行增加“产品/数量/单价/折扣率/成本价”列头，数字框加宽到 140/150/130/140px，4 位小数不再截断；采购、退货、出入库、调拨明细数量/单价同步加宽
- [x] `pnpm typecheck`、`pnpm build` 通过；提交 `1aa14f45`
- [x] 合同明细改为带列头的固定宽度网格：产品/规格/单位/数量/含税单价/税率/折扣率/成本价，输入框外层固定宽度，不再撑满整行或挤成一串数字
- [x] `pnpm typecheck`、`pnpm build` 通过；提交 `c84d5724`
- [x] 合同明细保留并回写 `productId`：产品名称改为可输入/可检索产品档案的自动完成；按名称唯一匹配自动补齐产品 ID、规格、单位、售价、成本价
- [x] 销售出库：合同明细未关联产品时给出明确提示并统计跳过行数，不再只显示“请填写出库数量”
- [x] `pnpm typecheck`、`pnpm build` 通过；提交 `dfec514e`
- [x] 后端兜底：合同保存时 `productId` 为空则按产品名称唯一匹配补齐；V169 从原报价单明细/产品档案回填历史合同的 `product_id`
- [x] 后端 **275 tests, 0 failures**（V169 已在本地 MySQL 应用）；提交 `8f0fdce7`
- [x] 合同“重新打开”：已完成/已关闭合同可恢复为生效执行，写变更记录；完成/关闭按钮加二次确认；`ContractControllerTest` 5/5 通过；提交 `e5e28a9c`
- [x] 本位币兜底：CNY 不再依赖 `fin_currency` 行也能建发票；V170 为所有缺 CNY 的租户补行；新租户开通时复制本位币/币种；`MultiCurrencyTest` 3/3 通过
- [x] 采购订单/采购退货/销售退货/出入库/调拨/销售出库明细增加列头（产品、数量、单价、备注等）；提交 `c0ac9bba`

## 22. 业务链路闭合（2026-12-11）

- [x] 采购入库即生成“暂估应付”，应付列表来源显示“暂估”；同一采购订单多次入库累加同一笔
- [x] 采购发票登记时自动结转暂估应付：发票覆盖部分冲减暂估，覆盖全额则删除暂估；最终应付只有一笔
- [x] 暂估应付已付款时，付款记录和已付金额自动转到发票应付；发票金额小于已入库金额时拒绝结转
- [x] 合同详情新增“生成出库单”，跳转销售出库并自动带出合同、未出库明细、数量 0
- [x] 销售出库明细增加“产品 / 未出库 / 出库数量”列头；采购、退货、库存单据同步补齐
- [x] 新租户开通复制币种；V170 为存量租户补本位币
- [x] 验证：后端 **277 tests, 0 failures**；前端 typecheck/build 通过
- [x] `新建测试租户操作手册.docx` 已按当前代码更新（HTTPS、生成出库单、暂估应付结转、APK 1.6.0、合同重新打开）
- [x] 首页/个人中心路由兜底：即使角色未授权、菜单缺失，后端也返回 home 和 user-center 路由；V171/V172 为所有角色补授权

## 23. 权限与打印模板（2026-12-14）

- [x] 角色菜单保存自动补齐父级菜单；V173 回填历史授权
- [x] 权限校验在请求上下文缺少 authorities 时回退读取数据库权限；拒绝时记录具体缺失权限码
- [x] 首页/个人中心路由强制下发；V171/V172 给所有角色补授权
- [x] 打印模板支持 `{{{itemsHtml}}}` 原始 HTML 行块；合同、报价单打印数据补充客户、公司、明细、大写金额
- [x] V174 为所有租户初始化 CONTRACT_DEFAULT（工业品购销合同）与 QUOTATION_DEFAULT（报价单）模板；新租户开通复制打印模板
- [x] 验证：DesignerTest 5/5、SystemManageControllerTest 5/5、PermissionAspectTest 3/3、ErpBackendApplicationTests 1/1；前端 typecheck/build 通过
