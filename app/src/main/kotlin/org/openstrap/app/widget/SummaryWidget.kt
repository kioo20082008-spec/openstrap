package org.openstrap.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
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
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.width
import org.openstrap.app.R
import org.openstrap.app.data.WidgetKind
import org.openstrap.app.i18n.Strings
import org.openstrap.app.ui.glow.draw.renderToBitmap
import java.time.LocalDate
import java.time.ZoneId

/**
 * The summary widget («C1 Liquid», the owner's approved mockup SUM2): Energy, Recovery and Sleep side by side on one
 * graphite card, Energy at the start, no hairlines, no title. Each column: the number on top (white shading down to
 * its hue), a tall capsule of liquid filled to the value, its name under it. The Wide and the Large add the level word
 * under the number and the one-line note under the name. It reads what the Energy, Recovery and Sleep widgets read, so
 * its numbers are theirs. The whole widget opens the app.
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
        /** The column's hue. */
        val hue: Color
            get() = when (metric) {
                FillMetric.Energy -> Flat.Energy
                FillMetric.Recovery -> Flat.Recovery
                else -> Flat.Sleep
            }

        /** The word's colour: the hue, in its lighter tone where the plain one reads dim on the card. */
        val wordColor: Color
            get() = when (metric) {
                FillMetric.Energy -> Flat.EnergyWord
                FillMetric.Recovery -> Flat.Recovery
                else -> Flat.SleepPill
            }

        /** The capsule's share. */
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
    /** Between the columns: a Small's and a Wide's. */
    const val GAP_SMALL_DP = 6f
    const val GAP_DP = 10f

    /** Above the capsule's image (under the number or its word) and under it (above the name). */
    const val NUMBER_GAP_DP = 4f
    const val NAME_GAP_DP = 4f

    /** The number's size at most: a Small's, a Wide's, a Large's. */
    const val NUMBER_SMALL = 24f
    const val NUMBER_WIDE = 28f
    const val NUMBER_LARGE = 36f

    /** The number's least size while it makes room for the capsule. */
    const val NUMBER_MIN = 16f

    /** The capsule's least height: below it the note goes, then the word, then the number gets smaller. */
    const val CAPSULE_MIN_DP = 44f

    /** The capsule's width: at most this share of its column, a third of its height and [CAPSULE_MAX_DP]. */
    const val CAPSULE_SHARE = 0.5f
    const val CAPSULE_MAX_DP = 30f
    const val CAPSULE_LEAST_DP = 10f

    /** Room above and below the capsule in its image, for its glow. */
    const val GLOW_PAD_DP = 4f

    /** The names' least size, and the least room between two names. */
    const val NAME_MIN_SP = 8.5f
    const val NAME_SPACE_DP = 6f
}

/** The three columns at the size Glance lays out, the strap's button over Sleep's, the names in one line under them. */
@Composable
private fun SummaryContent(m: SummaryWidget.Shown) {
    val context = LocalContext.current
    FlatWidget(openToday(context), BITMAP_EXTRA, background = { f, corner -> summaryCard(f.drawWidth, f.drawHeight, corner, f.density) }) { f ->
        val compact = f.bucket == WidgetSizes.Small
        val gap = if (compact) SummaryLook.GAP_SMALL_DP else SummaryLook.GAP_DP
        val colW = (f.flatWidth - 2 * gap) / 3f
        val drawW = ((f.flatDrawWidth - 2 * gap) / 3f).coerceAtLeast(8f)
        val fit = SummaryFit.of(context, m, f, colW, gap, compact)
        // The capsules take what the real cell has beyond the one the layout fits.
        val capH = fit.capH + (f.drawHeight - f.fitHeight).coerceAtLeast(0f)
        // Energy at the start: the right in Arabic. A right to left launcher mirrors the row itself.
        val columns = if (WidgetRtl) m.rows.reversed() else m.rows
        Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
            columns.forEachIndexed { i, r ->
                if (i > 0) Spacer(GlanceModifier.width(gap.dp))
                val status = f.status.takeIf { r.metric == FillMetric.Sleep }
                Column(GlanceModifier.defaultWeight().fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    SummaryColumn(r, f, fit, colW, drawW, capH, status)
                }
            }
        }
        Spacer(GlanceModifier.height(SummaryLook.NAME_GAP_DP.dp))
        // The names as the eye reads them, left to right: an image isn't mirrored with the row.
        val shown = if (summaryEnergyRight) m.rows.reversed() else m.rows
        Image(
            ImageProvider(summaryFoot(context, shown, fit, drawW, gap, f.flatDrawWidth, f.density)), null,
            GlanceModifier.fillMaxWidth().height(fit.footH.dp), contentScale = ContentScale.FillBounds,
        )
    }
}

/** Energy's column is on the right: in Arabic, or on a right to left launcher, which mirrors the row. */
private val summaryEnergyRight: Boolean
    get() = WidgetArabic ||
        (WidgetHost.systemRtl ?: (android.content.res.Resources.getSystem().configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL))

/**
 * What the columns show and how big, the same in all three so they line up: the number's [size], the strap button's
 * row [topH] (0 without one), the word's slot [wordH] when [word], the [note] under the name, the capsule's room
 * [capH] (its image's height in the cell the layout fits) and its pill's width [capW], the names' size [nameSp], their
 * line [nameH] and the foot's height [footH].
 */
private class SummaryFit(
    val size: Float, val topH: Float, val word: Boolean, val wordH: Float, val note: Boolean,
    val capH: Float, val capW: Float, val nameSp: Float, val nameH: Float, val footH: Float,
) {
    companion object {
        fun of(context: Context, m: SummaryWidget.Shown, f: WidgetFrame, colW: Float, gap: Float, compact: Boolean): SummaryFit {
            val topH = if (f.status != null) StatusButton.SIZE_DP + SummaryLook.NUMBER_GAP_DP else 0f
            val base = when (f.bucket) {
                WidgetSizes.Small -> SummaryLook.NUMBER_SMALL
                WidgetSizes.Large -> SummaryLook.NUMBER_LARGE
                else -> SummaryLook.NUMBER_WIDE
            }
            val nameSp = nameSize(context, m, colW, gap)
            val nameH = footLine(context, nameSp, medium = true)
            val wordH = fontLine(context, Flat.WORD_SP) + Flat.LINE_GAP_DP
            val noteH = footLine(context, Flat.LINE_SP, medium = false) + Flat.LINE_GAP_DP
            val fixed = f.flatHeight - topH - SummaryLook.NUMBER_GAP_DP - SummaryLook.NAME_GAP_DP - nameH
            // As large as the widest number lets all three be.
            var size = m.rows.minOf { r ->
                FlatNumeral.measure(context, r.value?.toString() ?: NO_VALUE, r.unit.takeIf { r.value != null }, base, colW).size
            }
            fun extra(word: Boolean, note: Boolean) = (if (word) wordH else 0f) + (if (note) noteH else 0f)
            fun cap(word: Boolean, note: Boolean) = fixed - FlatNumeral.height(size) - extra(word, note)
            var word = !compact && m.rows.any { it.word != null }
            var note = !compact && m.rows.any { it.status != null }
            if (note && cap(word, note) < SummaryLook.CAPSULE_MIN_DP) note = false
            if (word && cap(word, note) < SummaryLook.CAPSULE_MIN_DP) word = false
            if (cap(word, note) < SummaryLook.CAPSULE_MIN_DP) {
                val room = fixed - extra(word, note) - SummaryLook.CAPSULE_MIN_DP
                size = minOf(size, maxOf(SummaryLook.NUMBER_MIN, room / FlatNumeral.height(1f)))
            }
            size = size.coerceAtLeast(12f)
            val capH = cap(word, note).coerceAtLeast(2 * SummaryLook.GLOW_PAD_DP + 8f)
            val capW = minOf(colW * SummaryLook.CAPSULE_SHARE, (capH - 2 * SummaryLook.GLOW_PAD_DP) / 3f, SummaryLook.CAPSULE_MAX_DP)
                .coerceAtLeast(SummaryLook.CAPSULE_LEAST_DP).coerceAtMost(colW)
            return SummaryFit(size, topH, word, wordH, note, capH, capW, nameSp, nameH, nameH + (if (note) noteH else 0f))
        }

        /**
         * The names' size: [Flat.LABEL_SP], or smaller until each name, centred under its capsule, keeps
         * [SummaryLook.NAME_SPACE_DP] from its neighbour's (a long one may reach past its column into the gap and
         * over a short neighbour's empty room), and fits the card. Recovery is always the middle one.
         */
        private fun nameSize(context: Context, m: SummaryWidget.Shown, colW: Float, gap: Float): Float {
            val d = context.resources.displayMetrics.density
            val paint = footPaint(context, Flat.LABEL_SP, true, d)
            val (e, r, s) = m.rows.map { paint.measureText(it.label) / d }
            val step = colW + gap
            val room = step - SummaryLook.NAME_SPACE_DP
            var k = 1f
            fun limit(need: Float, has: Float) {
                if (need > 0f && has > 0f && need > has) k = minOf(k, has / need)
            }
            limit((e + r) / 2, room)
            limit((r + s) / 2, room)
            // An outer name wider than its column is pushed in from the card's edge, toward the middle one.
            limit(e + r / 2, room + colW / 2)
            limit(s + r / 2, room + colW / 2)
            limit(r, 3 * colW + 2 * gap)
            return (Flat.LABEL_SP * k).coerceAtLeast(SummaryLook.NAME_MIN_SP)
        }
    }
}

/**
 * A column: the strap's button row (when there's a button, in Sleep's column only, at the card's end), the number
 * shaded to the hue with Recovery's "%" small and muted, the level word in the hue (Wide and Large), then the capsule
 * filling the rest, [capH] high. Columns hold the same slots so the capsules line up.
 */
@Composable
private fun ColumnScope.SummaryColumn(
    r: SummaryWidget.Row, f: WidgetFrame, fit: SummaryFit, colW: Float, drawW: Float, capH: Float, status: StatusLine?,
) {
    val context = LocalContext.current
    val number = r.value?.toString() ?: NO_VALUE
    val unit = r.unit.takeIf { r.value != null }
    if (fit.topH > 0f) {
        Box(GlanceModifier.fillMaxWidth().height(fit.topH.dp), contentAlignment = if (WidgetRtl) Alignment.TopStart else Alignment.TopEnd) {
            if (status != null) {
                f.spot.put(0f, status)
                StatusButtonView(status, f)
            }
        }
    }
    FlatNumber(
        number, unit, FlatNumeral.measure(context, number, unit, fit.size, colW), f.density, r.label + " " + number + (unit ?: ""),
        fill = r.value?.let { SummaryCapsule.top(r.metric) },
    )
    if (fit.word) {
        Box(GlanceModifier.fillMaxWidth().height(fit.wordH.dp), contentAlignment = Alignment.BottomCenter) {
            r.word?.let { FontText(it, Flat.WORD_SP, r.wordColor, medium = true, maxWidthDp = colW) }
        }
    }
    Spacer(GlanceModifier.height(SummaryLook.NUMBER_GAP_DP.dp))
    Image(
        ImageProvider(SummaryCapsule.bitmap(drawW, capH, fit.capW, r.value?.let { r.share }, r.metric, f.density)), null,
        GlanceModifier.fillMaxWidth().defaultWeight(), contentScale = ContentScale.Fit,
    )
}

/** A paint for the names and notes under the capsules, at [sp] (the system font scale on top) and [density] px a dp. */
private fun footPaint(context: Context, sp: Float, medium: Boolean, density: Float): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = if (medium) WidgetFonts.medium(context) else WidgetFonts.text(context, false)
    textSize = sp * context.resources.configuration.fontScale * density
}

/** One line of [footPaint], dp. */
private fun footLine(context: Context, sp: Float, medium: Boolean): Float {
    val d = context.resources.displayMetrics.density
    val fm = footPaint(context, sp, medium, d).fontMetrics
    return (fm.descent - fm.ascent) / d
}

/**
 * The names under the capsules, and the notes under them when [SummaryFit.note], as one image [wDp] wide: each centred
 * under its column ([rows] from the left, each [colW] wide with [gap] between), so a long name can reach past its
 * column, kept inside the card.
 */
private fun summaryFoot(context: Context, rows: List<SummaryWidget.Row>, fit: SummaryFit, colW: Float, gap: Float, wDp: Float, density: Float): Bitmap {
    val name = footPaint(context, fit.nameSp, true, density).apply { color = Flat.Label.toArgb() }
    val line = footPaint(context, Flat.LINE_SP, false, density).apply { color = Flat.Muted.toArgb() }
    val w = (wDp * density).coerceAtLeast(1f)
    val nameBase = -name.fontMetrics.ascent
    val lineBase = (fit.nameH + Flat.LINE_GAP_DP) * density - line.fontMetrics.ascent
    return renderToBitmap(w, fit.footH * density) { c ->
        rows.forEachIndexed { i, r ->
            val cx = (colW / 2 + i * (colW + gap)) * density
            fun put(text: String, paint: TextPaint, max: Float, baseline: Float) {
                val t = TextUtils.ellipsize(text, paint, max, TextUtils.TruncateAt.END).toString()
                val tw = paint.measureText(t)
                c.drawText(t, (cx - tw / 2).coerceIn(0f, (w - tw).coerceAtLeast(0f)), baseline, paint)
            }
            put(r.label, name, w, nameBase)
            if (fit.note) r.status?.let { put(it, line, colW * density, lineBase) }
        }
    }
}

/**
 * The summary's card [w] by [h] dp with [corner] dp corners: the flat graphite with a very soft lift of light rising
 * from below its foot, as the mockup's radial gradient (120% by 80% at 50% 115%, #1E2430 to the card by 60%).
 */
internal fun summaryCard(w: Float, h: Float, corner: Float, density: Float): Bitmap {
    val pw = (w * density).coerceAtLeast(1f)
    val ph = (h * density).coerceAtLeast(1f)
    val r = corner * density
    return renderToBitmap(pw, ph) { c ->
        c.drawRoundRect(0f, 0f, pw, ph, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Flat.Card.toArgb() })
        val cx = pw / 2
        val cy = ph * 1.15f
        val ry = ph * 0.8f * 0.6f
        val rx = pw * 1.2f * 0.6f
        val lift = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx, cy, ry, LIFT, Flat.Card.toArgb(), Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(rx / ry, 1f, cx, cy) })
            }
        }
        c.drawRoundRect(0f, 0f, pw, ph, r, r, lift)
    }
}

/** The light under the summary's card. */
private val LIFT = 0xFF1E2430.toInt()

/**
 * The summary's capsules («C1 Liquid»): a rounded pill track, the liquid filling it from the foot to the value, dark at
 * the bottom and light at the top in the metric's own four tones, a light wavy band at its surface, a shine down it,
 * three small bubbles, and a soft glow of the liquid behind.
 */
internal object SummaryCapsule {
    private val ENERGY = intArrayOf(0xFF7A1E2E.toInt(), 0xFFE2453A.toInt(), 0xFFFF7A5C.toInt(), 0xFFFFB38A.toInt())
    private val RECOVERY = intArrayOf(0xFF2F5A12.toInt(), 0xFF6FB81E.toInt(), 0xFFB8F03A.toInt(), 0xFFEEFF9A.toInt())
    private val SLEEP = intArrayOf(0xFF2A1C78.toInt(), 0xFF5B45E0.toInt(), 0xFF8C7BFF.toInt(), 0xFFC9C0FF.toInt())

    /** Where the four tones sit up the liquid, from its foot. */
    private val STOPS = floatArrayOf(0f, 0.45f, 0.85f, 1f)

    private val TRACK_TOP = 0xFF2A313B.toInt()
    private val TRACK_FOOT = 0xFF1B2027.toInt()

    /** The track's edge: white at 6%. */
    private const val EDGE = 0x0FFFFFFF

    /** The surface's band: white at 28%. */
    private const val BAND = 0x47FFFFFF

    /** The shine, white at 0, 35% and 0 across the pill. */
    private val SHINE = intArrayOf(0x00FFFFFF, 0x59FFFFFF, 0x00FFFFFF)
    private val SHINE_AT = floatArrayOf(0f, 0.3f, 0.55f)

    /** The glow's alpha, 55%. */
    private const val GLOW_ALPHA = 140

    /** The bubbles: across the pill, down the liquid from its surface, radius dp, colour (white at 35%, 30%, 40%). */
    private val BUBBLES = listOf(
        floatArrayOf(0.62f, 0.55f, 2.2f) to 0x59FFFFFF,
        floatArrayOf(0.38f, 0.75f, 1.6f) to 0x4DFFFFFF,
        floatArrayOf(0.55f, 0.30f, 1.3f) to 0x66FFFFFF,
    )

    /** [metric]'s liquid, its four tones from the foot. */
    fun liquid(metric: FillMetric): IntArray = when (metric) {
        FillMetric.Energy -> ENERGY
        FillMetric.Recovery -> RECOVERY
        else -> SLEEP
    }

    /** [metric]'s lightest tone, which its number shades down to. */
    fun top(metric: FillMetric): Color = Color(liquid(metric)[3])

    private fun liquidShader(foot: Float, surface: Float, tones: IntArray) =
        LinearGradient(0f, foot, 0f, surface, tones, STOPS, Shader.TileMode.CLAMP)

    /**
     * The capsule in an image [wDp] by [hDp]: the pill [capWDp] wide, centred, its height less
     * [SummaryLook.GLOW_PAD_DP] above and below, filled to [share] (null or 0: the empty track) in [metric]'s liquid.
     */
    fun bitmap(wDp: Float, hDp: Float, capWDp: Float, share: Float?, metric: FillMetric, density: Float): Bitmap {
        val w = (wDp * density).coerceAtLeast(1f)
        val h = (hDp * density).coerceAtLeast(1f)
        return renderToBitmap(w, h) { c ->
            val pad = minOf(SummaryLook.GLOW_PAD_DP * density, h / 6f)
            val cw = minOf(capWDp * density, w)
            val left = (w - cw) / 2
            val right = left + cw
            val top = pad
            val foot = h - pad
            val ph = foot - top
            if (ph > 0f && cw > 0f) {
                val r = minOf(cw / 2, ph / 2)
                val pill = RectF(left, top, right, foot)
                val tones = liquid(metric)
                val surface = share?.coerceIn(0f, 1f)?.takeIf { it > 0f }?.let { foot - ph * it }
                // The glow behind, where the liquid is.
                if (surface != null && foot - surface >= 1f) {
                    val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = liquidShader(foot, surface, tones)
                        alpha = GLOW_ALPHA
                        maskFilter = BlurMaskFilter((cw * 0.35f).coerceIn(1f, 8f * density), BlurMaskFilter.Blur.NORMAL)
                    }
                    c.drawRoundRect(left, surface, right, foot, r, r, glow)
                }
                c.drawRoundRect(pill, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, top, 0f, foot, TRACK_TOP, TRACK_FOOT, Shader.TileMode.CLAMP)
                })
                if (surface != null && foot - surface >= 1f) {
                    val lh = foot - surface
                    c.save()
                    c.clipPath(Path().apply { addRoundRect(pill, r, r, Path.Direction.CW) })
                    c.drawRect(left, surface, right, foot, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = liquidShader(foot, surface, tones) })
                    // The surface: a light band, slightly wavy, about 6 dp deep.
                    val u = 0.7f * density
                    val band = Path().apply {
                        moveTo(left, surface + 3 * u)
                        quadTo(left + cw / 4, surface - 3 * u, left + cw / 2, surface + 2 * u)
                        quadTo(left + cw * 3 / 4, surface + 7 * u, right, surface + u)
                        lineTo(right, surface + 9 * u)
                        lineTo(left, surface + 9 * u)
                        close()
                    }
                    c.drawPath(band, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BAND })
                    // The shine down it, left of centre.
                    c.drawRect(left, surface, right, foot, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(left, 0f, right, 0f, SHINE, SHINE_AT, Shader.TileMode.CLAMP)
                    })
                    if (lh > 8f * density) BUBBLES.forEach { (at, ink) ->
                        c.drawCircle(left + cw * at[0], surface + lh * at[1], at[2] * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink })
                    }
                    c.restore()
                }
                // The track's edge.
                val sw = maxOf(1f, 0.75f * density)
                c.drawRoundRect(
                    left + sw / 2, top + sw / 2, right - sw / 2, foot - sw / 2, r - sw / 2, r - sw / 2,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw; color = EDGE },
                )
            }
        }
    }
}

/** A column's number while there's none. */
private const val NO_VALUE = "–"

/** Room for the capsules, the numbers and the names beside the background, in the bitmap budget. */
private const val BITMAP_EXTRA = 1.75
