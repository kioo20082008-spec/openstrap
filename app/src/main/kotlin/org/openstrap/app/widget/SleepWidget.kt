package org.openstrap.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.layout.ContentScale
import androidx.glance.layout.size
import java.time.LocalDate
import java.time.ZoneId
import org.openstrap.app.R
import org.openstrap.app.data.DetailRoutes
import org.openstrap.app.data.WidgetKind
import org.openstrap.app.i18n.Strings

/**
 * The Sleep widget (widgets spec 3.2): last night's score, time asleep and stages, as the Sleep tab's hero tells them.
 * The Wide lays them side by side, the Large adds how often you woke and the time in each stage, in the flat look
 * ([FlatMetric]). The whole widget opens the Sleep score's detail for that night.
 */
class SleepWidget : LoadingWidget<SleepWidgetModel>(WidgetKind.Sleep) {
    override fun shown(data: WidgetData, context: Context): SleepWidgetModel = load(data)

    override fun sample(): SleepWidgetModel = ZoneId.systemDefault().let { WidgetSamples.sleep(LocalDate.now(it), it) }

    @Composable
    override fun Content(data: SleepWidgetModel) = SleepContent(data)

    companion object {
        /**
         * This morning's night as the Sleep tab reads it ([WidgetSnapshot.gather]), and yesterday's while this
         * morning's isn't synced. "After your first night" until the strap has stored a sleep.
         */
        internal fun load(data: WidgetData): SleepWidgetModel {
            val read = checkNotNull(data.sleep) { "not read for Sleep" }.getOrNull()
                ?: return SleepWidgetModel.from(null, null, firstNight = false, napsToday = false, zone = data.zone)
            return SleepWidgetModel.from(read.tonight, read.yesterday, read.firstNight, read.napsToday, data.zone, read.deleted, needMinutes = read.needMinutes)
        }
    }
}

/** The Sleep widget's receiver. The first one placed stops Moment leading with last night (spec 3.1). */
class SleepWidgetReceiver : PlacedWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SleepWidget()
}

/* ------------------------------------------------------------------------------------------------ */
/* Layout                                                                                            */
/* ------------------------------------------------------------------------------------------------ */

/**
 * The widget at the size Glance lays out, in the flat look ([FlatMetric], the owner's WG2 mockup): the label with
 * Sleep's dot and the night's score in a small violet pill at the end, time asleep as the big number, "Need 8:30 ·
 * 22:58 → 06:56", and the night's stages as a small hypnogram on four lanes. The Wide lays them side by side, the Large
 * adds the time in each stage and how often you woke as rows. A night opens its Sleep score; while waiting, the Sleep
 * screen.
 */
@Composable
private fun SleepContent(m: SleepWidgetModel) {
    val context = LocalContext.current
    val open = if (m.date != null) openMetric(context, DetailRoutes.SLEEP_SCORE, m.date) else openMetric(context, DetailRoutes.SLEEP, null)
    val label = SleepWidgetModel.STALE_TITLE
    FlatWidget(open, BITMAP_EXTRA) { frame ->
        val number = m.asleepClock
        if (m.waiting != null || number == null) {
            FlatWaiting(label, Flat.Sleep, m.waiting, frame)
            return@FlatWidget
        }
        val hero = FlatHero(number, null, null, Flat.Ink, sleepLine(m), listOfNotNull(m.asleep, m.scoreDescription).joinToString(", "), smallSize = SMALL_NUMBER_DP, below = needLine(m))
        val spans = m.spans
        val chart = if (spans.isEmpty() || m.nightTo <= m.nightFrom) null else FlatChart(
            m.legend.joinToString(", ") { it.label }, maxSmall = 44f, min = 20f,
        ) { w, h, d, _ -> hypnogram(w, h, d, spans, m.nightFrom, m.nightTo) }
        val end = m.score?.let { score -> FlatEnd("  $score  ") { ScorePill(score, frame) } }
        val rows = m.stages.map { FlatRowItem(it.name, it.time, it.share, Flat.stage(it.stage)) } +
            listOfNotNull(m.woke?.let { FlatRowItem(it, null) })
        FlatMetric(label, Flat.Sleep, end, hero, chart, rows, frame)
    }
}

/**
 * "22:58 → 06:56" in the muted grey; "Earlier night" first while yesterday's night stands in, so it isn't taken for
 * last night's. Null with nothing to say.
 */
private fun sleepLine(m: SleepWidgetModel): List<Pair<String, Color>>? {
    val parts = listOfNotNull(m.note?.takeIf { m.stale }, m.bedWake)
    if (parts.isEmpty()) return null
    return listOf(parts.joinToString(" · ") to Flat.Muted)
}

/** "Need 8:30", under the night's times; not for a night standing in from before. */
private fun needLine(m: SleepWidgetModel): List<Pair<String, Color>>? =
    m.need?.takeIf { !m.stale }?.let { listOf("${Strings.app.get(R.string.system_widget_flat_need)} $it" to Flat.Muted) }

/** The night's score in its small violet pill. */
@Composable
private fun ScorePill(score: String, f: WidgetFrame) {
    val context = LocalContext.current
    val (bitmap, w) = scorePill(context, score, PILL_DP, f.density)
    Image(ImageProvider(bitmap), null, GlanceModifier.size(w.dp, PILL_DP.dp), contentScale = ContentScale.FillBounds)
}

/** The Small's number (time asleep is wider than a score) and the pill's height, dp. */
private const val SMALL_NUMBER_DP = 40f
private const val PILL_DP = 18f

/* ------------------------------------------------------------------------------------------------ */
/* Bitmaps                                                                                           */
/* ------------------------------------------------------------------------------------------------ */

/** Room for the number, the hypnogram and the stage rows' bars beside the backgrounds, in the bitmap budget. */
private const val BITMAP_EXTRA = 1.35
