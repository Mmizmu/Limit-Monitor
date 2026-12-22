# 第三方组件

下列组件适用各自的许可条款，项目的[版权声明](COPYRIGHT.md)不改变这些条款。

| 组件 | 来源与用途 | 许可与声明 |
| --- | --- | --- |
| Codex 0.179.0 | [OpenAI 发布页](https://github.com/openai/codex/releases/tag/rust-v0.179.0)，构建前由 Restore-Client.ps1 下载 ARM64 Linux musl 客户端并校验压缩包与程序文件 | [Apache 2.0 许可文本](app/src/main/assets/third_party/Codex-LICENSE.txt)及[上游 NOTICE](app/src/main/assets/third_party/Codex-NOTICE.txt)，含 Ratatui 归属说明 |
| Gradle Wrapper 9.1.0 | [Gradle](https://github.com/gradle/gradle/tree/v9.1.0)，仓库含启动脚本及 Wrapper JAR | [Gradle 许可文本](gradle/wrapper/LICENSE)及[随附声明](gradle/wrapper/NOTICE) |
| Kotlin 2.2.21 | [Kotlin](https://github.com/JetBrains/kotlin)，编译器插件与标准库 | [Apache 2.0 及随附声明](https://github.com/JetBrains/kotlin/tree/master/license) |
| Android Gradle Plugin、AndroidX、Compose、Material 3、DataStore、WorkManager | [Android 开源项目](https://source.android.com/docs/setup/about/licenses)与 [AndroidX](https://android.googlesource.com/platform/frameworks/support/)，构建工具及 Android 库 | 主要采用 Apache 2.0，具体以各构件的许可证和声明为准 |
| JUnit 4.13.2 | [JUnit 4](https://github.com/junit-team/junit4)，仅用于测试 | [Eclipse Public License 1.0](https://github.com/junit-team/junit4/blob/r4.13.2/LICENSE-junit.txt) |

直接依赖的版本见 [app/build.gradle.kts](app/build.gradle.kts)。源码树不含 Codex 可执行文件，Releases 的 APK 含上游原版客户端与运行时依赖。随包提供 [Ratatui MIT 许可](app/src/main/assets/third_party/Ratatui-LICENSE.txt)、[运行时依赖说明](app/src/main/assets/third_party/DEPENDENCIES.txt) 及上表所列的 Codex 许可与声明。本表列出主要直接依赖，未逐项审计所有传递依赖和客户端内嵌库。如需分发构建产物，应先取得原创部分的相应许可并单独核对所用版本的许可、声明和服务条款。

OpenAI、ChatGPT、Codex 等名称用于说明兼容性及依赖来源，相关商标归各自权利人所有。
