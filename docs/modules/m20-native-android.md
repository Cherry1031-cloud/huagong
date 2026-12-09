# M20-01 原生安卓客户端

## 定位

老板和员工在离开电脑时使用的原生 Android App。数据全部来自现有 `/api/v1`
接口，不加载 WebView，也不单独维护业务数据。

代码目录：`android-native/`。

## 技术栈

- Kotlin 2.0
- Jetpack Compose + Material 3
- OkHttp + kotlinx.serialization
- 单 Activity，Compose 内部路由
- 签名复用仓库 Android Secrets

## 功能

- 首次启动配置服务器地址
- 账号密码登录、租户编码、MFA 动态验证码
- Access Token 过期自动用 Refresh Token 续期
- 首页经营概览：客户、合同、应收、逾期
- 审批：待审批/全部、审批详情与审批记录、通过/驳回
- 考勤：公司 Wi-Fi 判断、正常打卡、外勤打卡必填理由、今日记录
- 客户、合同、库存、应收查询
- 经营分析：本月销售/采购/毛利/提成、应收账龄、低库存
- 通知中心：未读数量、单条已读、全部已读
- 我的：个人信息、工资条、版本号、退出登录
- 按登录用户的角色/按钮权限隐藏首页入口和底部导航

## 权限映射

| 入口 | 后端权限 |
|---|---|
| 审批 | `approval:query` |
| 客户 | `crm:customer:query` |
| 合同 | `sal:contract:query` |
| 库存 | `inv:stock:query` |
| 应收 | `fin:receivable:query` |
| 考勤 / 我的 / 工资条 | 登录即可 |
| R_SUPER | 全部入口 |

租户管理员在网页端「角色管理 → 菜单权限」中勾选「移动端」下的菜单，
即可控制员工在 App / H5 中可见的功能。

## 构建

GitHub Actions 手动触发 `Native Android`，产物：

```text
huagong-native-android-release/app-release.apk
```

版本号取 CI 的 `run_number`，例如 `1.0.57`。

## 已知限制

- 只做查询与审批/打卡，不在 App 内录入合同、采购单等复杂单据
- 依赖 HTTP 时需允许明文流量；正式公网建议 HTTPS
- 没有离线缓存和消息推送

## 离线队列、崩溃上报与单据草稿（2026-12-09）

- 写操作（POST/PUT/DELETE，登录除外）网络失败时写入 `OfflineQueue`
  （SharedPreferences + kotlinx.serialization），首页显示待同步数量与最后错误，
  可“立即重试”；应用启动与点击重试时按顺序重放，网络仍不可用则保留并停止
- 崩溃上报：`CrashReporter` 捕获未处理异常，POST `/system/frontend-errors`，
  不接第三方
- 单据草稿页（首页“单据”）：采购订单、销售出库、费用报销最小录入，只建草稿
- 深色模式：按系统深色主题切换 Material3 darkColorScheme
- APK：`android-native/app/build/outputs/apk/release/app-release.apk`（1.0.0）

## 审批/发票附件与横向适配（2026-12-09）

- 审批详情弹窗加载 `APPROVAL` 类型附件并支持下载
- 新增“发票”页：发票列表、详情金额/状态、附件下载
- Compose 布局在横屏与系统字号缩放下按默认响应式布局显示
