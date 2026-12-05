package moe.cloudy.android.ui.pages

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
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
import moe.cloudy.android.data.store.Settings
import moe.cloudy.android.data.store.SettingsRepository
import moe.cloudy.android.data.store.homeModuleName
import moe.cloudy.android.player.SleepTimer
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

/** One settings row: its name and one control, the desktop settings design. */
@Composable
private fun SettingRow(name: String, control: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(name, style = MaterialTheme.typography.bodyLarge)
        control()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPage(settings: SettingsRepository, sleepTimer: SleepTimer, onBack: () -> Unit) {
    val current by settings.settings.collectAsStateWithLifecycle(initialValue = Settings())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // A picture of the listener's own goes in the app's files, so that it
    // stays after the picker's permission is gone.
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
            if (ok) {
                settings.setBackground(file.absolutePath)
            } else {
                Toast.makeText(context, "图片保存失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Text(
                "界面",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )

            SettingRow("外观") {
                SingleChoiceSegmentedButtonRow {
                    val options = listOf(
                        Appearance.LIGHT to "浅色",
                        Appearance.DARK to "深色",
                        Appearance.SYSTEM to "跟随系统",
                    )
                    options.forEachIndexed { index, (appearance, label) ->
                        SegmentedButton(
                            selected = current.appearance == appearance,
                            onClick = { scope.launch { settings.setAppearance(appearance) } },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = options.size,
                            ),
                        ) {
                            Text(label)
                        }
                    }
                }
            }

            SettingRow("主界面背景") {
                Row {
                    androidx.compose.material3.TextButton(
                        onClick = { pickBackground.launch("image/*") },
                    ) {
                        Text(if (current.background.isEmpty()) "选择图片" else "更换")
                    }
                    if (current.background.isNotEmpty()) {
                        androidx.compose.material3.TextButton(
                            onClick = { scope.launch { settings.setBackground("") } },
                        ) {
                            Text("清除")
                        }
                    }
                }
            }

            SettingRow("音质") {
                var expanded by remember { mutableStateOf(false) }
                Box {
                    androidx.compose.material3.TextButton(onClick = { expanded = true }) {
                        Text(levelLabel(current.level))
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        LevelEntries.forEach { (id, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    scope.launch { settings.setLevel(id) }
                                    expanded = false
                                },
                            )
                        }
                    }
                }
            }

            SettingRow("音效") {
                Switch(
                    checked = current.effectsOn,
                    onCheckedChange = { scope.launch { settings.setEffectsOn(it) } },
                )
            }
            if (current.effectsOn) {
                SettingRow("均衡器") {
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        androidx.compose.material3.TextButton(onClick = { expanded = true }) {
                            Text(moe.cloudy.android.audio.AudioEffects.PRESET_NAMES.getOrElse(current.effectPreset) { "原声" })
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            moe.cloudy.android.audio.AudioEffects.PRESET_NAMES.forEachIndexed { index, name ->
                                DropdownMenuItem(
                                    text = { Text(name) },
                                    onClick = {
                                        scope.launch { settings.setEffectPreset(index) }
                                        expanded = false
                                    },
                                )
                            }
                        }
                    }
                }
                SettingRow("低音增强") {
                    var local by remember { mutableStateOf(current.bassDb.coerceIn(0, 12).toFloat()) }
                    androidx.compose.runtime.LaunchedEffect(current.bassDb) { local = current.bassDb.coerceIn(0, 12).toFloat() }
                    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Slider(
                            value = local,
                            onValueChange = { local = it },
                            onValueChangeFinished = {
                                scope.launch { settings.setBassDb(local.toInt()) }
                            },
                            valueRange = 0f..12f,
                            modifier = Modifier.width(160.dp),
                        )
                        Text("${local.toInt()} dB", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            SettingRow("定时关闭") {
                var expanded by remember { mutableStateOf(false) }
                val chosen by sleepTimer.minutes.collectAsStateWithLifecycle()
                Box {
                    androidx.compose.material3.TextButton(onClick = { expanded = true }) {
                        Text(if (chosen == 0) "未开启" else "${chosen} 分钟后暂停")
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        listOf(0 to "未开启", 15 to "15 分钟", 30 to "30 分钟", 60 to "1 小时", 120 to "2 小时")
                            .forEach { (minutes, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        if (minutes == 0) sleepTimer.cancel() else sleepTimer.start(minutes)
                                        expanded = false
                                    },
                                )
                            }
                    }
                }
            }

            Text(
                "首页模块",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            current.homeOrder.forEachIndexed { index, id ->
                SettingRow(homeModuleName(id)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            enabled = index > 0,
                            onClick = {
                                val order = current.homeOrder.toMutableList()
                                order.removeAt(index)
                                order.add(index - 1, id)
                                scope.launch { settings.setHomeOrder(order) }
                            },
                        ) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "上移")
                        }
                        IconButton(
                            enabled = index < current.homeOrder.lastIndex,
                            onClick = {
                                val order = current.homeOrder.toMutableList()
                                order.removeAt(index)
                                order.add(index + 1, id)
                                scope.launch { settings.setHomeOrder(order) }
                            },
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "下移")
                        }
                        Switch(
                            checked = id !in current.homeHidden,
                            onCheckedChange = { shown ->
                                val hidden = if (shown) current.homeHidden - id else current.homeHidden + id
                                scope.launch { settings.setHomeHidden(hidden) }
                            },
                        )
                    }
                }
            }

            SettingRow("主题色") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Accent.entries.forEach { accent ->
                        val selected = current.accent == accent
                        val swatchColor = if (accent == Accent.SYSTEM) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            Color(accent.color)
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .then(
                                    if (selected) Modifier.border(
                                        3.dp,
                                        MaterialTheme.colorScheme.onSurface,
                                        CircleShape,
                                    ) else Modifier
                                )
                                .clickable { scope.launch { settings.setAccent(accent) } },
                        )
                    }
                }
            }
        }
    }
}
