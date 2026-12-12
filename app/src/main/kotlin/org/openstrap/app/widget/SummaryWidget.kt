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
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.width
import androidx.glance.unit.ColorProvider
import org.openstrap.app.R
import org.openstrap.app.data.WidgetKind
import org.openstrap.app.i18n.Strings
import java.time.LocalDate
import java.time.ZoneId

/**
 * The summary widget in the flat look: Energy, Recovery and Sleep side by side on one graphite card, Energy at the
 * start, hairlines between the columns, no title. Each column: a dot in its hue and its name, the number big and bold,
 * its word in the hue, a muted note, and a small meter in the hue at the foot. Compact (a Small): the dot, the number
 * and the meter alone. It reads what the Energy, Recovery and Sleep widgets read, so its numbers are theirs. The whole
 * widget opens the app.
 */
class SummaryWidget : LoadingWidget<SummaryWidget.Shown>(WidgetKind.Summary) {
    override fun shown(data: WidgetData, context: Context): Shown = load(data)

    override fun sample(): Shown {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        return columns(WidgetSamples.energy(today), WidgetSamples.recovery(today), WidgetSamples.sleep(today, zone))
    }

    @Composable
    override fun Content(data: Shown) = SummaryContent(data)

    /**
     * One column: its [label], its [value] out of 100 (null before there's one), its [metric], the level [word] and the
     * one-line [status] note under it ("Woke at 91", "This morning", "7 h 51").
     */
    data class Row(val label: String, val value: Int?, val metric: FillMetric, val status: String?, val word: String? = null) {
        /** The column's hue: its dot and its meter. */
        val hue: Color
            get() = when (metric) {
                FillMetric.Energy -> Flat.Energy
                FillMetric.Recovery -> Flat.Recovery
                else -> Flat.Sleep
            }

        /** The word's colour: Recovery's zone, else the hue. */
        val wordColor: Color get() = if (metric == FillMetric.Recovery && value != null) Flat.zone(value) else hue

        /** The meter's share. */
        val share: Float get() = (value ?: 0).coerceIn(0, 100) / 100f

        /** Recovery is a share, so it has "%" after it; Energy and Sleep are scores, as their own widgets write them. */
        val unit: String? get() = if (metric == FillMetric.Recovery) "%" else null
    }

    /** The three columns, from the start. */
    data class Shown(val energy: Row, val recovery: Row, val sleep: Row) {
        val rows: List<Row> get() = listOf(energy, recovery, sleep)
        val title: String get() = Strings.app.get(R.string.widget_summary_name)
        val description: String
            get() = title + ", " + rows.joinToString(", ") { r -> r.label + " " + (r.value?.toString() ?: "–") }
    }

    companion object {
        private fun row(label: Int, value: Int?, metric: FillMetric, status: String?, word: String?) =
            Row(Strings.app.get(label), value, metric, status.takeIf { value != null }, word.takeIf { value != null })

        /** "Woke at 91" ("Started at" after a night with the strap off); null without a value at waking. */
        private fun wokeAt(m: EnergyWidgetModel): String? = m.wakeValue?.let { wake ->
            Strings.app.get(if (m.startEstimate) R.string.system_widget_flat_started_at else R.string.system_widget_flat_woke_at) + " " + wake
        }

        private fun columns(energy: EnergyWidgetModel?, recovery: RecoveryWidgetModel?, sleep: SleepWidgetModel?) = Shown(
            row(R.string.widget_energy_name, energy?.now, FillMetric.Energy, energy?.let { wokeAt(it) }, energy?.band),
            row(R.string.widget_recovery_name, recovery?.score?.toIntOrNull(), FillMetric.Recovery, recovery?.note, recovery?.word),
            row(
                R.string.widget_sleep_name, sleep?.score?.toIntOrNull(), FillMetric.Sleep,
                sleep?.let { if (it.stale) it.note else it.asleepTime }, sleep?.word,
            ),
        )

        internal fun load(data: WidgetData): Shown {
            val today: LocalDate = data.now.atZone(data.zone).toLocalDate()
            val energy = data.energy?.let { EnergyWidgetModel.from(today, it.charge) }
            val recovery = data.recovery?.let { RecoveryWidgetModel.from(it.today, it.yesterday) }
            val sleep = data.sleep?.let { SleepWidget.load(data) }
            return columns(energy, recovery, sleep)
        }
    }
}

/** The summary widget's receiver. */
class SummaryWidgetReceiver : PlacedWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SummaryWidget()
}

/** The summary's measures, dp and sp. */
internal object SummaryLook {
    /** The gap on each side of a hairline: a Small's and a Wide's. */
    const val GAP_SMALL_DP = 7f
    const val GAP_DP = 10f

    /** The meter under each number, and the gap above it. */
    const val BAR_DP = 6f
    const val BAR_GAP_DP = 8f

    /** The number's size at most: a Small's, a Wide's, a Large's. */
    const val NUMBER_SMALL = 30f
    const val NUMBER_WIDE = 36f
    const val NUMBER_LARGE = 46f

    /** Below this the note goes, then the word. */
    const val NUMBER_MIN = 22f
}

/** The three columns at the size Glance lays out, compact on a Small, the strap's button in Sleep's column. */
@Composable
private fun SummaryContent(m: SummaryWidget.Shown) {
    val context = LocalContext.current
    FlatWidget(openToday(context), BITMAP_EXTRA) { f ->
        val compact = f.bucket == WidgetSizes.Small
        val gap = if (compact) SummaryLook.GAP_SMALL_DP else SummaryLook.GAP_DP
        val colW = (f.flatWidth - 2 * (1f + 2 * gap)) / 3f
        val drawW = ((f.flatDrawWidth - 2 * (1f + 2 * gap)) / 3f).coerceAtLeast(8f)
        val fit = SummaryFit.of(context, m, f, colW, compact)
        // Energy at the start: the right in Arabic. A right to left launcher mirrors the row itself.
        val columns = if (WidgetRtl) m.rows.reversed() else m.rows
        Row(GlanceModifier.fillMaxSize()) {
            columns.forEachIndexed { i, r ->
                if (i > 0) {
                    Spacer(GlanceModifier.width(gap.dp))
                    Box(GlanceModifier.width(1.dp).fillMaxHeight().background(ColorProvider(Flat.Hairline))) {}
                    Spacer(GlanceModifier.width(gap.dp))
                }
                val status = f.status.takeIf { r.metric == FillMetric.Sleep }
                Column(
                    GlanceModifier.defaultWeight().fillMaxHeight(),
                    horizontalAlignment = if (compact) Alignment.CenterHorizontally else if (WidgetRtl) Alignment.End else Alignment.Start,
                ) {
                    if (compact) CompactColumn(r, f, fit, colW, drawW, status) else WideColumn(r, f, fit, colW, drawW, status)
                }
            }
        }
    }
}

/** What the columns show and the number's size, the same in all three so they line up. */
private class SummaryFit(val size: Float, val topH: Float, val word: Boolean, val note: Boolean) {
    companion object {
        fun of(context: Context, m: SummaryWidget.Shown, f: WidgetFrame, colW: Float, compact: Boolean): SummaryFit {
            val topH = maxOf(
                if (compact) Flat.DOT_DP else fontLine(context, Flat.LABEL_SP),
                if (f.status != null) StatusButton.SIZE_DP else 0f,
            )
            val base = when (f.bucket) {
                WidgetSizes.Small -> SummaryLook.NUMBER_SMALL
                WidgetSizes.Large -> SummaryLook.NUMBER_LARGE
                else -> SummaryLook.NUMBER_WIDE
            }
            val avail = f.flatHeight - topH - Flat.TOP_GAP_DP - SummaryLook.BAR_GAP_DP - SummaryLook.BAR_DP
            val wordH = fontLine(context, Flat.WORD_SP) + Flat.LINE_GAP_DP
            val noteH = fontLine(context, Flat.LINE_SP) + Flat.LINE_GAP_DP
            val anyWord = !compact && m.rows.any { it.word != null }
            val anyNote = !compact && m.rows.any { it.status != null }
            fun sized(word: Boolean, note: Boolean): Float {
                val room = avail - (if (word) wordH else 0f) - (if (note) noteH else 0f)
                val byHeight = minOf(base, room / FlatNumeral.height(1f))
                // As large as the widest number lets all three be.
                return m.rows.minOf { r ->
                    FlatNumeral.measure(context, r.value?.toString() ?: NO_VALUE, r.unit.takeIf { !compact && r.value != null }, byHeight, colW).size
                }
            }
            var word = anyWord
            var note = anyNote
            var size = sized(word, note)
            if (note && size < SummaryLook.NUMBER_MIN) { note = false; size = sized(word, note) }
            if (word && size < SummaryLook.NUMBER_MIN) { word = false; size = sized(word, note) }
            return SummaryFit(size.coerceAtLeast(12f), topH, word, note)
        }
    }
}

/** The compact column: the dot (or the strap's button) at the top centre, the number, the meter at the foot. */
@Composable
private fun ColumnScope.CompactColumn(r: SummaryWidget.Row, f: WidgetFrame, fit: SummaryFit, colW: Float, drawW: Float, status: StatusLine?) {
    val context = LocalContext.current
    val number = r.value?.toString() ?: NO_VALUE
    Box(GlanceModifier.fillMaxWidth().height(fit.topH.dp), contentAlignment = Alignment.Center) {
        if (status != null) {
            f.spot.put(0f, status)
            StatusButtonView(status, f)
        } else {
            Dot(r.hue)
        }
    }
    Spacer(GlanceModifier.defaultWeight())
    FlatNumber(number, null, FlatNumeral.measure(context, number, null, fit.size, colW), f.density, r.label + " " + number)
    Spacer(GlanceModifier.height(SummaryLook.BAR_GAP_DP.dp))
    Meter(r, drawW, f)
}

/**
 * The Wide's column: the dot and the name at the top start (the strap's button at the end of Sleep's), then the number
 * with its unit, the word in the hue, the note, and the meter at the foot.
 */
@Composable
private fun ColumnScope.WideColumn(r: SummaryWidget.Row, f: WidgetFrame, fit: SummaryFit, colW: Float, drawW: Float, status: StatusLine?) {
    val context = LocalContext.current
    val number = r.value?.toString() ?: NO_VALUE
    val unit = r.unit.takeIf { r.value != null }
    val nameRoom = colW - Flat.DOT_DP - Flat.DOT_GAP_DP - (if (status != null) StatusButton.SIZE_DP + 4f else 0f)
    // Beside the strap's button a name that won't fit whole leaves the dot alone.
    val name = r.label.takeIf { status == null || fontWidth(context, it, Flat.LABEL_SP) <= nameRoom }
    if (status != null) f.spot.put((fit.topH - StatusButton.SIZE_DP) / 2, status)
    val label: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (WidgetRtl) {
                name?.let { FontText(it, Flat.LABEL_SP, Flat.Label, medium = true, maxWidthDp = nameRoom); Spacer(GlanceModifier.width(Flat.DOT_GAP_DP.dp)) }
                Dot(r.hue)
            } else {
                Dot(r.hue)
                name?.let { Spacer(GlanceModifier.width(Flat.DOT_GAP_DP.dp)); FontText(it, Flat.LABEL_SP, Flat.Label, medium = true, maxWidthDp = nameRoom) }
            }
        }
    }
    val button: @Composable () -> Unit = { status?.let { StatusButtonView(it, f) } }
    Row(GlanceModifier.fillMaxWidth().height(fit.topH.dp), verticalAlignment = Alignment.CenterVertically) {
        if (WidgetRtl) { button(); Spacer(GlanceModifier.defaultWeight()); label() }
        else { label(); Spacer(GlanceModifier.defaultWeight()); button() }
    }
    Spacer(GlanceModifier.height(Flat.TOP_GAP_DP.dp))
    Spacer(GlanceModifier.defaultWeight())
    FlatNumber(number, unit, FlatNumeral.measure(context, number, unit, fit.size, colW), f.density, r.label + " " + number + (unit ?: ""))
    // The word and the note as one child: Glance drops a column's children past ten.
    val word = r.word.takeIf { fit.word }
    val note = r.status.takeIf { fit.note }
    if (word != null || note != null) Column(horizontalAlignment = if (WidgetRtl) Alignment.End else Alignment.Start) {
        word?.let {
            Spacer(GlanceModifier.height(Flat.LINE_GAP_DP.dp))
            FontText(it, Flat.WORD_SP, r.wordColor, medium = true, maxWidthDp = colW)
        }
        note?.let {
            Spacer(GlanceModifier.height(Flat.LINE_GAP_DP.dp))
            FontText(it, Flat.LINE_SP, Flat.Muted, maxWidthDp = colW)
        }
    }
    Spacer(GlanceModifier.height(SummaryLook.BAR_GAP_DP.dp))
    Meter(r, drawW, f)
}

/** The column's meter: [SummaryLook.BAR_DP] high across it, its share in the hue on the track. */
@Composable
private fun Meter(r: SummaryWidget.Row, drawW: Float, f: WidgetFrame) {
    Image(
        ImageProvider(meterBitmap(drawW, SummaryLook.BAR_DP, r.share, r.hue, f.density)), null,
        GlanceModifier.fillMaxWidth().height(SummaryLook.BAR_DP.dp), contentScale = ContentScale.FillBounds,
    )
}

/** A column's number while there's none. */
private const val NO_VALUE = "–"

/** Room for the numbers, the words and the meters beside the background, in the bitmap budget. */
private const val BITMAP_EXTRA = 1.1
