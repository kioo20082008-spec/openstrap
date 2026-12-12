package org.openstrap.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import android.text.TextPaint
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.unit.ColorProvider
import org.openstrap.app.MainActivity
import org.openstrap.app.R
import org.openstrap.app.i18n.Strings
import org.openstrap.app.data.WidgetKind
import org.openstrap.app.ui.glow.draw.drawGhostLine
import org.openstrap.app.ui.glow.draw.drawStageStrip
import org.openstrap.app.ui.glow.draw.ghostLineGeometry
import org.openstrap.app.ui.glow.draw.renderToBitmap
import org.openstrap.app.ui.theme.MetricColors
import org.openstrap.app.ui.theme.SportIcons

/**
 * The Moment widget (widgets spec 3.1): what matters now, following the day as Today's hero does, from the same
 * moment, sentences and numbers. A glow card in the moment's light and mood, never leading with a metric whose own
 * widget is placed. The whole widget opens Today, or the live screen while a workout records; in the workout window
 * its Start opens Ready with your usual sport. It refreshes at each moment's end and, while it counts minutes, every
 * five ([WidgetUpdater.scheduleMoment]).
 */
class MomentWidget : LoadingWidget<MomentWidgetModel>(WidgetKind.Moment) {
    override fun shown(data: WidgetData, context: Context): MomentWidgetModel = load(data, context.widgets)

    override fun sample(): MomentWidgetModel = java.time.ZoneId.systemDefault().let { WidgetSamples.moment(java.time.LocalDate.now(it), it) }

    @Composable
    override fun Content(data: MomentWidgetModel) = MomentContent(data)

    companion object {
        /**
         * Everything Today's hero reads, as one refresh read it ([WidgetSnapshot.gather]): the moment's inputs, today's
         * Recovery and Energy, last night as the Sleep tab reads it, the workouts, the day's heart rate and steps. Then
         * the alarm for the next change, from the same inputs.
         */
        internal fun load(data: WidgetData, widgets: WidgetUpdater): MomentWidgetModel {
            val input = checkNotNull(data.momentWidget) { "not read for Moment" }.getOrThrow()
            val forced = WidgetRefresh.momentOverride
            val model = MomentWidgetModel.from(input, data.now, data.zone, forced)
            // The debug gallery's forced moment has no end of its own.
            if (forced == null) widgets.scheduleMoment(input.inputs, model.tick, data.now, data.zone)
            return WidgetRefresh.moodOverride?.let { model.copy(mood = it) } ?: model
        }
    }
}

/** The Moment widget's receiver. Its first placed sets the moment's alarm as it renders, its last removed clears it. */
class MomentWidgetReceiver : PlacedWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MomentWidget()
}

/* ------------------------------------------------------------------------------------------------ */
/* Taps                                                                                              */
/* ------------------------------------------------------------------------------------------------ */

/** Today, as it is now (spec 4): its root, over whatever tab or page was showing. */
internal fun openToday(context: Context): Intent =
    Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_MOMENT, MainActivity.MOMENT_NOW).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)

/* ------------------------------------------------------------------------------------------------ */
/* Layout                                                                                            */
/* ------------------------------------------------------------------------------------------------ */

/** The moment's name: every widget's title (spec 3.1). */
private val NameStyle = WidgetType.title

/** The sport's name while recording: Body 500 on the Small, the hero's light type on the Wide and Large. */
private val SportStyle = WidgetType.body.copy(fontWeight = FontWeight.Medium)

/** Open's word, black on its white pill. */
private val OpenStyle = WidgetType.body.copy(color = ColorProvider(Color.Black), fontWeight = FontWeight.Medium)

/** Room for the dots, the chart, play and the tile beside the backgrounds, in the bitmap budget. */
private const val BITMAP_EXTRA = 1.4

/** The moment's glow behind, then the size's content. */
@Composable
private fun MomentContent(m: MomentWidgetModel) {
    val context = LocalContext.current
    val open = if (m.opensLive) openLiveWorkout(context) else openToday(context)
    // While a workout records, the recording is the news and the live screen shows the strap: no status line.
    GlowWidget(
        m.light.style(m.mood), open, BITMAP_EXTRA, showStatus = m.recording == null,
        hue = if (m.mood == org.openstrap.app.ui.glow.draw.GlowMood.Day) RingWidget.Energy else RingWidget.Sleep,
    ) { f ->
        val r = m.recording
        when {
            r != null -> FlatRecording(r, f)
            f.bucket == WidgetSizes.Small -> if (m.meters != null) MomentSmall(m, m.meters, f) else SmallContent(m, f)
            f.bucket == WidgetSizes.Wide -> if (m.meters != null) FlatContent(m, m.meters, f)
            else WideContent(m, MomentLayout.wide(m, f.contentWidth, f.contentHeight, f.fontScale, f.status), f)
            else -> if (m.meters != null) FlatContent(m, m.meters, f)
            else WideContent(m, MomentLayout.large(m, f.contentWidth, f.contentHeight, f.fontScale, f.status), f)
        }
    }
}

/** The half gap above and below at the cell's real height; the gaps between are weights and share the rest. */
private fun edge(fit: MomentLayout.Fit, f: WidgetFrame): Float = fit.edgeGap(f.drawHeight - 2 * WidgetSizes.PADDING_DP)

/** Small: the name, the number (with Start beside it in the workout window), its word; or the recording's. */
@Composable
private fun ColumnScope.SmallContent(m: MomentWidgetModel, f: WidgetFrame) {
    val fit = MomentLayout.small(m, f.contentWidth, f.contentHeight, f.fontScale, f.status)
    val edge = edge(fit, f)
    Spacer(GlanceModifier.height(edge.dp))
    Top(fit, f, edge)
    val r = m.recording
    if (r != null) {
        if (fit.tile > 0f) { Gap(); Tile(r, fit.tile, f) }
        fit.sport?.let { Gap(); Text(it.text, style = SportStyle.copy(fontSize = it.sp.sp), maxLines = 1) }
        fit.since?.let { Gap(); Since(it, f) }
    } else if (fit.dot > 0f) {
        Gap()
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            DotNumber(m.number.orEmpty(), fit.dot, f.density, m.numberDescription)
            if (fit.play) {
                Spacer(GlanceModifier.defaultWeight())
                Play(m, f)
            }
        }
        fit.word?.let { Gap(); Text(it.text, style = WidgetType.word.copy(fontSize = it.sp.sp), maxLines = 1) }
    } else {
        fit.waiting?.let { Gap(); Text(it.text, style = WidgetType.secondary.copy(fontSize = it.sp.sp), maxLines = 1) }
        if (fit.play) { Gap(); Play(m, f) }
    }
    Spacer(GlanceModifier.height(edge.dp))
}

/** Wide and Large: the name, the sentence, the number row, the Large's chart; or the recording's. */
@Composable
private fun ColumnScope.WideContent(m: MomentWidgetModel, fit: MomentLayout.Fit, f: WidgetFrame) {
    val edge = edge(fit, f)
    Spacer(GlanceModifier.height(edge.dp))
    val r = m.recording
    if (r != null) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Name(fit.name)
            Spacer(GlanceModifier.defaultWeight())
            if (fit.open) OpenPill(f)
        }
        if (fit.tile > 0f) { Gap(); Tile(r, fit.tile, f) }
        fit.sport?.let { Gap(); Text(it.text, style = WidgetType.hero.copy(fontSize = it.sp.sp), maxLines = 1) }
        fit.since?.let { Gap(); Since(it, f) }
    } else {
        Top(fit, f, edge)
        fit.sentence?.let { Gap(); Text(it.text, style = WidgetType.hero.copy(fontSize = it.sp.sp), maxLines = MomentLayout.SENTENCE_LINES) }
        fit.row?.let { Gap(); NumberRow(m, it, f) }
        fit.waiting?.let { Gap(); Text(it.text, style = WidgetType.secondary.copy(fontSize = it.sp.sp), maxLines = 1) }
        if (fit.chart > 0f) m.chart?.let { Gap(); Chart(it, fit.chart, f) }
    }
    Spacer(GlanceModifier.height(edge.dp))
}

/**
 * Wide and Large in the flat look (the owner's WG2 mockup): the moment's name as the headline with one muted line of
 * its advice under it and the day and the clock at the end, then three meters, Sleep, Recovery and Energy, each a
 * label, an 8 dp bar in its hue and the value. The Large adds the moment's chart under them when there's room. Short
 * of room the advice goes first.
 */
@Composable
private fun ColumnScope.FlatContent(m: MomentWidgetModel, meters: MomentMeters, f: WidgetFrame) {
    val context = LocalContext.current
    val w = f.flatWidth
    val status = f.status
    val endW = if (status != null) StatusButton.SIZE_DP else fontWidth(context, m.day.orEmpty(), Flat.LINE_SP) + 36f
    val textW = (w - endW - 8f).coerceAtLeast(w * 0.5f)
    val headH = fontLine(context, HEADLINE_SP, strong = true)
    val adviceH = fontLine(context, ADVICE_SP)
    val rowH = maxOf(fontLine(context, Flat.ROW_SP), FlatNumeral.height(METER_VALUE_SP))
    val metersH = 3 * rowH + 2 * METER_GAP_DP
    val advice = (m.sentences + listOfNotNull(m.waiting)).let { all -> all.firstOrNull { fontWidth(context, it, ADVICE_SP) <= textW } ?: all.lastOrNull() }
    val showAdvice = advice != null && maxOf(headH + 4f + adviceH, if (status != null) StatusButton.SIZE_DP else 0f) + 8f + metersH <= f.flatHeight + 0.5f
    val topH = maxOf(headH + (if (showAdvice) 4f + adviceH else 0f), if (status != null) StatusButton.SIZE_DP else 0f)
    val chartH = if (f.bucket == WidgetSizes.Large && m.chart != null) {
        (f.flatHeight - topH - metersH - 2 * 14f - MomentLayout.CHART_LABEL_GAP_DP - WidgetText.line(WidgetText.CAPTION_SP, f.fontScale))
            .coerceAtMost(72f).takeIf { it >= 32f } ?: 0f
    } else 0f
    if (status != null) f.spot.put(0f, status)
    val head: @Composable () -> Unit = {
        Column(GlanceModifier.width(textW.dp), horizontalAlignment = if (WidgetRtl) Alignment.End else Alignment.Start) {
            FontText(m.name, HEADLINE_SP, Flat.Ink, strong = true, maxWidthDp = textW)
            if (showAdvice && advice != null) {
                Spacer(GlanceModifier.height(4.dp))
                FontText(advice, ADVICE_SP, Flat.Muted, maxWidthDp = textW)
            }
        }
    }
    val end: @Composable () -> Unit = {
        if (status != null) StatusButtonView(status, f) else Clock(m.day)
    }
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        if (WidgetRtl) { end(); Spacer(GlanceModifier.defaultWeight()); head() }
        else { head(); Spacer(GlanceModifier.defaultWeight()); end() }
    }
    Spacer(GlanceModifier.defaultWeight())
    Column(GlanceModifier.fillMaxWidth()) {
        val labels = listOf(
            Triple(Strings.app.get(R.string.widget_sleep_name), meters.sleep, Flat.Sleep) to meters.sleep?.toString(),
            Triple(Strings.app.get(R.string.widget_recovery_name), meters.recovery, Flat.Recovery) to meters.recovery?.let { "$it%" },
            Triple(Strings.app.get(R.string.widget_energy_name), meters.energy, Flat.Energy) to meters.energy?.toString(),
        )
        labels.forEachIndexed { i, (meter, value) ->
            if (i > 0) Spacer(GlanceModifier.height(METER_GAP_DP.dp))
            MeterRow(meter.first, meter.second, meter.third, value ?: NO_VALUE, rowH, f)
        }
    }
    if (chartH > 0f) m.chart?.let {
        Spacer(GlanceModifier.defaultWeight())
        Chart(it, chartH, f)
    }
}

/** A meter: its label, the bar ([value] of 100 in [hue] on the track), the [text] bold at the end. */
@Composable
private fun MeterRow(label: String, value: Int?, hue: Color, text: String, rowH: Float, f: WidgetFrame) {
    val context = LocalContext.current
    val track = (f.flatDrawWidth - METER_LABEL_DP - METER_VALUE_DP - 2 * METER_SIDE_GAP_DP).coerceAtLeast(8f)
    val bar = ImageProvider(meterBitmap(track, METER_BAR_DP, (value ?: 0).coerceIn(0, 100) / 100f, hue, f.density))
    val fit = FlatNumeral.measure(context, text, null, METER_VALUE_SP, METER_VALUE_DP)
    val labelView: @Composable () -> Unit = {
        Box(GlanceModifier.width(METER_LABEL_DP.dp), contentAlignment = if (WidgetRtl) Alignment.CenterEnd else Alignment.CenterStart) {
            FontText(label, Flat.ROW_SP, Flat.Label, maxWidthDp = METER_LABEL_DP)
        }
    }
    val valueView: @Composable () -> Unit = {
        Box(GlanceModifier.width(METER_VALUE_DP.dp), contentAlignment = if (WidgetRtl) Alignment.CenterStart else Alignment.CenterEnd) {
            FlatNumber(text, null, fit, f.density, "$label $text")
        }
    }
    Row(GlanceModifier.fillMaxWidth().height(rowH.dp), verticalAlignment = Alignment.CenterVertically) {
        if (WidgetRtl) {
            valueView()
            Spacer(GlanceModifier.width(METER_SIDE_GAP_DP.dp))
            Image(bar, null, GlanceModifier.defaultWeight().height(METER_BAR_DP.dp), contentScale = ContentScale.FillBounds)
            Spacer(GlanceModifier.width(METER_SIDE_GAP_DP.dp))
            labelView()
        } else {
            labelView()
            Spacer(GlanceModifier.width(METER_SIDE_GAP_DP.dp))
            Image(bar, null, GlanceModifier.defaultWeight().height(METER_BAR_DP.dp), contentScale = ContentScale.FillBounds)
            Spacer(GlanceModifier.width(METER_SIDE_GAP_DP.dp))
            valueView()
        }
    }
}

/**
 * The Small in the flat look: the moment's name as the headline (two lines at most) with the strap's button at its
 * end, then the three meters, Sleep, Recovery and Energy, each its label and value over a 6 dp bar in its hue. Short of
 * room the name keeps one line, then the meters drop their labels for a dot, the bar and the value on one line.
 */
@Composable
private fun ColumnScope.MomentSmall(m: MomentWidgetModel, meters: MomentMeters, f: WidgetFrame) {
    val context = LocalContext.current
    val w = f.flatWidth
    val status = f.status
    // In the workout window, Start (light, as everywhere) at the title's end, unless the strap's button is there.
    val play = m.start.takeIf { status == null }
    val endW = if (status != null) StatusButton.SIZE_DP else if (play != null) SMALL_PLAY_DP else 0f
    val titleW = (w - (if (endW > 0f) endW + 6f else 0f)).coerceAtLeast(w * 0.5f)
    val labelH = maxOf(fontLine(context, Flat.ROW_SP), FlatNumeral.height(SMALL_VALUE_SP))
    val full = 3 * (labelH + SMALL_BAR_GAP_DP + SMALL_BAR_DP) + 2 * SMALL_METER_GAP_DP
    val compact = 3 * maxOf(FlatNumeral.height(SMALL_VALUE_SP), Flat.DOT_DP) + 2 * SMALL_METER_GAP_DP
    val statusH = endW
    fun fits(lines: Int, metersH: Float): android.text.StaticLayout? {
        val title = linesLayout(context, m.name, SMALL_HEAD_SP, Flat.Ink, true, titleW, lines)
        return title.takeIf { maxOf(linesHeight(context, it), statusH) + SMALL_TITLE_GAP_DP + metersH <= f.flatHeight + 0.5f }
    }
    var labels = true
    val title = fits(2, full) ?: fits(1, full) ?: run { labels = false; fits(2, compact) ?: linesLayout(context, m.name, SMALL_HEAD_SP, Flat.Ink, true, titleW, 1) }
    if (status != null) f.spot.put(0f, status)
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        val button: @Composable () -> Unit = {
            if (status != null) StatusButtonView(status, f)
            else if (play != null) Image(
                ImageProvider(playBitmap(SMALL_PLAY_DP, SMALL_PLAY_ICON_DP, f.density)),
                contentDescription = m.startLabel,
                modifier = GlanceModifier.size(SMALL_PLAY_DP.dp).clickable(actionStartActivity(openReady(context, play))),
                contentScale = ContentScale.FillBounds,
            )
        }
        if (WidgetRtl) { button(); Spacer(GlanceModifier.defaultWeight()); FlatLines(title) }
        else { FlatLines(title); Spacer(GlanceModifier.defaultWeight()); button() }
    }
    Spacer(GlanceModifier.defaultWeight())
    Column(GlanceModifier.fillMaxWidth()) {
        meterItems(meters).forEachIndexed { i, (label, value, hue) ->
            if (i > 0) Spacer(GlanceModifier.height(SMALL_METER_GAP_DP.dp))
            SmallMeter(label, value.first, hue, value.second ?: NO_VALUE, labels, labelH, f)
        }
    }
}

/** The three meters, Sleep, Recovery and Energy: each its label, its value of 100 with its text, and its hue. */
private fun meterItems(meters: MomentMeters): List<Triple<String, Pair<Int?, String?>, Color>> = listOf(
    Triple(Strings.app.get(R.string.widget_sleep_name), meters.sleep to meters.sleep?.toString(), Flat.Sleep),
    Triple(Strings.app.get(R.string.widget_recovery_name), meters.recovery to meters.recovery?.let { "$it%" }, Flat.Recovery),
    Triple(Strings.app.get(R.string.widget_energy_name), meters.energy to meters.energy?.toString(), Flat.Energy),
)

/** A Small's meter: its label and value over the bar, or ([labels] off) a dot, the bar and the value on one line. */
@Composable
private fun SmallMeter(label: String, value: Int?, hue: Color, text: String, labels: Boolean, labelH: Float, f: WidgetFrame) {
    val context = LocalContext.current
    val share = (value ?: 0).coerceIn(0, 100) / 100f
    val fit = FlatNumeral.measure(context, text, null, SMALL_VALUE_SP, SMALL_VALUE_DP)
    val number: @Composable () -> Unit = { FlatNumber(text, null, fit, f.density, "$label $text") }
    if (labels) {
        Column(GlanceModifier.fillMaxWidth()) {
            Row(GlanceModifier.fillMaxWidth().height(labelH.dp), verticalAlignment = Alignment.CenterVertically) {
                val name: @Composable () -> Unit = { FontText(label, Flat.ROW_SP, Flat.Label, maxWidthDp = f.flatWidth - SMALL_VALUE_DP - 4f) }
                if (WidgetRtl) { number(); Spacer(GlanceModifier.defaultWeight()); name() }
                else { name(); Spacer(GlanceModifier.defaultWeight()); number() }
            }
            Spacer(GlanceModifier.height(SMALL_BAR_GAP_DP.dp))
            Image(
                ImageProvider(meterBitmap(f.flatDrawWidth, SMALL_BAR_DP, share, hue, f.density)), null,
                GlanceModifier.fillMaxWidth().height(SMALL_BAR_DP.dp), contentScale = ContentScale.FillBounds,
            )
        }
        return
    }
    val track = (f.flatDrawWidth - Flat.DOT_DP - SMALL_VALUE_DP - 2 * SMALL_SIDE_GAP_DP).coerceAtLeast(8f)
    val bar = ImageProvider(meterBitmap(track, SMALL_BAR_DP, share, hue, f.density))
    val valueBox: @Composable () -> Unit = {
        Box(GlanceModifier.width(SMALL_VALUE_DP.dp), contentAlignment = if (WidgetRtl) Alignment.CenterStart else Alignment.CenterEnd) { number() }
    }
    Row(GlanceModifier.fillMaxWidth().height(fit.height.dp), verticalAlignment = Alignment.CenterVertically) {
        if (WidgetRtl) {
            valueBox()
            Spacer(GlanceModifier.width(SMALL_SIDE_GAP_DP.dp))
            Image(bar, null, GlanceModifier.defaultWeight().height(SMALL_BAR_DP.dp), contentScale = ContentScale.FillBounds)
            Spacer(GlanceModifier.width(SMALL_SIDE_GAP_DP.dp))
            Dot(hue)
        } else {
            Dot(hue)
            Spacer(GlanceModifier.width(SMALL_SIDE_GAP_DP.dp))
            Image(bar, null, GlanceModifier.defaultWeight().height(SMALL_BAR_DP.dp), contentScale = ContentScale.FillBounds)
            Spacer(GlanceModifier.width(SMALL_SIDE_GAP_DP.dp))
            valueBox()
        }
    }
}

/** The Small's headline, sp; its meters' value size, the value column, the bar, the gaps, dp. */
private const val SMALL_HEAD_SP = 14f
private const val SMALL_VALUE_SP = 13f
private const val SMALL_VALUE_DP = 36f
private const val SMALL_BAR_DP = 6f
private const val SMALL_BAR_GAP_DP = 4f
private const val SMALL_METER_GAP_DP = 7f
private const val SMALL_SIDE_GAP_DP = 6f
private const val SMALL_TITLE_GAP_DP = 8f
private const val SMALL_PLAY_DP = 32f
private const val SMALL_PLAY_ICON_DP = 13f

/**
 * While a workout records, in the flat look, at every size: the sport at the top (its tile, its name and "Recording
 * since 17:42", and Open, a light pill, on the Wide and Large; its icon and name on the Small), the active time big as
 * the hero, and the latest heart rate under it with a dot in the heart's hue. The whole widget opens the live screen.
 */
@Composable
private fun ColumnScope.FlatRecording(r: MomentRecording, f: WidgetFrame) {
    val context = LocalContext.current
    val small = f.bucket == WidgetSizes.Small
    val w = f.flatWidth
    val bpm = Strings.app.get(R.string.core_detail_label_bpm_latest)
    // The heart's line: the rate and its unit, and the start on the Small, which has no line for it at the top.
    val heart: List<Pair<String, Color>> = r.heartRate?.let { hr ->
        listOf(hr.toString() to Flat.Ink, " $bpm" to Flat.Muted)
    } ?: if (small) listOf(r.sinceShort to Flat.Muted) else emptyList()
    val heartH = if (heart.isEmpty()) 0f else fontLine(context, REC_LINE_SP) + REC_HEART_GAP_DP
    val topH = if (small) maxOf(fontLine(context, Flat.LABEL_SP), REC_ICON_DP) else REC_TILE_DP
    val long = r.activeMillis >= LONG_TIMER_MS
    val base = when (f.bucket) {
        WidgetSizes.Small -> 34f
        WidgetSizes.Large -> 64f
        else -> 46f
    }
    val byHeight = (f.flatHeight - topH - Flat.TOP_GAP_DP - heartH) / (TIMER_LINE * f.fontScale)
    val timerSp = minOf(base, byHeight, timerSpForWidth(w, long, f.fontScale)).coerceAtLeast(14f)
    if (small) {
        Row(GlanceModifier.fillMaxWidth().height(topH.dp), verticalAlignment = Alignment.CenterVertically) {
            val icon: @Composable () -> Unit = {
                Image(
                    ImageProvider(iconBitmap(SportIcons.of(r.sport.shownType), Flat.Steps, REC_ICON_DP, f.density)), null,
                    GlanceModifier.size(REC_ICON_DP.dp), contentScale = ContentScale.FillBounds,
                )
            }
            val name: @Composable () -> Unit = {
                FontText(r.sport.name, Flat.LABEL_SP, Flat.Label, medium = true, maxWidthDp = w - REC_ICON_DP - Flat.DOT_GAP_DP)
            }
            if (WidgetRtl) { Spacer(GlanceModifier.defaultWeight()); name(); Spacer(GlanceModifier.width(Flat.DOT_GAP_DP.dp)); icon() }
            else { icon(); Spacer(GlanceModifier.width(Flat.DOT_GAP_DP.dp)); name() }
        }
    } else {
        RecordingTop(r, f)
    }
    Spacer(GlanceModifier.defaultWeight())
    FlatTimer(r, timerSp)
    if (heart.isNotEmpty()) {
        Spacer(GlanceModifier.height(REC_HEART_GAP_DP.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val dot: @Composable () -> Unit = { Dot(Flat.Heart) }
            val line: @Composable () -> Unit = { ToneText(heart, REC_LINE_SP, w - Flat.DOT_DP - Flat.DOT_GAP_DP) }
            if (WidgetRtl) { line(); Spacer(GlanceModifier.width(Flat.DOT_GAP_DP.dp)); dot() }
            else { dot(); Spacer(GlanceModifier.width(Flat.DOT_GAP_DP.dp)); line() }
        }
    }
}

/** The Wide's and Large's top row: the sport's tile, its name over "Recording since 17:42", and Open at the end. */
@Composable
private fun RecordingTop(r: MomentRecording, f: WidgetFrame) {
    val context = LocalContext.current
    val (pill, pillW) = lightPill(context, MomentLayout.OPEN, REC_PILL_DP, f.density)
    val room = (f.flatWidth - REC_TILE_DP - pillW - 2 * REC_ROW_GAP_DP).coerceAtLeast(40f)
    val tile: @Composable () -> Unit = {
        Image(
            ImageProvider(
                tileBitmap(SportIcons.of(r.sport.shownType), REC_TILE_DP, REC_TILE_CORNER_DP, REC_TILE_ICON_DP, f.density, Flat.Steps.copy(alpha = 0.12f), Flat.Steps),
            ),
            null, GlanceModifier.size(REC_TILE_DP.dp), contentScale = ContentScale.FillBounds,
        )
    }
    val texts: @Composable () -> Unit = {
        Column(horizontalAlignment = if (WidgetRtl) Alignment.End else Alignment.Start) {
            FontText(r.sport.name, REC_NAME_SP, Flat.Ink, strong = true, maxWidthDp = room)
            Spacer(GlanceModifier.height(2.dp))
            FontText(r.since, Flat.LINE_SP, Flat.Muted, maxWidthDp = room)
        }
    }
    val open: @Composable () -> Unit = {
        Image(
            ImageProvider(pill), MomentLayout.OPEN,
            GlanceModifier.size(pillW.dp, REC_PILL_DP.dp).clickable(actionStartActivity(openLiveWorkout(context))),
            contentScale = ContentScale.FillBounds,
        )
    }
    Row(GlanceModifier.fillMaxWidth().height(REC_TILE_DP.dp), verticalAlignment = Alignment.CenterVertically) {
        if (WidgetRtl) {
            open(); Spacer(GlanceModifier.defaultWeight()); texts(); Spacer(GlanceModifier.width(REC_ROW_GAP_DP.dp)); tile()
        } else {
            tile(); Spacer(GlanceModifier.width(REC_ROW_GAP_DP.dp)); texts(); Spacer(GlanceModifier.defaultWeight()); open()
        }
    }
}

/**
 * The live timer in the flat look: a RemoteViews Chronometer, which ticks on its own with no widget updates, at [sp]
 * (the system font scales it). Its base puts the workout's active time at now; paused, it stands still.
 */
@Composable
private fun FlatTimer(r: MomentRecording, sp: Float) {
    val context = LocalContext.current
    val views = RemoteViews(context.packageName, R.layout.widget_chronometer_flat).apply {
        val base = MomentRecording.chronometerBase(SystemClock.elapsedRealtime(), System.currentTimeMillis(), r)
        setChronometer(R.id.widget_chronometer_flat, base, null, !r.paused)
        setTextViewTextSize(R.id.widget_chronometer_flat, TypedValue.COMPLEX_UNIT_SP, sp)
    }
    AndroidRemoteViews(views)
}

/** The timer's size, sp, at which "0:00:00" ("00:00" while it's under the hour mark) is no wider than [w] dp. */
private fun timerSpForWidth(w: Float, long: Boolean, fontScale: Float): Float {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textSize = 100f
        letterSpacing = -0.02f
    }
    val perSp = paint.measureText(if (long) "0:00:00" else "00:00") / 100f
    return w * 0.96f / (perSp * fontScale).coerceAtLeast(0.01f)
}

/** The timer's line for its size, and the active time from which it's sized for hours (it may pass the hour unseen). */
private const val TIMER_LINE = 1.2f
private const val LONG_TIMER_MS = 45 * 60 * 1000L

/** The recording's sport tile, its icon, its corner, the Small's icon, Open's height, the gaps, dp; the lines, sp. */
private const val REC_TILE_DP = 40f
private const val REC_TILE_ICON_DP = 20f
private const val REC_TILE_CORNER_DP = 12f
private const val REC_ICON_DP = 16f
private const val REC_PILL_DP = 34f
private const val REC_ROW_GAP_DP = 10f
private const val REC_HEART_GAP_DP = 6f
private const val REC_NAME_SP = 14f
private const val REC_LINE_SP = 12f

/** The day's name and the live clock beside it, muted. */
@Composable
private fun Clock(day: String?) {
    val context = LocalContext.current
    val clock: @Composable () -> Unit = { AndroidRemoteViews(RemoteViews(context.packageName, R.layout.widget_clock)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (WidgetRtl) {
            clock()
            day?.let { Spacer(GlanceModifier.width(4.dp)); FontText(it, Flat.LINE_SP, Flat.Muted) }
        } else {
            day?.let { FontText(it, Flat.LINE_SP, Flat.Muted); Spacer(GlanceModifier.width(4.dp)) }
            clock()
        }
    }
}

/** The headline and its advice, sp; a meter's label and value columns, its bar, the gaps, dp. */
private const val HEADLINE_SP = 16f
private const val ADVICE_SP = 11.5f
private const val METER_LABEL_DP = 62f
private const val METER_VALUE_DP = 38f
private const val METER_SIDE_GAP_DP = 10f
private const val METER_BAR_DP = 8f
private const val METER_GAP_DP = 10f
private const val METER_VALUE_SP = 14f

/** A meter's value while there's none. */
private const val NO_VALUE = "–"

@Composable
private fun Name(name: MomentLayout.Line) = Text(name.text, style = NameStyle.copy(fontSize = name.sp.sp), maxLines = 1)

/** The top row: the moment's name, with the strap status button at its right when it shows (spec 5), [above] dp under the content's top. */
@Composable
private fun Top(fit: MomentLayout.Fit, f: WidgetFrame, above: Float) {
    val top = fit.top
    if (top != null) TopRowView(fit.name.text, null, top, f, above, NameStyle) else Name(fit.name)
}

/** The dots with the word beside them, the figure or the Start button on the right, bottoms aligned. */
@Composable
private fun NumberRow(m: MomentWidgetModel, row: MomentLayout.NumberRow, f: WidgetFrame) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        DotNumber(m.number.orEmpty(), row.dot, f.density, m.numberDescription)
        row.word?.let {
            Spacer(GlanceModifier.width(MomentLayout.WORD_GAP_DP.dp))
            Text(it.text, style = WidgetType.word.copy(fontSize = it.sp.sp), maxLines = 1)
        }
        Spacer(GlanceModifier.defaultWeight())
        when {
            row.play -> Play(m, f)
            row.figure != null -> Text(row.figure.text, style = WidgetType.secondary.copy(fontSize = row.figure.sp.sp), maxLines = 1)
        }
    }
}

/** The Start button, white with the black play triangle, opening Ready with your usual sport. */
@Composable
private fun Play(m: MomentWidgetModel, f: WidgetFrame) {
    val sport = m.start ?: return
    val context = LocalContext.current
    Image(
        ImageProvider(playBitmap(MomentLayout.PLAY_DP, StartLayout.PLAY_ICON_DP, f.density)),
        contentDescription = m.startLabel,
        modifier = GlanceModifier.size(MomentLayout.PLAY_DP.dp).clickable(actionStartActivity(openReady(context, sport))),
        contentScale = ContentScale.FillBounds,
    )
}

/** The chart [height] dp high across the content, its times under it as Captions. */
@Composable
private fun Chart(chart: MomentChart, height: Float, f: WidgetFrame) {
    val w = f.flatDrawWidth * f.density
    val h = height * f.density
    val bitmap = renderToBitmap(w, h) { c ->
        when (chart.kind) {
            MomentChartKind.Stages -> drawStageStrip(c, chart.stages, w, h)
            MomentChartKind.Line -> ghostLineGeometry(chart.shares, null, 1f, w, h, f.density)?.let { drawGhostLine(c, it, Color.White, f.density) }
        }
    }
    Column(GlanceModifier.fillMaxWidth()) {
        Image(
            ImageProvider(bitmap),
            contentDescription = chart.description,
            modifier = GlanceModifier.fillMaxWidth().height(height.dp),
            contentScale = ContentScale.FillBounds,
        )
        Spacer(GlanceModifier.height(MomentLayout.CHART_LABEL_GAP_DP.dp))
        Row(GlanceModifier.fillMaxWidth()) {
            Text(chart.from, style = WidgetType.caption, maxLines = 1)
            Spacer(GlanceModifier.defaultWeight())
            Text(chart.to, style = WidgetType.caption, maxLines = 1)
        }
    }
}

/** The sport's tile, [size] dp, as Start's. */
@Composable
private fun Tile(r: MomentRecording, size: Float, f: WidgetFrame) {
    val corner = StartLayout.TILE_CORNER_DP * size / StartLayout.TILE_DP
    val icon = (size * StartLayout.ICON_DP / StartLayout.TILE_DP).coerceIn(StartLayout.ICON_DP, 28f)
    Image(
        ImageProvider(tileBitmap(SportIcons.of(r.sport.shownType), size, corner, icon, f.density)),
        contentDescription = null,
        modifier = GlanceModifier.size(size.dp),
        contentScale = ContentScale.FillBounds,
    )
}

/** The red recording dot and "Recording since 17:42". */
@Composable
private fun Since(line: MomentLayout.Line, f: WidgetFrame) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            ImageProvider(dotBitmap(MetricColors.heart, f.density)),
            contentDescription = null,
            modifier = GlanceModifier.size(MomentLayout.REC_DOT_DP.dp),
            contentScale = ContentScale.FillBounds,
        )
        Spacer(GlanceModifier.width(MomentLayout.REC_DOT_GAP_DP.dp))
        Text(line.text, style = WidgetType.secondary.copy(fontSize = line.sp.sp), maxLines = 1)
    }
}

/** Open, a white pill as Start's while recording, opening the live screen. */
@Composable
private fun OpenPill(f: WidgetFrame) {
    val context = LocalContext.current
    val w = MomentLayout.openWidth(f.fontScale)
    Box(
        GlanceModifier.size(w.dp, MomentLayout.PLAY_DP.dp)
            .background(ImageProvider(pillBitmap(w, MomentLayout.PLAY_DP, f.density)), ContentScale.FillBounds)
            .clickable(actionStartActivity(openLiveWorkout(context))),
        contentAlignment = Alignment.Center,
    ) { Text(MomentLayout.OPEN, style = OpenStyle, maxLines = 1) }
}
