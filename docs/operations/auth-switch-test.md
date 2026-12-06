# Auth 切换测试环境（Phase 3b）

日期：2026-12-06

目标：在测试环境验证 identity 原生登录接管 `/api/v1/auth` 的完整链路，以及
关闭开关后回退旧单体。仓库默认配置保持关闭，生产未部署。

## 组成

```text
gateway-auth    :18080  GATEWAY_AUTH_NATIVE_ENABLED=true
gateway-legacy  :18090  GATEWAY_AUTH_NATIVE_ENABLED=false
identity        原生登录开启，facade 代理未迁移路径
backend         旧单体（Flyway、用户、MFA 绑定接口）
MySQL / Redis   一次性测试容器
```

`deploy/docker-compose.auth-test.yml` 是容器化编排（全部测试凭据为一次性
测试值）；`tools/run-auth-switch-local.sh` 用本地 jar + MySQL/Redis 容器
运行同一套冒烟测试。

## 运行

```bash
# 容器化（需要 Docker）
docker compose -f deploy/docker-compose.auth-test.yml up -d --build --wait
bash tools/auth-switch-smoke.sh

# 或本地进程（自动构建 jar、启动、断言、清理）
bash tools/run-auth-switch-local.sh
```

## 覆盖的断言

- identity 原生登录签发 access/refresh
- 未迁移的 `getUserInfo` 经 identity facade 回到旧单体
- refresh 轮换，旧 refresh 复用被拒绝
- logout 后 access/refresh 均被拉黑
- 通过 facade 完成 MFA 绑定，identity 返回 mfaToken，TOTP 验证后签发 token
- 关闭开关的 gateway 走旧单体登录
- 三服务使用相同 `JWT_SECRET`、`MFA_SECRET_KEY` 和 Redis

## 注意

- 测试环境显式打开两个开关；仓库默认仍为 false
- 测试凭据不可用于生产；生产启用清单见 `services/README.md`
- 容器编排中的镜像构建未在本次验证中完整执行（本地 jar 路径已验证）；
  首次执行 `--build` 需要能拉取 Maven/JRE 基础镜像
