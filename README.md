# 山东宇硕化工有限公司

自建企业管理系统，业务蓝图参考智邦国际 ERP。当前形态是**模块化单体 + 可拆分
微服务**双轨：

- 生产默认仍由 `backend/` 单体承载全部业务；
- `services/` 下的网关、身份与业务服务已可独立构建、独立镜像；
- 多租户已实现 SHARED（共享库 + `tenant_id`）与 SCHEMA（每租户独立 Schema）
  两种隔离，共享租户随单体 Flyway 迁移，独立 Schema 租户由 identity 开通、
  备份与升级；DATABASE 模式预留，尚未实现路由；
- 当前阶段：2026-12-28 完成钉钉式考勤闭环（多段班次/弹性宽限/补卡加班外出出差/
  月度日结算汇总/迟到扣款规则与工资单快照/WiFi 与定位打卡校验修复）、线索跟进
  记录、合同提交审批流与生效权限拆分、角色菜单权限修复（收回销售采购库存权限、
  补线索与员工档案权限、销售可进审批中心）、APP 自更新与免租户编码登录、全 App
  与表单控件视觉升级；后端本地全量测试 298 个用例通过。服务器仍为已验收版本，
  本轮代码尚未部署生产。

## 文档

- 阶段与提交记录：[docs/architecture/migration-status-2026-12-06.md](docs/architecture/migration-status-2026-12-06.md)
- 成熟度路线图：[docs/roadmap-maturity.md](docs/roadmap-maturity.md)
- 剩余项清单：[docs/roadmap-remaining.md](docs/roadmap-remaining.md)
- 不足与待办整合（含用户反馈）：[docs/backlog-2026-12-08.md](docs/backlog-2026-12-08.md)
- 目标架构：[docs/architecture/target-platform.md](docs/architecture/target-platform.md)
- 微服务与租户隔离：
  [identity-service](docs/architecture/identity-service.md)、
  [tenant-schema-routing](docs/architecture/tenant-schema-routing.md)、
  [ADR-0003](docs/adr/0003-microservices-schema-per-tenant.md)
- 权限：[permission-templates](docs/architecture/permission-templates.md)、
  [rbac-cutover](docs/architecture/rbac-cutover.md)
- 审批：[金额条件](docs/architecture/approval-conditions.md)、
  [会签](docs/architecture/approval-countersign.md)
- 设计器与报表：[designer](docs/architecture/designer.md)、
  [report-center](docs/architecture/report-center.md)
- 部署与运维：[docs/ops/deployment.md](docs/ops/deployment.md)
- E2E： [session-e2e](docs/ops/session-e2e.md)、
  [roles-e2e](docs/ops/roles-e2e.md)
- 安全：[secret-management](docs/ops/secret-management.md)、
  [security-scanning](docs/ops/security-scanning.md)
- 调研：[zbintel-erp-research](docs/zbintel-erp-research.md)、
  [soybean-template-and-payroll-research](docs/soybean-template-and-payroll-research.md)

## 功能概览

- **CRM**：客户档案/联系人/跟进记录/线索、同名查重与合并、客户公海
  （领取/分配/回收/留痕）、客户意向与等级、每日工作日志、客户信用额度、销售退货
- **销售**：报价与价格策略、渠道订单导入、合同明细/税额/毛利、收款计划与
  收款登记、销售出库、售后服务、发货物流
- **库存**：产品/仓库/库位（温区/隔离区）、出入库、调拨、盘点、批次与效期、序列号（出入库/调拨/盘点/追溯）、
  移动加权成本、库存金额、批号出入库追溯、出入库/调拨/盘点库位库存与库位查询页；仓库与出入库/
  调拨/盘点按公司隔离；销售出库
  可选客户并校验信用额度；采购退货按已入库数量校验累计退货
- **采购**：供应商、采购订单、分批入库自动生成入库单、采购退货
- **财务**：应收/应付、收付款、发票登记/红冲/手工核销、电子发票台账、费用报销（生成应付）、
  总账/凭证/余额表/利润表/资产负债表、银行账户与对账、银企直连、多币种、
  月结锁账；利润表、资产负债表、现金流量表；发票/费用/应付/凭证/银行账户
  与报表按公司隔离
- **人资**：员工档案/入职/转正/调岗/离职、合同与到期提醒、员工附件、
  薪资调整历史、组织架构版本
- **绩效工资**：阶梯提成、合同完成自动计提、退货冲回、考勤/社保/个税（年度累计预扣）、
  工资单与工资条；工资单按员工所属公司隔离
- **审批**：采购/报价/付款/收款/合同折扣/报销流程；步骤支持金额条件、标量字段
  表达式、或签（ANY）与会签（ALL）
- **设计器**：租户自定义字段、HTML 打印模板（客户/合同/采购/入库/出库/
  调拨/盘点/工资条，支持服务端 PDF 下载）、审批流设计器；集团身份
  `R_GROUP` 可查看本租户全部公司，新增单据可选择所属公司
- **报表中心**：7 个内置明细/主题报表、参数化查询、Excel 导出；结果区支持
  表格/折线/柱状/饼图切换（按完整结果集聚合，最多 5000 行，超限明确提示）；
  自定义报表
  支持白名单数据源、单个受控关联（合同→收款计划/明细、采购→退货、
  客户→合同）、字段选择、固定筛选、可链式引用的四则运算计算字段、私有/共享
- **工作台/移动端**：经营指标、趋势、账龄、库存预警；H5 工作台/审批/跟进/
  应收/查询、Wi-Fi 考勤与请假；原生安卓 1.2.0（首页/审批/考勤/客户/合同/
  库存/应收/工资条/通知/经营分析/客户跟进）见 `android-native/`
- **平台**：RBAC/数据权限、角色与用户级权限覆盖、字段脱敏、按钮权限、租户在线会话、审计/登录日志、
  通知中心（审批按角色成员逐人投递，应收按负责人，跟进/合同到期提醒）、
  企业微信/钉钉 Webhook、开放平台 API、多租户开通/计费/白标、
  TOTP 与 WebAuthn、业务附件（客户/合同/发票）、上传文件扫描、Excel 导入、
  单据打印
- **集团**：同一租户内多公司档案，客户/报价/合同/采购订单按公司归属；角色
  可再限制可见公司（财务、库存仍共用）

## 架构

```text
浏览器/App
   │
   ├─ 生产默认：backend（Spring Boot 单体，/api/v1/**）
   │
   └─ 微服务模式（网关开关默认关闭）：
        gateway（WebFlux JWT + 会话校验 + 最长前缀反代）
          ├─ identity（登录/MFA/会话/角色/租户开通/权限模板）
          ├─ crm / sales / inventory / purchase / finance
          ├─ hr / approval / quality / manufacturing
          └─ services/common（租户头、租户数据源路由、Outbox、
             自定义字段、打印模板、回收站）
```

- 网关与业务服务的切流开关默认关闭，未切流的路径继续走单体；
- 业务事件通过 Outbox + HTTP sink 投递到 `/internal/events`，消费端 inbox
  幂等并带补偿队列；
- 大表（登录日志、审计日志、库存流水）按月/年时间分区；
- `deploy/k8s/base` 提供 ACK 用 Deployment/Service/HPA/PDB/Ingress/NetworkPolicy
  清单，**尚未部署到阿里云**。

## 技术栈

| 层 | 选型 |
|---|---|
| 前端 | Vue 3 + TypeScript + Vite + Pinia + Naive UI + ECharts（Soybean Admin） |
| 单体后端 | Java 17 + Spring Boot 4.2 + Spring Security + MyBatis-Plus |
| 微服务 | Spring Boot 4.2（WebFlux 网关、JDBC、Flyway、Outbox） |
| 数据库 | MySQL 8.0（Flyway 迁移、租户 Schema 独立迁移） |
| 缓存 | Redis 7（Token、会话、限流、登录锁定） |
| 测试 | JUnit/Spring Test、Testcontainers、Playwright |
| 部署 | Docker Compose（当前）；K8s/ACK + ALB 清单（待部署） |

## 目录

```text
frontend/        # Soybean Admin 前端
backend/         # Spring Boot 单体（生产默认路径）
services/        # gateway、identity、业务微服务与 common 库
deploy/          # docker-compose、K8s 清单、测试种子与编排
e2e/             # Playwright 端到端测试
android-native/  # Kotlin + Jetpack Compose 原生安卓 App
app-shell/       # 跨平台 App 壳方案与原生 Wi-Fi 插件参考
docs/            # 架构、ADR、调研、运维文档
tools/           # 调研与开发辅助脚本
```

## 本地开发

### 1. 数据库与 Redis

推荐用 Docker 起独立 MySQL（端口 3307，不占用本机 3306）：

```bash
cd deploy
cp .env.example .env
docker compose up -d mysql redis
```

如使用本机 MySQL，自行创建数据库 `huagong_erp`（utf8mb4）并修改
`backend/.env`。

本机已安装免 Docker 的绿色版依赖到 D 盘（MySQL 8.0.44 + Redis 5.0.14.1）：

```text
D://env//start-dev-services.bat   # 启动 MySQL(3306, root/root, 库 huagong_erp) 与 Redis(6379)
D://env//stop-dev-services.bat    # 停止
```

### 2. 后端

```bash
cd backend
cp .env.example .env      # 填写 DB_URL / DB_USERNAME / DB_PASSWORD
export JAVA_HOME="C:/Users/Lenovo/.jdks/ms-17.0.20.1"
./mvnw spring-boot:run
```

- API：<http://localhost:8080>
- 健康检查：<http://localhost:8080/actuator/health>
- OpenAPI：<http://localhost:8080/swagger-ui.html>

### 3. 前端

```bash
cd frontend
pnpm install
pnpm dev
```

- 访问：<http://localhost:9527>
- 前端通过 `/proxy-default` 代理到 `http://localhost:8080/api/v1`
  （见 `frontend/.env`）

> 在 Git Bash 中 `pnpm dev` 卡住无输出时，可改用
> `cmd //c "node_modules\\.bin\\vp.cmd dev --mode test --port 9527"`。

## 测试

```bash
# 单体后端全量（298 个用例；需 MySQL 8 + Redis，见下方环境变量）
cd backend
DB_URL="jdbc:mysql://127.0.0.1:3306/huagong_erp?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false" \
DB_USERNAME=root DB_PASSWORD=root REDIS_HOST=127.0.0.1 REDIS_PORT=6379 \
JWT_SECRET=ci-test-secret-at-least-32-bytes-long FLYWAY_ENABLED=true \
PAYMENT_CHANNEL=mock PAYMENT_SECRET=e2e-payment-secret ./mvnw -o test

# 仅不依赖数据库的单元测试（15 个测试类 47 个用例）
grep -rL "@SpringBootTest" src/test/java --include="*Test.java" | \
  sed 's#src/test/java/##; s#\.java$##; s#/#.#g' | paste -sd, - | \
  xargs -I{} ./mvnw -o test -Dtest="{}"

# identity / gateway
./backend/mvnw -f services/identity/pom.xml test   # 58
./backend/mvnw -f services/gateway/pom.xml test    # 27

# 前端
cd frontend && pnpm typecheck && pnpm build
```

浏览器 E2E（需先启动 `deploy/docker-compose.auth-test.yml` 并写入
`deploy/session-e2e/seed.sql`，标准套件 29 个用例）：

```text
reports 3（含图表切换与计算字段）、document-designer 2、designer 2、approval-flow 1、
permission-templates 5、roles-users 5、session-admin 8
```

具体命令见 `docs/ops/session-e2e.md`。

## 上线检查清单

- [ ] 修改所有默认账号密码（admin / sales01 等），删除演示账号
- [ ] `deploy/.env.prod` 中替换全部 `REPLACE_ME_*`：数据库密码、`JWT_SECRET`、
      `MFA_SECRET_KEY`（`openssl rand -base64 48`，不能相同）
- [ ] 后端与前端重新部署，确认 Flyway 已执行到最新版本（当前 V187）
- [ ] V182 起自动补齐请假/考勤申请/报销默认审批流（审批人 R_SUPER），收回非财务报销付款权限；
      合同与折扣审批默认由 R_SUPER 审批。升级后通知所有用户重新登录以刷新角色权限缓存。
- [ ] 全站 HTTPS；安卓 Release 包已改为禁止明文 HTTP（仅 Debug 包允许）
- [ ] Nginx 参考 `deploy/nginx.conf.example`：`client_max_body_size 200m`、
      gzip、静态资源长缓存、SSE 关闭缓冲
- [ ] 安卓 Release 正式签名：`android-native/keystore.properties` 或环境变量
      `ANDROID_KEYSTORE_PATH/PASSWORD/ALIAS/KEY_PASSWORD`（该文件已被 gitignore，
      请妥善备份 keystore，丢失后无法发布覆盖升级）
- [ ] 考勤组确认：WiFi 打卡至少配置 SSID/BSSID/出口 IP 之一；不需要外勤的
      考勤组关闭「外勤打卡」；迟到扣款规则与绩效 LATE_COUNT 指标二选一
- [ ] 权限确认：老板账号使用 `R_SUPER`；销售角色已收回采购/库存权限；合同审批
      流程「合同提交审批」的审批角色与实际审批人一致

## 约定

- API 前缀 `/api/v1`，统一响应 `{ code, msg, data, traceId }`，HTTP 200；
  成功 `0000`，失效 `8888`，过期 `9999`
- 金额 `DECIMAL(18,4)`，禁止浮点
- 业务表带 `tenant_id`，软删除 `deleted_at`，乐观锁 `version`；所有查询显式
  带租户条件
- Snowflake ID 在 JSON 中一律按字符串输出，避免 JS 精度丢失
- 提交前跑后端测试、前端 `pnpm typecheck`，涉及页面的改动补 E2E
- 生产不部署中间版本，不提交任何密钥

## 进度

- [x] M0–M19 平台基座、CRM、销售、库存、采购、财务、绩效工资、BI、移动端、
  多租户计费/白标、两步验证
- [x] M20-01 原生安卓 App（登录/MFA/审批/考勤/客户/合同/库存/应收/经营分析/
  通知/工资条，按角色权限过滤入口）
- [x] 多租户隔离（SHARED / SCHEMA）、租户 Schema 开通/备份/升级
- [ ] DATABASE 隔离模式（预留，未实现路由）
- [x] 公司维度与员工-公司授权
- [x] 网关、identity 与 9 个业务微服务骨架、Outbox 事件、跨服务消费
- [x] 权限模板、角色 CRUD、角色公司范围、权限变更审计
- [x] 在线用户、踢下线、会话审计、会话过期独立扫描
- [x] 审批金额条件、标量字段表达式、或签/会签
- [x] 自定义字段、打印模板、审批流设计器
- [x] 集团角色 R_GROUP + 新增数据选择所属公司
- [x] 入库/出库/调拨/盘点/工资条模板打印
- [x] 打印模板服务端 PDF（A4、中文字体自动探测）
- [x] 报表目录、主题报表、自定义报表、图表切换
- [x] 每日工作日志与员工动态、客户意向、租户公司管理页面（V105–V107）
- [x] 业务附件（V108/V110）与工作日志 Excel 导出
- [x] 通知按人投递、跟进提醒与合同到期提醒（V109）
- [x] 原生安卓 1.3.0：业绩上报（按单选公司）、客户跟进、蓝色主题
- [x] 产品价格台账、各公司概览、已发货未收款、收款人/时间、考勤异常
- [x] approval-service 单体兼容路由、条件/会签、远程发起、持久化回调、
  幂等接收、FAILED 查看/重放与 Prometheus 指标
- [x] 原生 Android 审批远程开关（构建参数，真机/模拟器尚未执行）
- [x] 钉钉式考勤闭环、迟到扣款规则与工资单快照、WiFi/定位打卡修复（V175–V178）
- [x] 线索跟进记录、合同提交审批流、角色菜单权限修复（V179–V181）
- [x] 默认请假/考勤/报销审批流、采购入库与报销付款权限收紧、半天假 AM/PM 日结与周末不计旷工、工资自动补齐日结、工作日志数据隔离（V182）
- [x] 补卡/请假审批明细透传、考勤后台直接审批补卡、跨天打卡修正、管理员手工调整日结考勤状态且不被重算冲掉（V183）
- [x] 绩效业绩+考勤口径修正（草稿合同不计业绩、回款归合同负责人、非销售剔除业绩指标、锁定防重算覆盖）、默认绩效审批流与员工自查（V184）
- [x] 销售出库/退货权限收口与数据范围隔离、防超发与物流状态机、已付款退货生成客户应退款单与退款付款记账、退货回补库位库存、出库即确认收入与应收且发票按差额防重（口径 A）、报表中心按业务域鉴权与价格台账进价脱敏、通用出入库改名其他出入库防混用（V185）
- [x] 安卓 1.0.5：自更新、免租户编码登录、线索/工作日志入口、全 App 视觉与表单升级
- [x] 安卓 1.0.7（versionCode 8，已被 1.0.8 取代请勿单独分发）：首次登录/密码重置强制改密页（识别后端 A0412 自动拦截并改密后自动重登）、我的页补充绩效与修改密码入口、子页顶栏通知铃铛未读角标、打卡成功震动反馈与醒目结果横幅、非工作日支持加班打卡；后端加固非超管禁止篡改超管账号/分配超管角色，报表订阅定时任务加分布式锁
- [x] 全面审查整改（V186）：修正财务月结/银行对账/电票作废/渠道转合同等 9 处前端按钮权限码；BizRecordGuard 共享主数据附件误拒非全范围角色修复；审批 decide/cancel 主表行锁防并发重复推进；审批详情直接查看关联业务附件（网页 + App）及审批参与人下载放行；报销/采购订单/销售退货/绩效支持撤回审批；报价 `send` 统一走审批入口；采购付款/收款/采购订单等 7 类停用审批流模板预置（可在审批流页一键启用）；制造 BOM 维护权限独立 `mfg:bom:manage`、领料限下达/生产中状态并同步库位库存、部分完工累计不封单且完工回补库位；工资发放生成管理费用/银行总账凭证（幂等）并记录发放时间、累计个税仅取已发工资；看板/经营分析合同额只算已生效与已完成；客户合并迁移自定义字段值；App 离线队列仅业务码 0000 删单且按账号+公司隔离、SSE 退避防死循环与自动刷新 Token、8 处列表刷新失败不冲掉已加载列表、通知未读用真实接口值并局部更新
- [x] 安卓 1.0.8（versionCode 9）：修复“我的”页账号卡与修改密码卡重叠问题；新增“单据与报销 → 我的报销单”（查看草稿、上传票据、提交审批、撤回审批与查看关联附件），原“销售出库草稿”正名为“其他出库草稿”并加防混用说明；报销新增类别与费用日期选择；所有草稿保存加防重 loading；主按钮统一主题主色、卡片圆角统一 `AppRadius.lg`、指标数字加大并启用等宽数字、首页问候优先真实姓名、考勤状态胶囊按正常/异常着色、打卡圆环文字防溢出；UI 层协程统一使用不吞 `CancellationException` 的 `runCatchingUi`
- [x] 剩余模块与体验整改（V187）：补齐在线用户（Redis 会话登记、登录/刷新自动去重、踢下线同时拉黑 Access 与 Refresh Token、按用户批量踢下线）与权限模板后端（CRUD、应用模板到角色自动补全父级菜单、数据范围/自定义部门/公司下发、权限变更审计记录），启用对应系统菜单并移除无后端队列支撑的“审批回调”菜单与路由；质检与批次库存隔离（`inv_stock_batch.quality_status`：检验 PENDING 冻结为 HOLD、PASSED 放行 RELEASED、FAILED 标 REJECTED、删除恢复，出库单/销售出库/采购退货/生产领料全部拦截冻结批次并排除 FEFO，库存批次页显示质检状态标签）；接口幂等键窗口延长至 24 小时防离线长延迟重复建单；删除最后一个关联后清理孤儿物理文件
- [x] 安卓 1.0.9（versionCode 10，当前推荐发布版本）：二级页导航返回栈（从详情/通知返回来源页而非固定回首页）；HTTP 非 200 响应解析后端业务错误提示而非裸 `HTTP 500`；列表首屏加载改为卡片骨架屏；首页离线队列卡片支持手动“立即重试同步”；审批意见未提交关闭时弹“放弃确认”防误触清空
- [x] 本机 D 盘绿色版 MySQL/Redis 与后端全量 298 个测试通过
- [x] Playwright E2E：标准 27 + approval-service 3 + remote 1，新增模板打印
  与图表超限用例
- [ ] 自定义报表多关联/跨数据源组合
- [ ] 审批回调真实通知渠道
- [ ] 移动端推送、iOS/鸿蒙
- [ ] Phase 11：ACK/ALB/RDS/Redis/OSS/ACR、域名/ICP/TLS、Argo CD、
  压测与恢复演练、灰度与回滚
