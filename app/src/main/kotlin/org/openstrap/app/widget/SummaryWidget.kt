package org.openstrap.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import org.openstrap.app.R
import org.openstrap.app.data.WidgetKind
import org.openstrap.app.i18n.Strings
import org.openstrap.app.ui.glow.draw.renderToBitmap
import java.time.LocalDate
import java.time.ZoneId

/**
 * The summary widget: the Today page's three dials ([org.openstrap.app.ui.glow.DialsHero]) on one card, Sleep,
 * Recovery and Energy from the start, no title. Each is a ring in its metric's hue filled to the value with the number
 * in it, its name under it and its level word under that. The Wide and the Large add the one-line note under the word.
 * It reads what the Sleep, Recovery and Energy widgets read, so its numbers are theirs. The whole widget opens the app.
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
     * One dial: its [label], its [value] out of 100 (null before there's one), its [metric], the level [word] and the
     * one-line [status] note under it ("Woke at 91", "This morning", "7 h 51").
     */
    data class Row(val label: String, val value: Int?, val metric: FillMetric, val status: String?, val word: String? = null) {
        /** The dial's hue. */
        val hue: Color
            get() = when (metric) {
                FillMetric.Energy -> Flat.Energy
                FillMetric.Recovery -> Flat.Recovery
                else -> Flat.Sleep
            }

        /** The ring's share. */
        val share: Float get() = (value ?: 0).coerceIn(0, 100) / 100f

        /** Sleep and Recovery have "%" after them and Energy nothing, as the Today dials write them. */
        val unit: String? get() = if (metric == FillMetric.Energy) null else "%"
    }

    /** The three dials, from the start. */
    data class Shown(val sleep: Row, val recovery: Row, val energy: Row) {
        val rows: List<Row> get() = listOf(sleep, recovery, energy)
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
            row(
                R.string.widget_sleep_name, sleep?.score?.toIntOrNull(), FillMetric.Sleep,
                sleep?.let { if (it.stale) it.note else it.asleepTime }, sleep?.word,
            ),
            row(R.string.widget_recovery_name, recovery?.score?.toIntOrNull(), FillMetric.Recovery, recovery?.note, recovery?.word),
            row(R.string.widget_energy_name, energy?.now, FillMetric.Energy, energy?.let { wokeAt(it) }, energy?.band),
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


/** The summary's measures, dp and sp: the Today dials' proportions, scaled to the column. */
private object SummaryLook {
    /** Between the dials: a Small's, and a Wide's or Large's. */
    const val GAP_SMALL_DP = 4f
    const val GAP_DP = 10f

    /** Under the strap's button. */
    const val TOP_GAP_DP = 4f

    /** The Today dial: its size, its ring and its number, which the others are scaled from. */
    const val DIAL_DP = 104f
    const val STROKE_DP = 8f
    const val NUMBER = 28f

    /** The ring's least width, and its least diameter. */
    const val STROKE_MIN_DP = 4f
    const val DIAL_MIN_DP = 28f

    /** A small dial's number takes more of it, and drops its "%". */
    const val SMALL_DIAL_DP = 56f
    const val SMALL_NUMBER_SHARE = 0.34f
    const val UNIT_SHARE = 0.4f

    /** Under the ring, and between the lines, dp. */
    const val NAME_GAP_DP = 8f
    const val LINE_GAP_DP = 2f

    /** The word's and note's size, the names' least size, and the least room between two names. */
    const val WORD_SP = 11f
    const val NAME_MIN_SP = 8.5f
    const val NAME_SPACE_DP = 6f
}

/** The strap's button in its row when there's one, then the three dials with their words as one image. */
@Composable
private fun SummaryContent(m: SummaryWidget.Shown) {
    val context = LocalContext.current
    FlatWidget(openToday(context), BITMAP_EXTRA) { f ->
        val status = f.status
        val topH = if (status != null) StatusButton.SIZE_DP + SummaryLook.TOP_GAP_DP else 0f
        if (status != null) {
            f.spot.put(0f, status)
            Box(GlanceModifier.fillMaxWidth().height(topH.dp), contentAlignment = if (WidgetRtl) Alignment.TopStart else Alignment.TopEnd) {
                StatusButtonView(status, f)
            }
        }
        // The image is as high as the real cell, and laid out to fit the smallest one.
        val h = (f.drawHeight - Flat.TOP_DP - Flat.BOTTOM_DP - topH).coerceAtLeast(SummaryLook.DIAL_MIN_DP)
        Image(
            ImageProvider(summaryDials(context, m, f, f.flatHeight - topH, h)), m.description,
            GlanceModifier.fillMaxWidth().height(h.dp), contentScale = ContentScale.FillBounds,
        )
    }
}

/** Sleep's dial is on the right: in Arabic, or on a right to left launcher. An image isn't mirrored with the layout. */
private val summaryStartRight: Boolean
    get() = WidgetArabic ||
        (WidgetHost.systemRtl ?: (android.content.res.Resources.getSystem().configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL))

/** A paint at [sp] (the system font scale on top) and [density] px a dp. */
private fun summaryPaint(context: Context, sp: Float, face: Typeface, color: Color, density: Float): TextPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face
        textSize = sp * context.resources.configuration.fontScale * density
        this.color = color.toArgb()
    }

/** One line of [paint] drawn at [density] px a dp, dp. */
private fun summaryLine(paint: TextPaint, density: Float): Float {
    val fm = paint.fontMetrics
    return (fm.descent - fm.ascent) / density
}

/**
 * The names' size: [Flat.LABEL_SP], or smaller until each name, centred under its dial, keeps
 * [SummaryLook.NAME_SPACE_DP] from its neighbour's (a long one may reach past its column into the gap), and fits the
 * card. Recovery is always the middle one.
 */
private fun summaryNameSize(context: Context, m: SummaryWidget.Shown, colW: Float, gap: Float): Float {
    val d = context.resources.displayMetrics.density
    val paint = summaryPaint(context, Flat.LABEL_SP, WidgetFonts.text(context, true), Flat.Ink, d)
    val (a, b, c) = m.rows.map { paint.measureText(it.label) / d }
    val step = colW + gap
    val room = step - SummaryLook.NAME_SPACE_DP
    var k = 1f
    fun limit(need: Float, has: Float) {
        if (need > 0f && has > 0f && need > has) k = minOf(k, has / need)
    }
    limit((a + b) / 2, room)
    limit((b + c) / 2, room)
    // An outer name wider than its column is pushed in from the card's edge, toward the middle one.
    limit(a + b / 2, room + colW / 2)
    limit(c + b / 2, room + colW / 2)
    limit(b, 3 * colW + 2 * gap)
    return (Flat.LABEL_SP * k).coerceAtLeast(SummaryLook.NAME_MIN_SP)
}

/**
 * The three dials [hDp] high across the content, fitted to [fitH] dp: each a ring on the track from the top clockwise,
 * the number in the middle, the name, the level word when all three fit, and on the Wide and Large the note. What the
 * height has no room for goes: the note, then the word.
 */
private fun summaryDials(context: Context, m: SummaryWidget.Shown, f: WidgetFrame, fitH: Float, hDp: Float): Bitmap {
    val density = f.density
    val compact = f.bucket == WidgetSizes.Small
    val gap = if (compact) SummaryLook.GAP_SMALL_DP else SummaryLook.GAP_DP
    val colW = ((f.flatWidth - 2 * gap) / 3f).coerceAtLeast(8f)
    val drawColW = ((f.flatDrawWidth - 2 * gap) / 3f).coerceAtLeast(8f)

    val name = summaryPaint(context, summaryNameSize(context, m, colW, gap), WidgetFonts.text(context, true), Flat.Ink, density)
    val word = summaryPaint(context, SummaryLook.WORD_SP, WidgetFonts.text(context, false), Flat.Muted, density)
    val nameH = summaryLine(name, density)
    val wordH = summaryLine(word, density) + SummaryLook.LINE_GAP_DP

    var words = m.rows.any { it.word != null } &&
        m.rows.all { r -> r.word == null || word.measureText(r.word) / density <= colW + gap - 2f }
    var notes = !compact && m.rows.any { it.status != null }
    fun textH() = SummaryLook.NAME_GAP_DP + nameH + (if (words) wordH else 0f) + (if (notes) wordH else 0f)
    // A dial that would get too small to hold its number gives up lines first.
    val want = minOf(colW, SummaryLook.SMALL_DIAL_DP)
    if (notes && fitH - textH() < want) notes = false
    if (words && fitH - textH() < want) words = false
    val dial = minOf(colW, fitH - textH(), SummaryLook.DIAL_DP).coerceAtLeast(SummaryLook.DIAL_MIN_DP)

    val scale = dial / SummaryLook.DIAL_DP
    val stroke = maxOf(SummaryLook.STROKE_MIN_DP, SummaryLook.STROKE_DP * scale)
    val small = dial < SummaryLook.SMALL_DIAL_DP
    val numberDp = if (small) dial * SummaryLook.SMALL_NUMBER_SHARE else SummaryLook.NUMBER * scale
    val inner = (dial - 2 * stroke - 2f).coerceAtLeast(8f)

    val w = (f.flatDrawWidth * density).coerceAtLeast(1f)
    val h = (hDp * density).coerceAtLeast(1f)
    // From the left: Sleep last where it starts on the right.
    val shown = if (summaryStartRight) m.rows.reversed() else m.rows
    return renderToBitmap(w, h) { c ->
        val top = ((hDp - dial - textH()) / 2).coerceAtLeast(0f) * density
        val d = dial * density
        val sw = stroke * density
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sw
        }
        shown.forEachIndexed { i, r ->
            val cx = (drawColW / 2 + i * (drawColW + gap)) * density
            val box = RectF(cx - d / 2 + sw / 2, top + sw / 2, cx + d / 2 - sw / 2, top + d - sw / 2)
            ring.strokeCap = Paint.Cap.BUTT
            ring.color = Flat.Track.toArgb()
            c.drawArc(box, 0f, 360f, false, ring)
            if (r.share > 0f) {
                ring.strokeCap = Paint.Cap.ROUND
                ring.color = r.hue.toArgb()
                c.drawArc(box, -90f, 360f * r.share, false, ring)
            }

            val text = r.value?.toString() ?: NO_VALUE
            val unit = r.unit?.takeIf { r.value != null && !small }
            val number = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = WidgetFonts.number(context)
                textSize = numberDp * density
                color = Flat.Ink.toArgb()
            }
            val after = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = WidgetFonts.text(context, true)
                textSize = number.textSize * SummaryLook.UNIT_SHARE
                color = Flat.Muted.toArgb()
            }
            var tw = number.measureText(text) + (unit?.let { after.measureText(it) } ?: 0f)
            if (tw > inner * density) {
                val k = inner * density / tw
                number.textSize *= k
                after.textSize *= k
                tw *= k
            }
            // The digits' middle on the ring's: their cap height is about 0.72 em.
            val baseline = top + d / 2 + number.textSize * 0.36f
            c.drawText(text, cx - tw / 2, baseline, number)
            unit?.let { c.drawText(it, cx - tw / 2 + number.measureText(text), baseline, after) }

            var y = top + d + SummaryLook.NAME_GAP_DP * density
            fun put(line: String?, paint: TextPaint, max: Float) {
                if (line != null) {
                    val t = TextUtils.ellipsize(line, paint, max, TextUtils.TruncateAt.END).toString()
                    val lw = paint.measureText(t)
                    c.drawText(t, (cx - lw / 2).coerceIn(0f, (w - lw).coerceAtLeast(0f)), y - paint.fontMetrics.ascent, paint)
                }
                y += paint.fontMetrics.descent - paint.fontMetrics.ascent + SummaryLook.LINE_GAP_DP * density
            }
            put(r.label, name, w)
            if (words) put(r.word, word, (drawColW + gap - 2f) * density)
            if (notes) put(r.status, word, drawColW * density)
        }
    }
}

/** A dial's number while there's none. */
private const val NO_VALUE = "–"

/** Room for the dials beside the background, in the bitmap budget. */
private const val BITMAP_EXTRA = 1.25
