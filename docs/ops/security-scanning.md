# 安全扫描与端到端测试

## 1. 上传文件防护

上传入口 `POST /api/v1/files` 现在经过 `FileScanService`：

1. **扩展名白名单**：默认 `jpg,jpeg,png,gif,webp,pdf,doc,docx,xls,xlsx,csv,txt`，可用 `FILE_ALLOWED_EXTENSIONS` 覆盖。
2. **危险类型阻断**：`exe/dll/bat/cmd/sh/ps1/js/svg/html/jar/class/php/jsp` 等直接拒绝。
3. **魔数校验**：图片、PDF、Office 文件内容必须与扩展名一致，`txt/csv` 拒绝包含 NUL 字节的二进制内容。
4. **ClamAV（可选）**：配置 `CLAMAV_HOST`/`CLAMAV_PORT` 后通过 INSTREAM 扫描；扫描服务不可用时**拒绝上传**（fail-closed），不会静默放行。
5. **下载响应头**：`Content-Disposition: attachment`、`X-Content-Type-Options: nosniff`、`Content-Security-Policy: sandbox`。

配置：

```yaml
app:
  file:
    allowed-extensions: ${FILE_ALLOWED_EXTENSIONS:jpg,jpeg,png,gif,webp,pdf,doc,docx,xls,xlsx,csv,txt}
    clamav-host: ${CLAMAV_HOST:}
    clamav-port: ${CLAMAV_PORT:3310}
```

验证：`FileUploadSecurityTest` 覆盖 exe、伪造 png、svg、无扩展名拒绝，以及合法 png/txt 上传和下载头。

生产建议：单独部署 ClamAV 容器并配置 `CLAMAV_HOST`；文件目录不要与 Web 根目录重合。

## 2. 依赖与密钥扫描

`.github/workflows/security.yml` 使用 Trivy 对仓库做文件系统扫描：

- `vuln`：Maven/npm 依赖漏洞
- `secret`：误提交的密钥、Token
- `misconfig`：Docker/Compose 配置
- 仅阻断 `HIGH/CRITICAL` 且已有修复版本的漏洞；每周一自动跑一次

本地可复用：

```bash
docker run --rm -v "$PWD:/repo" aquasec/trivy:latest fs \
  --scanners vuln,secret,misconfig --severity HIGH,CRITICAL --ignore-unfixed /repo
```

2026-11-27 本地补充执行：

- `pnpm audit --registry=https://registry.npmjs.org --prod`：修复前 1 critical / 8 high；已清理模板演示用的 `xlsx`、`wangeditor`，升级 `vue-i18n` 11.4.14，并通过 pnpm overrides 固定 `minimist 1.2.8`、`follow-redirects 1.16.2`、`lodash 4.18.1`；复跑后 **0 high / 0 critical**（仅 4 个 low/moderate）。
- 同时把 `vite-plus`、`typescript-native-bridge` 从 `latest` 固定为当前版本，避免每次安装漂移。
- `osv-scanner 2.7.1` 扫描后端 Maven 依赖：修复前 8 critical / 7 high；已在 `pom.xml` 覆盖 Tomcat 10.1.59、Jackson 2.21.7、Netty 4.1.137.Final、log4j 2.25.5、commons-lang3 3.18.0、POI 5.4.0、commons-compress 1.27.1，复扫后仅剩 2 个 Spring Framework 6.2 SSE 漏洞（6.x 无修复版本）。
- 后端已升级 **Spring Boot 4.2 / Spring Framework 7.1 / Tomcat 11**，OSV 与 Trivy 复扫为 0 个高危漏洞，原 `.trivyignore.yaml` 例外已删除。
- 已完成 Jackson 3 迁移（ADR 0002），移除 `spring-boot-jackson2`；JJWT 与 WebAuthn4J 内部仍携带 Jackson 2.21.8 传递依赖，不参与 Spring MVC 序列化。
- 前端 OSV 扫描的 5 个 high 均来自构建/测试开发依赖；生产依赖 `pnpm audit --prod` 为 0 high / 0 critical。
- Trivy 本地执行因漏洞库 OCI 源在当前网络被拒绝而未能完成；CI 中由 GitHub 托管网络下载漏洞库后执行。
- CI 增加 CycloneDX SBOM 产物上传，以及后端/前端最终镜像的 Trivy image 扫描任务。
- 前端镜像升级为 `nginx:alpine`（1.31.10 / Alpine 3.24.4，固定 digest）并在构建时执行 `apk upgrade` 获取已修复的 Alpine 包；镜像以非 root 用户运行、监听 8080。

已知限制：Trivy 依赖漏洞库更新；SBOM 仅在 CI 产物中，不提交仓库；镜像扫描只覆盖 HIGH/CRITICAL 且有修复版本的漏洞。

## 3. 端到端测试（Playwright）

独立的 `e2e/` 工程，避免与前端依赖耦合：

```bash
cd e2e
pnpm install
# 本机已有 Chrome 时可跳过浏览器下载
PW_CHANNEL=chrome pnpm test
# CI / 无 Chrome 环境
pnpm install-browsers && pnpm test
```

默认访问 `http://localhost:9527`，可用 `E2E_BASE_URL` 覆盖；后端需运行在 `http://localhost:8080`。

当前用例（6 个）：

1. 登录进入工作台
2. 发票应收对账页面加载并下载 Excel 导出
3. 租户账单弹窗打开（含套餐、账期、生成账单）
4. 租户账单通过 UI 生成、收款并变为已支付
5. 临时用户启用 TOTP 后，UI 完成“密码 → 动态码 → 首页”登录
6. API 业务链路：客户 → 产品/仓库/入库 → 合同 → 出库 → 收款 → 完成 → 出库/收款凭证 → 提成

CI 的 `E2E smoke tests` 任务会启动 MySQL/Redis、后端与前端预览，安装 Chromium 后执行；失败时上传 `e2e/test-results` 与前后端日志。

已知限制：业务链路与账单用例会写入测试数据（客户/合同/租户等），应在独立测试库执行；文件上传病毒扫描与 WebAuthn 未纳入 E2E。
