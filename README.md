# Limit Monitor

一款独立开发的 Android 额度查看工具，使用 4×1 桌面组件展示五小时和每周两个窗口的剩余比例及重置时间。

**非官方项目。** 本项目由独立开发者维护，与 OpenAI 没有隶属关系，未获 OpenAI 赞助或背书。[下载正式版 APK](https://github.com/Mmizmu/Limit-Monitor/releases/tag/v1.0.0) · [隐私与安全说明](PRIVACY.md)。原创部分[保留版权](COPYRIGHT.md)，另见[第三方组件与许可](THIRD_PARTY.md)。

## 界面与刷新

- 圆环从 12 点起逆时针绘制。低于 30% 时显示橙色，低于 10% 时显示红色。缺失数据以短横线表示。
- 组件上点击圆环刷新，点击日期打开应用。组件默认不显示百分号，外观设置可切换。首页时间保留年份，组件采用 MM/dd HH:mm，时区为 Asia/Shanghai。
- 默认每 30 分钟安排后台任务，可选仅手动、其他间隔或仅 Wi-Fi。Android 可能延迟任务。重置时间到达时等待新读数，失败时保留最近数据并标记状态。

## 数据适用范围

项目通过 [Codex App Server](https://learn.chatgpt.com/docs/app-server) 的 account/rateLimits/read 查询窗口，只处理 plus 套餐、codex 额度组中长度为 300 和 10080 分钟的窗口。剩余百分比由 100 减去 usedPercent 得出，重置时间来自 resetsAt。它不查询 API 账单，也不能推算消息条数。

只有在账号适用[共享额度](https://help.openai.com/en/articles/20001625-understanding-chatgpt-and-codex-shared-usage-limits)且与官方用量页核对一致时，才可将这些数值理解为对应的共享额度。套餐规则、接口和登录方式可能变化。内置 Linux 客户端在 Android 上的运行属于实验性兼容方案。

## 授权与隐私

授权由客户端按[官方登录流程](https://learn.chatgpt.com/docs/auth)处理，授权范围可能超过只读额度。请在官方页面核对权限，不要分享一次性代码、登录链接、账号凭证或原始日志。遇到授权或刷新失败，请检查账号权限、网络和官方服务状态。

- 应用使用本机回环转发器连接 auth.openai.com 与 chatgpt.com 的 443 端口，不解密 TLS 流量。无需自行部署服务器。
- 会话持久化使用 Android Keystore 和 AES-GCM。客户端运行时会在应用私有 noBackup 目录使用解密的临时授权文件，正常结束时清除，异常退出后可能保留到下次启动。退出登录清理本地状态，远端授权需在官方账户管理页面撤销。
- Debug 版本可由已授权的调试电脑调试。请勿将个人账号凭证、密钥或包含用量的截图提交到仓库。

## 构建环境

仅支持 ARM64 真机，最低 Android 8，目标 Android 16。使用 JDK 25、SDK 36、Build-Tools 36.0.0、Gradle Wrapper 9.1.0、AGP 8.13.2 与 Kotlin 2.2.21。

仓库不含大型原生客户端。Windows 构建时，先检查并运行 [Restore-Client.ps1](Restore-Client.ps1)，从上游固定版本下载并校验 SHA-256。未恢复客户端时，登录与读取无法工作。

```powershell
.\Restore-Client.ps1
.\gradlew.bat testDebugUnitTest testReleaseUnitTest lintDebug lintRelease
.\gradlew.bat assembleDebug assembleRelease
```

本地 Gradle 构建的 Release 默认未签名。GitHub Releases 提供已签名的 APK，个人可免费下载安装。签名材料应独立保管，后续升级需使用相同应用 ID 和签名。Debug 与 Release 数据相互隔离，只有 Debug 含演示模式。

[兼容性与测试范围](TESTING.md)
