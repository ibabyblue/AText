package com.ibabyblue.atext.compose

import android.graphics.Typeface
import android.util.TypedValue
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.ibabyblue.atext.*
import com.ibabyblue.atext.TextStyle
import kotlin.math.*

data class TextAppearance(
    val size: TextUnit = 16.sp,
    val color: Color = Color.Unspecified,
    val typeface: Typeface = Typeface.DEFAULT,
)

@Composable
internal fun defaultTextColor(): Color {
    val context = LocalContext.current
    val resources = LocalResources.current
    val configuration = LocalConfiguration.current
    return remember(context, resources, configuration) {
        val v = TypedValue()
        context.theme.resolveAttribute(android.R.attr.textColorPrimary, v, true)
        Color(
            if (v.resourceId == 0) v.data
            else resources.getColorStateList(v.resourceId, context.theme).defaultColor
        )
    }
}

private fun TextBrush.brush(rtl: Boolean): Brush =
    when (this) {
        is TextBrush.Solid -> SolidColor(Color(color))
        is TextBrush.Gradient -> {
            val sorted =
                stops
                    .map { it.position.finiteOr(0f).coerceIn(0f, 1f) to Color(it.color) }
                    .sortedBy { it.first }
            if (sorted.size < 2) SolidColor(sorted.firstOrNull()?.second ?: Color.Transparent)
            else
                object : ShaderBrush() {
                    override fun createShader(size: Size): Shader {
                        fun point(p: GradientPoint) =
                            Offset(
                                (if (rtl && p.semantic) 1 - p.x else p.x) * size.width,
                                p.y * size.height,
                            )
                        val a = point(start)
                        val b = point(end)
                        return LinearGradientShader(
                            a,
                            if (a == b) a + Offset(1f, 0f) else b,
                            sorted.map { it.second },
                            sorted.map { it.first },
                        )
                    }
                }
        }
    }

@Composable
private fun Label(
    text: CharSequence,
    modifier: Modifier,
    style: TextStyle?,
    appearance: TextAppearance,
    lines: Int = Int.MAX_VALUE,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val color = if (appearance.color == Color.Unspecified) defaultTextColor() else appearance.color
    val fill = remember(style?.fill, rtl, color) { style?.fill?.brush(rtl) ?: SolidColor(color) }
    val outline = style?.outline
    val stroke = remember(outline, rtl) { outline?.brush?.brush(rtl) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val pad = (outline?.widthDp ?: 0f).finiteOr(0f).coerceAtLeast(0f).dp
    BasicText(
        if (text is AnnotatedString) text else AnnotatedString(text.toString()),
        modifier.padding(pad).drawBehind {
            val result = layout
            if (stroke != null && result != null && pad.value > 0)
                drawText(result, stroke, drawStyle = Stroke(2 * pad.toPx()))
        },
        style =
            androidx.compose.ui.text.TextStyle(
                brush = fill,
                fontSize = appearance.size,
                fontFamily = FontFamily(appearance.typeface),
            ),
        onTextLayout = if (stroke != null) ({ layout = it }) else null,
        maxLines = lines,
        overflow = if (lines == 1) TextOverflow.Ellipsis else TextOverflow.Clip,
    )
}

@Composable
fun StyledText(
    text: CharSequence,
    modifier: Modifier = Modifier,
    style: TextStyle? = null,
    appearance: TextAppearance = TextAppearance(),
    shimmer: ShimmerConfig? = null,
) {
    Label(
        text,
        if (shimmer == null) modifier else modifier.shimmerText(config = shimmer),
        style,
        appearance,
    )
}

/** Monotonic active playback time. Pauses exclude background and unfocused frames. */
@Composable
internal fun elapsedTime(
    identity: Any?,
    playback: PlaybackState,
    active: Boolean = true,
): State<Long> {
    val elapsed = remember(identity) { mutableLongStateOf(0L) }
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(elapsed, playback, focused, active) {
        if (playback == PlaybackState.Stopped) elapsed.longValue = 0L
        if (!active || playback != PlaybackState.Playing || !focused) return@LaunchedEffect
        var previous = withFrameNanos { it }
        while (true) withFrameNanos {
            elapsed.longValue += it - previous
            previous = it
        }
    }
    return elapsed
}

@Composable
internal fun motionEnabled(): Boolean {
    val scale = rememberCoroutineScope().coroutineContext[androidx.compose.ui.MotionDurationScale]
    return (scale?.scaleFactor ?: 1f) > 0f
}

@Composable
fun MarqueeText(
    text: CharSequence,
    modifier: Modifier = Modifier,
    config: MarqueeConfig = MarqueeConfig(),
    playback: PlaybackState = PlaybackState.Playing,
    appearance: TextAppearance = TextAppearance(),
    style: TextStyle? = null,
) {
    var overflows by remember { mutableStateOf(false) }
    val moving =
        motionEnabled() &&
            config.speedDpPerSecond.isFinite() &&
            config.speedDpPerSecond > 0 &&
            playback != PlaybackState.Stopped
    val elapsed = elapsedTime(listOf(text, config), playback, overflows && moving)
    Layout(
        content = {
            Label(text, Modifier, style, appearance, 1)
            if (moving && overflows)
                Label(text, Modifier.clearDuplicateSemantics(), style, appearance, 1)
        },
        modifier = modifier.clipToBounds(),
    ) { children, limits ->
        val first =
            children
                .first()
                .measure(if (moving) Constraints() else limits.copy(minWidth = 0, minHeight = 0))
        val width = first.width.coerceIn(limits.minWidth, limits.maxWidth)
        overflows = moving && first.width > width
        val second = children.getOrNull(1)?.measure(Constraints())
        val distance = first.width + config.spacingDp.finiteOr(24f).coerceAtLeast(0f).dp.toPx()
        layout(width, first.height.coerceIn(limits.minHeight, limits.maxHeight)) {
            val travel =
                if (overflows && distance > 0)
                    (max(0.0, elapsed.value / 1e9 - config.initialDelayMillis / 1000.0) *
                            config.speedDpPerSecond *
                            density % distance)
                        .roundToInt()
                else 0
            first.placeRelativeWithLayer(-travel, 0)
            second?.placeRelativeWithLayer(distance.roundToInt() - travel, 0)
        }
    }
}

private fun Modifier.clearDuplicateSemantics() = this.then(Modifier.clearAndSetSemantics {})

@Composable
fun RotatingText(
    messages: List<CharSequence>,
    modifier: Modifier = Modifier,
    config: RotatorConfig = RotatorConfig(),
    playback: PlaybackState = PlaybackState.Playing,
    appearance: TextAppearance = TextAppearance(),
    style: TextStyle? = null,
    onSettled: ((Int, CharSequence) -> Unit)? = null,
) {
    if (messages.isEmpty()) return
    val enabled = motionEnabled()
    val hold = config.intervalMillis.coerceIn(1, Int.MAX_VALUE.toLong())
    val transition =
        if (enabled) config.transitionMillis.coerceIn(0, Int.MAX_VALUE.toLong()) else 0L
    val cycle = hold + transition
    val elapsed = elapsedTime(listOf(messages, config), playback, messages.size > 1)
    val index by
        remember(elapsed, cycle, messages.size) {
            derivedStateOf { ((elapsed.value / 1000000 / cycle) % messages.size).toInt() }
        }
    val settling by
        remember(elapsed, cycle, hold) {
            derivedStateOf { elapsed.value / 1000000 % cycle >= hold }
        }
    val callback by rememberUpdatedState(onSettled)
    var previous by remember(messages) { mutableIntStateOf(0) }
    LaunchedEffect(index) {
        if (index != previous) {
            previous = index
            callback?.invoke(index, messages[index])
        }
    }
    Layout(
        modifier = modifier.clipToBounds(),
        content = {
            Label(messages[index], Modifier, style, appearance)
            if (settling && messages.size > 1)
                Label(messages[(index + 1) % messages.size], Modifier, style, appearance)
        },
    ) { children, limits ->
        val current = children[0].measure(limits.copy(minHeight = 0))
        val next = children.getOrNull(1)?.measure(limits.copy(minHeight = 0))
        val t =
            if (next != null && transition > 0)
                ((elapsed.value / 1000000 % cycle - hold).toFloat() / transition).coerceIn(0f, 1f)
            else 0f
        val h =
            (current.height + ((next?.height ?: current.height) - current.height) * t).roundToInt()
        layout(
            max(current.width, next?.width ?: 0),
            h.coerceIn(limits.minHeight, limits.maxHeight),
        ) {
            current.placeRelative(0, (-current.height * t).roundToInt())
            next?.placeRelative(0, (current.height * (1 - t)).roundToInt())
        }
    }
}

@Composable
fun TypewriterText(
    text: CharSequence,
    modifier: Modifier = Modifier,
    config: TypewriterConfig = TypewriterConfig(),
    appearance: TextAppearance = TextAppearance(),
    style: TextStyle? = null,
) {
    val ends = remember(text) { graphemeEnds(text.toString()) }
    val enabled = motionEnabled()
    val speed = config.charactersPerSecond.takeIf { it.isFinite() && it > 0 } ?: 20f
    var complete by remember(text, config) { mutableStateOf(false) }
    val elapsed = elapsedTime(listOf(text, config), PlaybackState.Playing, enabled && !complete)
    val count by
        remember(elapsed, enabled, ends, speed) {
            derivedStateOf {
                if (!enabled || complete) ends.size
                else
                    (1.0 +
                            (elapsed.value / 1e9 -
                                config.initialDelayMillis.coerceAtLeast(0) / 1000.0) * speed)
                        .toInt()
                        .coerceIn(0, ends.size)
            }
        }
    SideEffect { complete = count == ends.size }
    Label(text.subSequence(0, ends.getOrNull(count - 1) ?: 0), modifier, style, appearance)
}
