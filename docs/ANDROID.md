# 肥鱼 FlowChat Android App

Android 版把 Python、FastAPI 和前端一起放进 APK。用户安装后直接打开即可，不需要在手机上安装 Python、Termux，也不依赖电脑持续运行。

## 下载

[下载肥鱼 FlowChat 0.6.2 Android APK](https://github.com/Icy-Lunar/FeiYu-FlowChat/releases/download/v0.6.2/FeiYu-FlowChat-0.6.2-debug.apk)

- 发布文件：`FeiYu-FlowChat-0.6.2-debug.apk`
- 文件大小：约 40.65 MB
- SHA-256：`401630166882D1A6ADB78D37FED6BDBD90D70605CE487E34DFF11AA85787B349`

> 0.6.1 在部分小米 Android 17 设备上可能启动闪退。0.6.2 已修复系统栏初始化时机问题，请勿继续安装 0.6.1。

校验文件可以确认下载过程中没有损坏。Windows PowerShell 可运行：

```powershell
Get-FileHash .\FeiYu-FlowChat-0.6.2-debug.apk -Algorithm SHA256
```

输出应与上面的 SHA-256 完全一致。

## 在手机上安装

1. 使用安卓手机浏览器打开下载链接并保存 APK；
2. 点击下载完成通知，或在“文件/下载”中找到 APK；
3. 如果系统提示“禁止安装未知应用”，只为当前浏览器或文件管理器开启一次“允许来自此来源的应用”；
4. 返回安装页面，点击“安装”；
5. 安装完成后打开“肥鱼 FlowChat”，等待“正在启动本地对话库”结束。

Debug APK 是使用 Android 调试证书签名的侧载包。系统显示“未知开发者”或 Play Protect 复核提示属于侧载应用的常见安全提示；请只从本仓库 Release 下载，并在安装前核对 SHA-256。后续版本若签名发生变化，系统可能要求先备份数据、卸载旧版再安装。

首次进入后，导入和阅读 DeepSeek 对话不需要 API Key。需要继续对话时：

1. 打开“连接模型”，点击“打开 DeepSeek 创建 Key”；
2. 在系统浏览器创建并复制 Key；
3. 返回 App，点击“从剪贴板粘贴”，再点击“保存并开始使用”。

DeepSeek API 会按服务商规则计费。卸载或更换签名版本前，请先在“数据保全中心”创建完整备份并保存到系统“下载”目录。

## 运行结构

```text
Android App
├─ Chaquopy 内置 CPython 3.13
│  └─ FastAPI：http://127.0.0.1:8765
├─ WebView：只显示上述回环地址
├─ App 私有目录：对话、附件、版本、配置
└─ 独立私有文件：API Key（不进入归档或备份）
```

外部链接不会在本地 WebView 中打开。DeepSeek 开放平台和官方文档会交给系统浏览器；用户复制 Key 并返回 App 后，点击“从剪贴板粘贴”即可。

## 兼容范围

- Android 7.0 / API 24 或更高版本；
- 真机架构：`arm64-v8a`；
- 模拟器架构：`x86_64`；
- 首个移动端包面向 Android。iOS 需要单独的 Python 运行时、签名和分发工程，本版本不伪装成已支持。

## 开发者构建：GitHub Actions

仓库中的 `.github/workflows/android-apk.yml` 会完成以下工作：

1. 在 Python 3.13 + Pydantic v1 环境运行全部测试；
2. 安装 Java 17 与 Gradle 8.9；
3. 构建 Android Debug APK；
4. 上传 `feiyu-flowchat-android-debug` 构建产物。

在 GitHub 仓库打开 **Actions → Android APK → Run workflow**，等待完成后下载产物并解压，即可得到 `app-debug.apk`。Debug APK 适合内部测试和侧载；公开发布前应配置自己的 release 签名。

## 开发者构建：Android Studio

以下依赖只用于从源码构建 APK，安装和使用已经发布的 APK 不需要 JDK、Gradle 或 Android Studio。

准备：

- Android Studio；
- JDK 17（项目当前 Android Gradle Plugin 的已验证构建运行时，不会替换用户电脑上的其他 JDK）；
- Android SDK 35。

步骤：

1. 在 Android Studio 中打开 `mobile/android`；
2. 等待 Gradle 同步和 Python 依赖下载完成；
3. 连接 Android 手机或启动模拟器；
4. 点击 **Run**，或使用 **Build → Build APK(s)**。

如果已安装 Gradle 8.9，也可以运行：

```powershell
Set-Location mobile\android
gradle --no-daemon :app:assembleDebug
```

APK 输出位置：

```text
mobile/android/app/build/outputs/apk/debug/app-debug.apk
```

## 为什么使用 Pydantic v1 兼容层

桌面端继续使用 Pydantic v2。Pydantic v2 依赖原生的 `pydantic-core`，当前 Chaquopy Android 软件包索引没有对应的官方 wheel，因此 Android 构建固定使用 `pydantic==1.10.24` 和仍支持它的 `fastapi==0.118.3`。

`app/pydantic_compat.py` 只提供本项目需要的方法和验证器映射，保证桌面端与 Android 使用同一份模型和归档格式。CI 会在 Android 依赖组合下重复运行测试，防止兼容层悄悄失效。

参考：

- [Chaquopy Android 配置与内置 Python](https://chaquo.com/chaquopy/doc/current/android.html)
- [Chaquopy 版本兼容表](https://chaquo.com/chaquopy/doc/current/versions.html)
- [FastAPI 的 Pydantic v1/v2 兼容说明](https://fastapi.tiangolo.com/how-to/migrate-from-pydantic-v1-to-pydantic-v2/)
- [Android 回环地址网络安全配置](https://developer.android.com/privacy-and-security/security-config)

## 数据与安全

- `flowchat-data/` 和 `flowchat-secrets.json` 位于 Android App 私有目录；
- `flowchat-secrets.json` 被 Android 系统备份规则明确排除；
- FlowChat 自己创建的 ZIP 备份也不会包含 Key；
- WebView 禁止文件协议访问，不暴露 JavaScript Interface；
- WebView 只保留回环地址，外部网页交给系统浏览器；
- WebView 根容器应用系统栏、屏幕开孔和键盘安全间距，避免状态栏、灵动岛、手势条或三键导航覆盖操作控件；
- Key 从剪贴板进入页面时使用安全的 JavaScript 字符串编码，不写入 URL 或日志。

卸载 App 会删除私有目录。卸载前应先在“数据保全中心”创建完整备份并下载到系统“下载”目录。

## 常见问题

### 第一次打开较慢

首次启动需要加载内置 Python 和依赖，通常比后续启动慢。页面会一直显示“正在启动本地对话库”，不会出现空白 WebView。

### 安装 0.6.1 后打开即闪退

这是 0.6.1 在部分厂商 Android 17 系统上的已知问题：Activity 创建界面前过早访问了系统栏控制器。请下载 0.6.2 并直接覆盖安装；使用同一调试签名覆盖安装不会清除现有归档和设置。

### 显示本地服务启动失败

先彻底关闭并重新打开 App。仍然失败时，在 Android Studio 的 Logcat 中筛选 `python.stderr`，把异常堆栈附到 Issue；不要附带 API Key 或私有对话。

### 安装时提示“应用未安装”

先确认系统为 Android 7.0 或更高版本，并检查设备是否还有足够空间。如果手机上已有使用不同签名安装的同名 App，先在旧 App 的“数据保全中心”导出备份，再卸载旧版并重新安装。

### 状态栏、灵动岛或底部导航仍覆盖按钮

先确认安装的是 0.6.2 或更高版本，再从最近任务中彻底关闭并重新打开 App。0.6.2 会在 Android 15 及以上读取状态栏、屏幕开孔、手势导航、三键导航和输入法安全区；旋转屏幕或切换导航方式后也会重新计算。若个别厂商仍未正确上报安全区，请提交手机型号、Android 版本、导航方式和不含隐私信息的截图。

### 浏览器无法直接打开 APK

进入仓库的 [v0.6.2 Release 页面](https://github.com/Icy-Lunar/FeiYu-FlowChat/releases/tag/v0.6.2)，在 Assets 中点击 `FeiYu-FlowChat-0.6.2-debug.apk`。微信等内置浏览器可能阻止 APK 下载，此时选择“在系统浏览器中打开”。

### 为什么 APK 比普通网页壳大

APK 同时包含 Python 解释器、FastAPI 依赖和两种 CPU 架构。发布时可以通过 Android App Bundle 按架构拆分，减少单台设备的下载体积。
