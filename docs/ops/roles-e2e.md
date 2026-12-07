# 角色与用户角色 E2E（Phase 10n-3f）

需要与权限模板 E2E 相同的环境，并且：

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
E2E_BASE_URL=http://127.0.0.1:9527 \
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

当前 Docker 不可用，以上用例只做了 `playwright test --list` 编译/识别验证，
尚未实际执行。
