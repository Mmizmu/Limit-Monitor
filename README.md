# Limit Monitor

用 Android 4×1 桌面组件查看 ChatGPT Plus 账号的五小时和每周额度。两个圆环显示剩余百分比，下面是各自的重置时间。独立开发，与 OpenAI 无隶属关系，未获其赞助或背书。

**[下载 v1.1.0 正式版 APK（108.6 kB）](https://github.com/Mmizmu/Limit-Monitor/releases/download/v1.1.0/Limit-Monitor-v1.1.0.apk)** · [版本说明和 SHA-256 校验文件](https://github.com/Mmizmu/Limit-Monitor/releases/tag/v1.1.0) · [隐私与安全](PRIVACY.md)

> 登录前请了解：应用沿用 Codex 的公开 OAuth 客户端标识，授权页面可能显示 **Codex**。Limit Monitor 没有独立注册的 OAuth 身份，授权范围可能超出只读额度。此直连方式的第三方分发支持尚未确认，接口可能变更或停止工作。请核对授权页面，仅在接受这些权限时继续。

## 安装和升级

1. 使用 Android 8.0 或更高版本。下载 APK 并对照校验文件核对 SHA-256。仅在信任来源时安装。
2. 已安装 v1.0.0 的用户可直接覆盖安装。请保留原应用及其数据。新版兼容旧版加密会话，首次启动会尝试导入刷新设置、组件外观和最近读数。如果授权已失效，需要重新登录。
3. 首次使用时点“立即刷新”，选择设备码或浏览器登录。仅在官方页面输入自己刚申请的设备码。请勿向任何人提供代码或凭证。
4. 从首页添加组件。点圆环刷新，点日期打开应用。系统可能延迟后台任务。

## 显示与设置

- 圆环从 12 点起逆时针绘制。低于 30% 默认显示橙色，低于 10% 显示红色。未知值显示为 `--`。
- 首页保留年份和百分号。组件时间为 `MM/dd HH:mm`，百分号默认关闭，可在外观设置中开启。时区为上海时间。
- 可选仅手动、每 15、30、60、120 分钟刷新，默认 30 分钟。支持仅 Wi-Fi。刷新失败时保留最近读数并标记状态。

## 数据范围和兼容性

v1.1.0 使用 Kotlin 直接查询用量，移除了完整的 Codex 可执行文件。应用只接受 Plus 返回的完整五小时和每周窗口，用 100 减去已用百分比得到剩余值，重置时间取自服务器。请核对你的[官方用量页](https://chatgpt.com/codex/settings/usage)。额度是否共享取决于账号。应用不显示 API 账单或可发送的消息条数。

## 本地构建

使用 Android SDK 36、Build-Tools 36.0.0、Gradle Wrapper 9.1.0、AGP 8.13.2 和 Kotlin 2.2.21。验证环境使用 JDK 25。已无需下载原生客户端。

```powershell
.\gradlew.bat :app:testReleaseUnitTest :app:lintRelease :app:assembleRelease
```

本地 Release 默认未签名。正式签名密钥不在仓库中。Debug 使用单独包名，包含本地演示选项。

[测试范围](TESTING.md) · [第三方许可](THIRD_PARTY.md) · [版权及使用范围](COPYRIGHT.md)

正式 APK 供个人免费下载和非商业使用。原创部分保留版权，源码公开展示，不额外授权再发布。
