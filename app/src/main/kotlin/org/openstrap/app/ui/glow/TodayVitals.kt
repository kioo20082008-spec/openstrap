package org.openstrap.app.ui.glow

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openstrap.app.R
import org.openstrap.app.data.History
import org.openstrap.app.presentation.Metric
import org.openstrap.app.presentation.TodayCopy
import org.openstrap.app.ui.dashboard.DailyHistory
import org.openstrap.app.ui.dashboard.DayUiState
import org.openstrap.app.ui.dashboard.avg
import org.openstrap.app.ui.theme.AppColors
import org.openstrap.app.ui.theme.NumberFamily

/*
 * Today's vitals card (the W1 design): each body signal as a figure and a dot on your 30-day normal. A flat solid
 * card like the rest of the rings design.
 */

/** Within your normal: the good green. Off it, either way: amber, with the word saying which way. */
private val InRange = Color(0xFF3DDC84)
private val OffRange = Color(0xFFFFC24A)

private class Vital(val metric: Metric, val label: String, val today: Float?, val normal: History.Normal?, val asChange: Boolean = false)

/** Heart-rate variability, resting heart rate, breathing and skin temperature against your normal; a row opens its metric. */
@Composable
internal fun TodayVitalsCard(state: DayUiState, history: DailyHistory?, onOpen: (Metric) -> Unit, modifier: Modifier = Modifier) {
    val hrv = rememberNormal(Metric.Hrv, state.date, history)
    val rhr = rememberNormal(Metric.RestingHr, state.date, history)
    val breath = rememberNormal(Metric.Breathing, state.date, history)
    val skin = rememberNormal(Metric.SkinTemperature, state.date, history)
    val names = listOf(
        stringResource(R.string.glow_recovery_hrv), stringResource(R.string.glow_recovery_resting_hr),
        stringResource(R.string.glow_recovery_breathing_rate), stringResource(R.string.glow_recovery_skin_temperature),
    )
    val vitals = remember(state, hrv, rhr, breath, skin) {
        listOf(
            Vital(Metric.Hrv, names[0], state.hrv.avg()?.toFloat(), hrv),
            Vital(Metric.RestingHr, names[1], state.restingHeartRate?.toFloat(), rhr),
            Vital(Metric.Breathing, names[2], state.breathRate.takeIf { it.isNotEmpty() }?.map { it.y }?.average()?.toFloat(), breath),
            Vital(Metric.SkinTemperature, names[3], state.skinTemperature.takeIf { it.isNotEmpty() }?.map { it.y }?.average()?.toFloat(), skin, asChange = true),
        )
    }
    Column(modifier.fillMaxWidth().padding(top = 10.dp).ringCard().padding(horizontal = 18.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.glow_recovery_body_signals), Modifier.weight(1f), color = AppColors.ink, style = GlowType.body.copy(fontWeight = FontWeight.Bold))
            Text(stringResource(R.string.glow_recovery_against_normal), color = AppColors.muted, style = GlowType.caption)
        }
        vitals.forEach { v ->
            RingDivider()
            VitalRow(v) { onOpen(v.metric) }
        }
    }
}

@Composable
private fun VitalRow(v: Vital, onClick: () -> Unit) {
    val direction = History.status(v.today, v.normal)
    val hue = if (direction == null || direction == 0) InRange else OffRange
    val value = v.today?.let { t -> if (v.asChange && v.normal != null) v.metric.formatChange(t - v.normal.mean) else v.metric.format(t) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(v.label, color = AppColors.ink, style = GlowType.body)
            Text(
                if (v.today == null) stringResource(R.string.glow_today_vitals_waiting) else TodayCopy.normalWord(direction),
                color = if (v.today == null || direction == null) AppColors.muted else AppColors.readable(hue), style = GlowType.caption,
            )
        }
        Ltr { RangeBar(v, hue) }
        Spacer(Modifier.width(14.dp))
        Ltr {
            Row(Modifier.widthIn(min = 72.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Start) {
                Text(value ?: "–", color = AppColors.ink, style = TextStyle(fontFamily = NumberFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, textDirection = TextDirection.Ltr), maxLines = 1)
                if (value != null && v.metric.unit.isNotEmpty()) {
                    Spacer(Modifier.width(4.dp))
                    Text(v.metric.unit, color = AppColors.muted, style = GlowType.caption, maxLines = 1, modifier = Modifier.padding(bottom = 2.dp))
                }
            }
        }
    }
}

/** Your normal as a band on a line, the reading as a dot ringed in the card's colour; nothing but the line until there's a normal. */
@Composable
private fun RangeBar(v: Vital, hue: Color) {
    val track = AppColors.ink.copy(alpha = 0.08f)
    val band = AppColors.ink.copy(alpha = 0.14f)
    val ring = AppColors.glass
    val dot = AppColors.readable(hue)
    Canvas(Modifier.width(104.dp).height(16.dp)) {
        val n = v.normal
        val y = size.height / 2
        drawLine(track, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round)
        if (n == null) return@Canvas
        val spread = (n.high - n.low).coerceAtLeast(0.1f)
        val lo = n.low - spread
        val hi = n.high + spread
        fun x(q: Float) = ((q - lo) / (hi - lo)).coerceIn(0f, 1f) * size.width
        drawLine(band, Offset(x(n.low), y), Offset(x(n.high), y), 8.dp.toPx(), StrokeCap.Round)
        val t = v.today ?: return@Canvas
        drawCircle(ring, 6.dp.toPx(), Offset(x(t), y))
        drawCircle(dot, 4.dp.toPx(), Offset(x(t), y))
    }
}
