# Android 功能矩阵：对齐桌面版 Cloudy v1.5.2

桌面基准：tag `v1.5.2`（`8a22621`，2026-12-14）。状态列在每次阶段验收时更新。

## 播放与声音

| 桌面功能 | Android 实现位置 | 状态 |
|---|---|---|
| 音质选择（标准—超清母带） | `SettingsRepository`, 播放页 | 已有，需验证 |
| 歌曲过渡：关闭 / 淡入淡出 / 智能混音 | `player/TransitionEngine`，设置 | 待做 |
| 智能混音完全体（Beat This! / HTDemucs） | `automix` 推理与模型下载 | 待做 |
| 淡入淡出、手动切歌短淡出、静音跳过 | player | 部分 |
| 音量均衡（LUFS） | `analysis/Loudness` + 播放增益 | 待做 |
| 十段均衡器、九预设、8D/360、低音/声场/人声/混响 | `audio/PcmEffects` | 待做 |
| 智能音效 / 情绪调音 | `audio/AutoEffects` | 待做 |
| 高保真模式（桌面独占的 Android 等价） | player/设置 | 待做 |
| 副歌标记与跳到副歌 | `chorus` 分析、进度条 | 待做 |
| 无缝播放/缓冲与重试/慢网稳定性 | Media3 播放服务 | 已有，需加固 |
| 定时关闭 | `SleepTimer` | 已有 |
| 一起听房间禁用过渡、本地/播客规则 | `together`/player | 待做 |

## 歌词、正在播放与视觉

| 桌面功能 | Android 实现位置 | 状态 |
|---|---|---|
| LRC/YRC、翻译/音译 | `lyrics/LyricsParser` | 已有，需扩展 |
| 同时间戳双语 LRC 合并 | lyrics | 待做 |
| 本地 / 云盘增强 LRC/YRC 逐字 | lyrics | 待做 |
| AMLL TTML / 酷狗 KRC 逐字来源 | `lyrics/WordLyrics` | 待做 |
| 跟唱高亮（逐字、英文按词、长句跨行） | `ui/stage` | 原逐字高亮，待升级 |
| 整行亮起（原逐字高亮改名） | `ui/stage` | 待做 |
| 律动：流光/云阶/倾诉/尺素/心象/换景 | `ui/stage` | 仅简化版，待做 |
| 动画强度（平静/标准/混乱） | `ui/stage` | 待做 |
| 间奏三个点 | Now Playing | 待做 |
| 九种背景 + 隐现自定义 | `ui/backdrop` | 仅封面取色/丝绸，待做 |
| 评论抽屉覆盖歌词、添加到歌单、齿轮页签 | `PlayerScreen` | 部分 |
| 竖屏/横屏/平板布局 | `PlayerScreen` | 待做 |
| 桌面歌词完整面板与悬浮窗能力 | `FloatingLyricsService` | 基础已有，待做 |
| 迷你窗（Android 悬浮窗等价） | `MiniWindowService` | 待做 |
| 应用图标（云 C/渐变/纯色/猫/自定义） | 资源与设置 | 待做 |
| 字体按中文/英文/日文 | 主题 | 待做 |
| 背景图显示程度与模糊 | 主题/首页 | 部分 |
| 主题色跟随系统/封面、材质 | 主题 | 部分 |
| 性能：限帧、后台释放、低端降级 | player/ui | 待做 |

## 发现、资料库与搜索

| 桌面功能 | Android 实现位置 | 状态 |
|---|---|---|
| 台历式首页各模块（每日/风格/雷达/FM/周报）与排序隐藏 | `HomePage` | 部分 |
| 历史日推 | 首页/页面 | 待做 |
| 风格漫游（语种/心情/场景/曲风/随机） | `StyleRoamPage` | 待做 |
| 私人 FM、心动模式、12 雷达 | `RadioPage` 等 | 待做 |
| 听歌周报、听歌排行、听歌足迹 | `ListenPage` | 待做 |
| 搜索建议、全类型（含用户/播客）、原唱优先、清除 | `SearchPage` | 部分 |
| 专辑/歌手/歌单/榜单/播客/用户页与计数评论 | pages | 部分，待补齐 |
| 歌手最新/全部歌曲与总数 | `ArtistScreen` | 部分 |
| 歌单续播、拖动排序、批量增删、选歌搜索 | `PlaylistDetailScreen` | 部分 |
| 云盘上传/删除/歌词与队列 | `CloudPage`, `CloudUploadRepository` | 仅列表/删除 |
| 下载队列、目录与文件名模板、标签/封面/歌词 | `DownloadRepository` | 部分 |
| 本地音乐、标签、album artist、优先本地、DSD/WMA/AIFF | `LocalLibrary` | 待补齐 |
| 听歌识曲（系统声音、15 秒、VIP、续播、记录） | `recognition` | 基础已有 |
| 播客订阅、节目、评论、字幕/转写 | podcasts | 部分 |

## 社交、一起听与账号

| 桌面功能 | Android 实现位置 | 状态 |
|---|---|---|
| 一起听（建房/加入/同步/歌单/恢复） | `TogetherRepository`, 页面 | 待做 |
| 私信（会话、历史、文字、表情、分享卡片） | `PrivateMessages` | 待做 |
| 评论：精彩/最新、回复、点赞、复制、各页入口 | `CommentsSheet` | 部分 |
| 感谢/用户页、发私信入口 | `UserScreen` | 待做 |
| 歌曲百科（事实/制作人员/相似） | `WikiScreen` | 待做 |
| 网易云听歌记录上报 | `ListenLogRepository` | 待做 |
| 账号资料/会员与退出 | `MinePage` | 部分 |

## 平台与之前欠缺

| 项目 | Android 实现 | 状态 |
|---|---|---|
| 稳定/预览渠道、应用内更新（整包 APK） | `UpdateRepository` | 待做 |
| 关于、QQ 群、反馈、感谢墙分厅、诊断日志 | 设置/关于页 | 待做 |
| 崩溃日志 crash.log | `diagnostics/CrashLog` | 已加骨架 |
| 空间音频/混响/响度均衡（此前砍项） | 音效链 | 待做 |
| 私信 / 百科 / 完整评论（此前砍项） | 社交页面 | 待做 |
| 批量操作（此前未做） | 列表多选 | 待做 |
| 播客字幕/转写 | speech 移植 | 待做 |
| 文件打开意图、通知与权限、后台限制 | manifest/服务 | 待做 |

## 平台差异（不移植或等价）

- 托盘 / 任务栏缩略图 / macOS 刘海 / Dock / 全局快捷键 / 鼠标悬停 / 鼠标 Shift 连选：用 MediaSession 通知、媒体键、长按多选对应。
- 声卡独占 / 逐首采样率：Android 无公共独占 API，提供高保真模式与输出信息。
- 液态玻璃 / AMD 专用玻璃：用半透明表面 + RenderEffect/AGSL，低版本降级。
- 迷你窗/桌面歌词固定到所有窗口之下：Android 悬浮窗只能位于上层。
- 启动器任意自定义图标：系统限制，自定义图片用于应用内与通知。
- MCP、Discord 动态、增量更新：不移植。
- 1.5.5-preview 的音源插件架构：不在 v1.5.2，本次不做。
