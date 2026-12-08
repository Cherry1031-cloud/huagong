# 山东宇硕化工有限公司 跨平台 App 壳

目标：复用现有 Vue H5，在 **iPhone / Android / HarmonyOS** 上提供可安装 App，并通过原生桥读取 Wi-Fi SSID/BSSID 供考勤校验。

## 架构

```
Vue H5（frontend/）
   │  打包 dist 内置到壳（或加载生产 HTTPS 地址）
   ├── iOS：WKWebView（Capacitor）
   ├── Android：WebView（Capacitor）
   └── HarmonyOS NEXT：ArkTS Web 组件
          │
          └── window.HuagongApp.getWifiInfo() → { ssid, bssid }
```

- iOS/Android 使用 Capacitor 壳，共用一套原生插件接口
- HarmonyOS NEXT 不是 Android，需单独 ArkTS 壳；Web 页面与 JS 桥协议保持一致
- H5 在普通浏览器中无法读取 SSID/BSSID；`frontend/src/utils/native-app.ts` 检测不到桥时返回 `null`
- 后端校验顺序：BSSID → SSID → 办公网出口 IP；都未命中则打卡记为“外勤”，必须填写理由
- 服务端仍以 **IP + 原生上报信息** 双重校验，客户端上报不作为唯一依据

## JS 桥协议

页面调用：

```ts
window.HuagongApp.getWifiInfo()
// Promise<{ ssid?: string; bssid?: string }> 或 JSON 字符串
```

- 未授权、未连接 Wi-Fi 或读取失败时返回 `{}` 或 `null`
- 不提供持续扫描/定位，只在打卡时读取当前连接
- 页面在调用前会做 2.5 秒超时降级，不阻塞打卡流程

## 平台要求

### iOS

- Capability：Access WiFi Information
- `Info.plist`：`NSLocationWhenInUseUsageDescription`
- 使用 `NEHotspotNetwork.fetchCurrent`（需要定位权限；企业内部分发/上架审核需说明用途）
- App Store 审核可能要求解释 Wi-Fi 用途；企业内部可走 Apple Developer Enterprise 或 MDM 分发

### Android

- 权限：`ACCESS_FINE_LOCATION`；Android 13+ 增加 `NEARBY_WIFI_DEVICES`
- 需要开启系统定位服务，否则 SSID 可能返回 `<unknown ssid>`
- 使用 `WifiManager.getConnectionInfo()` 读取 SSID/BSSID
- 建议 targetSdk 35，处理权限拒绝与 Android 12+ 近似定位授权

### HarmonyOS NEXT

- ArkTS Web 组件加载 H5
- 权限：`ohos.permission.GET_WIFI_INFO`、定位权限（按系统版本要求）
- 使用 `@ohos.wifiManager` 的 `getLinkedInfo()` 读取 SSID/BSSID
- 通过 `javaScriptProxy` 注入 `HuagongApp.getWifiInfo`
- 需要 DevEco Studio 与华为 AGC 签名/上架

## 首次启动配置服务器

App 首次打开时会要求填写服务器地址（例如 `https://erp.example.com` 或
`http://192.168.1.10:8080`），保存后写入本地存储，后续直接进入登录页。
地址会自动补全 `/api/v1`，因此不需要重新打包就能切换服务器。

## 构建步骤（iOS/Android）

```bash
# 先在仓库根目录按 App 模式构建 H5（使用 hash 路由 + 生产 HTTPS API）
# 打包前修改 frontend/.env.app 中的 VITE_SERVICE_BASE_URL
cd frontend && pnpm exec vp build --mode app

cd ../app-shell
pnpm install
pnpm sync:web           # 复制 ../frontend/dist 到 www
pnpm cap:add:ios        # 首次
pnpm cap:add:android    # 首次
pnpm cap:sync           # 同步 Web 资源与原生依赖
pnpm cap:open:ios       # Xcode
pnpm cap:open:android   # Android Studio
```

HarmonyOS 壳在 DevEco Studio 中单独创建工程，Web 资源指向 `frontend/dist`，把 `harmony/WifiBridge.ets` 注册到 Web 组件。

## 原生插件参考

- [native-refs/android/WifiPlugin.kt](native-refs/android/WifiPlugin.kt)
- [native-refs/ios/WifiPlugin.swift](native-refs/ios/WifiPlugin.swift)
- [native-refs/harmony/WifiBridge.ets](native-refs/harmony/WifiBridge.ets)

Android/iOS 的 Capacitor 工程已生成，插件已注册到对应工程；HarmonyOS 工程需在 DevEco Studio 中创建后参考 `native-refs/harmony` 接入。

## 构建产物与上架

### Android

```bash
cd app-shell/android
./gradlew assembleDebug        # 调试 APK
./gradlew assembleRelease      # 自签名 release APK
./gradlew bundleRelease        # 上架 AAB（需签名配置）
```

发布签名使用环境变量（未设置时回退 debug 签名，仅供内部测试）：

| 变量 | 说明 |
|---|---|
| `ANDROID_KEYSTORE_PATH` | keystore 文件路径 |
| `ANDROID_KEYSTORE_PASSWORD` | keystore 密码 |
| `ANDROID_KEY_ALIAS` | key alias |
| `ANDROID_KEY_PASSWORD` | key 密码 |

GitHub Actions 使用同名 Secrets：`ANDROID_KEYSTORE_BASE64`（keystore 的 base64）、
`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`。

本地自签名 keystore 生成：

```bash
keytool -genkeypair -v -keystore huagong-release.jks -alias huagong \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Huagong CRM, O=Huagong, C=CN"
```

> keystore 和密码不要提交到仓库；丢失后新包无法覆盖安装旧包。当前开发环境已生成
> `.secrets/huagong-release.jks`（已被 `.gitignore` 忽略），请自行备份。

- 国内分发：华为应用市场、小米/OPPO/vivo 应用商店、应用宝；海外 Google Play
- 需要开发者账号、隐私政策、应用截图、权限用途说明

### iOS

- 使用 Xcode 打开 `app-shell/ios/App/App.xcworkspace`
- 在 Signing & Capabilities 选择 Team，确认 Access WiFi Information capability
- Archive 后在 App Store Connect 创建版本，TestFlight 内测，再提交审核
- 需要 Apple Developer Program、证书、Provisioning Profile、隐私说明（Wi-Fi/定位用途）
- 企业内部可使用 Apple Developer Enterprise 或 MDM 分发

### HarmonyOS

- 用 DevEco Studio 创建 HarmonyOS NEXT 工程，Web 组件加载 `frontend/dist`（app 模式）
- 注册 `harmony/WifiBridge.ets` 为 `javaScriptProxy`，申请 Wi-Fi/定位权限
- 在 AppGallery Connect 创建应用、配置签名证书与隐私声明，提交华为应用市场审核

### CI

`.github/workflows/mobile.yml`（手动触发）会构建：

- Android debug APK
- iOS 模拟器 `.app`（未签名）

iOS IPA、Android release AAB 和 HarmonyOS 安装包的签名需要各自的开发者账号与证书，无法在本仓库内自动完成。

## 安全与合规

- 只读取当前 Wi-Fi，不采集周围 AP 列表，不做持续定位
- 首次使用前在 App 内提示用途并申请权限；拒绝后仍可使用外勤打卡（需理由）
- SSID/BSSID 仅用于考勤校验，服务端保存最近一次打卡的网络标识用于审计
- 不上传通讯录、照片、IMEI 等无关信息

## 当前限制

- 本仓库在 Windows 环境，无法在本机编译 iOS/HarmonyOS；需要 macOS + Xcode / DevEco Studio
- Android/iOS 壳与原生插件尚未接入 CI（需要签名证书与设备农场）
- 上架前需完成真机兼容性、权限拒绝、企业 MDM 分发验证
