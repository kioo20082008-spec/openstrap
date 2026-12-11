package org.openstrap.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.appwidget.GlanceAppWidget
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
import org.openstrap.app.R
import org.openstrap.app.data.DayWindow
import org.openstrap.app.data.DetailRoutes
import org.openstrap.app.data.Summaries
import org.openstrap.app.data.WidgetKind
import org.openstrap.app.ui.glow.draw.GlowMood

/**
 * The Steps widget (widgets spec 3.3): today's steps against the goal, glanceable all day. The Wide adds how far
 * to go, the Large this week day by day, in the flat look. The whole widget opens the Steps detail.
 */
class StepsWidget : LoadingWidget<StepsWidget.Shown>(WidgetKind.Steps) {
    override fun shown(data: WidgetData, context: Context): Shown = load(data)

    override fun sample(): Shown = Shown(WidgetSamples.steps(java.time.LocalDate.now()), GlowMood.Day)

    @Composable
    override fun Content(data: Shown) = StepsContent(data)

    /** What the widget shows and the light it's lit in. */
    data class Shown(val model: StepsWidgetModel, val mood: GlowMood)

    companion object {
        /**
         * Today's steps as Today's Steps card counts them: the synced minutes with the strap's live total on top
         * ([org.openstrap.app.data.LiveSteps]), the day's line from the minutes hour by hour, the goal from settings,
         * and this week's earlier days from the daily totals the app's week shows. The mood from the moment now
         * ([widgetMood]).
         */
        internal fun load(data: WidgetData): Shown {
            val read = checkNotNull(data.steps) { "not read for Steps" }
            val at = data.now.atZone(data.zone)
            val today = at.toLocalDate()
            val goal = read.goal.getOrThrow()
            val model = read.day?.let { d ->
                val hourly = Summaries.hourlySteps(d.minutes, DayWindow.of(today, data.zone).from)
                StepsWidgetModel.from(today, d.steps, hourly, at.hour, goal, d.past)
            } ?: StepsWidgetModel.from(today, 0, List(24) { 0f }, at.hour, goal, emptyMap())
            return Shown(model, widgetMood(data, data.usualBedtime))
        }
    }
}

/** The Steps widget's receiver. */
class StepsWidgetReceiver : PlacedWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StepsWidget()
}

/* ------------------------------------------------------------------------------------------------ */
/* Layout                                                                                            */
/* ------------------------------------------------------------------------------------------------ */

/**
 * The widget at the size Glance lays out, in the flat look (the owner's WG2 mockup): the label with Steps' dot, a
 * half-circle gauge toward the goal with the steps and "of 8,000" in it, and today's steps hour by hour at the foot.
 * The Wide lays the gauge and the hours side by side with how far to go, the Large adds this week day by day.
 */
@Composable
private fun StepsContent(data: StepsWidget.Shown) {
    val m = data.model
    val context = LocalContext.current
    val open = openMetric(context, DetailRoutes.STEPS, m.date)
    FlatWidget(open, BITMAP_EXTRA) { f ->
        val top = flatTop(m.title, null, f)
        FlatTopRow(m.title, Flat.Steps, top, f)
        val avail = f.flatHeight - top.height
        when (f.bucket) {
            WidgetSizes.Small -> {
                // The gauge as high as the room leaves above the hours, the hours going first when it's short.
                val withBars = avail - HOURS_SMALL_DP - Flat.CHART_GAP_DP - GAUGE_TOP_DP >= MIN_GAUGE_DP
                val room = avail - GAUGE_TOP_DP - (if (withBars) HOURS_SMALL_DP + Flat.CHART_GAP_DP else 0f)
                val gh = minOf(room, gaugeHeight(f.flatWidth), MAX_GAUGE_DP)
                Spacer(GlanceModifier.height(GAUGE_TOP_DP.dp))
                Row(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Gauge(m, m.smallText, gh, f) }
                Spacer(GlanceModifier.defaultWeight())
                if (withBars) Hours(m, f.flatDrawWidth, HOURS_SMALL_DP, f)
            }
            else -> {
                val large = f.bucket == WidgetSizes.Large && m.week.isNotEmpty()
                val weekH = WEEK_BARS_DP + fontLine(context, Flat.ROW_SP) + 6f + Flat.CHART_GAP_DP + 1f
                val body = (avail - Flat.TOP_GAP_DP - (if (large) Flat.TOP_GAP_DP + weekH else 0f)).coerceIn(0f, Flat.MAX_BODY_DP)
                val gh = minOf(body, gaugeHeight(f.flatWidth * 0.45f))
                val gw = gaugeWidth(gh)
                val sideW = f.flatDrawWidth - gw - Flat.SIDE_GAP_DP
                val hoursH = minOf(body * 0.55f, 56f)
                Spacer(GlanceModifier.height(Flat.TOP_GAP_DP.dp))
                Row(GlanceModifier.fillMaxWidth().height(body.dp), verticalAlignment = Alignment.Bottom) {
                    if (WidgetRtl) {
                        Column(GlanceModifier.defaultWeight().height(body.dp)) { StepsSide(m, sideW, hoursH, f) }
                        Spacer(GlanceModifier.width(Flat.SIDE_GAP_DP.dp))
                        Gauge(m, m.stepsText, gh, f)
                    } else {
                        Gauge(m, m.stepsText, gh, f)
                        Spacer(GlanceModifier.width(Flat.SIDE_GAP_DP.dp))
                        Column(GlanceModifier.defaultWeight().height(body.dp)) { StepsSide(m, sideW, hoursH, f) }
                    }
                }
                Spacer(GlanceModifier.defaultWeight())
                if (large) Week(m, f)
            }
        }
    }
}

/** The Wide's side: how far along ("84% of your goal · 1,568 to go"), then the hours at the foot. */
@Composable
private fun ColumnScope.StepsSide(m: StepsWidgetModel, w: Float, hoursH: Float, f: WidgetFrame) {
    val line = if (m.goalMet) m.share else "${m.share} · ${m.toGo}"
    Column(GlanceModifier.fillMaxWidth(), horizontalAlignment = if (WidgetRtl) Alignment.End else Alignment.Start) {
        FontText(line, Flat.LINE_SP, Flat.Muted, maxWidthDp = w)
    }
    Spacer(GlanceModifier.defaultWeight())
    Hours(m, w, hoursH, f)
}

/** The gauge [h] dp high with [number] and "of 8,000" in it, read out as the steps' description. */
@Composable
private fun Gauge(m: StepsWidgetModel, number: String, h: Float, f: WidgetFrame) {
    val context = LocalContext.current
    val w = gaugeWidth(h)
    val inner = (w - 2 * GAUGE_STROKE_DP) * 0.8f
    val fit = FlatNumeral.measure(context, number, null, minOf(GAUGE_NUMBER_DP * h / MAX_GAUGE_DP, GAUGE_NUMBER_DP).coerceAtLeast(18f), inner)
    val of = context.getString(R.string.system_widget_flat_of_goal, m.goalText)
    Box(
        GlanceModifier.size(w.dp, h.dp).background(ImageProvider(stepsGauge(w * f.density, h * f.density, f.density, m.progress)), ContentScale.FillBounds),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FlatNumber(number, null, fit, f.density, m.description)
            FontText(of, Flat.LINE_SP, Flat.Muted, maxWidthDp = inner)
            Spacer(GlanceModifier.height(2.dp))
        }
    }
}

/** The day's hours, [w] by [h] dp. */
@Composable
private fun Hours(m: StepsWidgetModel, w: Float, h: Float, f: WidgetFrame) {
    Image(
        ImageProvider(hourlyBars(w.coerceAtLeast(1f) * f.density, h * f.density, f.density, m.hourly)),
        contentDescription = null,
        modifier = GlanceModifier.fillMaxWidth().height(h.dp),
        contentScale = ContentScale.FillBounds,
    )
}

/** The Large's week under a hairline: "This week" and how many days met the goal, then a bar a day with its letter. */
@Composable
private fun Week(m: StepsWidgetModel, f: WidgetFrame) {
    val context = LocalContext.current
    Column(GlanceModifier.fillMaxWidth()) {
        FlatHairline()
        Spacer(GlanceModifier.height(Flat.CHART_GAP_DP.dp))
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (WidgetRtl) {
                FontText(m.weekLine, Flat.ROW_SP, Flat.Ink, maxWidthDp = f.flatWidth * 0.6f)
                Spacer(GlanceModifier.defaultWeight())
                FontText(StepsWidgetModel.THIS_WEEK, Flat.ROW_SP, Flat.Muted, maxWidthDp = f.flatWidth * 0.4f)
            } else {
                FontText(StepsWidgetModel.THIS_WEEK, Flat.ROW_SP, Flat.Muted, maxWidthDp = f.flatWidth * 0.4f)
                Spacer(GlanceModifier.defaultWeight())
                FontText(m.weekLine, Flat.ROW_SP, Flat.Ink, maxWidthDp = f.flatWidth * 0.6f)
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        Image(
            ImageProvider(weekStepsBars(context, f.flatDrawWidth * f.density, WEEK_BARS_DP * f.density, f.density, m)),
            contentDescription = context.getString(R.string.system_widget_steps_week_description),
            modifier = GlanceModifier.fillMaxWidth().height(WEEK_BARS_DP.dp),
            contentScale = ContentScale.FillBounds,
        )
    }
}

/** The gauge's width for [h] dp of height: its half circle, the stroke and the caps. */
private fun gaugeWidth(h: Float): Float = 2 * (h - GAUGE_STROKE_DP - 2f) + GAUGE_STROKE_DP + 2f

/* ------------------------------------------------------------------------------------------------ */
/* Bitmaps                                                                                           */
/* ------------------------------------------------------------------------------------------------ */

/** Room for the gauge, the number, the hours and the week beside the backgrounds, in the bitmap budget. */
private const val BITMAP_EXTRA = 1.35

/** The gauge: its stroke, its height at most and at least, its number's size at the most, the gap above it, dp. */
private const val GAUGE_STROKE_DP = 9f
private const val MAX_GAUGE_DP = 80f
private const val MIN_GAUGE_DP = 52f
private const val GAUGE_NUMBER_DP = 28f
private const val GAUGE_TOP_DP = 4f

/** The Small's hours' height, and the Large's week bars with their letters, dp. */
private const val HOURS_SMALL_DP = 20f
private const val WEEK_BARS_DP = 52f
