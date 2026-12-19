package moe.cloudy.android.ui.kit

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalConfiguration
import moe.cloudy.android.ui.theme.CloudyCorners
import moe.cloudy.android.ui.theme.CloudyDims
import moe.cloudy.android.ui.theme.CloudyType
import moe.cloudy.android.ui.theme.LocalCloudyPalette
import moe.cloudy.android.ui.LocalOpenSidebar

/** The kit's shared shapes, the desktop's 8/14/20/26. */
val KitCornerSmall = CloudyCorners.small
val KitCornerMedium = CloudyCorners.card
val KitCornerLarge = CloudyCorners.pane
val KitCornerXL = CloudyCorners.dialog

/** A page with a top bar, the same skeleton everywhere. */
@Composable
fun KitPage(
    title: String,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    actions: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val palette = LocalCloudyPalette.current
    val openSidebar = LocalOpenSidebar.current
    val pad = if (LocalConfiguration.current.screenWidthDp >= 840) CloudyDims.pagePadWide else CloudyDims.pagePad
    Column(
        modifier = Modifier.fillMaxSize().background(palette.bg).statusBarsPadding(),
    ) {
        if (onBack != null || openSidebar != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = pad - 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (openSidebar != null) {
                    CloudyIconButton(Icons.Filled.Menu, "打开侧栏", openSidebar, iconSize = 18.dp)
                }
                if (onBack != null) {
                    CloudyIconButton(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack, iconSize = 18.dp)
                }
                Spacer(Modifier.weight(1f))
                actions()
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = pad).padding(
                top = if (onBack == null && openSidebar == null) 16.dp else 0.dp,
                bottom = 14.dp,
            ),
        ) {
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = CloudyType.group, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
            }
            Text(title, style = CloudyType.pageTitle, color = palette.text)
        }
        Box(Modifier.fillMaxSize().weight(1f)) {
            content(PaddingValues(0.dp))
        }
    }
}

/** A group's heading; groups hold two rows or more. */
@Composable
fun SettingSection(title: String, hint: String? = null) {
    val palette = LocalCloudyPalette.current
    Column(modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 6.dp)) {
        Text(title, style = CloudyType.group, color = palette.muted)
        if (hint != null) {
            Text(hint, style = CloudyType.small, color = palette.faint)
        }
    }
}

/**
 * One settings row: its name and one control. The description is not shown
 * under the name; on touch devices a long press on the name opens it, and a
 * search shows it. This is the desktop row's hover behaviour moved to touch.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingRow(
    name: String,
    desc: String? = null,
    modifier: Modifier = Modifier,
    control: @Composable () -> Unit,
) {
    val palette = LocalCloudyPalette.current
    var showDesc by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .combinedClickable(
                onClick = { if (desc != null) showDesc = true },
                onLongClick = { if (desc != null) showDesc = true },
            )
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            name,
            style = CloudyType.rowTitle,
            color = palette.text,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        control()
    }
    if (showDesc && desc != null) {
        CloudyDialog(onDismissRequest = { showDesc = false }) {
            Text(name, style = CloudyType.dialogTitle, color = palette.text)
            Spacer(Modifier.height(8.dp))
            Text(desc, style = CloudyType.secondary, color = palette.muted)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                CloudyTextAction("知道了", { showDesc = false })
            }
        }
    }
}

/** A row that opens another page or action. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NavRow(
    name: String,
    value: String = "",
    desc: String? = null,
    onClick: () -> Unit,
) {
    val palette = LocalCloudyPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .combinedClickable(onClick = onClick, onLongClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = CloudyType.rowTitle, color = palette.text)
            if (desc != null) {
                Text(desc, style = CloudyType.small, color = palette.muted)
            }
        }
        if (value.isNotEmpty()) {
            Text(
                value,
                style = CloudyType.secondary,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(4.dp))
        Text("›", style = CloudyType.dialogTitle, color = palette.faint)
    }
}

/** A switch in a row. */
@Composable
fun SwitchControl(checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    CloudySwitch(checked = checked, onChange = onChange, enabled = enabled)
}

/** A segmented choice of two or three short labels. */
@Composable
fun SegmentedControl(
    options: List<String>,
    selected: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    CloudySegmented(options = options, selected = selected, onChange = onChange, modifier = modifier)
}

/** A value and its ⌄, with no capsule round it, as the desktop settings rows. */
@Composable
fun ChoiceControl(
    value: String,
    options: List<String>,
    onChoose: (Int) -> Unit,
    enabled: Boolean = true,
) {
    val palette = LocalCloudyPalette.current
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .clip(CloudyCorners.small)
                .clickable(enabled = enabled) { open = true }
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                value,
                style = CloudyType.button,
                color = if (enabled) palette.text else palette.faint,
            )
            Icon(
                Icons.Filled.ArrowDropDown,
                contentDescription = "展开",
                tint = palette.muted,
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = CloudyCorners.dialog,
            containerColor = palette.pane,
            tonalElevation = 0.dp,
            shadowElevation = 12.dp,
        ) {
            options.forEachIndexed { i, label ->
                DropdownMenuItem(
                    text = {
                        Text(
                            label,
                            style = CloudyType.rowTitle,
                            color = if (i == options.indexOf(value)) palette.accent else palette.text,
                        )
                    },
                    onClick = {
                        onChoose(i)
                        open = false
                    },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/** An action whose words have no capsule, in the accent. */
@Composable
fun ActionControl(text: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    CloudyTextAction(text = text, onClick = onClick, enabled = enabled, danger = danger)
}

/** A slider with its value shown at the end. */
@Composable
fun SliderControl(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    label: (Float) -> String = { it.toString() },
    modifier: Modifier = Modifier,
) {
    val palette = LocalCloudyPalette.current
    Column(modifier = modifier.width(230.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = value.coerceIn(range.start, range.endInclusive),
                onValueChange = onChange,
                valueRange = range,
                modifier = Modifier.weight(1f),
                colors = androidx.compose.material3.SliderDefaults.colors(
                    thumbColor = palette.text,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = palette.text.copy(alpha = 0.14f),
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                ),
            )
            Text(
                label(value),
                style = CloudyType.small,
                color = palette.muted,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

/** A primary action. */
@Composable
fun KitPrimaryButton(text: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    CloudyPillButton(text = text, onClick = onClick, modifier = modifier, enabled = enabled, primary = true)
}

/** An empty list's words and action. */
@Composable
fun EmptyState(title: String, hint: String? = null, action: String? = null, onAction: (() -> Unit)? = null) {
    val palette = LocalCloudyPalette.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = CloudyType.rowStrong, color = palette.text)
        if (hint != null) {
            Text(
                hint,
                style = CloudyType.secondary,
                color = palette.muted,
            )
        }
        if (action != null && onAction != null) {
            CloudyTextAction(action, onAction)
        }
    }
}

/** An error, with a retry when one is possible. */
@Composable
fun ErrorState(message: String, retry: (() -> Unit)? = null) {
    val palette = LocalCloudyPalette.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(message, style = CloudyType.secondary, color = Color(0xFFE5484D))
        if (retry != null) CloudyTextAction("重试", retry)
    }
}

/** A scrolling column for a settings page. */
@Composable
fun SettingsColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp),
    ) { content() }
}

/** A caution under a row, in the warn colour. */
@Composable
fun WarnLine(text: String) {
    val palette = LocalCloudyPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color(0xFFE5484D))
        Spacer(Modifier.width(6.dp))
        Text(text, style = CloudyType.small, color = palette.muted)
    }
}

/**
 * An icon-only button with a label, the desktop's iconButton helper.
 */
@Composable
fun KitIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    CloudyIconButton(icon = icon, contentDescription = label, onClick = onClick, enabled = enabled, tint = tint)
}

/** A pill button, in the accent or plain. */
@Composable
fun KitPillButton(
    text: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    enabled: Boolean = true,
) {
    CloudyPillButton(text = text, onClick = onClick, enabled = enabled, primary = selected)
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableNoop(onClick: () -> Unit): Modifier =
    this.then(Modifier.combinedClickable(onClick = onClick))
