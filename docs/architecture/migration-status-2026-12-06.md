# 架构迁移状态（2026-12-06）

本文件记录本轮连续执行的阶段、真实测试结果、未完成项和生产部署前置条件。
**Phase 10 未完成，Phase 11 未执行**；不得把本文件当作全部迁移完成的证明。

## 2026-12-09 增量（未部署生产）

### 售后换货 / 回收站 / 原生附件

- 售后换货：`sal_after_sale_item`、可视化明细、退回入库、换出出库、
  跨仓库、单据回写、重复确认与类型拦截、集成测试。
- 回收站：单体 `/api/v1/recycle-bin`、批量恢复/彻底删除、保留期清理、
  `/manage/recycle` 页面与 E2E、恢复与保留期集成测试。
- 原生安卓：合同附件查看/上传，复用客户附件流程。

### 财务对账与收入口径

- 收入确认口径确定为**按发票确认**：发货只结转成本，发票凭证拆分收入/销项税。
- 新增应收对账 `GET /finance/ledger/ar-reconciliation`：GL 1122 余额 vs
  应收子台账未收，返回差异、匹配状态和客户明细；报表页新增“应收对账”页签。

### 报表聚合

- 新增 `POST /api/v1/reports/{code}/aggregate`，图表改为服务端分页聚合，
  不再在浏览器截断 5000 行；返回分组、扫描行数与是否达到扫描上限。
- 当前默认聚合按 1000 行分页流式汇总，单次最多扫描 20 万行；各 handler 的
  SQL GROUP BY 优化尚未全部替换。

### 审批能力

- 条件表达式支持 `AND`/`OR`、括号、`payload.a.b` 嵌套字段和 `contains`；
  单体与 approval-service 使用同一套安全解析器。
- 会签新增 `RATIO`（按比例）与 `COUNT`（指定人数）；任务记录
  `required_approvals`，达到阈值后自动推进并取消剩余待办。
- H5 审批显式切流开关 `VITE_APPROVAL_API_URL`；留空继续走单体。
- 新增迁移：单体 V125、approval-service V5。

- 序列号全链路：V122 `inv_serial_number`；入库登记、出库校验并标记客户，
  `/api/v1/inventory/trace/serial` 查询入库单、出库单、客户与时间；
  库存追溯页新增“序列号追溯”。
- 库位操作：V123 `inv:location:move`；库位库存页支持上架、拣货、库位间移库，
  上架校验“仓库总库存 − 已分配库位库存”。
- 财务：所有者权益变动表 `/api/v1/finance/ledger/equity-statement`；
  现金流量表支持经营/投资/筹资分类，手工凭证可选择现金流类别。
- 批次生产关联：V124 `inv_batch_link` 与 `/inventory/trace/batch/link`，
  追溯页展示“源批次 → 成品批次”，配合出入库事件中的客户得到批次到客户链路。
- 原生安卓：`/api/v1/public/app-version/android` 与“我的-检查更新”；客户附件
  查看/上传；首页离线缓存；15 分钟后台未读通知轮询（本地通知，非 FCM）；
  H5 移动端客户/库存支持摄像头扫码。
- 测试：后端全量测试通过（含新增序列号、库位操作、现金流分类、权益表、
  批次关联、App 版本接口用例）；前端 typecheck、生产构建通过；Android
  `assembleDebug` 通过。新增功能的浏览器 E2E 与真机验证见剩余清单。

## 已完成并有提交

| 阶段 | 内容 | 提交 |
|---|---|---|
| Phase 3b | auth 测试编排、17 项冒烟断言（原生登录、facade、轮换、退出、MFA、开关回退） | `a9a0ae6` |
| Phase 4 | CRM 服务：客户/联系人/线索/跟进、Outbox、网关切流开关、K8s/CI | `655463b` |
| Phase 5 | Sales：报价/合同/收款计划/发货/退货/售后/价格策略、边界事件 | `1ba7de3` |
| Phase 6 | Inventory：产品/仓库/库位/出入库/调拨/盘点/批次/序列号档案 | `0af6b5f` |
| Phase 7 | Purchase：供应商/采购订单/部分到货/采购退货、边界事件 | `0f95328` |
| Phase 8 | Finance 核心：科目/应收/应付/发票/费用/凭证/余额表/月结 | `315ab1b` |
| Phase 9 | HR：员工/合同/异动/请假/考勤/薪资/工资单/提成 | `9cfafa4` |
| Phase 10a | Approval：顺序审批引擎（定义/实例/任务/Outbox） | `d4e5459` |
| Phase 10b | Finance 扩展：预收预付/核销、退款申请状态机、发票查验接口 | `e032740` |
| Phase 10c | Finance 暂估应付与发票核销 | `b70ac70` |
| Phase 10d | 自定义字段通用能力（所有业务服务） | `5255a05` |
| Phase 10e | 打印模板通用能力（存储 + 转义渲染） | `6600511` |
| Phase 10f | Quality 服务：质检、COA、MSDS、危化品资质 | `06f4927` |
| Phase 10g | Manufacturing 服务：BOM、工单、领料、完工 | `5f5d508` |
| Phase 10h | 通用回收站（所有业务服务实体注册） | `965f281`、`03632a2` |
| Phase 10i | 事件消费端：inbox 幂等、HTTP 路由、重试/死信、合同→应收、自动凭证 | `60ada8a` |
| Phase 10j | 库存事件联动：采购到货/销售发货/退货/采购退货自动出入库 | `aa3371d` |
| Phase 10k | 采购到货→暂估应付、采购发票入账与自动冲暂估 | `ae4db0c` |
| Phase 10l | 销售发货→收入/成本凭证（发货确认收入） | `abd2311` |
| Phase 10m | 消费失败补偿队列：失败记录、重放后自动解决、人工 resolve | `b24cbd4` |
| Phase 10n-1 | 会话模型：sid、Redis 会话注册表、登录/MFA/刷新/退出接入 | `48d1cf1` |
| Phase 10n-2 | 在线会话列表、单会话/按用户踢下线（网关键权未接） | `48d1cf1` |
| Phase 10n-2b | 网关键权：sid 强校验、1s 缓存、失败关闭、Redis 容器测试 | `cb564d7` |
| Phase 10n-2c | gateway 真实 Redis 集成测试（会话、缓存、多副本、故障） | `24b12cd` |
| Phase 10n-2d | 在线用户对外 API + JWT 角色授权 + 踢人审计 | `92ebea2` |
| Phase 10n-2e | 前端在线用户页面 + 菜单 + sessions 网关开关 | `76bd497` |
| Phase 10n-2f | 会话全量审计 + 保留期清理 | `83f9163` |
| Phase 10n-3a-c | 权限模板模型/API、应用到角色、前端管理页 | `ea08f70` |
| Phase 10n-4 | 权限变更审计（模板创建/修改/删除/应用）+ 前端记录 | `6bc7127` |
| Phase 10n-3/4 E2E | 权限模板页面 4 个浏览器用例 | `621593d` |
| Phase 10n-3d | 旧 RBAC 写接口开关 + 前端只读 | `ccc4589` |
| Phase 10n-3e | identity 角色 CRUD、菜单/数据范围授权、用户角色分配 + 审计 | `8748a5e` |
| Phase 10n-3f | 角色/用户页 E2E：compose 自适应环境 + 5/5 通过 | `1c05fc3` |
| Phase 10n-2g | 会话过期独立扫描（Redis ZSET + Lua 原子领取） | `b93529e` |
| Phase 10n-5d | 审批流金额条件分支（单体设计器 + 引擎） | `2948807` |
| Phase 10n-5f | 审批流任意标量字段条件表达式 | `73070b9` |
| Phase 10n-2e2 | 在线用户 E2E：8/8 通过，修复 CORS/菜单种子/网关常量路由 | `5b7d2a3` |
| Phase 10n-3g | COMPANY/MOBILE 模板项应用、角色公司范围、E2E 5/5 + 5/5 + 8/8 | `7e131d9` |
| Phase 10n-5a/5b | 自定义字段设计器 + 客户表单接入、打印模板设计器 | `1219e26` |
| Phase 10n-5c | 客户列表接入真实打印（模板选择 + 服务端渲染 + 弹窗打印） | `91704f6` |
| Phase 10n-5e | 审批会签 ANY/ALL：按角色成员预分配任务、全通过推进、驳回取消其余 | `41d5aa2` |
| Phase 10n-5g | 合同/采购表单接入自定义字段与模板打印（共用表单组件） | `005fd0c` |
| Phase 10n-6a | 报表中心：目录/分类/权限、参数表单、分页查询、Excel 导出 | `38f3405` |
| Phase 10n-6b | 业务主题报表：客户销售、月度趋势、供应商采购、仓库库存汇总 | `4ff96b7` |
| Phase 10n-6c | 自定义报表：白名单数据源、字段/筛选配置、私有/共享、运行与导出 | `6e7ebc9` |
| Phase 10n-6d | 报表页浏览器 E2E + 修复切换竞态与自定义报表 ID 精度 | `1e04bee` |
| Phase 10n-6b2 | 报表图表视图：折线/柱状/饼图切换、维度与指标选择（纯前端） | `fd15a8e` |
| Phase 10n-6c2 | 自定义报表计算字段：安全算术表达式、查询与导出结果追加 | `b6dabbc` |
| Phase 10n-6e2 | 计算字段链式引用 + 报表图表跨页汇总 | `ecd8dfe` |
| Phase 10n-6f | 自定义报表受控跨数据源关联 | `5435585` |
| Phase 10n-6f2 | 受控跨数据源关联浏览器 E2E；种子预置两条收款计划 | `61ae50c` |
| Phase 10n-7a | approval-service 条件分支与表达式引擎对齐 | `3c3e537` |
| Phase 10n-7b | approval-service 会签 + identity 角色成员内部接口 | `0d7a6c5` |
| Phase 10n-7c | approval-service 单体兼容路由（流程/实例/批量）、姓名与 canApprove、网关前缀 | `7d9c5f5` |
| Phase 10n-7e | 会签浏览器 E2E + 网关中文查询参数双重编码修复 | `7f5a77f` |
| Phase 10n-7d | approval-service 浏览器 E2E：独立 compose 网关/前端、设计器→提交→审批 | `4d40312` |
| Phase 10n-7e | approval-service 会签浏览器 E2E + 网关保留编码 query | `7f5a77f` |
| Phase 10n-7f | 按 bizType + min_amount 发起、单体远程开关与决定回调 | `2fbe744` |
| Phase 10n-7g | 决策回调持久化与指数退避重试（SHARED/SCHEMA） | `5249ffd` |
| Phase 10n-7h | 远程发起→审批→持久化回调→采购订单确认全链路 E2E | `0e18f2f` |
| Phase 10n-7i | 回调接收幂等表（instanceId 去重），远程 E2E 保持通过 | `80b0668` |
| Phase 10n-7j | FAILED 回调管理端列表/摘要/重放 + 前端页面与菜单 | `368487c` |
| Phase 10n-8 | 回调 Prometheus 指标、Android 审批远程开关、库存/工资条模板打印、图表超限提示、剩余项清单 | `292c228` |
| Phase 10n-9 | 打印模板服务端 PDF（A4、中文字体探测、前端下载） | `e654a9b` |
| Phase 10n-10 | 业务校验：销售出库客户信用额度 + 采购退货累计数量 | `00a63a4` |
| Phase 10n-11a | 多公司：库存仓库/出入库/调拨/盘点按公司隔离 | `d9e09a2` |
| Phase 10n-11a2 | 集团身份 R_GROUP + 新增数据可选所属公司 | `b9a9b7e` |
| Phase 10n-11c | 多公司：工资单按员工所属公司隔离 | `7f148b4` |
| Phase 10n-11b | 多公司：财务单据/凭证/银行账户与总账报表按公司隔离 | `8daddc3` / `83985a9` |
| Phase 10n-12 | 批次追溯：批号库存分布、出入库流水与往来单位 | `b3bf179` |
| Phase 10n-13 | 财务深度：现金流量表（按现金/银行科目与业务来源汇总） | `4311e67` |
| Phase 10n-14 | 库位库存：入库/出库/调拨/盘点绑定库位、库位余额、流水与查询页 | `95eb067a` / `93ffa76` / `11565cb` |
| Phase 10n-7k | 回调运维页浏览器 E2E（FAILED 过滤与重放） | `bc97010` |
| Phase 10n-6e | 报表图表/计算字段浏览器 E2E（26 用例回归） | `2f3987b` |
| Phase 10n-6e3 | 链式计算字段与图表跨页聚合浏览器 E2E；种子增至 25 张合同 | `d7956d5` |
| 品牌更名 | 显示品牌改为“山东宇硕化工有限公司”：V104 迁移配置/租户名，前后端、identity、Android、部署文案同步 | `35685ab` |
| M1-06 工作日志 | 客户意向 V105、按员工/日期工作日志接口与页面、CRM 服务同步、Android 1.2.0 跟进入口 | `d55e2dd` |
| 菜单组件修复 | V106 修正产品列表、仓库管理、价格策略的 view key | `4162cdf` |
| 公司管理 | V107 租户公司管理页面与权限；客户列表显示最后跟进人/时间 | `9dea4f6` |
| 员工动态 | 工作日志增加新签合同/金额与按员工汇总、下钻 | `1c9ad50` |
| 通知按人投递 | V109 通知 user_id 唯一键；审批按角色成员、应收按负责人；跟进/合同到期提醒 | `5f1123f` |
| 业务附件 | V108/V110 `sys_attachment`，客户/合同/电子发票附件面板；工作日志导出与审批数 | `87314b0` |
| Android 1.2.1 | 蓝色主题，versionCode 102 | `1b6a38f` |
| 价格台账与多公司 | V111 产品价格台账、各公司概览、已发货未收款、按单 companyId | `327bb55` |
| 收款与考勤 | V112 收款人/时间；工作日志收款与考勤异常 | `327bb55` |
| 自动化测试 | NewReportsTest 3/3；new-pages E2E 4/4；E2E 初始化脚本 | `08ea22c`、`9c6698b`、`94cce84` |
| 期初导入查重 | 期初应收/应付按合同号/采购单号 SKIP/UPDATE | `1e1fb91` |
| 组合环境 E2E | 全部环境开关 + 干净数据库 48/48 通过；字段权限菜单 V153 | `7461e5b`、`31d90ad`、`886b86f` |
| APK 1.4.0 | 最终安装包，versionCode 104 | `7864de2` |

公共能力：`services/common`（租户头解析、SHARED/SCHEMA 路由 DataSource、
每租户事务、服务级 Schema 迁移/备份/恢复、Outbox 写入/中继、API envelope）。

所有网关切流开关默认关闭，生产仍由旧单体承载。

## 测试结果（本轮实际执行）

```text
backend:         214 tests, 0 failures（含金额/表达式条件、会签、报表、审批回调、服务端 PDF、信用/累计退货、库存公司隔离与集团身份）
frontend:        vue-tsc / vite build 通过（含报表图表视图与受控关联）
android:         未执行（Gradle 8.11.1 分发包下载超时；无模拟器/真机）
kubectl:         kubectl kustomize deploy/k8s/base 通过
identity:        60 tests, 0 failures, 0 skipped（含 Redis 过期扫描、并发领取、角色成员与用户目录）
gateway:         27 tests, 0 failures（含 sessions/permissions/roles 路由）
e2e session:     8 tests, 0 failures（Chrome，gateway-session/off）
e2e permission:  4 tests, 0 failures（创建/应用/审计、租户隔离、开关关闭）
e2e roles:       5 tests, 0 failures（compose frontend-e2e + permissions 网关）
e2e standard:    29 tests, 0 failures（原 27 + 图表超限 + 模板打印）
e2e approval-svc:3 tests, 0 failures（设计器 + 会签 + 回调运维页）
e2e approval-remote:1 test, 0 failures（远程发起 → 审批 → 回调确认采购单）
crm:             6 个 Testcontainers 集成测试（含自定义字段、打印模板、回收站）
sales/purchase/hr:
                 每个服务 3 个 Testcontainers 集成测试
inventory:       5 个 Testcontainers 集成测试（含自动出入库、失败补偿与重放）
finance:         8 个 Testcontainers 集成测试（含事件消费、暂估/发票冲回、发货收入/成本、退款凭证）
approval:        10 tests, 0 failures, 0 skipped（9 个集成测试 + 指标单元测试）
quality:         3 个 Testcontainers 集成测试（质检/COA/MSDS/危化品）
manufacturing:   3 个 Testcontainers 集成测试（BOM/工单/领料/完工）
                 合计 37 tests，0 failures
auth smoke:      17 assertions（tools/auth-switch-smoke.sh）
frontend:        pnpm typecheck 通过（含在线用户/权限模板页面）
```

每个服务的集成测试均覆盖 SHARED CRUD、SCHEMA 迁移开通、租户隔离；核心服务
额外覆盖事件/金额/库存/过账/工资等业务不变量。

## 跨服务与架构缺口（未完成）

1. **消息队列未接入**：当前使用 Outbox → 内部 HTTP 投递 + 消费方 inbox 幂等，
   已接通合同→应收、到货→入库+暂估应付、发货→出库+收入/成本凭证、退货→
   出入库、采购发票→入账/冲暂估；消费失败进入补偿队列。仍无 Broker 的分区/
   顺序/消费位点，红字/差异补偿单、税额拆分与应收对账未实现。
2. **权限与数据权限未迁移**：服务只校验网关认证与租户头；按钮级权限、部门/
   本人数据范围、公司权限过滤仍在旧单体。
3. **跨服务读模型缺失**：CRM 客户信用已用/逾期为 0；Sales/Purchase 保存 ID 与
   名称快照；报表读模型未建。
4. **服务级租户 Schema 台账分散**：每个服务用自己的 `/internal/service-migration`
   维护 Flyway；identity 的租户台账只覆盖 identity Schema，尚无统一编排。
5. Finance 缺口：销售/采购事件自动生成应收/应付、银行账户/流水/对账、期初
   余额、多币种、发票-收付款匹配、财务报表、固定资产；发票查验仅有接口占位
   （默认人工核验，真实税务接口是部署阻塞项）。
6. HR 缺口：WiFi/移动打卡、节假日、审批流对接、个税累计预扣、银行代发、
   员工附件、组织架构历史。
7. 服务级迁移的备份是实例内快照；整实例/异地备份仍依赖 `deploy/backup.sh`。

## Phase 10：部分完成（明确记录）

已实现并测试：

- 10a Approval：可复用顺序审批引擎（USER/ROLE 审批人、提交/通过/驳回/撤销，
  HR/财务尚未自动发起）
- 10b Finance：预收预付与核销、退款申请状态机、发票查验接口
  （默认 MANUAL，STUB_VERIFIED 仅测试）
- 10c Finance：暂估应付与发票核销（按来源单据唯一；采购事件自动生成未实现）
- 10d 自定义字段：所有业务服务共享定义/值接口与类型校验；前端设计器和
  动态表单渲染未实现
- 10e 打印模板：模板 CRUD 与 HTML 转义渲染；可视化设计器和 PDF 导出未实现
- 10f Quality：来料/过程/出货质检、COA、MSDS、危化品资质与到期预警
- 10g Manufacturing：BOM、工单、物料需求快照、领料、完工
- 10h 回收站：通用列表/恢复/彻底删除，所有业务服务注册主要实体，CRM 客户
  彻底删除级联清理联系人和跟进
- 10i 事件消费端：内部 HTTP 投递、消费方 inbox 幂等、失败重试/死信与重放、
  合同生效自动生成应收、退款/暂估自动凭证
- 10j 库存联动：采购到货入库、销售发货出库、销售退货入库、采购退货出库
- 10k 采购到货自动生成暂估应付；采购发票（IN + 采购订单）自动入账并冲暂估，
  暂估核销凭证为借 2203 / 贷 1405
- 10l 销售发货确认收入与成本：借 1122 / 贷 6001、借 6401 / 贷 1405；收入
  确认点为发货（产品已决策）
- 10m 消费失败补偿队列：独立事务记录失败事件、支持 outbox 重放、重试成功后
  自动 RESOLVED，并提供人工 resolve 接口
- 10n-1 会话模型：access/refresh 带 sid，Redis 会话注册表（内存回退），
  登录/MFA/刷新/退出全生命周期接入，旧 token 过渡放行
- 10n-2 在线会话列表与踢下线：`/internal/sessions` 列表、单会话踢出、
  按用户批量踢出，并拉黑 refresh JTI
- 10n-2b 网关键权：sid 存在性校验、旧 token 过渡/严格模式、1 秒本地缓存、
  Redis 故障失败关闭（503/8888）；Redis Testcontainers 覆盖登录写入、刷新
  轮换、多实例共享与踢出
- 10n-2c gateway 真实 Redis 集成测试：会话存在/缺失、缓存过期后踢出生效、
  双副本共享、Redis 故障失败关闭与 fail-open 开关
- 10n-2d 在线用户对外 API：identity 自行解析 JWT，平台/租户超管分级，
  租户范围强制取 JWT，踢人写 `sys_session_audit`；网关新增 sessions 开关，
  外部 `/internal/**` 拒绝
- 10n-2e 前端在线用户页面：菜单迁移 V86（仅 R_SUPER）、平台租户筛选、
  单会话/按用户踢出、跨租户原因必填、二次确认、30 秒自动刷新；
  `pnpm typecheck` 通过
- 10n-2f 会话审计：登录成功/失败、MFA 成功/失败、刷新、会话过期、退出、
  踢人/按用户踢人写入 `sys_session_audit`；含 ip/ua、双索引、90 天保留清理，
  审计失败不阻断业务
- 10n-2e2 在线用户 E2E：8/8 通过（平台/租户/员工权限、单会话/按用户踢出、
  refresh 失效、网关 401、内部路径 404、sessions 关闭不切流）；过程中修复：
  - 网关放行 `/api/v1/route/getConstantRoutes`（登录前前端引导）
  - gateway-session 需配置 `SESSIONS_SERVICE_URI` 与 E2E CORS 来源
  - E2E 种子按租户写入独立菜单（ID 9600-9603）并使用 UTF-8 连接
- 审计旧表兼容：自动检测并补 `actor_id`/`ip`/`ua`，不再依赖人工删表

- 10n-3a-c 权限模板：租户库 V87 模型、identity CRUD/应用 API、前端
  `/system/permission-templates` 页面；应用为覆盖角色菜单/数据范围/CUSTOM 部门；
  会话管理改为 `system:session:query/kick` 权限码（R_SUPER 仍直通）
- 10n-4 权限变更审计：V89 `sys_permission_change`，记录模板创建/修改/删除/
  应用（含 before/after、操作人、IP/UA），查询接口与前端记录列表
- 权限模板 E2E：4/4 通过（平台/租户/员工权限、创建/应用/审计、开关关闭不切流）；
  在线用户 E2E 回归 8/8 通过
- 10n-3d 旧 RBAC 写开关：`LEGACY_RBAC_WRITE_ENABLED`（默认 true）拒绝旧
  角色/菜单写接口；前端 `VITE_LEGACY_RBAC_WRITE_ENABLED=N` 将按钮置灰；
  默认仍保持旧行为，切换时两开关同时置为停写
- 10n-3e identity 角色 CRUD：分页/详情/新增/修改/删除、菜单树、菜单与数据
  范围授权、用户角色分配；`/system/roles/**` 纳入 permissions 网关前缀；
  角色与用户角色变更写入 `sys_permission_change`；用户页
  `VITE_IDENTITY_ROLE_ASSIGNMENT=Y` 后角色分配走 identity
- 10n-3f 角色/用户页 E2E：5/5 通过（角色 CRUD/菜单授权/审计、R_SUPER 保护、
  已分配角色不可删、租户隔离、用户页 identity 分配、旧 roleIds 写入 403）；
  compose 新增 `frontend-e2e`，backend/gateway 与前端开关全部内置，无需手工设置
- 10n-2g 会话过期独立扫描：Redis ZSET + Lua 原子领取，多副本只处理一次；
  登录/刷新写 score，退出/踢人删除；过期写 `SESSION_EXPIRED` 并清理会话；
  `SESSION_EXPIRY_SCAN_MS` 默认 60000
- 10n-5d 审批流条件分支：步骤支持金额运算符/阈值，发起与通过时过滤适用
  步骤；设计器页面可配置，无匹配步骤拒绝发起
- 10n-5f 任意标量字段表达式：`amount/bizType/bizNo/payload.<key>`，支持
  比较与 contains；保存时校验语法和字段白名单，payload 缺失视为不满足
- 10n-6a 报表中心：V97 `sys_report_definition` + 3 个内置报表（销售合同、
  采购订单、库存余额）和菜单 1150；`ReportHandler` 代码注册、参数白名单校验、
  服务端分页、Excel 导出；前端 `/system/reports` 目录 + 动态参数表单；
  详见 `docs/architecture/report-center.md`
- 10n-6b 业务主题报表：V98 新增客户销售汇总、销售月度趋势、供应商采购汇总、
  仓库库存汇总 4 个聚合报表，复用 6a 的目录、参数校验、分页与导出；测试覆盖
  客户/月份聚合结果与租户过滤
- 10n-6c 自定义报表：V99 `sys_custom_report` + 菜单 1151/1261；4 个白名单
  数据源、字段/筛选校验、私有/共享可见性、运行分页与导出；前端
  `/system/reports/custom` 设计器；`report:design:manage` 控制写入
- 10n-6b2 报表图表视图：报表中心结果区切换表格/图表，支持折线、柱状、饼图，
  可选择维度与数值指标；按当前页数据聚合，纯前端 ECharts 实现
- 10n-6c2 自定义报表计算字段：V100 `computed_fields_json`；最多 10 个，
  支持数字、已选数值字段、四则运算与括号；Java 解析求值，保存与查询双重校验，
  结果追加到查询与导出
- 10n-6e2 计算字段可引用前面已定义的计算字段，按序求值并拒绝前向/循环引用；
  图表视图按 200 条/页拉取全部数据（上限 5000）后聚合，显示截断提示
- 10n-6f 跨数据源受控关联：V101 `join_key`；销售合同→收款计划/合同明细、
  采购订单→退货、客户→合同；关联 SQL 静态注册、LEFT JOIN 带租户与软删除，
  字段/筛选/计算字段统一白名单校验；一对多按关联行展开
- 10n-7a approval-service 条件对齐：V2 增加步骤条件/表达式、实例金额与 payload；
  发起和通过时按条件重算适用步骤，无适用步骤拒绝发起。
  详见 `docs/architecture/approval-service-parity.md`
- 10n-14 库位库存：V119 给入库/出库单与库存流水增加 `location_id`，新增
  `inv_location_stock`；入库增加、出库扣减库位余额，库存不足拒绝；V120
  调拨/盘点增加库位绑定并同步库位余额；前端四类单据可选库位；V121 新增
  `/inventory/location-stock` 库位库存查询页与菜单 1154
- 10n-13 现金流量表：`GET /finance/ledger/cash-flow` 按已过账凭证中的
  现金/银行科目净变动与业务来源汇总，前端财务报表新增“现金流量表”页签；
  当前投资/筹资活动未细分，经营现金流按来源归类
- 10n-12 批次追溯：`GET /inventory/trace/batch` 返回批号在各仓库存与
  出入库流水，流水关联销售出库/退货客户与采购退货供应商；前端
  `/inventory/trace` 页面与菜单 1153；库位级库存与追溯仍未实现
- 10n-11b 财务公司隔离：V117 给发票/费用/应付/凭证/银行账户增加 `company_id`
  并回填默认公司；列表按当前公司过滤，创建按请求或当前公司；应付从采购
  订单继承公司；凭证自动记账取当前/默认公司；三大财务报表按凭证公司过滤；
  发票/费用/凭证/银行账户表单增加“所属公司”，银行账户选项按公司过滤。
  期初余额、批量对账等剩余范围待补
- 10n-11c 工资公司隔离：V116 给 `hr_payroll` 增加 `company_id`；生成时按员工
  所属公司快照，列表按当前公司过滤，集团身份看全部；改/发校验公司权限
- 10n-11a2 集团身份：V115 新增 `R_GROUP`（集团管理员，租户内全公司可见，
  非平台超管）；客户/报价/采购/售后/出入库/调拨/盘点/合同新增表单可选
  “所属公司”，后端按请求 companyId 校验访问；普通用户“全部公司”视图
  仍限制在授权公司内
- 10n-11a 库存公司隔离：V114 给仓库与出入库/调拨/盘点单增加 `company_id`，
  旧数据回填默认公司；新建单据取当前公司并校验仓库归属，列表按
  `X-Company-Id` 过滤；库存余额按仓库天然分仓。财务与工资的公司隔离
  仍在 11b/11c
- 10n-10 业务校验：V113 给 `inv_stock_out` 增加可选 `customer_id`，出库页可选
  客户，确认时按信用额度校验（未选客户保持原行为）；采购退货按采购订单
  实际入库数量校验“已退 + 本次”，CONFIRMED/PENDING_APPROVAL 均计入
- 10n-9 服务端 PDF：`POST /api/v1/system/print-templates/{id}/pdf`，
  OpenHTMLtoPDF + A4 样式；`PRINT_PDF_FONT_PATH`/系统字体探测中文，
  无字体且内容含中文时返回 A0400；前端模板弹窗增加“下载 PDF”；
  Docker 镜像安装 `fonts-droid-fallback`；模板打印 E2E 同时校验 `%PDF-`
- 10n-8 收尾包：
  - 回调 Prometheus 指标 `approval_callback_failed/pending/sending`，告警示例
    `deploy/prometheus/approval-callback-alerts.yml`；
  - Android 新增构建参数 `APPROVAL_REMOTE_ENABLED`/`APPROVAL_REMOTE_BASE_URL`，
    审批列表/详情/通过/驳回可切到 approval 网关；App 端未执行；
  - 入库/出库/调拨/盘点/工资条接入模板打印，种子模板 9720–9724；
  - 图表 >5000 行提示改为显著 NAlert，新增 E2E；
  - 重写 `docs/roadmap-remaining.md`，README 与设计器文档同步
- 10n-7j 回调运维：approval-service 增加回调分页/摘要/FAILED 重放接口（R_SUPER）；
  V103 菜单 1152 与前端 `/system/approval-callbacks` 页面；重放重置 attempts 并
  在 15 秒调度内重新投递；告警仍需 Prometheus/通知侧配置
- 10n-7h 远程全链路：compose 增加 `backend-remote`（远程发起）与 approval
  回调地址；E2E 创建采购订单→确认→审批→轮询回调后 CONFIRMED；修复回调缺
  `X-Tenant-Id` 与单体回调未设置 TenantContext 两个缺陷
- 10n-7f 按业务发起：approval-service `POST /instances/by-biz` 按
  `bizType + min_amount` 选流程；单体 `APPROVAL_REMOTE_ENABLED` 开启后业务
  `start` 改调服务；最终决定回调 `/internal/approval/decisions` 并由单体发布
  `ApprovalDecidedEvent`；回调失败只记录日志，尚无自动重试
- 10n-7d approval-service 浏览器 E2E：compose 增加 approval、gateway-approval、
  frontend-approval；设计器创建流程 → 原生入口提交实例 → 审批中心通过；
  修复 R_SUPER 不能处理未分配 ROLE 任务；approval-service 表需先手工迁移
- 10n-7b approval-service 会签：V3 任务增加 approvalMode/approverId；identity
  内部角色成员接口 + approval-service 客户端；发起时按成员预分配任务，
  `FOR UPDATE` 串行推进，全员通过才继续，驳回取消其余任务；无成员拒绝发起

仍未实现，不能宣称 Phase 10 完成：

- 用户级权限模板（仅角色模板）
- COMPANY/MOBILE 模板项只存储、未应用
- 旧 RBAC 写开关已实现但默认仍开启；打开 permissions 网关并验证 identity
  角色 CRUD 后再显式停写
- 角色页/用户页 E2E 已执行并通过
- 旧单体用户 CRUD 仍在 backend；仅角色分配可切到 identity
- 权限模板/权限变更追踪
- 报表中心图表最多汇总 5000 行；计算字段只支持四则运算；自定义报表仅支持一个受控关联
- 回调 FAILED 告警尚未接入 Prometheus/通知渠道，仅提供 summary 接口与日志
- 网关键权与会话 API 开关默认关闭，需按上线顺序显式开启
- 自动生成红字/差异补偿单（当前是运维队列 + 重放/人工处理）
- 发货凭证的税额拆分（收入含税/未税）与合同应收子台账/GL 应收对账
- 审批流可视化设计器
- 回收站保留期/批量操作/审计，除 CRM 客户外的子表级联清理
- 前端在线用户页面、权限模板/权限变更追踪、字段级权限
- 抽样方案/AQL、检验标准库、COA 模板联动、与采购/库存自动触发
- 委外、工序/工艺路线、排产、与库存自动扣料/入库、成本归集
- 批次追溯、特殊仓储
- 300+ 报表、报表订阅/导出、移动端推送/iOS/鸿蒙

这些不是云资源阻塞，而是需要产品设计、排期和大量开发，超出本轮窗口。

## Phase 11：未执行，阻塞项

生产切换依赖以下云/生产操作，本轮不得执行：

- ACK 集群、ALB Ingress、ACR、RDS MySQL、云 Redis、OSS
- 域名、ICP 备案、TLS 证书、WAF
- Argo CD/环境仓库、镜像拉取密钥
- 全链路压测、备份恢复演练、灰度租户、回滚演练
- 生产数据库账号授权与迁移窗口

## 一次性部署清单（资源就绪后）

1. **密钥**：`JWT_SECRET`（gateway/identity/backend 一致）、`MFA_SECRET_KEY(S)`、
   `IDENTITY_INTERNAL_TOKEN`、`DB_*`、`TENANT_DB_*`，全部放 Secret，不入库。
   多副本 identity 必须启用 Redis（`IDENTITY_REDIS_ENABLED=true`），会话与
   踢下线依赖 Redis；关闭时只在单实例内存生效。
2. **账号权限**：
   - 控制面 `DB_USERNAME`：`sys_tenant`、`sys_tenant_migration` 读写/建表；
     共享库迁移期间需要 SELECT。
   - 租户库 `TENANT_DB_USERNAME`：`CREATE/DROP DATABASE` + `tenant_%` DDL/DML；
     共享迁移期间需要共享库 SELECT。
3. **镜像**：CI 构建并推送 gateway、identity、crm、sales、inventory、purchase、
   finance、hr、approval、quality、manufacturing；identity/新服务镜像从仓库根目录
   构建。
4. **K8s**：应用 `deploy/k8s/base`，确认 HPA/PDB/NetworkPolicy/Secret 引用。
5. **服务级 Schema**：对每个 SCHEMA 租户逐个服务调用
   `POST /internal/service-migration/upgrade?apply=true`
   （Header: `X-Internal-Token`、`X-Tenant-Id`、`X-Tenant-Isolation: SCHEMA`）。
   SHARED 租户继续使用共享库，不需要建服务级 Schema。
6. **验证阶梯**（每级先测试环境、再灰度、可回滚）：
   - auth：先开 identity 开关和 gateway auth 开关，运行
     `tools/auth-switch-smoke.sh`；异常立即关开关。
   - 会话强校验：identity 启用 Redis 后，先保持
     `GATEWAY_SESSION_CHECK_ENABLED=false` 部署 gateway；再打开开关
     （`STRICT_SID=false`）观察 401/503；旧 token 过期后改
     `STRICT_SID=true`。生产保持 `FAIL_OPEN=false`，Redis 故障返回 503。
   - 会话审计：`SESSION_AUDIT_RETENTION_DAYS`（默认 90）与
     `SESSION_AUDIT_CLEANUP_CRON` 可调；旧 `sys_session_audit` 会自动补
     `actor_id`/`ip`/`ua` 列。
   - 角色 CRUD：打开 permissions 网关后验证 `/api/v1/system/roles`（分页、菜单
     授权、数据范围、用户角色分配）；前端构建同时设置
     `VITE_IDENTITY_ROLE_ASSIGNMENT=Y` 与 `VITE_LEGACY_RBAC_WRITE_ENABLED=N`，
     确认后再停用旧写开关。
   - 权限模板：先以 `SPRING_FLYWAY_TARGET=87` 部署 backend（只建表、不建菜单），
     部署 identity 并打开 `GATEWAY_PERMISSIONS_ENABLED=true`，验证 API 后再
     去掉 target 执行 V88/V89，菜单出现后验证页面。E2E 通过后，后端设置
     `LEGACY_RBAC_WRITE_ENABLED=false`、前端以
     `VITE_LEGACY_RBAC_WRITE_ENABLED=N` 发布，停用旧角色/菜单写接口。
   - 在线用户 API 与页面：确认 identity、Redis、菜单迁移正常后，先打开
     `GATEWAY_SESSION_CHECK_ENABLED=true`，再打开
     `GATEWAY_SESSIONS_ENABLED=true`；两个开关必须同时开启，踢下线才会立即
     生效（只开 sessions 时旧 access token 仍可用到过期）。回滚顺序相反。
     仅 `R_SUPER` 可访问；平台超管跨租户、租户超管限本租户；踢人审计写入
     `sys_session_audit`。
   - CRM → Sales → Inventory → Purchase → Finance → HR → Approval → Quality →
     Manufacturing：逐个打开 `GATEWAY_*_ENABLED`，观察错误率/延迟/库存与金额
     校验，再放量。
   - Finance 发票查验：生产保持 `FINANCE_INVOICE_VERIFY_MODE=MANUAL`；接入
     真实税务/第三方查验接口并验收后才能改为自动查验。
   - 事件消费：先确认 finance/inventory 已部署且 `/internal/events` 可用，再
     设置 `SALES_OUTBOX_ROUTES`、`PURCHASE_OUTBOX_ROUTES`（默认空=只写日志）。
     打开后检查 `GET /internal/outbox/summary` 的 PENDING/FAILED；FAILED 用
     `POST /internal/outbox/retry?eventId=...` 重放。
7. **备份**：整实例 `deploy/backup.sh` + 每租户 `__bak_` 快照；执行一次恢复
   演练后再切流。
8. **观测**：Prometheus/Grafana/Loki、慢查询、连接池、Outbox 积压、
   迁移失败数、网关 5xx/延迟告警。
9. **回滚**：任一服务异常，关闭对应 `GATEWAY_*_ENABLED` 回到旧单体；SCHEMA
   租户的数据切换需按 `tenant-schema-routing.md` 的备份/恢复流程处理。

Phase 10 仍有未实现功能，部署清单只覆盖已完成的服务拆分、auth 切换与已交付
的服务能力。

## 2026-12-09 第二批增量（未部署生产）

- CRM：客户合并/同名查重/公海（V128）
- 通知：角色投递、已读按人隔离（V129）、SSE、销售退货提醒
- 质检：单体最小质检模块（V132）；附件/PDF 水印/批量 ZIP（V130/V131）
- 权限：用户级 GRANT/DENY（V133）、敏感字段脱敏、按钮权限
- 导入：按编号查重 SKIP/UPDATE
- 报价：审批（QUOTATION）、打印模板、转合同变更记录（V134）
- 库存：序列号调拨/盘点（V135）、库位温区/隔离区（V136）
- 财务：费用生成应付（V137/V138）、红字发票（V139）、手工核销、个税累计预扣（V140）
- 报表：计算函数、订阅（V143）
- 安全：Webhook SSRF、强制改密（V141）、前端错误日志（V142）
- 验证：后端 251 tests 通过；前端 typecheck/build 通过；Android assembleRelease 成功
- 未完成：Android 复杂单据/离线队列、生产工序/排产/委外/成本、批次级成本、
  人资流程、DATABASE 租户隔离、E2E 全量

## 2026-12-09 第三批增量（未部署生产）

- 人资 V144、字段权限 V145、COA/MSDS V146、批次成本 V147、维修成本 V148、
  应付外币 V149、字段权限页 V150、期初公司隔离 V151
- manufacturing 服务 V2：工艺路线/排产/委外/成本/批次关联、多级 BOM
- DATABASE 租户隔离开通/路由/备份恢复/升级
- Android：离线队列、崩溃上报、单据草稿、发票/审批附件、深色模式
- 验证：后端 260 tests 通过；前端 typecheck/build；Android release；
  E2E 15 passed/0 failed/33 env-gated skipped

## 2026-12-09 后续修复

- V152 单体生产工单；V153 字段权限菜单组件；V154 隐藏单体不可用的在线用户、
  权限模板、审批回调、银企直连菜单；V155 员工-账号唯一关联；V156/V157 销售链员工快照；V158 采购员工快照；V159 销售退货/出库员工快照；V160 库存员工快照；V161 费用/审批/工资员工快照；V162 发票员工快照；员工业务概览；V163 KPI 指标/评分/绩效工资；V164 目标覆盖/确认/锁定/审批；全业务列表筛选
- 前端 29 张表格按列宽修正 `scroll-x`，租户/合同操作列完整显示
- 验证：后端 266 tests 通过；前端 typecheck/build 通过；组合环境 E2E 48/48

## 2026-12-11 审计修复

- V165 回收站恢复/彻底删除权限；V166 应付唯一键改为 `(tenant_id, invoice_id)`；
  V167 期初余额唯一键加入 `company_id`；V168 生产工单 `warehouse_id`
- 多租户硬编码清理；附件/自定义字段业务记录校验；IDOR/公司头/权限负向修复
- 应付只按采购发票生成；费用报销单一路径；红冲/作废同步应付；损益结转按公司
- 销售出库/退货/采购退货同步批次、序列号、库位；销售退货按已出库数量
- 核心单据行锁 + `updateById` 校验；远程审批回调事务；Android 幂等头
- 验证：后端 275 tests 0 failures；前端 typecheck/build；Android assembleDebug
