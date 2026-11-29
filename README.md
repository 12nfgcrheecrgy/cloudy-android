# Cloudy Android

Cloudy 桌面版（Go + MyGo，自绘即时模式 UI）的 Android 重写版本：全 Kotlin + Jetpack Compose，个人自用起步。

## 状态

- **M0 脚手架**：完成。
- **M1 最小可听**：完成。扫码登录/Cookie 导入、我的歌单、歌单详情、播放（Media3 后台播放 + 通知栏控制）、LRC 歌词、杀进程重开恢复队列与进度。
- **M2 核心体验**：完成。搜索（含建议）、发现页、专辑/歌手页、逐字歌词点亮、音质选择、流缓存边下边播。
- **M3 个人功能**：完成。每日推荐、最近播放、云盘、本地音乐、下载（带歌词/封面）、定时关闭。
- **M4 招牌特性**：完成。封面取色背景、Android 13+ 丝绸 shader、律动歌词、桌面歌词悬浮窗、随机/循环/队列、听歌识曲（麦克风指纹）。
- **M5 打磨**：按计划交付核心项。已做音效（均衡器 + 低音增强）、淡入淡出、播客；按计划砍项：私信/评论/歌曲百科、空间音频移植、响度均衡、应用内更新（待 Android 发布仓库）。
- 详细计划与逐包对应见 `PLAN.md`。

## 构建

需要 JDK 17 与 Android SDK（platform 35、build-tools 35.0.0）。首次安装 SDK（国内可用腾讯镜像）：

```sh
# cmdline-tools
curl -sSL -o cmdtools.zip https://mirrors.cloud.tencent.com/AndroidSDK/commandlinetools-linux-11076708_latest.zip
unzip -q cmdtools.zip -d ~/Android/Sdk/cmdline-tools
mv ~/Android/Sdk/cmdline-tools/cmdline-tools ~/Android/Sdk/cmdline-tools/latest

# 组件
SDK_TEST_BASE_URL=https://mirrors.cloud.tencent.com/AndroidSDK/ \
  ~/Android/Sdk/cmdline-tools/latest/bin/sdkmanager --sdk_root=$HOME/Android/Sdk \
  "platforms;android-35" "build-tools;35.0.0" "platform-tools"

# 依赖与 Gradle 分发走阿里云/腾讯镜像（已在工程里配好）
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 ./gradlew :app:assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`（debug 包名带 `.debug` 后缀，可与正式包共存）。

## 发布签名

`keystore.properties`（不入库）：

```properties
storeFile=release.keystore
storePassword=…
keyAlias=…
keyPassword=…
```

生成：

```sh
keytool -genkeypair -keystore release.keystore -alias cloudy -keyalg RSA -keysize 2048 -validity 10000
```

## 测试

```sh
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 ./gradlew :app:testDebugUnitTest
```

单测覆盖：eapi 加密格式（解密回环 + 摘要）、LRC/YRC 解析（对照桌面版 `internal/lyrics` 的测试预期）、设置映射。

## 结构

```
app/src/main/java/moe/cloudy/android/
  data/netease/   # API 层：eapi 加密、扫码登录、歌单、播放地址、歌词（对照桌面 internal/netease 移植）
  data/store/     # DataStore 设置
  player/         # Media3 后台播放服务 + 播放器仓库（队列、进度、恢复）
  lyrics/         # LRC/YRC 解析（对照桌面 internal/lyrics 移植）
  ui/             # Compose 页面：首页/发现/搜索/我的/设置/登录/歌单/播放
```

## 与桌面版的对应关系

| 桌面版 | Android 版 |
|---|---|
| keyring 存 MUSIC_U | Android Keystore + EncryptedSharedPreferences |
| settings.json | DataStore Preferences |
| 托盘/任务栏缩略图 | Media3 MediaSession 通知 |
| WASAPI 听歌识曲 | 麦克风识曲（M4） |
| 桌面歌词窗口 | 悬浮窗（M4） |

许可证与桌面版一致：AGPL-3.0。
