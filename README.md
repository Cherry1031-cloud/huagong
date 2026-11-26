# 华工 ERP

自建企业管理系统，业务蓝图参考智邦国际 ERP。当前处于 **M0 平台基座 + M1 客户/合同** 阶段。

- 调研报告：[docs/zbintel-erp-research.md](docs/zbintel-erp-research.md)
- 模板与提成工资调研：[docs/soybean-template-and-payroll-research.md](docs/soybean-template-and-payroll-research.md)
- M0/M1 规格：[docs/modules/m0-m1-spec.md](docs/modules/m0-m1-spec.md)

## 技术栈

| 层 | 选型 |
|---|---|
| 前端 | Vue 3 + TypeScript + Vite + Pinia + Naive UI（Soybean Admin `example` 分支） |
| 后端 | Java 17 + Spring Boot 3.5 + Spring Security + MyBatis-Plus |
| 数据库 | MySQL 8.0（Flyway 迁移） |
| 缓存 | Redis（后续启用） |
| 部署 | Docker Compose |

## 目录

```
frontend/   # Soybean Admin 前端
backend/    # Spring Boot 后端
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

> 本机已装 JDK 17.0.20.1（`C:/Users/Lenovo/.jdks/ms-17.0.20.1`），Spring Boot 3.5 支持 17+。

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

- [x] 智邦 ERP 调研、技术选型、仓库与协作配置
- [x] M0-01 前后端工程初始化
- [x] M0-02 后端基座（统一响应/异常/分页/traceId/OpenAPI）
- [x] M0-03 数据库基座（15 张 sys_* 表 + 种子数据）
- [x] M0-04 认证登录与 JWT（登录/刷新/登出/用户信息）
- [x] M0-05 RBAC 权限与数据范围
- [x] M0-06 组织/用户/角色/菜单后端接口（前端页面随 M0-08）
- [x] M0-07 字典/编号规则/附件/审计日志
- [x] M0-08 前端基座（登录/动态菜单/首页/用户/角色/菜单）
- [x] M0-08b 部门/字典/审计页面、角色菜单分配、菜单 CRUD、用户启停/重置密码
- [x] M0-09 个人中心与修改密码（M0 完成）
- [x] M1-01 客户档案与联系人
- [x] M1-02 客户跟进记录
- [x] M1-03 合同与明细（金额/税额/成本/毛利）
- [x] M1-04 收款计划与收款登记
- [x] M1-05 工作台统计/Excel 导出/合同 360°（M1 完成）
- [x] M2-01 产品与仓库主数据
- [ ] M2-02 入库/出库与库存台账
- [ ] M2-03 调拨/盘点/批次效期
- [ ] M1-01 ~ M1-05 客户/合同
- [ ] M5 绩效提成工资（按毛利）
