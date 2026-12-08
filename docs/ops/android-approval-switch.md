# Android 审批远程开关（Phase 10n-8）

原生 Android 的待办列表、详情、通过、驳回可通过构建参数切到 approval-service：

```bash
APPROVAL_REMOTE_ENABLED=true \
APPROVAL_REMOTE_BASE_URL=http://<gateway>:18083 \
./gradlew :app:assembleDebug
```

- 关闭（默认）或地址为空：继续使用登录时配置的 `serverUrl + /api/v1`，
  即现有单体链路
- 开启：审批请求使用 `APPROVAL_REMOTE_BASE_URL + /api/v1`，指向
  `gateway-approval`；网关负责注入租户/用户头
- 路径仍为 `/api/v1/approvals`、`/api/v1/approvals/{id}/approve|reject`，
  与 approval-service 兼容路由一致
- App 的 `Approval`/`ApprovalTask` 模型使用 `ignoreUnknownKeys`，可兼容
  `applicantName`、`canApprove`、`tasks`、`approvalMode` 等字段
- 登录、其他业务页面仍走原 `serverUrl`，切换只影响审批

## 验证状态（2026-12-08）

- 远程链路本身：`approval-remote.spec.ts` 1/1（浏览器，backend-remote →
  approval-service → 回调 → 采购单确认）
- Android：**App 端未执行**。Gradle 8.11.1 分发包下载超时，环境无模拟器/
  真机；`ApiClient` 仅做代码级开关，未声称 App 已验证
