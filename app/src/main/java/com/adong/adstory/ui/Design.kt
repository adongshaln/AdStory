package com.adong.adstory.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch

private val light =
    lightColorScheme(
        background = Color(0xfff7f5ed),
        surface = Color(0xfffffdf7),
        surfaceVariant = Color(0xffede9dd),
        primary = Color(0xff206453),
        onPrimary = Color(0xfffefff9),
        onSurface = Color(0xff282a26),
        onBackground = Color(0xff282a26),
        onSurfaceVariant = Color(0xff64675e),
        outlineVariant = Color(0xffdcdccf),
        primaryContainer = Color(0xffe1eee5),
        onPrimaryContainer = Color(0xff194c3f),
        error = Color(0xff914321),
    )
private val dark =
    darkColorScheme(
        background = Color(0xff222420),
        surface = Color(0xff2e302c),
        surfaceVariant = Color(0xff393c35),
        primary = Color(0xffa3dcc5),
        onPrimary = Color(0xff14372b),
        onSurface = Color(0xfff4f2e9),
        onBackground = Color(0xfff4f2e9),
        onSurfaceVariant = Color(0xffc2c5ba),
        outlineVariant = Color(0xff50534a),
        primaryContainer = Color(0xff293e35),
        onPrimaryContainer = Color(0xffc4eed8),
        error = Color(0xffffb493),
    )
val colors
    @Composable get() = MaterialTheme.colorScheme
val motion
    @Composable get() = LocalAsterMotionEnabled.current

@Composable
fun StoryTheme(night: Boolean, reduce: Boolean, content: @Composable () -> Unit) {
    val enabled = rememberAsterMotionEnabled() && !reduce
    CompositionLocalProvider(LocalAsterMotionEnabled provides enabled) {
        MaterialTheme(colorScheme = if (night) dark else light) {
            Surface(Modifier.fillMaxSize(), color = colors.background) { content() }
        }
    }
}

@Composable
fun Modifier.touch(enabled: Boolean = true, action: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val click = rememberAsterClick(action, enabled)
    return this.appleSpringPressable(
            pressedScale = .969f,
            enabled = enabled && motion,
            interactionSource = source,
            pressedAlpha = .85f,
        )
        .clickable(
            source,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = click,
        )
}

@Composable
fun Action(
    title: String,
    icon: ImageVector? = null,
    solid: Boolean = false,
    enabled: Boolean = true,
    mini: Boolean = false,
    action: () -> Unit,
) {
    val fg =
        when {
            !enabled -> colors.onSurfaceVariant.copy(.55f)
            solid -> colors.onPrimary
            mini -> colors.onSurfaceVariant
            else -> colors.primary
        }
    Box(
        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).touch(enabled, action),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.then(
                if (solid)
                    Modifier.background(
                            if (enabled) colors.primary else colors.surfaceVariant,
                            CircleShape,
                        )
                        .padding(horizontal = 16.dp, vertical = 11.dp)
                else Modifier.padding(horizontal = 4.dp)
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (icon != null) Icon(icon, null, Modifier.size(if (mini) 16.dp else 18.dp), tint = fg)
            Text(
                title,
                color = fg,
                fontSize = if (mini) 13.sp else 14.sp,
                fontWeight = if (mini) FontWeight.Medium else FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun Glyph(icon: ImageVector, label: String, enabled: Boolean = true, action: () -> Unit) {
    Box(Modifier.size(48.dp).touch(enabled, action), contentAlignment = Alignment.Center) {
        Icon(
            icon,
            label,
            tint = if (enabled) colors.onSurface else colors.onSurfaceVariant.copy(.45f),
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
fun Hint(text: String, accent: Boolean = false) {
    Text(
        text,
        color = if (accent) colors.primary else colors.onSurfaceVariant,
        fontSize = 13.sp,
        lineHeight = 20.sp,
    )
}

@Composable
fun Label(text: String) {
    Text(
        text,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = colors.onSurface,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

@Composable
fun Item(title: String, sub: String = "", active: Boolean = false, action: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .touch(action = action)
            .heightIn(min = 56.dp)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = if (active) colors.primary else colors.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            if (sub.isNotEmpty())
                Text(
                    sub,
                    color = colors.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                )
        }
        Icon(
            if (active) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            if (active) "当前选择" else null,
            tint = if (active) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
fun Segments(
    options: List<String>,
    index: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    val space = LocalDensity.current
    val offset =
        animateFloatAsState(
            index.toFloat(),
            AsterSpring.motion(motion) { AsterSpring.snappy() },
            label = "选中位置",
        )
    BoxWithConstraints(
        modifier
            .heightIn(min = 48.dp)
            .background(colors.surfaceVariant, RoundedCornerShape(15.dp))
            .padding(3.dp)
    ) {
        val width = maxWidth / options.size
        Box(Modifier.matchParentSize()) {
            Box(
                Modifier.width(width)
                    .fillMaxHeight()
                    .graphicsLayer { translationX = offset.value * with(space) { width.toPx() } }
                    .background(colors.surface, RoundedCornerShape(12.dp))
            )
        }
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, s ->
                Box(
                    Modifier.weight(1f)
                        .heightIn(min = 42.dp)
                        .touch { onSelect(i) }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        s,
                        fontWeight = if (index == i) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (index == i) colors.primary else colors.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
                }
            }
        }
    }
}

@Composable
fun Reveal(show: Boolean, content: @Composable () -> Unit) {
    val fade = AsterSpring.motion<Float>(motion) { AsterSpring.editorial() }
    val h = AsterSpring.motion<IntSize>(motion) { AsterSpring.spatial() }
    AnimatedVisibility(
        show,
        enter = fadeIn(fade) + expandVertically(h, expandFrom = Alignment.Top),
        exit =
            fadeOut(if (motion) AsterSpring.fadeOutSpec() else snap()) +
                shrinkVertically(h, shrinkTowards = Alignment.Top),
    ) {
        content()
    }
}

enum class Page(val label: String) {
    Books("我的作品"),
    Create("新建作品"),
    Scenes("章节与场景"),
    History("版本历史"),
    Materials("本场资料"),
    Preferences("设置"),
    Preset("写作预设"),
    Range("写作范围"),
    Ideas("找灵感"),
    Backup("导入与导出"),
    Pin("固定要求"),
}

/** The scrim outlives the last frame of the sheet, so an exit never clicks through. */
@Composable
fun Panels(page: Page?, close: () -> Unit, body: @Composable ColumnScope.(Page) -> Unit) {
    val enabled = motion
    val transition = updateTransition(page != null, label = "面板")
    val ratio by
        transition.animateFloat(
            transitionSpec = { AsterSpring.motion(enabled) { AsterSpring.spatial() } },
            label = "面板位置",
        ) {
            if (it) 1f else 0f
        }
    var last by remember { mutableStateOf(page) }
    if (page != null) SideEffect { last = page }
    val showing = page ?: last ?: return
    if (page == null && !transition.currentState && !transition.isRunning) return
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var height by remember { mutableIntStateOf(1) }
    var dy by remember { mutableFloatStateOf(0f) }
    val mask = remember { MutableInteractionSource() }
    LaunchedEffect(page != null) {
        if (page != null && drag.value != 0f)
            drag.animateTo(0f, AsterSpring.motion(enabled) { AsterSpring.settle() })
    }
    Box(
        Modifier.fillMaxSize().pointerInput(page == null) {
            // Keep consuming the gesture during exit, including a quick second tap.
            if (page == null)
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach {
                        it.consume()
                    }
                }
        }
    ) {
        Box(
            Modifier.matchParentSize()
                .graphicsLayer {
                    alpha =
                        ratio.coerceIn(0f, 1f) * .32f * (1 - drag.value / height).coerceIn(0f, 1f)
                }
                .background(Color.Black)
                .clickable(mask, null, onClick = close)
        )
        Column(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = 800.dp)
                .fillMaxHeightLimit(
                    showing == Page.Preset || showing == Page.Materials || showing == Page.Pin
                )
                .onSizeChanged { height = it.height.coerceAtLeast(1) }
                .graphicsLayer { translationY = size.height * (1 - ratio) + drag.value * ratio }
                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                .background(colors.surface)
                .clickable(remember { MutableInteractionSource() }, null, onClick = {})
                .padding(horizontal = 20.dp)
                .padding(bottom = 12.dp)
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .draggable(
                        rememberDraggableState {
                            dy = (dy + it).coerceIn(0f, height.toFloat())
                            scope.launch { drag.snapTo(dy) }
                        },
                        Orientation.Vertical,
                        onDragStarted = {
                            drag.stop()
                            dy = drag.value
                        },
                        onDragStopped = { v ->
                            if (drag.value > height * .32f || v > 1050f) close()
                            else
                                scope.launch {
                                    drag.animateTo(
                                        0f,
                                        AsterSpring.motion(enabled) { AsterSpring.settle() },
                                        initialVelocity = v,
                                    )
                                }
                        },
                    )
            ) {
                Spacer(Modifier.height(11.dp))
                Box(
                    Modifier.align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .background(colors.outlineVariant, CircleShape)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        showing.label,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 19.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Glyph(Icons.Rounded.Close, "关闭", action = close)
                }
            }
            AnimatedContent(
                showing,
                transitionSpec = {
                    val slide = AsterSpring.motion<IntOffset>(enabled) { AsterSpring.snappy() }
                    val fade = AsterSpring.motion<Float>(enabled) { AsterSpring.editorial() }
                    ((slideInHorizontally(slide) { it / 24 } + fadeIn(fade)) togetherWith
                            (slideOutHorizontally(slide) { -it / 24 } +
                                fadeOut(if (enabled) AsterSpring.fadeOutSpec() else snap())))
                        .using(
                            SizeTransform { _, _ ->
                                AsterSpring.motion(enabled) { AsterSpring.spatial() }
                            }
                        )
                },
                label = "面板内容",
            ) {
                Column(
                    Modifier.fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 8.dp)
                ) {
                    body(it)
                }
            }
        }
    }
}

// Keep the tab strip under the same finger even if one tab has fewer fields.
private fun Modifier.fillMaxHeightLimit(stableTabs: Boolean) = layout { measurable, c ->
    val limit = (c.maxHeight * .94f).toInt().coerceAtLeast(c.minHeight)
    val child =
        measurable.measure(
            c.copy(minHeight = if (stableTabs) limit else c.minHeight, maxHeight = limit)
        )
    layout(child.width, child.height) { child.placeRelative(0, 0) }
}
