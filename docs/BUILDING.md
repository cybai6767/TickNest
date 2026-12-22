# 在 Android Studio 中运行 TickNest｜时巢

从 [TickNest 仓库](https://github.com/cybai6767/TickNest) 获取源码。使用 Git 时可以运行以下命令。

```sh
git clone https://github.com/cybai6767/TickNest.git
```

1. 在 Android Studio 中选择 **File → Open**，打开包含 `settings.gradle.kts` 和 `gradlew` 的根目录。
2. 使用项目自带的 Gradle Wrapper。通过 SDK Manager 安装 Android SDK Platform 36 和 Platform Tools。首次同步需要联网下载依赖。
3. 等待 Gradle Sync 完成。项目的 [Gradle 守护进程配置](../gradle/gradle-daemon-jvm.properties) 指定 JDK 25，应用的 Java 编译目标为 17。
4. 选择 **app** 和 Android 8.0 或更高版本的设备，点击 **Run**。

## 验证改动

- 初次打开时，在 **设置 → 外观** 确认选中「跟随系统」。切换手机深浅色模式，检查应用是否同步。手动选定深色后重启应用，检查选择是否保留。
- 在 **设置 → 语言** 切到 English，然后在 **Settings → Language** 切回中文。检查统计页的日期、学习时长和科目名称。
- 点击设置底部的「在 GitHub 上查看时巢」，确认打开的是 `cybai6767/TickNest`。

只运行本地单元测试时，Windows 使用 `.\gradlew.bat :app:testDebugUnitTest`，macOS 或 Linux 使用 `./gradlew :app:testDebugUnitTest`。

## 项目标识

正式版应用 ID 为 `io.github.cybai6767.ticknest`，调试版「时巢 Dev」为 `io.github.cybai6767.ticknest.debug`。两个版本各自保存数据。Kotlin 命名空间仍为 `com.studytimer.app`。仓库中的 `docs/release/`、旧版商店更新记录及 F-Droid 草案保留自 Zaman，仅供追溯原项目的发行过程。

## 更新兼容性

调试版可以检查更新和查看更新日志。验证覆盖安装需要使用相同正式签名的两个版本，后者的 `versionCode` 必须更大。GitHub 正式 Release 使用 `vX.Y.Z` 标签，附件为 `TickNest-X.Y.Z.apk`，版本与 `versionName` 一致。应用核对 GitHub 返回的附件大小及 SHA-256 摘要，再检查包名、版本和签名。缺少可校验的附件时仅提供发布页入口。
