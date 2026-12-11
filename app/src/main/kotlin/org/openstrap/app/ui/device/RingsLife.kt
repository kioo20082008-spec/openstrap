package org.openstrap.app.ui.device

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.openstrap.app.ui.glow.GlowType
import org.openstrap.app.ui.glow.NoticeDot
import org.openstrap.app.ui.glow.PageRow
import org.openstrap.app.ui.glow.ROW_CARET_ALPHA
import org.openstrap.app.ui.glow.RingDivider
import org.openstrap.app.ui.glow.RowName
import org.openstrap.app.ui.glow.RowNameValue
import org.openstrap.app.ui.glow.TapCaret
import org.openstrap.app.ui.glow.detailPress
import org.openstrap.app.ui.glow.enterRise
import org.openstrap.app.ui.glow.rememberLoop
import org.openstrap.app.ui.theme.AppColors

/*
 * Life for the rings pages (You, Strap, Alarms, Firmware, Zepp): cards and rows cascade in by the order they first
 * show, rows sink under the finger, bars fill in and a sync runs as a travelling dot. Cheap: layer and draw reads only.
 */

/**
 * The order things first show in, so a page's cards cascade without each call site counting: everything composed
 * within [WINDOW_NS] of the last one takes the next step; after a pause (a scroll, a new page) it starts again at 0.
 * Composition runs on the main thread only.
 */
private object RiseOrder {
    private const val WINDOW_NS = 160_000_000L
    private var last = 0L
    private var count = 0
    fun next(): Int {
        val now = System.nanoTime()
        if (now - last > WINDOW_NS) count = 0
        last = now
        return count++
    }
}

/** Rises into place once ([enterRise]), at its turn among the things showing with it. */
@Composable
internal fun Modifier.riseIn(): Modifier {
    val index = remember { RiseOrder.next() }
    return enterRise(index)
}

/**
 * Sinks a little under the finger and springs back, without taking the press from the clickable inside it, so its
 * ripple, role and click stay as they were. A quick tap gives a short dip; a scroll that starts on it leaves it still.
 */
@Composable
internal fun Modifier.pressSink(enabled: Boolean = true, depth: Float = 0.97f): Modifier {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    return pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            // 1 = lifted quickly, 0 = cancelled (a scroll took it), null = still held after the wait.
            val early = withTimeoutOrNull(90L) { if (waitForUpOrCancellation() != null) 1 else 0 }
            when (early) {
                1 -> scope.launch {
                    scale.animateTo(depth, tween(70))
                    scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
                }
                0 -> Unit
                else -> {
                    scope.launch { scale.animateTo(depth, tween(110)) }
                    waitForUpOrCancellation()
                    scope.launch { scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) }
                }
            }
        }
    }.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

/**
 * A settings row in the W1 look: at least [RowMinHeight] tall, the [title] in Body with its current [value] either on
 * the right ([below] false, the Strap page) or as a muted line under it ([below] true, the You page), then the tap
 * caret when it opens something, or [trailing] (a switch, a pill). [divider] draws a [RingDivider] above it. It rises in
 * at its turn and gives a little under the finger. Same parameters as the [PageRow] it stood in for.
 */
@Composable
fun RingsRow(
    title: String,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    below: Boolean = false,
    divider: Boolean = true,
    titleColor: Color = AppColors.ink,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    selected: Boolean = false,
    dot: Boolean = false,
    /** With an [icon]: the row's hue, its icon drawn in it on a tile of it at 14% ([RowHue]); without, the quiet icon. */
    hue: Color? = null,
    /** A short muted value at the row's end, before the caret, beside a value under the title ([below]). */
    end: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth().riseIn()) {
        if (divider) RingDivider()
        Row(
            Modifier.fillMaxWidth()
                .let { if (onClick != null) it.detailPress(enabled = enabled, role = Role.Button, scale = 0.98f, onClick = onClick) else it }
                .let {
                    // The row whose page is open beside the list on a wide screen: tinted across the card's width.
                    if (!selected) it else it.semantics { this.selected = true }.drawBehind {
                        val inset = RingsRowInset.toPx()
                        drawRect(RowSelectedTint, Offset(-inset, 0f), Size(size.width + 2 * inset, size.height))
                    }
                }
                .alpha(if (enabled) 1f else 0.45f)
                .heightIn(min = RowMinHeight)
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) RingsRowIcon(icon, hue)
            if (below) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (dot) Row(verticalAlignment = Alignment.CenterVertically) {
                    RowName(title, titleColor)
                    Spacer(Modifier.width(8.dp))
                    NoticeDot()
                } else RowName(title, titleColor)
                if (value != null) Text(value, color = AppColors.muted, style = GlowType.secondary)
            } else RowNameValue(title, titleColor, value.takeIf { trailing == null }, Modifier.weight(1f))
            if (end != null) {
                Spacer(Modifier.width(10.dp))
                Text(end, color = AppColors.muted, style = GlowType.secondary, maxLines = 1)
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            } else if (onClick != null) {
                Spacer(Modifier.width(10.dp))
                TapCaret(ROW_CARET_ALPHA)
            }
        }
    }
}

/** The least a settings row is tall, so every row is an easy, even tap (W1: 58 dp). */
internal val RowMinHeight = 58.dp

/** A row whose page is open beside the list. */
private val RowSelectedTint: Color get() = AppColors.ink.copy(alpha = 0.08f)

/**
 * A row's icon on the start side, centred on the row, with the gap to its title after it. With a [hue], the W1 tile:
 * a 32 dp square rounded 10 dp in the hue at 14%, the 18 dp icon in the hue; without, the quiet 20 dp icon.
 */
@Composable
private fun RingsRowIcon(icon: ImageVector, hue: Color? = null) {
    if (hue != null) {
        Box(
            Modifier.padding(end = 12.dp).size(32.dp).clip(RowIconShape).background(hue.copy(alpha = 0.14f), RowIconShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(18.dp), tint = AppColors.readable(hue))
        }
    } else {
        Box(Modifier.padding(end = 14.dp).width(20.dp), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = AppColors.ink.copy(alpha = 0.7f))
        }
    }
}

/** A row's icon tile: rounded 10 dp. */
private val RowIconShape = RoundedCornerShape(10.dp)

/** Grows in along its width from its start edge, [index] steps (90 ms) after the first. */
@Composable
internal fun Modifier.growIn(index: Int = 0): Modifier {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(200L + index * 90L)
        p.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
    }
    return graphicsLayer {
        scaleX = p.value
        transformOrigin = TransformOrigin(1f, 0.5f)
    }
}

/**
 * A sync in progress: a quiet track in [hue] with a solid dot and its short tail travelling along it from the start
 * edge, one run every 1.4 s. Replaces the plain sliding bar on the Strap page.
 */
@Composable
internal fun SyncTrail(hue: Color, modifier: Modifier = Modifier.fillMaxWidth(), thickness: Dp = 4.dp) {
    val run = rememberLoop(1400)
    Canvas(modifier.height(thickness * 3)) {
        val y = size.height / 2
        val t = thickness.toPx()
        val rtl = layoutDirection == LayoutDirection.Rtl
        drawLine(hue.copy(alpha = 0.18f), Offset(t, y), Offset(size.width - t, y), t, StrokeCap.Round)
        val span = size.width - 2 * t
        val f = FastOutSlowInEasing.transform(run.value)
        val x = if (rtl) size.width - t - span * f else t + span * f
        val tail = size.width * 0.22f
        val from = if (rtl) (x + tail).coerceAtMost(size.width - t) else (x - tail).coerceAtLeast(t)
        // Flat (W1): a solid tail a step quieter than the dot, no gradient and no halo.
        drawLine(hue.copy(alpha = 0.5f), Offset(from, y), Offset(x, y), t, StrokeCap.Round)
        drawCircle(hue, t * 0.8f, Offset(x, y))
    }
}

/**
 * A row with a switch in the W1 look: the [title], an optional muted [subtitle] under it, and a [RingsSwitch] at the
 * end. A tap anywhere on the row flips it. Same parameters as the [org.openstrap.app.ui.glow.PageSwitchRow] it stood in for.
 */
@Composable
fun RingsSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    divider: Boolean = true,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    /** With an [icon]: its tile's hue, as on [RingsRow]. */
    hue: Color? = null,
) {
    Column(Modifier.fillMaxWidth().riseIn()) {
        if (divider) RingDivider()
        Row(
            Modifier.fillMaxWidth()
                .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
                .heightIn(min = RowMinHeight)
                // The switch's box is 44 dp, so the row keeps its height.
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) RingsRowIcon(icon, hue)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                RowName(title)
                if (subtitle != null) Text(subtitle, color = AppColors.muted, style = GlowType.secondary)
            }
            Spacer(Modifier.width(12.dp))
            // The row is the switch to a screen reader, so the knob isn't read a second time.
            RingsSwitch(checked, onChange, Modifier.clearAndSetSemantics {}, enabled = enabled)
        }
    }
}
