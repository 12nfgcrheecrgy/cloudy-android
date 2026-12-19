package moe.cloudy.android.ui.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import moe.cloudy.android.ui.theme.CloudyCorners
import moe.cloudy.android.ui.theme.CloudyDims
import moe.cloudy.android.ui.theme.CloudyType
import moe.cloudy.android.ui.theme.LocalCloudyMotion
import moe.cloudy.android.ui.theme.LocalCloudyPalette

/** A desktop page header: 56 tall, the old Material TopAppBar's lambdas, and the page's 30-point title. */
@Composable
fun CloudyTopBar(
    title: @Composable () -> Unit,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    val palette = LocalCloudyPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        navigationIcon()
        CompositionLocalProvider(
            LocalContentColor provides palette.text,
            LocalTextStyle provides MaterialTheme.typography.displaySmall,
        ) {
            Box(
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                title()
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

@Composable
fun Modifier.cloudyPress(interactionSource: MutableInteractionSource, pressedScale: Float): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = LocalCloudyMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && motion < 2) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 800f),
        label = "cloudy-press",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** A desktop round icon button: icon alone, a soft circle under the press, 48dp touch target. */
@Composable
fun CloudyIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalCloudyPalette.current.text,
    iconSize: Dp = CloudyDims.playerIcon,
    enabled: Boolean = true,
    selected: Boolean = false,
) {
    val palette = LocalCloudyPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = modifier
            .size(CloudyDims.touch)
            .clip(CircleShape)
            .background(
                when {
                    !enabled -> Color.Transparent
                    pressed -> palette.press
                    selected -> palette.hover
                    else -> Color.Transparent
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .cloudyPress(interaction, 0.88f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else palette.faint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun CloudyPlayButton(
    playing: Boolean,
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
) {
    val palette = LocalCloudyPalette.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .requiredSize(size)
            .clip(CircleShape)
            .background(palette.accent)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .cloudyPress(interaction, 0.88f),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.size(size * 0.42f),
                color = palette.onAccent,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (playing) "暂停" else "播放",
                tint = palette.onAccent,
                modifier = Modifier.size(size * 0.55f),
            )
        }
    }
}

/** A capsule with words, as the desktop's pillButton / primaryButton / dangerButton. */
@Composable
fun CloudyPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    primary: Boolean = false,
    danger: Boolean = false,
) {
    val palette = LocalCloudyPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val background = when {
        primary -> palette.accent
        danger -> if (pressed) Color(0xFFE5484D) else palette.hover
        pressed -> palette.press
        else -> palette.hover
    }
    val ink = when {
        primary -> palette.onAccent
        danger -> Color(0xFFE5484D)
        else -> palette.text
    }
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(CloudyCorners.pill)
            .background(background)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .cloudyPress(interaction, 0.96f)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            style = CloudyType.button,
            color = if (enabled) ink else palette.faint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Words with no capsule, in the accent, as desktop's action row / button. */
@Composable
fun CloudyTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    val palette = LocalCloudyPalette.current
    val interaction = remember { MutableInteractionSource() }
    Text(
        text,
        style = CloudyType.button,
        color = when {
            !enabled -> palette.faint
            danger -> Color(0xFFE5484D)
            else -> palette.accent
        },
        maxLines = 1,
        modifier = modifier
            .clip(CloudyCorners.small)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
    )
}

/** The desktop's switch, with a 48dp hit area. */
@Composable
fun CloudySwitch(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = LocalCloudyPalette.current
    val motion = LocalCloudyMotion.current
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (motion < 2) spring(dampingRatio = 0.8f, stiffness = 600f) else spring(dampingRatio = 1f, stiffness = 100000f),
        label = "cloudy-switch",
    )
    Box(
        modifier = modifier
            .size(48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(width = 42.dp, height = 25.dp)) {
            val trackColor = if (checked) palette.accent.copy(alpha = 0.9f)
            else palette.text.copy(alpha = if (palette.dark) 0.22f else 0.16f)
            drawRoundRect(
                color = trackColor,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
            )
            val r = size.height / 2f - 2.dp.toPx()
            val cx = (size.height / 2f) + (size.width - size.height) * progress
            drawCircle(color = Color.White, radius = r, center = androidx.compose.ui.geometry.Offset(cx, size.height / 2f))
        }
    }
}

/** Desktop segmented control: 30 tall, the capsule inset 3, ends round. */
@Composable
fun CloudySegmented(
    options: List<String>,
    selected: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCloudyPalette.current
    Row(
        modifier = modifier
            .height(30.dp)
            .clip(CloudyCorners.pill)
            .background(palette.text.copy(alpha = 0.065f))
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, label ->
            val active = index == selected
            Box(
                modifier = Modifier
                    .height(24.dp)
                    .clip(CloudyCorners.pill)
                    .background(if (active) palette.pane else Color.Transparent)
                    .clickable { onChange(index) }
                    .padding(horizontal = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = CloudyType.button,
                    color = if (active) palette.text else palette.muted,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun CloudySurface(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = CloudyCorners.pane,
    color: Color = LocalCloudyPalette.current.pane,
    elevation: Dp = 12.dp,
    content: @Composable () -> Unit,
) {
    val palette = LocalCloudyPalette.current
    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = palette.cardShade,
                spotColor = palette.cardShade,
            )
            .clip(shape)
            .background(color),
    ) { content() }
}

@Composable
fun CloudyDialog(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CloudySurface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            shape = CloudyCorners.dialog,
            elevation = 18.dp,
        ) {
            Column(Modifier.padding(20.dp)) { content() }
        }
    }
}

@Composable
fun CloudySearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onClear: (() -> Unit)? = null,
    onSubmit: (String) -> Unit = {},
) {
    val palette = LocalCloudyPalette.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit(value) }),
        textStyle = CloudyType.secondary.copy(color = palette.text),
        cursorBrush = SolidColor(palette.accent),
        modifier = modifier
            .clip(CloudyCorners.card)
            .background(palette.text.copy(alpha = 0.065f))
            .padding(horizontal = 10.dp)
            .height(36.dp),
        decorationBox = { inner ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                    tint = palette.faint,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable { onSubmit(value) }
                        .padding(5.dp),
                )
                Spacer(Modifier.width(7.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = CloudyType.secondary, color = palette.faint, maxLines = 1)
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "清除",
                        tint = palette.faint,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .clickable { onClear?.invoke() ?: onValueChange("") }
                            .padding(5.dp),
                    )
                }
            }
        },
    )
}

/** The desktop's thin progress line with a small round thumb, dragged to seek. */
@Composable
fun CloudySeekBar(
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    trackColor: Color = LocalCloudyPalette.current.text.copy(alpha = 0.2f),
    activeColor: Color = LocalCloudyPalette.current.text,
    thumbColor: Color = LocalCloudyPalette.current.text,
) {
    val value = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .height(28.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val width = size.width.coerceAtLeast(1).toFloat()
                    onSeek((down.position.x / width).coerceIn(0f, 1f))
                    down.consume()
                    drag(down.id) { change ->
                        onSeek((change.position.x / width).coerceIn(0f, 1f))
                        change.consume()
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(Modifier.fillMaxWidth().height(28.dp)) {
            val cy = size.height / 2f
            val line = 3.dp.toPx()
            val r = 5.dp.toPx()
            val corner = CornerRadius(line / 2f)
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(0f, cy - line / 2f),
                size = Size(size.width, line),
                cornerRadius = corner,
            )
            val at = size.width * value
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(0f, cy - line / 2f),
                size = Size(at, line),
                cornerRadius = corner,
            )
            drawCircle(
                color = thumbColor,
                radius = r,
                center = Offset(at.coerceIn(r, (size.width - r).coerceAtLeast(r)), cy),
            )
        }
    }
}
