# Cloudy Android 重写计划

桌面版 Cloudy（Go + MyGo 自绘即时模式 UI，非测试代码约 8 万行）的 Android 重写：全 Kotlin + Jetpack Compose，先个人自用，架构预留公开发布。

## 0.2.0 — 对齐桌面稳定版 1.5.2（2026-12）

- 已做：见 `CHANGELOG.md`；私信、一起听、百科、听歌记录/周报、云端上传、应用内更新、批量操作和此前砍掉的音效/响度相关能力已进入 Android；新增分析页、歌词舞台、背景、悬浮歌词与迷你窗、应用图标、感谢墙与崩溃日志。
- 仍缺（详见 CHANGELOG 的 Android 实现说明）：智能混音完全体 AI 模型；平台专属能力按 Android 等价方式处理。听歌识曲已支持系统声音，本地音乐可通过导入播放 WMA/AIFF/DSD，播客可在本机用 Vosk 生成中文字幕。
- 功能矩阵：`docs/desktop-parity-1.5.2.md`。

## 技术选型

| 层 | 选择 |
|---|---|
| 语言/UI | Kotlin 2.1 + Jetpack Compose（Material 3） |
| 播放 | Media3 ExoPlayer + MediaSessionService |
| 网络 | OkHttp + kotlinx.serialization（eapi 加密为纯调用层，无拦截器改造） |
| 存储 | DataStore（设置）、文件（播放队列，原子写）、Room（M3 起的历史/下载/识曲） |
| 凭据 | Android Keystore + EncryptedSharedPreferences |
| 图片 | Coil |
| minSdk / target | 26 / 35 |

## 架构映射

- MyGo 每帧重建 + 主线程单写 → Compose 重组 + 单一 StateFlow 状态；所有状态变更在主线程
- goroutine + `a.post{}` → 协程 + `Dispatchers.Main`；代际计数器（playGen/accountGen/lyricsGen）原样保留，异步结果回来先比对再落库
- 桌面 jobQueue → 自建协程队列 + 文件持久化（M3）

## 里程碑

### M0 脚手架 ✅
Gradle 工程（AGP 8.8 / Kotlin 2.1 / Gradle 8.10.2）、Compose 主题（浅/深/跟随系统、主题色六选一、系统色 31+）、Navigation 骨架（首页/发现/搜索/我的 + 设置）、签名配置（keystore.properties 不入库）。

### M1 最小可听 ✅
- **API 层**：eapi 加密（AES-128-ECB/PKCS7、MD5 摘要、52 位设备 ID）、扫码登录全流程（unikey → 二维码 → 轮询 800/801/802/803）、Cookie 导入登录、我的歌单、歌单详情（权限合并）、播放地址（eapi + web 回退、无损降级）、歌词接口
- **播放**：Media3 MediaSessionService 后台播放；播放器仓库管理队列（URL 按需解析、代际防串）、进度轮询、暂停/离开时保存、杀进程重开恢复队列与进度
- **歌词**：LRC/YRC 解析移植（多时间戳、翻译合并 1.5s 就近、逐字时间、空行分节）、播放页滚动歌词 + 高亮
- **界面**：登录页（二维码 zxing 绘制 + Cookie 输入）、我的页（资料/歌单/退出）、歌单详情、播放页（封面/进度/控制/歌词）、迷你播放条

### M2 核心体验 ✅
搜索（含建议）、发现页（推荐歌单/排行榜）、专辑/歌手页、逐字歌词点亮、播放队列持久化完善、音质选择 UI、SimpleCache 边下边播。批量操作未做。

### M3 个人功能 ✅
每日推荐、私人 FM、最近播放、听歌排行、云盘（列表/删除/读取歌词）、下载（按歌手/专辑目录、标签写入用现成库）、本地音乐扫描（MP3/FLAC/M4A/WAV/OGG，不做 DSD/WMA/AIFF）、定时关闭、心动模式。

### M4 招牌特性 ✅
封面取色播放页、丝绸/烟雾背景（AGSL 33+，低版本降级）、律动歌词（逐字放大/火花）、听歌识曲（麦克风 + 前台服务，移植 `internal/recognition`）、桌面歌词悬浮窗。

### M5 打磨（进行中）
已做：音效（系统五段均衡六预设 + 低音增强）、淡入淡出、播客（热门电台/详情/节目播放）。未做：空间音频/混响移植、响度均衡、私信/评论/百科、应用内更新（待 Android 发布仓库）。

### 明确不做（v1）
托盘/任务栏缩略图/全局快捷键（桌面概念）、macOS 刘海、MCP 自动化、开机自启。

## 桌面功能 → Android 映射

| 桌面版 | Android 版 |
|---|---|
| keyring 存 cookie | Keystore + EncryptedSharedPreferences |
| settings.json + writeFileAtomic | DataStore / 文件原子写 |
| 托盘、任务栏缩略图 | MediaSession 通知 |
| 全局快捷键 | 线控/蓝牙按键 |
| 桌面歌词窗口 | 悬浮窗（SYSTEM_ALERT_WINDOW） |
| WASAPI 听歌识曲 | 麦克风识曲 |
| 应用内更新（稳定/预览） | GitHub Releases 检查 + APK 安装 |

## 测试策略

- data/netease：加密确定性 + 解密回环（EapiTest）、live 测试 LIVE 门控（M2 起）
- lyrics：以桌面版 Go 测试的期望值做 golden 对照（LyricsParserTest）
- player：队列/进度/恢复逻辑纯 Kotlin 单测
- UI：关键流程 Compose Test（有设备后）；视觉人眼对比桌面版
- CI：GitHub Actions 单测 + assembleDebug

## 风险与对策

1. eapi 风控参数失效：deviceID 持久化、全 API 封装一处，Live 测试门控
2. 行为漂移：以 Go 测试为 golden，逐包对齐
3. ExoPlayer 格式缺口：网易云流媒体只有 MP3/FLAC；本地砍掉 DSD/WMA/AIFF
4. 后台被杀：MediaSessionService 前台服务为标准做法；国产机保活不做特殊适配（自用）
5. 范围蔓延：严格 M0→M5，每阶段可独立交付
