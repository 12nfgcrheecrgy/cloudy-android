# Cloudy Android

Cloudy 桌面版（Go + MyGo，自绘即时模式 UI）的 Android 重写版本：全 Kotlin + Jetpack Compose，个人自用起步。

## 状态

- **0.2.0（2026-12）**：对齐桌面稳定版 1.5.2。私信、一起听、歌曲百科、听歌记录/周报、云端上传、应用内更新、十段均衡器与分析页、歌词舞台与跟唱、十种播放页背景、歌词/迷你窗悬浮窗、应用图标切换、感谢墙等已落地；详见 `CHANGELOG.md`。
- 详细映射见 `docs/desktop-parity-1.5.2.md` 与 `PLAN.md`。
- 平台差异和暂缺项写在 `CHANGELOG.md` 的「Android 实现说明」：智能混音完全体 AI 模型尚未移植；听歌识曲已支持系统声音（Android 10+），本地音乐可通过「导入」播放 WMA/AIFF/DSD，播客可在本机用 Vosk 生成中文字幕。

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
  audio/          # DSP 音效链（十段均衡/环绕/混响）与实时分析
  data/listen/    # 听歌账本、周报与网易云听歌上报
  data/together/  # 一起听房间同步
  updates/        # 应用内更新检查、下载与安装
  diagnostics/    # 崩溃日志 crash.log
  ui/kit/         # 设置行、分段、选择器、弹层等桌面设计组件
  ui/components/  # 歌词舞台、播放页背景、歌曲菜单、评论等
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
桌面端来自：https://github.com/nya-owo/cloudy
