# 山东宇硕化工有限公司 原生安卓端

Kotlin + Jetpack Compose 原生客户端，直接调用现有 `/api/v1` 接口，不加载 WebView。

## 已实现

- 首次启动配置服务器地址
- 账号密码登录、MFA 动态验证码、Token 自动刷新
- 首页经营概览（客户、合同、应收、逾期）
- 审批列表、通过/驳回
- 考勤状态、公司 Wi-Fi 判断、外勤打卡与理由、今日打卡记录
- 客户、合同、库存查询
- 新增客户、新增合同草稿
- 请假申请、我的请假记录、撤销待审批申请
- 应收列表与收款进度
- 经营分析：本月销售/采购/毛利/提成、账龄、低库存
- 通知中心、未读标记、全部已读
- 按角色权限控制首页入口和底部导航
- 我的信息、工资条、版本号、退出登录
- 钉钉风格蓝色主题、白色顶栏/底栏、首页工作台四列入口
- 应用内更新检查（服务端 `/api/v1/public/app-version/android`，下载地址由
  `APP_ANDROID_DOWNLOAD_URL` 配置）
- 客户附件：查看、上传、下载后调用系统应用打开
- 首页离线缓存：网络失败时显示最近一次经营概览并标注“离线缓存”
- 首页下拉刷新、通知未读角标；页面切换过渡动画
- Token 使用 Android Keystore（AES-GCM）加密存储；角色/权限本地缓存，冷启动不误判
- 并发 401 只刷新一次令牌；离线队列带幂等键，网络恢复后自动重放
- Release 包启用 R8 代码压缩与资源裁剪
- 后台未读通知轮询（WorkManager，15 分钟，本地通知；不是 APNs/FCM 推送）

## 权限

- `INTERNET`
- `POST_NOTIFICATIONS`（Android 13+，未读通知本地提醒）
- `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`
- `ACCESS_WIFI_STATE`
- `NEARBY_WIFI_DEVICES`（Android 13+）

安卓 12 起读取 Wi-Fi 名称/BSSID 需要定位权限；Android 13+ 还需要附近设备权限。

## 构建

GitHub Actions 手动触发 **Native Android** 工作流，产物：

```text
huagong-native-android-release
```

签名复用仓库 Secrets：

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

本地构建需要 JDK 17 和 Android SDK 35：

```bash
cd android-native
./gradlew assembleRelease
```

## 服务器地址

App 首次启动填写根地址，例如：

```text
http://59.110.41.207:8080
```

不要填写 `/api/v1`，客户端会自动拼接。
