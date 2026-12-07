# 角色与用户角色 E2E（Phase 10n-3f）

需要与权限模板 E2E 相同的环境。compose 的 `frontend-e2e` 已内置前端开关，
`backend` 已设置 `LEGACY_RBAC_WRITE_ENABLED=false`，`gateway-session` 已打开
`GATEWAY_PERMISSIONS_ENABLED=true`；执行人只需启动 compose：

```bash
docker compose -f deploy/docker-compose.auth-test.yml up -d --build \
  mysql redis backend identity gateway-session gateway-session-off frontend-e2e
```

环境要求：

```text
GATEWAY_PERMISSIONS_ENABLED=true
LEGACY_RBAC_WRITE_ENABLED=false
前端构建：VITE_LEGACY_RBAC_WRITE_ENABLED=N
          VITE_IDENTITY_ROLE_ASSIGNMENT=Y
```

运行：

```bash
cd e2e
E2E_ROLES_USERS=1 \
E2E_IDENTITY_ROLE_ASSIGNMENT=1 \
E2E_LEGACY_RBAC_OFF=1 \
E2E_BASE_URL=http://127.0.0.1:19527 \
E2E_API_URL=http://127.0.0.1:18081/api/v1 \
PW_CHANNEL=chrome \
pnpm test:roles
```

覆盖：

- 平台超管新增/编辑/菜单授权/审计
- R_SUPER 不可修改；已分配用户的角色不可删除
- 租户超管只看到本租户角色
- 用户页角色分配走 identity，并写 `USER_ROLES_ASSIGNED`
- `LEGACY_RBAC_WRITE_ENABLED=false` 时旧用户 `roleIds` 写入返回 A0403

最近一次执行：5/5 通过（compose `frontend-e2e` + 真实 MySQL/Redis）。

执行中发现并修复：
- 网关 JWT 过滤器拦截 CORS preflight → 放行 OPTIONS
- 角色页写按钮受旧 RBAC 开关误伤 → identity 角色分配开启时允许写
- 用户公司 ID 未按字符串序列化导致雪花 ID 精度丢失 → UserView 修复
- 角色下拉项过多 → 角色页搜索、用户页角色选择 filterable
- 种子增加 tenant2 角色管理菜单和固定 E2E 角色

