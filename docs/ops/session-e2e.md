# 在线用户 E2E（Phase 10n-2e2）

本用例需要 MySQL、Redis、backend、identity，以及打开会话开关的 gateway：

```text
GATEWAY_SESSION_CHECK_ENABLED=true
GATEWAY_SESSIONS_ENABLED=true
```

Docker 不可用时用例会因 `E2E_SESSION_ADMIN` 未设置或容器缺失而跳过；不要把它
当成已执行。

## 1. 启动服务

```bash
docker compose -f deploy/docker-compose.auth-test.yml up -d \
  mysql redis backend identity gateway-session gateway-session-off
```

`gateway-session` 暴露 `18081`（开关全开），`gateway-session-off` 暴露 `18082`
（sessions 开关关闭，用于验证不切流）。

## 2. 写入 E2E 租户与用户

等待 backend Flyway 完成（V86 菜单迁移）后执行：

```bash
docker compose -f deploy/docker-compose.auth-test.yml exec -T mysql \
  mysql --default-character-set=utf8mb4 -uroot -pauth_test_root huagong_auth_test \
  < deploy/session-e2e/seed.sql
```

菜单按租户隔离，种子会为 tenant2 写入独立菜单行（ID 9600-9603）；不要复用
平台菜单 ID，否则主键冲突会改坏平台菜单。

权限模板 E2E 复用同一套环境，gateway 需同时打开
`GATEWAY_PERMISSIONS_ENABLED=true`，并使用：

```bash
E2E_PERMISSION_TEMPLATES=1 \
E2E_BASE_URL=http://127.0.0.1:19527 \
E2E_API_URL=http://127.0.0.1:18081/api/v1 \
E2E_PERMISSIONS_OFF_API_URL=http://127.0.0.1:18082/api/v1 \
pnpm exec playwright test tests/permission-templates.spec.ts
```

种子额外创建租户 2 的权限模板菜单（9604）、角色 `R_TPL` 与平台角色
`R_TPL_PLATFORM`；以及租户 2 的两家公司（9701/9702）和移动端菜单
（9610/9611），用于验证 COMPANY/MOBILE 模板项真正生效。种子还包含
设计器菜单（9620 自定义字段、9621 打印模板）和客户菜单（9630），
供 `designer.spec.ts` 使用。

种子还包含审批流程菜单（9640）、合同/采购菜单（9650/9660）及一条
DRAFT 合同（9801），分别供 `approval-flow.spec.ts` 和
`document-designer.spec.ts` 使用。

种子还包含报表中心菜单（9670 报表中心、9671 自定义报表）、7 条 tenant2
报表定义（9901–9907）、24 张 `E2E-RPT-*` 合同（9831–9854，用于验证图表
跨页聚合），以及 `E2E-CT-001` 的两条收款计划（9861/9862，用于验证受控关联）。

审批服务 E2E 使用独立网关与前端实例，不改变现有 27 个用例的链路：

```bash
docker compose -f deploy/docker-compose.auth-test.yml up -d --build \
  mysql redis backend identity approval gateway-approval frontend-approval

# approval-service 的表在共享 E2E 库中需要手工执行一次（V1–V4）
for f in services/approval/src/main/resources/db/migration/V*.sql; do
  docker compose -f deploy/docker-compose.auth-test.yml exec -T mysql \
    mysql --default-character-set=utf8mb4 -uroot -pauth_test_root huagong_auth_test < "$f"
done

# FAILED 回调种子依赖 appr_decision_callback，单独导入，避免标准栈失败
docker compose -f deploy/docker-compose.auth-test.yml exec -T mysql \
  mysql --default-character-set=utf8mb4 -uroot -pauth_test_root huagong_auth_test \
  < deploy/session-e2e/approval-callback-seed.sql

cd e2e
E2E_APPROVAL_SERVICE=1 \
E2E_APPROVAL_BASE_URL=http://127.0.0.1:19528 \
E2E_APPROVAL_API_URL=http://127.0.0.1:18083/api/v1 \
PW_CHANNEL=chrome \
pnpm exec playwright test tests/approval-service.spec.ts
```

覆盖：设计器创建流程 → 服务原生入口提交 → 审批中心通过；会签流程由
R_SALES 两名成员（tenant_admin + plain_user，种子已为 tenant_admin 追加
R_SALES）生成两个任务，第一次通过后仍为“审批中”，第二次后“已通过”。
用例中的中文关键字过滤同时回归网关查询参数编码。

还包括回调运维页：种子预置一条 FAILED 回调（E2E-CB-FAILED），按“失败”
过滤后显示最后错误，点击重放后该行离开 FAILED 列表。**每次运行前重新应用
种子**，否则上一轮重放后的 PENDING 状态会让用例找不到 FAILED 行。

重复执行 V1–V4 会因表/列已存在而报错，重跑前请确认只执行一次，或忽略这些
`already exists` 错误（E2E 数据可随时销毁）。

远程发起 + 回调全链路使用 `backend-remote` 与 approval 回调：

```bash
docker compose -f deploy/docker-compose.auth-test.yml up -d --build \
  mysql redis backend identity approval backend-remote gateway-approval frontend-approval

cd e2e
E2E_APPROVAL_REMOTE=1 \
E2E_APPROVAL_BASE_URL=http://127.0.0.1:19528 \
E2E_APPROVAL_API_URL=http://127.0.0.1:18083/api/v1 \
PW_CHANNEL=chrome \
pnpm exec playwright test tests/approval-remote.spec.ts
```

`backend-remote` 开启 `APPROVAL_REMOTE_ENABLED=true`；approval 通过
`APPROVAL_CALLBACK_URL` 回调它。用例会轮询采购订单状态，等待 15 秒调度周期。

模板打印 E2E（入库单与工资条，复用标准栈与种子模板 9720–9724）：

```bash
cd e2e
E2E_PRINT_TEMPLATES=1 \
E2E_BASE_URL=http://127.0.0.1:19527 \
E2E_API_URL=http://127.0.0.1:18081/api/v1 \
PW_CHANNEL=chrome \
pnpm exec playwright test tests/print-templates.spec.ts
```

报表 E2E：

```bash
cd e2e
E2E_REPORTS=1 \
E2E_BASE_URL=http://127.0.0.1:19527 \
E2E_API_URL=http://127.0.0.1:18081/api/v1 \
PW_CHANNEL=chrome \
pnpm exec playwright test tests/reports.spec.ts
```

合同/采购设计器 E2E：

```bash
cd e2e
E2E_DOCUMENT_DESIGNER=1 \
E2E_BASE_URL=http://127.0.0.1:19527 \
E2E_API_URL=http://127.0.0.1:18081/api/v1 \
PW_CHANNEL=chrome \
pnpm exec playwright test tests/document-designer.spec.ts
```

审批流 E2E：

```bash
cd e2e
E2E_APPROVAL_FLOW=1 \
E2E_BASE_URL=http://127.0.0.1:19527 \
PW_CHANNEL=chrome \
pnpm exec playwright test tests/approval-flow.spec.ts
```

设计器 E2E：

```bash
cd e2e
E2E_DESIGNER=1 \
E2E_BASE_URL=http://127.0.0.1:19527 \
E2E_API_URL=http://127.0.0.1:18081/api/v1 \
PW_CHANNEL=chrome \
pnpm exec playwright test tests/designer.spec.ts
```

种子数据：

```text
tenant2 / 租户管理员 tenant_admin / Admin@123（R_SUPER）
tenant2 / 普通员工 plain_user / Admin@123（R_SALES）
platform admin / Admin@123
```

## 3. 前端

compose 的 `frontend-e2e` 服务已在 `19527` 启动 Vite，并设置为：

```text
VITE_SERVICE_BASE_URL=http://127.0.0.1:18081/api/v1
VITE_HTTP_PROXY=N
VITE_LEGACY_RBAC_WRITE_ENABLED=N
VITE_IDENTITY_ROLE_ASSIGNMENT=Y
```

gateway-session 已设置 `SESSIONS_SERVICE_URI`/`PERMISSIONS_SERVICE_URI` 指向
identity，并放行前端来源；不需要手工设置环境变量。

## 4. 运行用例

```bash
cd e2e
E2E_SESSION_ADMIN=1 \
E2E_BASE_URL=http://127.0.0.1:19527 \
E2E_API_URL=http://127.0.0.1:18081/api/v1 \
E2E_SESSIONS_OFF_API_URL=http://127.0.0.1:18082/api/v1 \
PW_CHANNEL=chrome \
pnpm test:session
```

账号可用环境变量覆盖：`E2E_PLATFORM_USER/PASSWORD/TENANT`、
`E2E_TENANT_USER/PASSWORD/CODE`、`E2E_PLAIN_USER/PASSWORD`。

## 5. 覆盖场景

- 平台超管显示租户筛选，可切到租户 2 查看会话
- 租户超管不显示租户筛选，只能看本租户
- 普通员工菜单不可见，接口返回 A0403
- 平台跨租户单会话踢出：原因必填、二次确认、列表刷新
- 踢出后 refresh 返回 8888；网关缓存窗口（1 秒）后 access 返回 HTTP 401
- 按用户踢出使该用户全部会话失效
- 跨租户踢人未填原因时提示
- 网关拒绝外部 `/internal/**`（404）
- sessions 开关关闭的 gateway 不返回 `0000`
- 审计写入由 identity 集成测试覆盖，E2E 不直连数据库

## 6. 已知限制

- E2E 依赖固定种子账号与租户 ID 2；修改种子需同步 `session-admin.spec.ts`
- E2E 不验证 `sys_session_audit` 内容（需要数据库直连；由
  `AuthFlowTest` 覆盖）
- 种子给 tenant2 新增两家公司后，全局头部会出现公司切换器；页面控件断言
  一律限定在 `.card-wrapper` 内
- 最近一次执行：8/8 通过（Chrome，gateway-session 18081 + gateway-session-off
  18082）

## 本轮 E2E 执行（2026-12-09）

```bash
# 后端使用 mock 支付渠道
cd backend && PAYMENT_CHANNEL=mock ./mvnw spring-boot:run
# 前端
cd frontend && pnpm dev
# E2E
cd e2e && E2E_API_URL=http://localhost:8080/api/v1 PW_CHANNEL=chrome pnpm test
```

结果：15 passed，0 failed，33 skipped。跳过项由 `E2E_APPROVAL_FLOW`、
`E2E_PERMISSION_TEMPLATES`、`E2E_ROLES_USERS`、`E2E_IDENTITY_ROLE_ASSIGNMENT`
等环境开关控制，需要 approval-service/gateway/identity 联调环境。
