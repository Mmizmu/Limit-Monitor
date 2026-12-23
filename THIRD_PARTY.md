# 第三方组件与许可

本项目原创部分的[版权说明](COPYRIGHT.md)不改变第三方组件原有许可。

| 组件 | 使用方式与许可 |
| --- | --- |
| [OpenAI Codex 0.179.0](https://github.com/openai/codex/tree/rust-v0.179.0/codex-rs) | 将登录和用量查询相关逻辑改写为 Kotlin，见 [Bridge.kt](app/src/main/java/com/personal/limitmonitor/Bridge.kt)。[Apache 2.0](app/src/main/assets/third_party/Codex-LICENSE.txt) · [NOTICE](app/src/main/assets/third_party/Codex-NOTICE.txt) · [Ratatui 归属声明](app/src/main/assets/third_party/Ratatui-LICENSE.txt)。新版 APK 不包含原可执行文件。 |
| [AndroidX DataStore Preferences Proto 1.1.7](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/datastore/) | 读取 1.0 的偏好数据。Apache 2.0，重打包的 Protocol Buffers 运行库见[许可证](app/src/main/assets/third_party/Protobuf-LICENSE.txt)。 |
| [Kotlin 2.2.21](https://github.com/JetBrains/kotlin/tree/v2.2.21) | 编译器与标准库，[许可及声明](https://github.com/JetBrains/kotlin/tree/v2.2.21/license)。 |
| [Gradle Wrapper 9.1.0](https://github.com/gradle/gradle/tree/v9.1.0) | 构建脚本及 Wrapper JAR，[许可](gradle/wrapper/LICENSE) · [声明](gradle/wrapper/NOTICE)。 |
| Android Gradle Plugin 8.13.2 | 构建工具，见 [Android 开源项目许可](https://source.android.com/docs/setup/about/licenses)。 |
| [JUnit 4.13.2](https://github.com/junit-team/junit4) | 仅测试使用，[Eclipse Public License 1.0](https://github.com/junit-team/junit4/blob/r4.13.2/LICENSE-junit.txt)。 |

详见[构建配置](app/build.gradle.kts)与[随包声明](app/src/main/assets/third_party/DEPENDENCIES.txt)。本表主要列出直接依赖。OpenAI、ChatGPT、Codex 等商标归相应权利人所有。第三方源码许可不代表对第三方服务访问方式的认可。
