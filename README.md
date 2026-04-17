# SDKCollectorLab

用于手工验证 SDK 采集行为的 Android 测试工具工程。当前项目目标是先保证：

- Android Studio 可正常 Sync
- Gradle 可正常构建
- 可生成并安装 `debug APK`
- 可执行本地 JVM 单元测试

当前默认接入的是 `FakeSdkCollector`，便于先验证调用流程、日志记录和结果展示。

## 本地环境要求

- JDK: `17`
- Android Studio: 建议使用较新的稳定版
- Android SDK:
  - `compileSdk = 35`
  - `targetSdk = 35`
  - `minSdk = 24`

如果本机没有 JDK 17，`Android Studio Sync`、`./gradlew test`、`./gradlew assembleDebug` 都不会成功。

## 工程关键配置

- Gradle Wrapper: `8.9`
- Android Gradle Plugin: `8.7.3`
- Kotlin: `2.0.21`
- Compose:
  - 已启用 `buildFeatures.compose = true`
  - 使用 `org.jetbrains.kotlin.plugin.compose`
  - 当前不再额外写 `composeOptions.kotlinCompilerExtensionVersion`

## Android Studio 中如何 Sync

1. 打开 Android Studio。
2. 选择 `Open`。
3. 选择项目根目录 `SDKCollectorLab`。
4. 如果 Android Studio 提示选择 JDK，指定为 `JDK 17`。
5. 等待右上角 `Gradle Sync` 完成。

如果 Sync 失败，优先检查：

- `Gradle JDK` 是否为 `17`
- Android SDK Platform `35` 是否已安装
- 网络是否可访问 Gradle / Google Maven / Maven Central

## 如何执行本地测试

项目根目录下执行：

```bash
./gradlew test
```

这会执行 `app/src/test/` 下的 JVM 单元测试。

## 如何构建 Debug APK

项目根目录下执行：

```bash
./gradlew assembleDebug
```

构建成功后，APK 输出路径为：

```text
app/build/outputs/apk/debug/app-debug.apk
```

绝对路径示例：

```text
/Users/pengcheng/SDKCollectorLab/app/build/outputs/apk/debug/app-debug.apk
```

## 如何安装到 Android 手机

方式一：Android Studio

1. 手机打开开发者选项与 USB 调试。
2. USB 连接电脑。
3. 在 Android Studio 中选择设备。
4. 直接运行 `app` 模块。

方式二：ADB

先确认设备已连接：

```bash
adb devices
```

然后安装：

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

如果设备上已安装旧版本，`-r` 会直接覆盖安装。

方式三：无 `adb` 环境时手动安装

适用于没有开发环境、只需要自己在 Android 手机上做测试的人。

先确认 APK 已经构建完成：

```text
/Users/pengcheng/SDKCollectorLab/app/build/outputs/apk/debug/app-debug.apk
```

然后任选一种方式把 APK 传到手机：

1. 数据线传文件
2. 微信 / QQ 文件传输
3. 邮件附件发送到手机
4. 网盘上传后在手机下载
5. Mac 的 AirDrop 或其他近场传输工具

推荐最简单的做法：

1. 在电脑上找到 `app-debug.apk`
2. 把它发送到手机
3. 在手机上打开“文件管理”“下载”“微信文件”或对应接收位置
4. 点击 `app-debug.apk`
5. 按提示执行安装

如果手机提示“禁止安装未知应用”或“无法安装此类应用”，按下面处理：

1. 在弹窗里点击“设置”
2. 给当前来源开启安装权限
3. 常见来源包括：
   - 文件管理
   - 浏览器
   - 微信
   - QQ
   - 邮件客户端
4. 返回后重新点击 APK 安装

常见问题：

- 提示“安装被阻止”
  - 需要允许当前应用来源安装未知应用
- 提示“解析软件包时出现问题”
  - 重新传输 APK，避免文件损坏
  - 确认下载完整，没有被聊天工具自动改名或压缩
- 提示“应用未安装”
  - 手机上可能已有冲突版本，先卸载旧版本再安装
  - 也可能是系统版本过低；当前项目 `minSdk = 24`，Android 7.0 以下无法安装
- 点击 APK 没反应
  - 换一个文件管理器或从“下载”目录重新打开

给非开发测试同学的最短操作：

1. 让开发者把 `app-debug.apk` 发给你
2. 在手机里找到这个文件
3. 点击安装
4. 如果被系统拦截，就开启“允许此来源安装应用”
5. 安装完成后直接从桌面打开 `SDK Collector Lab`

## 最短验证流程

在项目根目录执行：

```bash
./gradlew test
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## 最短命令清单

```bash
cd /Users/pengcheng/SDKCollectorLab
./gradlew test
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## 当前说明

- 这次收尾只处理“可编译、可安装、可验证”相关内容，没有继续扩功能，也没有新增页面。
- SDK 替换入口仍在 `sdk/` 目录下，当前交付默认使用 `FakeSdkCollector`。
