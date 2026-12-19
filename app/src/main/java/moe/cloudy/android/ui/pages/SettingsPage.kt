package moe.cloudy.android.ui.pages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.store.Settings
import moe.cloudy.android.data.store.homeModuleName
import moe.cloudy.android.ui.kit.ActionControl
import moe.cloudy.android.ui.kit.ChoiceControl
import moe.cloudy.android.ui.kit.EmptyState
import moe.cloudy.android.ui.kit.KitPage
import moe.cloudy.android.ui.kit.NavRow
import moe.cloudy.android.ui.kit.SegmentedControl
import moe.cloudy.android.ui.kit.SettingRow
import moe.cloudy.android.ui.kit.SettingSection
import moe.cloudy.android.ui.kit.SettingsColumn
import moe.cloudy.android.ui.kit.SwitchControl
import moe.cloudy.android.ui.kit.WarnLine
import moe.cloudy.android.ui.theme.Accent
import moe.cloudy.android.ui.theme.Appearance

/** The stream levels, from the lowest, with the names the settings show. */
private val LevelEntries = listOf(
    "standard" to "标准",
    "higher" to "较高",
    "exhigh" to "极高",
    "lossless" to "无损",
    "hires" to "Hi-Res",
    "jymaster" to "超清母带",
)

private fun levelLabel(level: String): String =
    LevelEntries.firstOrNull { it.first == level }?.second ?: "极高"

private val EffectPresets = listOf(
    "original" to "原声",
    "pop" to "流行",
    "rock" to "摇滚",
    "jazz" to "爵士",
    "classical" to "古典",
    "electronic" to "电子",
    "smart" to "智能音效",
    "mood" to "情绪调音",
    "8d" to "8D 环绕",
    "360" to "360° 环绕",
)

private val TransitionChoices = listOf(
    "off" to "关闭",
    "fade" to "淡入淡出",
    "smart" to "智能混音",
)

private val MotionChoices = listOf(
    "full" to "全部",
    "lite" to "减少",
    "off" to "关闭",
)

private val MaterialChoices = listOf(
    "solid" to "纯色",
    "translucent" to "半透明",
    "glass" to "玻璃感",
)

private val DesktopLyricFontChoices = listOf(
    "default" to "默认",
    "serif" to "衬线",
    "mono" to "等宽",
)

private val DesktopLyricColorChoices = listOf(
    "auto" to "白色",
    "white" to "纯白",
    "black" to "黑色",
    "accent" to "主题色",
)

private val BackdropChoices = listOf(
    "" to "封面取色",
    "smoke" to "烟雾",
    "silk" to "丝绸",
    "latent" to "隐现",
    "bokeh" to "光斑",
    "aurora" to "极光",
    "stars" to "星空",
    "deep" to "深海",
    "ripple" to "波纹",
    "moon" to "月夜",
)

private val AppIconChoices = listOf(
    "cloud-c" to "云 C",
    "gradient" to "渐变",
    "solid" to "纯色",
    "cat" to "暹罗猫",
    "custom" to "自己的图片",
)

private val FontChoices = listOf("system" to "系统", "serif" to "衬线", "monospace" to "等宽")

private val LyricStyleChoices = listOf(
    "flow" to "流光",
    "cloud" to "云阶",
    "confide" to "倾诉",
    "chisu" to "尺素",
    "mind" to "心象",
    "scene" to "换景",
)

private val IntensityChoices = listOf("calm" to "平静", "standard" to "标准", "chaos" to "混乱")

private val AlignChoices = listOf("left" to "靠左", "center" to "居中", "right" to "靠右")

private val DesktopLyricStyles = listOf(
    "outline" to "白字描边",
    "plain" to "无背景",
    "shadow" to "阴影",
)

private enum class SettingsPage { HOME, PLAYBACK, SOUND, APPEARANCE, LYRICS, HOME_MODULES, DOWNLOAD, ABOUT }

@Composable
fun SettingsPage(app: CloudyApp, onBack: () -> Unit, onOpenThanks: () -> Unit = {}) {
    val settings = app.settings
    val current by settings.settings.collectAsStateWithLifecycle(initialValue = Settings())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var page by remember { mutableStateOf(SettingsPage.HOME) }
    val goHome = { page = SettingsPage.HOME }

    val pickBackground = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val file = java.io.File(context.filesDir, "home-background.img")
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("打不开图片")
                }.isSuccess
            }
            if (ok) settings.setBackground(file.absolutePath)
            else Toast.makeText(context, "图片保存失败", Toast.LENGTH_SHORT).show()
        }
    }

    when (page) {
        SettingsPage.HOME -> SettingsHome(
            current = current,
            app = app,
            onBack = onBack,
            onOpen = { page = it },
        )
        SettingsPage.PLAYBACK -> KitPage("播放", onBack = goHome) { padding ->
            SettingsColumn(Modifier.padding(padding)) {
                PlaybackSettings(current, settings, app, scope)
            }
        }
        SettingsPage.SOUND -> KitPage("音效", onBack = goHome) { padding ->
            SettingsColumn(Modifier.padding(padding)) {
                SoundSettings(current, settings, scope)
            }
        }
        SettingsPage.APPEARANCE -> KitPage("外观", onBack = goHome) { padding ->
            SettingsColumn(Modifier.padding(padding)) {
                AppearanceSettings(current, settings, scope, context, pickBackground)
            }
        }
        SettingsPage.LYRICS -> KitPage("歌词与正在播放", onBack = goHome) { padding ->
            SettingsColumn(Modifier.padding(padding)) {
                LyricsSettings(current, settings, scope)
            }
        }
        SettingsPage.HOME_MODULES -> KitPage("首页与侧栏", onBack = goHome) { padding ->
            SettingsColumn(Modifier.padding(padding)) {
                HomeModulesSettings(current, settings, scope)
            }
        }
        SettingsPage.DOWNLOAD -> KitPage("下载与缓存", onBack = goHome) { padding ->
            SettingsColumn(Modifier.padding(padding)) {
                DownloadSettings(current, settings, scope)
            }
        }
        SettingsPage.ABOUT -> KitPage("关于", onBack = goHome) { padding ->
            SettingsColumn(Modifier.padding(padding)) {
                AboutSettings(app, current, settings, scope, context, onOpenThanks)
            }
        }
    }
}

@Composable
private fun SettingsHome(
    current: Settings,
    app: CloudyApp,
    onBack: () -> Unit,
    onOpen: (SettingsPage) -> Unit,
) {
    val sleepMinutes by app.sleepTimer.minutes.collectAsStateWithLifecycle()
    KitPage("设置", onBack = onBack) { padding ->
        SettingsColumn(Modifier.padding(padding)) {
            SettingSection("听歌")
            NavRow("播放", levelLabel(current.level), "音质、切歌方式、歌曲过渡、音量均衡和听歌记录") {
                onOpen(SettingsPage.PLAYBACK)
            }
            NavRow("音效", EffectPresets.firstOrNull { it.first == current.effectsPreset }?.second ?: "原声",
                "均衡器、环绕、混响与智能/情绪调音") { onOpen(SettingsPage.SOUND) }
            NavRow("歌词与正在播放", LyricStyleChoices.firstOrNull { it.first == current.lyricStyle }?.second ?: "流光",
                "跟唱、逐字歌词、桌面歌词和迷你窗") { onOpen(SettingsPage.LYRICS) }

            SettingSection("界面")
            NavRow("外观", MaterialChoices.firstOrNull { it.first == current.material }?.second ?: "纯色",
                "明暗、主题色、背景图片、字体和应用图标") { onOpen(SettingsPage.APPEARANCE) }
            NavRow("首页与侧栏", "${current.homeOrder.size - current.homeHidden.size} 个模块",
                "首页有哪些模块、按什么顺序") { onOpen(SettingsPage.HOME_MODULES) }

            SettingSection("文件")
            NavRow("下载与缓存", current.downloadFolder, "下载音质、目录、文件名和缓存上限") {
                onOpen(SettingsPage.DOWNLOAD)
            }

            SettingSection("关于与更新")
            NavRow("关于") { onOpen(SettingsPage.ABOUT) }
            NavRow("定时关闭", if (sleepMinutes == 0) "未开启" else "$sleepMinutes 分钟后暂停") {
                onOpen(SettingsPage.PLAYBACK)
            }
        }
    }
}

@Composable
private fun PlaybackSettings(
    current: Settings,
    settings: moe.cloudy.android.data.store.SettingsRepository,
    app: CloudyApp,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    SettingSection("音质与声音")
    SettingRow("播放音质", "标准到超清母带；需要会员的音质会显示会员标记") {
        ChoiceControl(
            value = levelLabel(current.level),
            options = LevelEntries.map { it.second },
            onChoose = { i -> scope.launch { settings.setLevel(LevelEntries[i].first) } },
        )
    }
    SettingRow("单击歌曲时", "替换列表，或只插入到当前列表的下一首") {
        SegmentedControl(
            options = listOf("替换列表", "插播"),
            selected = if (current.clickAdds) 1 else 0,
            onChange = { i -> scope.launch { settings.setClickAdds(i == 1) } },
        )
    }
    SettingRow("歌曲过渡", "关闭、淡入淡出，或先分析节拍和调性的智能混音") {
        ChoiceControl(
            value = TransitionChoices.first { it.first == current.transition }.second,
            options = TransitionChoices.map { it.second },
            onChoose = { i -> scope.launch { settings.setTransition(TransitionChoices[i].first) } },
        )
    }
    if (current.transition == "fade") {
        SettingRow("淡入淡出时长", "切歌时重叠淡化的秒数") {
            ChoiceControl(
                value = "${current.crossfadeSec} 秒",
                options = listOf(2, 3, 5, 8, 10).map { "$it 秒" },
                onChoose = { i -> scope.launch { settings.setCrossfadeSec(listOf(2, 3, 5, 8, 10)[i]) } },
            )
        }
    }
    if (current.transition == "smart") {
        WarnLine("Android 版暂未提供完全体 AI 模型与鼓点加花，这里使用基础过渡")
    }
    SettingRow("音量均衡", "按每首歌的响度调整音量，幅度不会盖过歌本身") {
        SwitchControl(current.normalize) { scope.launch { settings.setNormalize(it) } }
    }
    SettingRow("高保真播放", "关闭音效与响度均衡；Android 不提供声卡独占") {
        SwitchControl(current.highFidelity) { scope.launch { settings.setHighFidelity(it) } }
    }
    SettingRow("在进度条上标出副歌", "正在播放的歌曲可在菜单里跳到副歌") {
        SwitchControl(current.chorusMarks) { scope.launch { settings.setChorusMarks(it) } }
    }
    SettingRow("计入网易云听歌记录", "使用网易云客户端相同的上报方式；可能影响听歌脚印和周报", ) {
        SwitchControl(current.scrobble) { scope.launch { settings.setScrobble(it) } }
    }
    SettingSection("定时关闭")
    val chosen by app.sleepTimer.minutes.collectAsStateWithLifecycle()
    SettingRow("定时关闭", "时间到后暂停播放") {
        ChoiceControl(
            value = if (chosen == 0) "未开启" else "$chosen 分钟后暂停",
            options = listOf("未开启", "15 分钟", "30 分钟", "1 小时", "2 小时"),
            onChoose = { i ->
                val minutes = listOf(0, 15, 30, 60, 120)[i]
                if (minutes == 0) app.sleepTimer.cancel() else app.sleepTimer.start(minutes)
            },
        )
    }
}

@Composable
private fun SoundSettings(
    current: Settings,
    settings: moe.cloudy.android.data.store.SettingsRepository,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    SettingSection("音效")
    SettingRow("音效", "均衡器、环绕与混响会作用于播放的声音") {
        SwitchControl(current.effectsOn) { scope.launch { settings.setEffectsOn(it) } }
    }
    if (current.effectsOn) {
        SettingRow("预设") {
            ChoiceControl(
                value = EffectPresets.firstOrNull { it.first == current.effectsPreset }?.second ?: "原声",
                options = EffectPresets.map { it.second },
                onChoose = { i -> scope.launch { settings.setEffectsPreset(EffectPresets[i].first) } },
            )
        }
        if (current.effectsPreset == "smart" || current.effectsPreset == "mood") {
            WarnLine("智能音效按曲风调音，情绪调音按歌曲情绪和歌词调音；缺少标签时会从歌词或声音判断")
        }
        SettingSection("均衡器", "十段，低到高，-12 到 +12 dB")
        var bands by remember(current.eqBands) { mutableStateOf(current.eqBands) }
        val names = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
        names.forEachIndexed { index, name ->
            SettingRow("$name Hz") {
                Slider(
                    value = (bands.getOrElse(index) { 0 }).toFloat(),
                    onValueChange = { v ->
                        bands = bands.toMutableList().also { it[index] = v.toInt() }
                    },
                    onValueChangeFinished = { scope.launch { settings.setEqBands(bands) } },
                    valueRange = -12f..12f,
                    modifier = Modifier.width(190.dp),
                )
            }
        }
        SettingRow("低音增强") {
            var local by remember(current.bassDb) { mutableStateOf(current.bassDb.toFloat()) }
            Slider(
                value = local,
                onValueChange = { local = it },
                onValueChangeFinished = { scope.launch { settings.setBassDb(local.toInt()) } },
                valueRange = 0f..12f,
                modifier = Modifier.width(190.dp),
            )
        }
        SettingSection("环绕与空间")
        SettingRow("环绕方式") {
            val choices = listOf("off" to "关闭", "8d" to "8D 环绕", "360" to "360°")
            ChoiceControl(
                value = choices.firstOrNull { it.first == current.spatial }?.second ?: "关闭",
                options = choices.map { it.second },
                onChoose = { i -> scope.launch { settings.setSpatial(choices[i].first) } },
            )
        }
        if (current.spatial == "8d") {
            SliderSetting("环绕速度", current.orbit, 0f..1f, { "${(it * 100).toInt()}%" }) {
                scope.launch { settings.setOrbit(it) }
            }
        }
        SliderSetting("声场", current.soundstage, 0f..1f, { "${(it * 100).toInt()}%" }) {
            scope.launch { settings.setSoundstage(it) }
        }
        SliderSetting("人声", current.vocal, 0f..1f, { "${(it * 100).toInt()}%" }) {
            scope.launch { settings.setVocal(it) }
        }
        SliderSetting("混响", current.room, 0f..1f, { "${(it * 100).toInt()}%" }) {
            scope.launch { settings.setRoom(it) }
        }
        SliderSetting("增益", current.preamp, -12f..12f, { "${it.toInt()} dB" }) {
            scope.launch { settings.setPreamp(it) }
        }
    }
}

@Composable
private fun SliderSetting(
    name: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    label: (Float) -> String,
    onChange: suspend (Float) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var local by remember(value) { mutableStateOf(value) }
    SettingRow(name) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = local,
                onValueChange = { local = it },
                onValueChangeFinished = { scope.launch { onChange(local) } },
                valueRange = range,
                modifier = Modifier.width(170.dp),
            )
            Text(label(local), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 4.dp))
        }
    }
}

@Composable
private fun AppearanceSettings(
    current: Settings,
    settings: moe.cloudy.android.data.store.SettingsRepository,
    scope: kotlinx.coroutines.CoroutineScope,
    context: Context,
    pickBackground: androidx.activity.result.ActivityResultLauncher<String>,
) {
    SettingSection("主题")
    SettingRow("外观") {
        SegmentedControl(
            options = listOf("浅色", "深色", "跟随系统"),
            selected = when (current.appearance) {
                Appearance.LIGHT -> 0
                Appearance.DARK -> 1
                Appearance.SYSTEM -> 2
            },
            onChange = { i ->
                scope.launch {
                    settings.setAppearance(
                        listOf(Appearance.LIGHT, Appearance.DARK, Appearance.SYSTEM)[i],
                    )
                }
            },
        )
    }
    SettingRow("主题色", "内置颜色，或跟随系统；也可让播放页跟随封面") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Accent.entries.forEach { accent ->
                val selected = current.accent == accent
                val swatch = when (accent) {
                    Accent.SYSTEM -> MaterialTheme.colorScheme.surfaceVariant
                    else -> Color(accent.color)
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .then(
                            if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            else Modifier,
                        )
                        .clickable { scope.launch { settings.setAccent(accent) } },
                )
            }
        }
    }
    SettingRow("颜色跟随封面", "播放页和部分页面底色从当前封面取色") {
        SwitchControl(current.colorFollowCover) { scope.launch { settings.setColorFollowCover(it) } }
    }
    SettingRow("材质", "纯色或半透明表面；Android 上不做窗外模糊") {
        ChoiceControl(
            value = MaterialChoices.firstOrNull { it.first == current.material }?.second ?: "纯色",
            options = MaterialChoices.map { it.second },
            onChoose = { i -> scope.launch { settings.setMaterial(MaterialChoices[i].first) } },
        )
    }
    SettingSection("播放页背景")
    SettingRow("背景") {
        ChoiceControl(
            value = BackdropChoices.firstOrNull { it.first == current.backdrop }?.second ?: "封面取色",
            options = BackdropChoices.map { it.second },
            onChoose = { i -> scope.launch { settings.setBackdrop(BackdropChoices[i].first) } },
        )
    }
    if (current.backdrop == "latent") {
        SliderSetting("像素大小", current.latentPixel.toFloat(), 2f..16f, { "${it.toInt()}" }) {
            scope.launch { settings.setLatentPixel(it.toInt()) }
        }
        SliderSetting("流速", current.latentSpeed, 0f..1f, { "${(it * 100).toInt()}%" }) {
            scope.launch { settings.setLatentSpeed(it) }
        }
        SliderSetting("扭曲", current.latentWarp, 0f..1f, { "${(it * 100).toInt()}%" }) {
            scope.launch { settings.setLatentWarp(it) }
        }
    }
    SettingSection("背景图片")
    SettingRow("主页背景图", "自己的图片放在首页后面") {
        Row {
            ActionControl(if (current.background.isEmpty()) "选择图片" else "更换") { pickBackground.launch("image/*") }
            if (current.background.isNotEmpty()) {
                ActionControl("清除", danger = true) { scope.launch { settings.setBackground("") } }
            }
        }
    }
    if (current.background.isNotEmpty()) {
        SliderSetting("显示程度", current.backgroundOpacity, 0f..1f, { "${(it * 100).toInt()}%" }) {
            scope.launch { settings.setBackgroundOpacity(it) }
        }
        SettingRow("模糊") { SwitchControl(current.backgroundBlur) { scope.launch { settings.setBackgroundBlur(it) } } }
    }
    SettingSection("应用图标与文字")
    SettingRow("应用图标", "桌面版可把自己的图片当作启动器图标；Android 只支持内置图标，自己的图片用于应用内") {
        ChoiceControl(
            value = AppIconChoices.firstOrNull { it.first == current.appIcon }?.second ?: "云 C",
            options = AppIconChoices.map { it.second },
            onChoose = { i ->
                val id = AppIconChoices[i].first
                if (id == "custom") {
                    Toast.makeText(context, "Android 启动器不支持任意图片图标，已保留当前图标", Toast.LENGTH_LONG).show()
                } else {
                    scope.launch { settings.setAppIcon(id) }
                }
            },
        )
    }
    SettingRow("中文字体", "播放页歌词里的中文；界面文字统一使用这一字体") {
        FontChoice(current.fontZh, settings, scope, settings::setFontZh)
    }
    SettingRow("英文字体", "播放页歌词里的英文；系统 / 衬线 / 等宽") {
        FontChoice(current.fontEn, settings, scope, settings::setFontEn)
    }
    SettingRow("日文字体", "播放页歌词里的日文假名；系统 / 衬线 / 等宽") {
        FontChoice(current.fontJa, settings, scope, settings::setFontJa)
    }
    SettingSection("动效")
    SettingRow("动效强度", "减少或关闭面板、封面和歌词动画；系统省电模式也会减少动画") {
        ChoiceControl(
            value = MotionChoices.firstOrNull { it.first == current.motion }?.second ?: "全部",
            options = MotionChoices.map { it.second },
            onChoose = { i -> scope.launch { settings.setMotion(MotionChoices[i].first) } },
        )
    }
    SettingRow("省电模式", "关闭动态背景、玻璃与大量动画") {
        SwitchControl(current.powerSave) { scope.launch { settings.setPowerSave(it) } }
    }
}

@Composable
private fun FontChoice(
    value: String,
    settings: moe.cloudy.android.data.store.SettingsRepository,
    scope: kotlinx.coroutines.CoroutineScope,
    set: suspend (String) -> Unit,
) {
    ChoiceControl(
        value = FontChoices.firstOrNull { it.first == value }?.second ?: "系统",
        options = FontChoices.map { it.second },
        onChoose = { i -> scope.launch { set(FontChoices[i].first) } },
    )
}

@Composable
private fun LyricsSettings(
    current: Settings,
    settings: moe.cloudy.android.data.store.SettingsRepository,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    SettingSection("正在播放")
    SettingRow("律动样式", "流光、云阶、倾诉、尺素、心象、换景") {
        ChoiceControl(
            value = LyricStyleChoices.firstOrNull { it.first == current.lyricStyle }?.second ?: "流光",
            options = LyricStyleChoices.map { it.second },
            onChoose = { i -> scope.launch { settings.setLyricStyle(LyricStyleChoices[i].first) } },
        )
    }
    SettingRow("动画强度", "所有律动样式通用") {
        ChoiceControl(
            value = IntensityChoices.firstOrNull { it.first == current.stageIntensity }?.second ?: "标准",
            options = IntensityChoices.map { it.second },
            onChoose = { i -> scope.launch { settings.setStageIntensity(IntensityChoices[i].first) } },
        )
    }
    SettingRow("跟唱高亮", "当前句从左到右平滑亮起，英文按词亮；播放页和桌面歌词各有一项") {
        SwitchControl(current.karaokeSweep) { scope.launch { settings.setKaraokeSweep(it) } }
    }
    SettingRow("整行亮起", "保持原逐字高亮，整句一起换色；默认关闭") {
        SwitchControl(current.lineBright) { scope.launch { settings.setLineBright(it) } }
    }
    SettingRow("显示翻译") { SwitchControl(current.showTranslation) { scope.launch { settings.setShowTranslation(it) } } }
    SettingRow("显示音译") { SwitchControl(current.showRoman) { scope.launch { settings.setShowRoman(it) } } }
    SettingRow("其他来源逐字歌词", "网易云没有逐字歌词时，尝试 AMLL TTML 和酷狗 KRC") {
        SwitchControl(current.wordLyricsOther) { scope.launch { settings.setWordLyricsOther(it) } }
    }
    SettingSection("桌面歌词")
    SliderSetting("歌词大小", current.desktopLyricsSize.toFloat(), 50f..150f, { "${it.toInt()}%" }) {
        scope.launch { settings.setDesktopLyricsSize(it.toInt()) }
    }
    SliderSetting("不透明度", current.desktopLyricsOpacity, 0.2f..1f, { "${(it * 100).toInt()}%" }) {
        scope.launch { settings.setDesktopLyricsOpacity(it) }
    }
    SettingRow("对齐方式") {
        ChoiceControl(
            value = AlignChoices.firstOrNull { it.first == current.desktopLyricsAlign }?.second ?: "居中",
            options = AlignChoices.map { it.second },
            onChoose = { i -> scope.launch { settings.setDesktopLyricsAlign(AlignChoices[i].first) } },
        )
    }
    SettingRow("歌词样式") {
        ChoiceControl(
            value = DesktopLyricStyles.firstOrNull { it.first == current.desktopLyricsStyle }?.second ?: "白字描边",
            options = DesktopLyricStyles.map { it.second },
            onChoose = { i -> scope.launch { settings.setDesktopLyricsStyle(DesktopLyricStyles[i].first) } },
        )
    }
    SettingRow("竖排") { SwitchControl(current.desktopLyricsVertical) { scope.launch { settings.setDesktopLyricsVertical(it) } } }
    SettingRow("锁定（鼠标穿透）", "锁定后不能拖动；在这个设置里关闭即可解锁") {
        SwitchControl(current.desktopLyricsLocked) { scope.launch { settings.setDesktopLyricsLocked(it) } }
    }
    SettingRow("字体") {
        ChoiceControl(
            value = DesktopLyricFontChoices.firstOrNull { it.first == current.desktopLyricsFont }?.second ?: "默认",
            options = DesktopLyricFontChoices.map { it.second },
            onChoose = { i -> scope.launch { settings.setDesktopLyricsFont(DesktopLyricFontChoices[i].first) } },
        )
    }
    SettingRow("颜色") {
        ChoiceControl(
            value = DesktopLyricColorChoices.firstOrNull { it.first == current.desktopLyricsColor }?.second ?: "白色",
            options = DesktopLyricColorChoices.map { it.second },
            onChoose = { i -> scope.launch { settings.setDesktopLyricsColor(DesktopLyricColorChoices[i].first) } },
        )
    }
    SettingSection("迷你窗")
    SettingRow("固定在桌面", "显示悬浮迷你播放器；Android 悬浮窗位于其他应用之上") {
        SwitchControl(current.miniWindowShown) { scope.launch { settings.setMiniWindowShown(it) } }
    }
    SettingRow("锁定位置和大小") { SwitchControl(current.miniWindowLocked) { scope.launch { settings.setMiniWindowLocked(it) } } }
    SettingRow("唱片转动") { SwitchControl(current.miniWindowRecord) { scope.launch { settings.setMiniWindowRecord(it) } } }
    SettingRow("封面模式", "去掉底部遮罩，歌词直接显示在封面上") {
        SwitchControl(current.miniWindowCoverOnly) { scope.launch { settings.setMiniWindowCoverOnly(it) } }
    }
}

@Composable
private fun HomeModulesSettings(
    current: Settings,
    settings: moe.cloudy.android.data.store.SettingsRepository,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    SettingSection("首页模块", "列表顺序就是首页顺序；关掉就不再显示")
    current.homeOrder.forEachIndexed { index, id ->
        SettingRow(homeModuleName(id)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ActionControl("上移", enabled = index > 0) {
                    if (index > 0) {
                        val order = current.homeOrder.toMutableList()
                        order.removeAt(index)
                        order.add(index - 1, id)
                        scope.launch { settings.setHomeOrder(order) }
                    }
                }
                ActionControl("下移", enabled = index < current.homeOrder.lastIndex) {
                    if (index < current.homeOrder.lastIndex) {
                        val order = current.homeOrder.toMutableList()
                        order.removeAt(index)
                        order.add(index + 1, id)
                        scope.launch { settings.setHomeOrder(order) }
                    }
                }
                SwitchControl(id !in current.homeHidden) { shown ->
                    val hidden = if (shown) current.homeHidden - id else current.homeHidden + id
                    scope.launch { settings.setHomeHidden(hidden) }
                }
            }
        }
    }
    if (current.homeHidden.isNotEmpty()) {
        NavRow("恢复全部模块", "重新显示所有首页模块") {
            scope.launch { settings.setHomeHidden(emptySet()) }
        }
    }
}

@Composable
private fun DownloadSettings(
    current: Settings,
    settings: moe.cloudy.android.data.store.SettingsRepository,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    var dialog by remember { mutableStateOf<String?>(null) }
    SettingSection("下载")
    SettingRow("下载音质") {
        ChoiceControl(
            value = levelLabel(current.downloadLevel),
            options = LevelEntries.map { it.second },
            onChoose = { i -> scope.launch { settings.setDownloadLevel(LevelEntries[i].first) } },
        )
    }
    SettingRow("下载文件夹", "保存下载歌曲的文件夹名") {
        ActionControl(current.downloadFolder) { dialog = "download-folder" }
    }
    SettingRow("文件名", "可用 {artist} {title} {album} {track}，空项会自动去掉") {
        ActionControl(current.downloadName) { dialog = "download-name" }
    }
    SettingSection("缓存")
    SettingRow("歌曲缓存上限", "流媒体听过就留一份，再次播放不用等") {
        ChoiceControl(
            value = "${current.cacheLimitMb} MB",
            options = listOf(256, 512, 1024, 2048, 4096, 8192).map { "$it MB" },
            onChoose = { i -> scope.launch { settings.setCacheLimitMb(listOf(256, 512, 1024, 2048, 4096, 8192)[i]) } },
        )
    }
    SettingSection("本地音乐")
    SettingRow("优先播放本地同名歌曲", "本地存在时用本地文件，减少等待与流量") {
        SwitchControl(current.preferLocal) { scope.launch { settings.setPreferLocal(it) } }
    }
    if (dialog != null) {
        var text by remember(dialog) {
            mutableStateOf(if (dialog == "download-folder") current.downloadFolder else current.downloadName)
        }
        AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(if (dialog == "download-folder") "下载文件夹" else "文件名模板") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        if (dialog == "download-folder") settings.setDownloadFolder(text.trim().ifEmpty { "Cloudy" })
                        else settings.setDownloadName(text.trim().ifEmpty { "{artist} - {title}" })
                    }
                    dialog = null
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun AboutSettings(
    app: CloudyApp,
    current: Settings,
    settings: moe.cloudy.android.data.store.SettingsRepository,
    scope: kotlinx.coroutines.CoroutineScope,
    context: Context,
    onOpenThanks: () -> Unit,
) {
    val version = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "?"
    }
    var checking by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<moe.cloudy.android.updates.UpdateInfo?>(null) }
    var showUpdate by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var apk by remember { mutableStateOf<java.io.File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var repoDialog by remember { mutableStateOf(false) }
    var repoText by remember { mutableStateOf(current.updateRepo) }
    var showLog by remember { mutableStateOf(false) }
    var logText by remember { mutableStateOf("") }
    SettingSection("Cloudy")
    SettingRow("版本", "当前安装的应用版本") { Text(version, style = MaterialTheme.typography.bodyMedium) }
    SettingRow("检查更新", "稳定版更新慢；预览版最早拿到新功能") {
        ActionControl(if (checking) "检查中…" else "检查更新", enabled = !checking) {
            checking = true
            error = null
            scope.launch {
                runCatching { app.updates.check(current.updateRepo, current.updateChannel) }
                    .onSuccess { info ->
                        if (info == null) {
                            Toast.makeText(context, "已是最新版本（$version）", Toast.LENGTH_SHORT).show()
                        } else {
                            update = info
                            apk = null
                            progress = 0f
                            showUpdate = true
                        }
                    }
                    .onFailure {
                        error = it.message ?: "更新检查失败"
                        Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                    }
                checking = false
            }
        }
    }
    error?.let { WarnLine(it) }
    SettingRow("更新渠道") {
        ChoiceControl(
            value = if (current.updateChannel == "preview") "预览版" else "稳定版",
            options = listOf("稳定版", "预览版"),
            onChoose = { i -> scope.launch { settings.setUpdateChannel(if (i == 1) "preview" else "stable") } },
        )
    }
    SettingRow("提醒新版本") { SwitchControl(current.updateChecks) { scope.launch { settings.setUpdateChecks(it) } } }
    SettingRow("下载后自动安装", "检查到更新时先询问，安装前再确认") {
        SwitchControl(current.autoInstall) { scope.launch { settings.setAutoInstall(it) } }
    }
    SettingRow("更新源", "GitHub 上 Android 发布仓库的 owner/repo；为空时显示未配置") {
        ActionControl(current.updateRepo.ifEmpty { "未配置" }) {
            repoText = current.updateRepo
            repoDialog = true
        }
    }
    SettingSection("交流与反馈")
    SettingRow("QQ 交流群", "聊使用、问题和新功能的群：573579446") {
        ActionControl("复制") {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("QQ 交流群", "573579446"))
            Toast.makeText(context, "已复制 QQ 交流群号", Toast.LENGTH_SHORT).show()
        }
    }
    SettingRow("写反馈", "带日志反馈问题和建议") {
        ActionControl("反馈") {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/nya-owo/cloudy/issues"))
            runCatching { context.startActivity(intent) }
                .onFailure { Toast.makeText(context, "没有可用的浏览器", Toast.LENGTH_SHORT).show() }
        }
    }
    SettingRow("诊断日志", "crash.log 记录闪退时的错误；反馈问题时可以一起复制给作者") {
        ActionControl("查看") {
            logText = moe.cloudy.android.diagnostics.CrashLog.read(context).ifEmpty { "没有崩溃日志。" }
            showLog = true
        }
    }
    SettingRow("感谢", "感谢支持 Cloudy 的朋友们") {
        ActionControl("查看") { onOpenThanks() }
    }

    if (repoDialog) {
        AlertDialog(
            onDismissRequest = { repoDialog = false },
            title = { Text("更新源") },
            text = {
                OutlinedTextField(
                    value = repoText,
                    onValueChange = { repoText = it },
                    label = { Text("owner/repo") },
                    placeholder = { Text("例如 your-name/cloudy-android") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { settings.setUpdateRepo(repoText.trim()) }
                    repoDialog = false
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { repoDialog = false }) { Text("取消") } },
        )
    }
    if (showLog) {
        AlertDialog(
            onDismissRequest = { showLog = false },
            title = { Text("诊断日志") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(logText, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Cloudy 诊断日志", logText))
                    Toast.makeText(context, "已复制诊断日志", Toast.LENGTH_SHORT).show()
                    showLog = false
                }) { Text("复制") }
            },
            dismissButton = { TextButton(onClick = { showLog = false }) { Text("关闭") } },
        )
    }
    update?.let { info ->
        if (showUpdate) {
            AlertDialog(
                onDismissRequest = { if (!downloading) showUpdate = false },
                title = { Text("发现新版本 ${info.tag}") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        if (info.prerelease) {
                            Text("预览版", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                        }
                        Text(info.notes.ifEmpty { "这个版本没有写更新说明。" }, style = MaterialTheme.typography.bodySmall)
                        if (downloading) {
                            Text("正在下载 ${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                        }
                        if (apk != null) {
                            Text("已下载，可以安装。", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !downloading,
                        onClick = {
                            val file = apk
                            if (file != null) {
                                if (!app.updates.canInstall()) {
                                    context.startActivity(app.updates.installPermissionIntent())
                                    Toast.makeText(context, "请允许安装未知应用，然后再点安装", Toast.LENGTH_LONG).show()
                                } else {
                                    runCatching { app.updates.install(file) }
                                        .onFailure { Toast.makeText(context, "无法打开安装程序", Toast.LENGTH_SHORT).show() }
                                    showUpdate = false
                                }
                            } else {
                                downloading = true
                                progress = 0f
                                scope.launch {
                                    runCatching {
                                        app.updates.download(info) { p ->
                                            Handler(Looper.getMainLooper()).post { progress = p }
                                        }
                                    }.onSuccess {
                                        apk = it
                                        if (current.autoInstall) {
                                            if (app.updates.canInstall()) {
                                                runCatching { app.updates.install(it) }
                                                showUpdate = false
                                            } else {
                                                context.startActivity(app.updates.installPermissionIntent())
                                            }
                                        }
                                    }.onFailure {
                                        error = it.message ?: "下载失败"
                                        Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                                    }
                                    downloading = false
                                }
                            }
                        },
                    ) { Text(if (apk != null) "安装" else "下载并安装") }
                },
                dismissButton = {
                    TextButton(enabled = !downloading, onClick = { showUpdate = false }) { Text("稍后") }
                },
            )
        }
    }
}
