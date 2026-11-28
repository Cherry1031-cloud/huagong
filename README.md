# 厘果 CRM

自建企业管理系统，业务蓝图参考智邦国际 ERP。已覆盖客户、销售合同、库存/批次、采购、总账与发票对账、绩效提成工资、BI 工作台、多租户计费/白标、两步验证与主数据导入，当前处于 **成熟度阶段（M19）**。

- 成熟度路线图：[docs/roadmap-maturity.md](docs/roadmap-maturity.md)
- 生产部署与运维：[docs/ops/deployment.md](docs/ops/deployment.md)
- 密钥与安全扫描：[docs/ops/secret-management.md](docs/ops/secret-management.md)、[docs/ops/security-scanning.md](docs/ops/security-scanning.md)
- 调研报告：[docs/zbintel-erp-research.md](docs/zbintel-erp-research.md)
- 模板与提成工资调研：[docs/soybean-template-and-payroll-research.md](docs/soybean-template-and-payroll-research.md)

## 功能概览

- CRM：客户档案/联系人/跟进记录
- 销售：报价与价格策略、渠道订单导入、销售出库、合同明细/税额/毛利、收款计划与收款登记、客户信用额度、销售退货、合同打印
- 库存：产品/仓库、出入库、调拨、盘点、批次与效期、移动加权成本、库存金额
- 采购：供应商、采购订单、采购入库自动生成入库单
- 财务：应收/应付、付款记录、发票登记与发票应收对账、电子发票台账、费用报销审批、会计科目、记账凭证、业务自动记账、科目余额表、财务报表、期初余额、银行账户与对账（支持流水 Excel 导入）、银企直连、多币种、月结锁账
- 绩效：阶梯提成规则、合同完成自动计提、销售退货提成冲回、考勤/社保/个税、月度工资单与工资条
- 工作台：经营指标、销售/采购趋势、应收账龄、库存预警
- 移动端：H5 工作台、待办审批、客户跟进、应收催收、客户/合同/库存查询、我的（资料/工资条/长期登录）、Wi-Fi 考勤打卡与请假；员工/老板原生安卓 App 见 `android-native/`，跨平台 App 壳保留在 `app-shell/`
- 平台：RBAC/数据权限、审计日志、登录日志、通知中心、企业微信/钉钉 Webhook、开放平台 API、多租户隔离/计费/白标、租户基础数据同步、TOTP 两步验证、上传文件类型与病毒扫描、Excel 导入、单据打印
- 集团：同一租户内多公司档案，客户/报价/合同/采购订单按公司归属，支持全部公司合计与单公司筛选（财务、库存仍共用）

## 技术栈

| 层 | 选型 |
|---|---|
| 前端 | Vue 3 + TypeScript + Vite + Pinia + Naive UI（Soybean Admin `example` 分支） |
| 后端 | Java 17 + Spring Boot 4.2 + Spring Security + MyBatis-Plus |
| 数据库 | MySQL 8.0（Flyway 迁移） |
| 缓存 | Redis 7（Token 黑名单、登录锁定） |
| 部署 | Docker Compose + Nginx（见 docs/ops/deployment.md） |

## 目录

```
frontend/   # Soybean Admin 前端
backend/    # Spring Boot 后端
e2e/        # Playwright 端到端测试
app-shell/  # 跨平台 App 壳方案与原生 Wi-Fi 插件参考
android-native/ # Kotlin + Jetpack Compose 原生安卓 App
deploy/     # docker-compose、部署脚本
docs/       # 调研、规格、ADR
tools/      # 调研与开发辅助脚本
```

## 本地开发

### 1. 数据库

推荐用 Docker 起独立 MySQL（端口 3307，不占用本机 3306）：

```bash
cd deploy
cp .env.example .env
docker compose up -d mysql redis
```

如果你要用本机 MySQL，请自行创建数据库 `huagong_erp`（utf8mb4），并修改后端 `.env`。

### 2. 后端

```bash
cd backend
cp .env.example .env      # 填写 DB_URL / DB_USERNAME / DB_PASSWORD
export JAVA_HOME="C:/Users/Lenovo/.jdks/ms-17.0.20.1"   # JDK 17+，本机用这个
./mvnw spring-boot:run
```

> 本机已装 JDK 17.0.20.1（`C:/Users/Lenovo/.jdks/ms-17.0.20.1`），Spring Boot 4.2 支持 17+。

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
- 前端通过 `/proxy-default` 代理到 `http://localhost:8080/api/v1`（见 `frontend/.env`）

> 如果在 Git Bash 里 `pnpm dev` 卡住不输出，改用：
> `cmd //c "node_modules\\.bin\\vp.cmd dev --mode test --port 9527"`

## 约定

- API 前缀 `/api/v1`，统一响应 `{ code, msg, data, traceId }`，HTTP 200；成功码 `0000`，失效 `8888`，过期 `9999`
- 金额 `DECIMAL(18,4)`，禁止浮点
- 所有表带 `tenant_id`（当前固定 1）、软删除、乐观锁
- 提交前跑后端测试与前端 `pnpm typecheck`

## 进度

- [x] M0 平台基座（认证、RBAC、数据权限、审计、字典、编号、附件）
- [x] M1 CRM 与销售（客户、跟进、合同、收款计划、工作台、导出）
- [x] M2 库存（产品/仓库、出入库、调拨、盘点、批次效期）
- [x] M3 采购（供应商、采购订单、采购入库）
- [x] M4 财务（应收、应付、付款记录）
- [x] M5 绩效工资（阶梯提成、合同完成计提、工资单）
- [x] M6 BI 工作台（经营指标、趋势、账龄、库存预警）
- [x] M7-01/M7-02 主数据与期初库存导入
- [x] M8-01 单据打印
- [x] M9 通知中心
- [x] M10-01 移动加权成本与月结
- [x] M10-02 销售出库与成本联动
- [x] M7-03 期初应收/应付导入
- [x] M8-02 全模块 Excel 导出与工资条打印
- [x] M11 生产运维与安全（Docker/CI/备份/监控/Redis/幂等/限流）
- [x] M8-03 客户/供应商对账单
- [x] M12-01/M12-02 审批流（采购、付款、收款、合同折扣）
- [x] M13 采购分批入库与采购退货
- [x] M14-01/M14-02 客户信用额度与销售退货
- [x] M14-03 销售报价与价格策略
- [x] M15-01 发票登记与费用报销审批
- [x] M16-01 考勤、社保公积金与个税
- [x] M17-01 移动端 H5（工作台、审批、跟进、应收）
- [x] M17-02a 企业微信/钉钉 Webhook 通知
- [x] M16-02 销售退货提成冲回
- [x] M15-02a 总账（会计科目、记账凭证、科目余额表、发票自动凭证）
- [x] M15-02b 期末损益结转
- [x] M15-02c 银行账户与银行对账
- [x] M15-02d 多币种（合同/发票本位币折算）
- [x] M15-02e 利润表与资产负债表
- [x] M15-02f 财务期初余额
- [x] M15-02g 业务自动记账（收付款、出库、退货）
- [x] M17-02b-1 电子发票台账
- [x] M17-02b-2 电商渠道订单导入
- [x] M17-02b-3 银企直连（通用网关协议）
- [x] M18-01 开放平台（API Key、只读客户/合同/应收接口）
- [x] M18-02 多租户隔离、开通、套餐/配额与白标
- [x] M18-03 租户账单/收款/自动续费/自动扣款/催缴发件箱与在线支付、租户自助账单中心、存量租户同步
- [x] M19-01 TOTP 两步验证、WebAuthn Passkey、密钥外置与生产启动校验
- [x] M20-01 原生安卓 App（登录/MFA/审批/考勤/客户/合同/库存/应收/经营分析/通知/工资条，按角色权限过滤入口）
- [x] M15-03 发票应收对账、超开票校验与逐笔核销
- [x] 安全与交付：上传扫描、Trivy 依赖扫描、Playwright E2E 流水线、Spring Boot 4.2/Spring 7.1
