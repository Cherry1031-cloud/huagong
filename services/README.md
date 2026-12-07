# 微服务目录

目标架构见 `docs/architecture/target-platform.md`，决策见
`docs/adr/0003-microservices-schema-per-tenant.md`。

当前阶段只搭骨架，不接管现有生产流量：

| 服务 | 状态 |
|---|---|
| gateway | JWT 校验 + 会话强校验（默认关闭）+ 反向代理（按开关切流） |
| identity | 租户目录 + 原生登录 + 会话/在线用户 + 权限模板 + 租户 Schema 开通/备份/升级（开关默认关闭） |
| crm | 客户、联系人、线索、跟进 + Outbox（切流开关默认关闭） |
| sales | 报价、合同、收款计划、发货、退货、售后、价格策略 + Outbox |
| inventory | 产品、仓库、库位、出入库、调拨、盘点、批次、序列号档案 + Outbox |
| purchase | 供应商、采购订单、部分到货、采购退货 + Outbox |
| finance | 科目、应收/收款、应付/付款、发票/查验、费用、凭证、月结、预收预付、退款 + Outbox |
| hr | 员工/合同/异动、考勤、请假、薪资、工资单、提成 + Outbox |
| approval | 审批流定义/实例/任务（顺序多级审批）+ Outbox |
| quality | 来料/过程/出货质检、COA、MSDS、危化品资质 + Outbox |
| manufacturing | BOM、生产工单、物料需求/领料、完工 + Outbox |
| approval / notification / report / file | 待拆 |

## 约定

- Java 17 + Spring Boot 4.2
- 每个服务独立 Maven 项目、独立镜像
- 端口统一 8080
- 健康检查：`/actuator/health/liveness`、`/actuator/health/readiness`
- 配置通过环境变量/ConfigMap/Secret
- 不跨服务访问数据库
- API 契约使用 OpenAPI，事件使用 Outbox

## 构建

```bash
mvn -f services/gateway/pom.xml -DskipTests package
mvn -f services/identity/pom.xml -DskipTests package
# business services share services/common
mvn -f services/pom.xml -pl crm -am -DskipTests package
# tests (Testcontainers MySQL)
mvn -f services/pom.xml -pl crm -am -Dtest=CrmApiTest \
  -Dsurefire.failIfNoSpecifiedTests=false test
```

## 原生登录开关

identity 已实现密码登录、TOTP/恢复码、access/refresh token、refresh 轮换与
撤销、登录限流和登录日志，但默认不接管流量：

```text
identity: IDENTITY_NATIVE_AUTH_ENABLED=false
gateway:  GATEWAY_AUTH_NATIVE_ENABLED=false
```

开启顺序：

1. identity 设置 `IDENTITY_NATIVE_AUTH_ENABLED=true`
2. identity 设置与 gateway/旧单体一致的 `JWT_SECRET`、`MFA_SECRET_KEYS`
3. identity 配置 `REDIS_HOST`/`REDIS_PORT`（多副本共享黑名单与限流状态）
4. 验证 identity 健康检查
5. gateway 设置 `GATEWAY_AUTH_NATIVE_ENABLED=true`、
   `IDENTITY_SERVICE_URI=http://identity.huagong.svc.cluster.local`

identity 只接管 `/login`、`/mfa/verify`、`/refreshToken`、`/logout`；其余
`/api/v1/auth/**`（getUserInfo、profile、MFA 管理、WebAuthn）仍由 identity
代理到旧单体，因此可以整段切换、逐步回滚。任一步只需把对应开关改回
`false` 即可恢复旧路径。

## 租户 Schema 开通（Phase 2）

新租户可以开通为独立 MySQL Schema，默认关闭，SHARED 老租户完全不受影响：

```text
identity: IDENTITY_TENANT_PROVISIONING_ENABLED=false
```

开启后 identity 的内部接口（`X-Internal-Token` 保护，不经过网关公开路由）：

```text
POST /internal/tenants/provision      {code,name,adminUsername,adminPassword,expireAt?,remark?}
GET  /internal/tenants/{code}/backups
POST /internal/tenants/{code}/backup
POST /internal/tenants/{code}/restore {backup}
```

开通流程：

1. 控制面写入 `sys_tenant`（`status=0`、`isolation_mode=SCHEMA`、`db_name`）
2. `CREATE DATABASE tenant_<id>`
3. 用打包进 identity 镜像的 Flyway 迁移建表（当前复用旧单体的
   `backend/src/main/resources/db/migration`）
4. 清空迁移种子数据，从平台租户（tenant 1）复制部门、岗位、菜单、角色、字典、
   配置、编号规则、会计科目、提成规则，并创建调用方指定的管理员
5. 校验管理员/R_SUPER/菜单/角色/编号规则/会计科目/默认公司
6. `status=1` 激活

任一步失败会关闭连接池、删除新 Schema、删除未激活的 `sys_tenant` 记录。

备份/恢复：

- 备份 = 同一 MySQL 实例内的 `tenant_<id>__bak_<时间戳>` Schema 全表快照
- 恢复前自动创建 safety 快照；恢复失败会回滚到 safety，回滚也失败则停用租户
- 备份保留天数由 `TENANT_BACKUP_RETENTION_DAYS` 控制
- 只覆盖租户级误操作；整实例/异地备份仍使用 `deploy/backup.sh`

运行要求：

- `TENANT_DB_USERNAME` 需要 `CREATE/DROP DATABASE` 以及 `tenant_%` 的
  DDL/DML 权限（建库、迁移、备份复制都用该账号）；控制面 `DB_USERNAME`
  只需要 `sys_tenant` 的读写权限
- `TENANT_DB_URL_TEMPLATE`、`TENANT_DB_USERNAME`、`TENANT_DB_PASSWORD` 指向
  RDS MySQL
- 镜像构建上下文改为仓库根目录（需要把迁移脚本打进镜像）

## CRM 服务（Phase 4）

`services/crm` 已从单体拆出客户、联系人、线索、跟进：

```text
GET/POST        /api/v1/crm/customers
GET/PUT/DELETE  /api/v1/crm/customers/{id}
GET/POST        /api/v1/crm/customers/{id}/contacts
PUT/DELETE      /api/v1/crm/customers/{id}/contacts/{contactId}
GET             /api/v1/crm/customers/{id}/credit
GET/POST        /api/v1/crm/leads
GET/PUT/DELETE  /api/v1/crm/leads/{id}
POST            /api/v1/crm/leads/{id}/convert
GET             /api/v1/crm/customers/{customerId}/follow-ups
GET             /api/v1/crm/follow-ups/reminders
POST/PUT/DELETE /api/v1/crm/follow-ups[/{id}]
```

- 公共能力在 `services/common`：租户头解析、SHARED/SCHEMA 数据源路由、
  每租户事务、服务级 Schema 迁移/备份/恢复、Outbox 写入与中继
- SCHEMA 租户使用 `tenant_<id>_crm`；SHARED 租户使用单体现有 CRM 表
- 写操作在同一事务内写 `crm_outbox`；中继默认日志/可选 webhook，MQ 适配
  仍未接入（阻塞项）
- 服务级迁移接口 `/internal/service-migration/**`，默认 dry-run，
  `CRM_MIGRATION_ENABLED`/`CRM_MIGRATION_APPLY_ENABLED` 默认 false
- 网关开关：

```text
GATEWAY_CRM_ENABLED=false
CRM_SERVICE_URI=http://crm:8080
```

未完全对齐的既有能力（诚实记录）：按钮级权限、数据权限（部门/本人）、
用户/部门名称联查、客户信用已用/逾期金额、公司权限过滤、编号规则生成
（当前使用 `C<id>`）。这些需要 identity/CRM/财务之间的 API 或读模型，
后续阶段补齐。

## Sales 服务（Phase 5）

`services/sales` 拥有报价、合同、收款计划、发货、退货、售后和价格策略：

```text
/api/v1/sales/quotations[...]          报价（含明细、转合同）
/api/v1/sales/contracts[...]           合同（含明细、确认、收款计划）
/api/v1/sales/deliveries[...]          出库（含明细、确认）
/api/v1/sales/returns[...]             销售退货（含明细、确认）
/api/v1/sales/after-sales[...]         售后工单
/api/v1/sales/price-policies[...]      价格策略
```

财务与库存边界：

- 合同确认只发 `contract.confirmed`（客户、币种、金额、税额、签订日期），
  不写应收/凭证表；finance-service 消费该事件后建应收
- 发货/退货确认只发 `delivery.confirmed` / `return.confirmed`（商品、数量、
  成本），不写库存表；inventory-service 负责扣减/回补
- 当前事件中继是日志/可选 webhook，MQ 消费端未接入（阻塞项）
- 明细金额由数量、单价、税率、折扣在服务内计算；合同/报价总额同样由服务
  内计算，不依赖单体
- 价格策略只做档案 CRUD；报价取价逻辑仍待接入（当前客户端传单价）

网关开关：

```text
GATEWAY_SALES_ENABLED=false
SALES_SERVICE_URI=http://sales:8080
```

未完全对齐：按钮级权限、数据权限、客户/产品名称联查（当前保存 ID 与名称
快照）、合同履约进度（delivered_quantity 未随出库回写）、渠道订单/收款
记录（归属财务后续阶段）。

## Inventory 服务（Phase 6）

`services/inventory` 拥有产品、仓库、库位、库存余额、出入库、调拨、盘点、批次和
序列号档案：

```text
/api/v1/inventory/products[...]       产品
/api/v1/inventory/warehouses[...]     仓库
/api/v1/inventory/locations[...]      库位
/api/v1/inventory/stock-ins[...]      入库单（草稿/确认）
/api/v1/inventory/stock-outs[...]     出库单（草稿/确认，库存不足拒绝）
/api/v1/inventory/transfers[...]      调拨单（确认后移动库存）
/api/v1/inventory/stocktakes[...]     盘点单（确认后按实盘调整）
/api/v1/inventory/stocks              库存余额
/api/v1/inventory/transactions        库存事务流水
/api/v1/inventory/batches             批次库存
/api/v1/inventory/serials[...]        序列号档案
```

- 确认入库/出库/调拨/盘点使用行锁 (`SELECT ... FOR UPDATE`) 更新余额、批次和
  流水，事务失败整体回滚
- 出库和调拨在余额/批次不足时返回冲突，不产生负库存
- 所有确认动作写 `inventory_outbox`（stock_in/out/transfer/stocktake.confirmed），
  供财务成本、销售履约等消费；不写销售/财务表
- 网关开关：

```text
GATEWAY_INVENTORY_ENABLED=false
INVENTORY_SERVICE_URI=http://inventory:8080
```

未完成：序列号与出入库单据的自动绑定（当前只有档案与手工维护）、批次先进先出/
近效期分配（当前按显式批次扣减）、库位级库存余额（余额仍按产品+仓库，库位是
档案）、库存预留/可用量与成本期间结转运算。

## Purchase 服务（Phase 7）

`services/purchase` 拥有供应商、采购订单（含部分到货）和采购退货：

```text
/api/v1/purchase/suppliers[...]    供应商
/api/v1/purchase/orders[...]       采购订单；confirm 确认，receive 分批到货
/api/v1/purchase/returns[...]      采购退货；confirm 确认
```

- 到货只更新 `pur_order_item.received_quantity` 和订单状态（PARTIAL/RECEIVED），
  发 `purchase_order.received` 事件（含仓库、商品、数量、单价）；库存入库由
  inventory-service 消费事件完成，采购服务不写库存表
- 订单确认发 `purchase_order.confirmed`（供应商、金额），退货确认发
  `purchase_return.confirmed`，供财务应付/成本消费
- 网关开关：

```text
GATEWAY_PURCHASE_ENABLED=false
PURCHASE_SERVICE_URI=http://purchase:8080
```

未完成：到货与库存入库单的双向关联（`stock_in_id` 尚未回写）、采购预付款/
退款、发票匹配（Phase 10）、供应商评级、审批流。

## Finance 服务（Phase 8）

`services/finance` 实现财务核心：

```text
/api/v1/finance/accounts[...]          会计科目（首次访问自动建标准科目表）
/api/v1/finance/receivables[...]       应收单 + /receipts 收款登记
/api/v1/finance/payables[...]          应付单 + /payments 付款登记
/api/v1/finance/invoices[...]          销项/进项发票
/api/v1/finance/expenses[...]          费用报销（DRAFT→SUBMITTED→APPROVED→PAID）
/api/v1/finance/vouchers[...]          记账凭证（借贷平衡校验、过账）
/api/v1/finance/trial-balance          科目余额表
/api/v1/finance/periods[...]           月结/反月结
```

- 凭证创建/过账校验借贷平衡、科目存在、期间未月结；过账后进入余额表
- 已月结期间禁止新增/过账凭证；有草稿凭证时禁止月结
- 应收/应付收付款校验不得超过未收/未付金额
- 所有写操作记录 finance_outbox；应收/应付/凭证事件可被报表/通知消费
- 网关开关：

```text
GATEWAY_FINANCE_ENABLED=false
FINANCE_SERVICE_URI=http://finance:8080
```

**未完成（诚实记录）**：销售/采购合同事件到应收/应付的自动创建（当前需要手工/内部
创建，MQ 消费端未接）、银行账户/流水/对账、期初余额、多币种换算、电子发票查验、
发票-收付款匹配、提成、财务报表（资产负债表/利润表/现金流量表）、固定资产、
税务申报。这些是 Phase 10/后续工作，不宣称已完成。

## HR 服务（Phase 9）

`services/hr` 实现 HR 与绩效核心：

```text
/api/v1/hr/employees[...]              员工档案
/api/v1/hr/employees/{id}/contracts    劳动合同
/api/v1/hr/employees/{id}/changes      调岗/晋升/离职异动
/api/v1/hr/leave-types[...]            请假类型（首次访问自动建默认类型）
/api/v1/hr/leave[...]                  请假申请/审批/驳回/撤销
/api/v1/hr/attendance[...]             月度考勤
/api/v1/performance/salary-configs     薪资配置
/api/v1/performance/payrolls           工资单 + /generate、/{id}/pay
/api/v1/performance/commission-rules   提成规则
/api/v1/performance/commissions        提成明细 + /{id}/pay
```

- 工资单按期间从薪资配置、考勤缺勤、提成汇总生成；社保/公积金按配置基数与
  比例计算；净额 = 基本工资 - 缺勤扣款 + 提成 - 社保 - 公积金
- 提成按毛利命中规则阶梯计算，同一合同唯一
- 所有写操作记录 hr_outbox
- 网关开关：

```text
GATEWAY_HR_ENABLED=false
HR_SERVICE_URI=http://hr:8080
```

**未完成**：WiFi/移动打卡与节假日设置、请假审批流对接 approval-service、个税
专项扣除与累计预扣、工资发放银行对接、员工附件/组织架构历史版本、App 内
MFA/改密。这些属于 Phase 10/后续工作。

## Approval 服务（Phase 10a）

`services/approval` 提供可复用的顺序审批引擎：

```text
/api/v1/approval/definitions[...]   审批流定义（步骤：USER 用户 / ROLE 角色）
/api/v1/approval/instances[...]     提交、查询、撤销审批实例
/api/v1/approval/tasks[...]         我的待办、approve/reject
```

- 支持多级顺序审批；角色审批匹配 JWT 角色编码，用户审批匹配用户 ID
- 通过/驳回写 approval_outbox（`approval_instance.approved/rejected`），
  HR 请假、财务报销等可订阅事件；当前尚未改造 HR/财务为自动发起审批
- 网关开关：

```text
GATEWAY_APPROVAL_ENABLED=false
APPROVAL_SERVICE_URI=http://approval:8080
```

## Finance 扩展（Phase 10b）

`services/finance` 在 Phase 8 基础上补充：

```text
/api/v1/finance/prepayments[...]             预收/预付 + /{id}/usages 核销
/api/v1/finance/refunds[...]                 退款申请 + /{id}/approve|reject|pay
/api/v1/finance/invoices/{id}/verify         发票查验
```

- 预收预付按方向（IN/OUT）记录，核销金额不能超过剩余余额，余额归零后置为
  CLOSED，否则 PARTIAL；每次核销写 `fin_prepayment_usage`
- 退款申请状态机：PENDING → APPROVED/REJECTED → PAID，非法状态转换返回 A0409
- 发票查验通过 `InvoiceVerifier` 接口隔离：默认 `MANUAL` 只记录人工核验状态；
  `STUB_VERIFIED` 仅用于测试环境，真实税务/第三方查验接口属于部署阻塞项
- 迁移 `V2__prepayments_refunds_invoice_verification.sql` 新增上述表并给
  `fin_invoice` 增加 verify 字段；全部写操作进入 finance_outbox
  （`prepayment.*`、`refund.*`、`invoice.verified`）
- 配置：`FINANCE_INVOICE_VERIFY_MODE=MANUAL`（默认），测试显式设为
  `STUB_VERIFIED`

Phase 10c 追加暂估应付：

```text
/api/v1/finance/estimated-payables[...]             暂估应付（按来源单据唯一）
/api/v1/finance/estimated-payables/{id}/offsets     发票核销
```

- 来源单据（默认 `PURCHASE_RECEIPT` + `sourceId`）唯一，重复创建返回 A0409
- 核销金额不能超过暂估余额；全部核销后状态 CLOSED，否则 PARTIAL，已关闭单据
  不允许继续核销
- 事件：`estimated_payable.created`、`estimated_payable.offset`
- 采购到货事件自动生成暂估仍未实现，当前由采购侧或财务手工发起

## 跨服务事件消费（Phase 10i/10j）

Outbox 不再只写日志，可通过内部 HTTP 投递到消费方：

```text
生产方 outbox → OutboxRelay → HttpOutboxSink（按 event_type 路由）
             → POST /internal/events（内部令牌 + 租户头）
             → 消费方 <service>_event_inbox 幂等处理
```

- 消费方 inbox 唯一键 `(tenant_id, source_service, source_event_id)`，业务写入
  与 inbox 同事务提交；重复事件返回 `data=false`
- 投递失败由生产方 outbox 重试，达到 `max-attempts` 后 `FAILED`
- 运维：`GET /internal/outbox/summary`、`POST /internal/outbox/retry?eventId=`
- 消费失败进入 `<service>_event_compensation` 运维队列（独立事务，不随 inbox
  回滚）：`GET /internal/compensations`、
  `POST /internal/compensations/{id}/resolve`；重试成功后自动 RESOLVED
- 已接通的业务链：
  - `contract.confirmed` → 财务应收
  - `purchase_order.received` → 库存采购入库 + 财务暂估应付
  - 采购入库发票 → 实际入账凭证 + 自动冲暂估
  - `delivery.confirmed` → 库存销售出库 + 财务收入/成本凭证（发货确认收入）
  - `return.confirmed` / `purchase_return.confirmed` → 库存退货入库/出库
  - 退款、暂估应付创建/核销 → 财务自动凭证（同步）
- 路由默认空（只写日志）；配置方式与限制见
  `docs/architecture/event-consumers.md`

## 自定义字段（Phase 10d）

`services/common` 提供跨服务通用自定义字段能力，接口路径随服务名变化：

```text
/api/v1/{service}/custom-fields[...]         字段定义（TEXT/NUMBER/DATE/SELECT/BOOLEAN）
/api/v1/{service}/custom-fields/values       实体字段值（整体替换）
```

- 定义按 `tenant_id + entityType + fieldKey` 唯一，停用后不可再写值
- 值为整体替换，必填与类型（数字/日期/布尔/选项）在写入时校验
- 表 `<service>_custom_field_definition` / `<service>_custom_field_value` 在
  路由后的数据库中首次访问时创建，与 outbox 表同一模式；备份/克隆会包含
- 合同细节见 `docs/api/custom-fields.md`；CRM 集成测试覆盖定义、必填、选项
  校验、停用与租户隔离
- 前端字段设计器、业务表单动态渲染、按自定义字段筛选/报表尚未实现

## 打印模板（Phase 10e）

`services/common` 提供跨服务打印模板存储与渲染：

```text
/api/v1/{service}/print-templates[...]        模板 CRUD（bizType + code 唯一）
/api/v1/{service}/print-templates/{id}/render {{placeholder}} 渲染
```

- 占位符 `{{key}}`，替换值做 HTML 转义；缺失字段返回 `missingKeys`
- 模板内容按原样保存，需由受信管理员维护；内容上限 200000 字符
- 表 `<service>_print_template` 首次访问时创建，与自定义字段同一模式
- 合同细节见 `docs/api/print-templates.md`；CRM 集成测试覆盖重复、渲染转义、
  缺失字段、停用与租户隔离
- 可视化设计器、PDF/Word 导出、条码/分页样式尚未实现

Phase 10 其余能力（回收站/在线用户/权限模板、质检/COA/MSDS/危化品、
生产/BOM、300+ 报表）仍未实现；本服务只是 Phase 10 的一部分。

## Quality 服务（Phase 10f）

`services/quality` 提供质量与合规能力：

```text
/api/v1/quality/inspections[...]             来料/过程/出货质检单 + items/complete
/api/v1/quality/coas[...]                    COA 草稿、签发
/api/v1/quality/msds[...]                    MSDS 草稿、发布
/api/v1/quality/hazard-credentials[...]      危化品资质、到期预警
```

- 质检单 PENDING → PASSED/FAILED：任一质检项 FAIL 即整单 FAILED；完结后不可
  再改项目
- COA 只能从 PASSED 质检单出具，DRAFT → ISSUED；MSDS DRAFT → PUBLISHED
- 危化品资质按 `expiringDays` 过滤到期/临期证书，返回 `daysRemaining` 与
  `expiring`
- 所有写操作进入 `quality_outbox`；合同见 `docs/api/quality-service.yaml`
- 网关开关：

```text
GATEWAY_QUALITY_ENABLED=false
QUALITY_SERVICE_URI=http://quality:8080
```

- 尚未实现：抽样方案/AQL、检验标准库、附件报告、COA 模板联动打印、与采购
  到货/库存批次的自动触发

## Manufacturing 服务（Phase 10g）

`services/manufacturing` 提供生产与 BOM 能力：

```text
/api/v1/manufacturing/boms[...]                     BOM + activate/deactivate
/api/v1/manufacturing/work-orders[...]              生产工单
/api/v1/manufacturing/work-orders/{id}/release      下达并快照物料需求
/api/v1/manufacturing/work-orders/{id}/issues       领料
/api/v1/manufacturing/work-orders/{id}/complete     完工
```

- BOM 草稿可改，启用需至少一个物料；同一产品启用新 BOM 会自动停用旧版本
- 工单只能由 ACTIVE BOM 创建；下达时按 `数量 × BOM 用量 × (1 + 损耗率)` 快照
  物料需求
- 状态机：DRAFT → RELEASED → IN_PROGRESS → COMPLETED；DRAFT/RELEASED 可取消
- 领料不能超过需求数量，逐笔记录 `mfg_material_issue`；完工数量不能超过计划
- 所有写操作进入 `manufacturing_outbox`；合同见
  `docs/api/manufacturing-service.yaml`
- 网关开关：

```text
GATEWAY_MANUFACTURING_ENABLED=false
MANUFACTURING_SERVICE_URI=http://manufacturing:8080
```

- 尚未实现：委外、工序/工艺路线、工单排产、与库存自动扣料/入库、成本归集

## 回收站（Phase 10h）

`services/common` 提供通用回收站，实体由各服务注册：

```text
/api/v1/{service}/recycle-bin?entity=...              软删除记录列表
/api/v1/{service}/recycle-bin/{entity}/{id}/restore   恢复
/api/v1/{service}/recycle-bin/{entity}/{id}           彻底删除
```

- 所有业务服务均已注册主要实体（CRM、Sales、Inventory、Purchase、Finance、
  HR、Approval、Quality、Manufacturing）；彻底删除 CRM 客户会级联清理联系人、
  跟进
- 表名与显示列来自代码注册，未注册实体返回 A0404
- 详细合同见 `docs/api/recycle-bin.md`；CRM 集成测试覆盖列表、恢复、彻底删除
  与级联清理
- 保留期、批量操作、审计日志、其他实体的级联清理未实现

## 租户升级与存量迁移（Phase 3a）

所有开关默认关闭：

```text
IDENTITY_TENANT_UPGRADE_ENABLED=false
IDENTITY_SHARED_MIGRATION_ENABLED=false        # dry-run 也必须先开启
IDENTITY_SHARED_MIGRATION_APPLY_ENABLED=false  # 实际迁移额外要求
TENANT_SHARED_SOURCE_SCHEMA=                   # 空=SELECT DATABASE()
```

内部接口（`X-Internal-Token`）：

```text
GET  /internal/tenants/migrations
GET  /internal/tenants/{code}/migration
POST /internal/tenants/{code}/upgrade?repair=false
POST /internal/tenants/upgrade?codes=a,b&repair=false
POST /internal/tenants/{code}/shared-migration {dryRun:true}
```

升级作业：

- 扫描所有 SCHEMA 租户，逐租户 Flyway 升级
- 台账 `sys_tenant_migration` 记录状态、当前/目标版本、尝试次数、错误
- 失败租户 `status=0` 暂停登录；重试成功自动恢复
- 可重复触发；已是最新版本跳过；`repair=true` 清理 Flyway 失败历史
- 单个失败不中断整批任务；同一租户不要并发执行开通/升级/存量迁移

存量 SHARED → SCHEMA：

- `dry-run` 默认：只读预检，输出逐表行数/金额报告，不建库、不切换
- 实际迁移：建库 → 全量迁移 → 清种子 → 按 tenant_id 复制 → 行数/金额/关键表
  校验 → 切换 isolation_mode 和 db_name
- 任一步失败自动删目标 Schema 并回滚为 SHARED，共享库原数据不动
- 共享库旧行保留；未实现双写/增量同步，执行需要停写维护窗口
- 租户库账号在迁移期间还需要共享库的 SELECT 权限（跨 Schema 复制）

## 当前限制

- gateway 目前把 `/api/**` 转发到旧单体，`/api/v1/auth` 可按开关切到 identity
- identity 尚未实现 MFA 绑定、WebAuthn、getUserInfo/profile
- 租户升级/迁移工具默认关闭；实际存量迁移需要维护窗口
- DATABASE 独立实例隔离未实现
- 租户 Schema 备份是实例内快照，不是异地备份
- 生产仍由现有单体提供服务
