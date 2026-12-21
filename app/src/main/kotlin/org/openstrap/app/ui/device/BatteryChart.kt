package org.openstrap.app.ui.device

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.openstrap.app.R
import org.openstrap.app.data.settings.BatteryLog
import org.openstrap.app.data.settings.LastCharge
import org.openstrap.app.ui.glow.GlowType
import org.openstrap.app.ui.glow.Ltr
import org.openstrap.app.ui.glow.ringCard
import org.openstrap.app.ui.theme.AppColors

/** The strap's battery green, as the hero's bar. */
private val BatteryLine = Color(0xFF6EE0C0)

/**
 * The battery since the last charge as an XY chart (W1 look): percent against time, the readings as a 2 dp line with a
 * light wash, the last one ringed, and a dashed line on to empty at today's pace, so the days left read at a glance.
 * Axis: 0, 50 and 100%; time from the charge to the projected empty point (at most [MAX_DAYS]).
 */
@Composable
internal fun BatteryChartCard(log: String?, charge: LastCharge?, now: Long, modifier: Modifier = Modifier) {
    val points = BatteryLog.points(log, now, charge)
    val drain = BatteryLog.drain(log, now, charge)
    val last = points.lastOrNull()
    val empty = drain?.emptyAt?.takeIf { it > now }
    Column(modifier.fillMaxWidth().padding(top = 10.dp).ringCard().padding(horizontal = 18.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.you_strap_chart_title), Modifier.weight(1f),
                color = AppColors.ink, style = GlowType.body.copy(fontWeight = FontWeight.Bold),
            )
            if (drain != null) Column(horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.you_strap_stat_use_value, drain.perDay), color = AppColors.muted, style = GlowType.caption)
                if (drain.early) Text(stringResource(R.string.you_strap_stat_use_early), color = AppColors.muted, style = GlowType.caption)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (points.size < 2 || last == null) {
            Text(stringResource(R.string.you_strap_chart_waiting), color = AppColors.muted, style = GlowType.caption)
            return@Column
        }
        val from = points.first().first
        val to = maxOf(now, last.first, minOf(empty ?: now, from + MAX_DAYS * 86_400L))
        val grid = AppColors.ink.copy(alpha = 0.06f)
        val muted = AppColors.muted
        val ring = AppColors.glass
        val line = AppColors.readable(BatteryLine)
        Ltr {
            Canvas(Modifier.fillMaxWidth().height(140.dp)) {
                val pad = 6.dp.toPx()
                fun x(t: Long) = pad + (size.width - 2 * pad) * ((t - from).toFloat() / (to - from).coerceAtLeast(1)).coerceIn(0f, 1f)
                fun y(p: Int) = pad + (size.height - 2 * pad) * (1f - p / 100f)
                for (p in listOf(0, 50, 100)) drawLine(grid, Offset(0f, y(p)), Offset(size.width, y(p)), 1.dp.toPx())
                val path = Path()
                points.forEachIndexed { i, (t, p) -> if (i == 0) path.moveTo(x(t), y(p)) else path.lineTo(x(t), y(p)) }
                // Flat to now: no new reading means the level held.
                if (now > last.first) path.lineTo(x(now), y(last.second))
                val endX = x(maxOf(now, last.first))
                val wash = Path().apply {
                    addPath(path)
                    lineTo(endX, size.height)
                    lineTo(x(from), size.height)
                    close()
                }
                drawPath(wash, line.copy(alpha = 0.12f))
                drawPath(path, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                if (empty != null) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                    // Straight to empty at [empty]; cut where the chart ends.
                    val startT = maxOf(now, last.first)
                    val endT = minOf(empty, to)
                    val endP = (last.second * (empty - endT) / (empty - startT).coerceAtLeast(1)).toInt()
                    drawLine(muted, Offset(endX, y(last.second)), Offset(x(endT), y(endP)), 1.5.dp.toPx(), pathEffect = dash)
                }
                val dot = Offset(endX, y(last.second))
                drawCircle(ring, 6.dp.toPx(), dot)
                drawCircle(line, 4.dp.toPx(), dot)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(stringResource(R.string.you_strap_chart_from), Modifier.weight(1f), color = muted, style = GlowType.caption)
            if (empty != null) {
                val days = (empty - now) / 86_400.0
                Text(
                    if (days < 1) stringResource(R.string.you_strap_chart_under_a_day)
                    else days.roundToInt().let { pluralStringResource(R.plurals.you_strap_chart_days_left, it, it) },
                    color = muted, style = GlowType.caption,
                )
            }
        }
    }
}

/** The chart looks this far ahead at most, so a slow drain doesn't squeeze the readings into a corner. */
private const val MAX_DAYS = 14L
