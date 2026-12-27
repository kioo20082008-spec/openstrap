package org.openstrap.app.widget

import androidx.compose.ui.graphics.compositeOver
import org.openstrap.app.ui.glow.w1StageColor
import org.openstrap.app.ui.glow.RingColors
import org.openstrap.app.data.settings.AppTheme
import org.openstrap.app.ui.theme.MetricColors
import org.openstrap.app.ui.theme.AppColors
import android.content.Context
import android.graphics.Bitmap
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.appwidget.cornerRadius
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
import androidx.glance.unit.ColorProvider
import org.openstrap.app.data.db.SleepStage
import org.openstrap.app.presentation.StageSpan
import org.openstrap.app.ui.glow.draw.renderToBitmap
import org.openstrap.app.ui.theme.AppIcons
import org.openstrap.app.ui.glow.draw.drawIcon
import kotlin.math.ceil

/*
 * The flat look (W1, Dec 2026, the owner's approved widget mockups WG2): a flat graphite card, a small dot in the
 * metric's hue beside its label, a big bold number with a small muted unit, one muted line, and a small chart at the
 * foot. The Wide lays the Small's number block and chart side by side, the Large adds the rows the widget's Large
 * always had under a hairline. Charts read left to right whatever the language, as the app's do.
 */

/**
 * The flat look's colours: the app's default theme ([AppColors.of] Navy) and the Today dials' metric hues
 * ([RingColors]). Widgets stay dark whatever theme the app wears.
 */
internal object Flat {
    private val App = AppColors.of(AppTheme.Navy)

    /** The app's ink at [alpha] as it lies on the card. */
    private fun onCard(alpha: Float): Color = App.ink.copy(alpha = alpha).compositeOver(App.glass)

    val Card = App.glass
    val Tile = App.control
    /** The dials' track: ink at 15%. */
    val Track = onCard(0.15f)
    val Empty = App.raised
    val Missing = onCard(0.22f)
    val Hairline = App.hairline
    val Label = onCard(0.85f)
    val Muted = onCard(App.mutedAlpha)
    val Ink = App.ink
    val Dark = App.page

    /** The metric hues. */
    val Recovery = RingColors.Recovery
    val Sleep = RingColors.Sleep
    val SleepPill = MetricColors.sleepLight
    val Energy = RingColors.Energy
    val Steps = RingColors.Steps
    val Heart = MetricColors.heart

    /** Recovery's zones, as the Recovery tab's: green from [GOOD_FROM], amber from [FAIR_FROM], red below. */
    val Good = Color(0xFF3DDC84)
    val Fair = Color(0xFFFFC24A)
    val Low = Color(0xFFFF5A6E)
    const val GOOD_FROM = 67
    const val FAIR_FROM = 34

    /** The card: its corner at most, its padding at the sides and at the top and bottom, dp. */
    const val CORNER_DP = 22f
    const val SIDE_DP = 15f
    const val TOP_DP = 14f
    const val BOTTOM_DP = 14f

    /** The label, the muted line, a row's label and value, sp. */
    const val LABEL_SP = 12f
    const val LINE_SP = 11f
    const val WORD_SP = 12f
    const val ROW_SP = 11.5f
    const val VALUE_SP = 12.5f

    /** The label's dot and its gap, the gap under the label row, under the number, and before the chart, dp. */
    const val DOT_DP = 7f
    const val DOT_GAP_DP = 6f
    const val TOP_GAP_DP = 10f
    const val LINE_GAP_DP = 3f
    const val CHART_GAP_DP = 8f

    /** The Wide's gap between the number block and the chart. */
    const val SIDE_GAP_DP = 16f

    /** The big number's size, dp: a Small's, a Wide's and a Large's. */
    const val NUMBER_SMALL = 46f
    const val NUMBER_WIDE = 50f
    const val NUMBER_LARGE = 52f

    /** A Large's row: its height over the text, and the chart above at least. */
    const val ROW_PAD_DP = 8f
    const val MIN_BODY_DP = 80f
    const val MAX_BODY_DP = 132f

    /** Recovery's zone colour for [score]. */
    fun zone(score: Int): Color = when {
        score >= GOOD_FROM -> Good
        score >= FAIR_FROM -> Fair
        else -> Low
    }

    /** A sleep stage's colour ([SleepStage]'s values), as the Sleep tab's. */
    fun stage(stage: Int): Color = w1StageColor(stage, light = false)

    /** A stage's lane on the hypnogram, awake at the top, deep at the bottom. */
    fun lane(stage: Int): Int = when (stage) {
        SleepStage.AWAKE -> 0
        SleepStage.REM -> 1
        SleepStage.LIGHT -> 2
        else -> 3
    }
}

/** The app is in Arabic: bars that fill start on the right, as the text does, whatever the launcher's direction. */
internal val WidgetArabic: Boolean get() = WidgetHost.appArabic ?: (java.util.Locale.getDefault().language == "ar")

/** The content's width and height inside the flat card's padding at the real cell's smallest size, dp. */
internal val WidgetFrame.flatWidth: Float get() = fitWidth - 2 * Flat.SIDE_DP
internal val WidgetFrame.flatHeight: Float get() = fitHeight - Flat.TOP_DP - Flat.BOTTOM_DP

/** The content's real width, dp, for bitmaps that span it. */
internal val WidgetFrame.flatDrawWidth: Float get() = drawWidth - 2 * Flat.SIDE_DP

/** One line of [FontText] at [sp] (the system font scale on top), dp: what the layouts' sums use. */
internal fun fontLine(context: Context, sp: Float, strong: Boolean = false): Float {
    val d = context.resources.displayMetrics.density
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = WidgetFonts.text(context, strong)
        textSize = sp * context.resources.configuration.fontScale * d
    }
    val fm = paint.fontMetrics
    return (fm.descent - fm.ascent) / d
}

/** [text]'s width in [FontText] at [sp], dp. */
internal fun fontWidth(context: Context, text: String, sp: Float, strong: Boolean = false): Float {
    val d = context.resources.displayMetrics.density
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = WidgetFonts.text(context, strong)
        textSize = sp * context.resources.configuration.fontScale * d
    }
    return (paint.measureText(text) + 2f) / d
}

/* ------------------------------------------------------------------------------------------------ */
/* The number                                                                                        */
/* ------------------------------------------------------------------------------------------------ */

/** The flat look's number: the app's figure face, extra bold (Alexandria in Arabic, Inter otherwise), Western digits, left to right whatever the layout, its unit small and muted. */
internal object FlatNumeral {
    private const val REFERENCE = 100f
    private const val WEIGHT = 800
    private const val UNIT_WEIGHT = 700
    private const val TRACKING = -0.03f
    private const val UNIT_SHARE = 0.4f
    private const val UNIT_GAP = 0.04f
    private const val CAP = 0.7275f
    private const val OVERSHOOT = 0.03f

    /** A number's measures, dp: its font [size], the image's [width] and [height], and the room under the digits. */
    data class Fit(val size: Float, val width: Float, val height: Float, val descent: Float)

    private fun paint(context: Context, size: Float, weight: Int, ink: Color): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            if (WidgetArabic) {
                typeface = if (weight >= WEIGHT) WidgetFonts.number(context) else WidgetFonts.text(context, true)
            } else {
                typeface = WidgetFonts.inter(context)
                setFontVariationSettings("'wght' " + weight)
            }
            textSize = size
            color = ink.toArgb()
        }

    /** The height a number takes at [size] dp, for the layouts' sums. */
    fun height(size: Float, number: String = "0"): Float = size * (CAP + OVERSHOOT) + descent(size, number)

    private fun descent(size: Float, number: String) = if (number.any { it == ',' || it == '.' }) size * 0.14f else size * 0.03f

    /** [number] with [unit] at [sizeDp], made smaller until it's no wider than [maxWidth] dp. */
    fun measure(context: Context, number: String, unit: String?, sizeDp: Float, maxWidth: Float): Fit {
        val n = paint(context, REFERENCE, WEIGHT, Flat.Ink).apply { letterSpacing = TRACKING }.measureText(number)
        val u = unit?.let { REFERENCE * UNIT_GAP + paint(context, REFERENCE * UNIT_SHARE, UNIT_WEIGHT, Flat.Muted).measureText(it) } ?: 0f
        val w = (n + u) * sizeDp / REFERENCE
        val size = if (w > maxWidth && w > 0f && maxWidth > 0f) sizeDp * maxWidth / w else sizeDp
        return Fit(size, ceil((n + u) * size / REFERENCE + 2f), height(size, number), descent(size, number))
    }

    /** The number at [fit], drawn at [density] px a dp: the digits in ink, the unit after them muted. */
    fun bitmap(context: Context, number: String, unit: String?, fit: Fit, density: Float): Bitmap {
        val size = fit.size * density
        val baseline = (fit.height - fit.descent) * density
        val n = paint(context, size, WEIGHT, Flat.Ink).apply { letterSpacing = TRACKING }
        return renderToBitmap(fit.width * density, fit.height * density) { c ->
            c.drawText(number, density, baseline, n)
            unit?.let {
                val u = paint(context, size * UNIT_SHARE, UNIT_WEIGHT, Flat.Muted)
                c.drawText(it, density + n.measureText(number) + size * UNIT_GAP, baseline, u)
            }
        }
    }
}

/** The number at [fit], read out as [description]. */
@Composable
internal fun FlatNumber(number: String, unit: String?, fit: FlatNumeral.Fit, density: Float, description: String?) {
    val context = LocalContext.current
    Image(
        ImageProvider(FlatNumeral.bitmap(context, number, unit, fit, density)),
        contentDescription = description,
        modifier = GlanceModifier.size(fit.width.dp, fit.height.dp),
        contentScale = ContentScale.FillBounds,
    )
}

/* ------------------------------------------------------------------------------------------------ */
/* Text                                                                                              */
/* ------------------------------------------------------------------------------------------------ */

/**
 * A line in two tones ([parts], each in its colour) at [sp] in the app's Alexandria, as an image, laid out by the
 * text's own direction (an Arabic line runs right to left). Wider than [maxWidthDp], it's the whole line muted with an
 * ellipsis, as [FontText] cuts it.
 */
@Composable
internal fun ToneText(parts: List<Pair<String, Color>>, sp: Float, maxWidthDp: Float) {
    if (parts.isEmpty()) return
    val context = LocalContext.current
    val d = context.resources.displayMetrics.density
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = WidgetFonts.text(context, false)
        textSize = sp * context.resources.configuration.fontScale * d
        color = parts.first().second.toArgb()
    }
    val text = SpannableStringBuilder()
    parts.forEach { (t, c) ->
        val from = text.length
        text.append(t)
        text.setSpan(ForegroundColorSpan(c.toArgb()), from, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    val full = Layout.getDesiredWidth(text, paint)
    if (full + 2f > maxWidthDp * d) {
        FontText(text.toString(), sp, parts.first().second, maxWidthDp = maxWidthDp)
        return
    }
    val w = ceil(full + 2f)
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, w.toInt()).setIncludePad(false).setMaxLines(1).build()
    val h = layout.height.toFloat().coerceAtLeast(1f)
    Image(
        ImageProvider(renderToBitmap(w, h) { c -> layout.draw(c) }), text.toString(),
        GlanceModifier.size((w / d).dp, (h / d).dp), contentScale = ContentScale.FillBounds,
    )
}

/** [text] at [sp] in Alexandria on at most [maxLines] lines [maxWidthDp] wide, the last cut with an ellipsis. */
internal fun linesLayout(context: Context, text: String, sp: Float, color: Color, strong: Boolean, maxWidthDp: Float, maxLines: Int): StaticLayout {
    val d = context.resources.displayMetrics.density
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = WidgetFonts.text(context, strong)
        textSize = sp * context.resources.configuration.fontScale * d
        this.color = color.toArgb()
    }
    val w = minOf(ceil(Layout.getDesiredWidth(text, paint) + 2f), maxWidthDp * d).toInt().coerceAtLeast(1)
    return StaticLayout.Builder.obtain(text, 0, text.length, paint, w)
        .setIncludePad(false)
        .setMaxLines(maxLines)
        .setEllipsize(android.text.TextUtils.TruncateAt.END)
        .build()
}

/** [layout]'s height, dp. */
internal fun linesHeight(context: Context, layout: StaticLayout): Float = layout.height / context.resources.displayMetrics.density

/** [layout] as an image, read out as its text. */
@Composable
internal fun FlatLines(layout: StaticLayout) {
    val context = LocalContext.current
    val d = context.resources.displayMetrics.density
    val w = layout.width.toFloat().coerceAtLeast(1f)
    val h = layout.height.toFloat().coerceAtLeast(1f)
    Image(
        ImageProvider(renderToBitmap(w, h) { c -> layout.draw(c) }), layout.text.toString(),
        GlanceModifier.size((w / d).dp, (h / d).dp), contentScale = ContentScale.FillBounds,
    )
}

/* ------------------------------------------------------------------------------------------------ */
/* The label row                                                                                     */
/* ------------------------------------------------------------------------------------------------ */

/** The label row's [TopRow] in [f]: the label, then [note] (or what stands for [end]'s width) or the strap's button. */
internal fun flatTop(label: String, note: String?, f: WidgetFrame, withWords: Boolean = f.bucket != WidgetSizes.Small): TopRow =
    TopRow.of(label, note, f.status, f.flatWidth - Flat.DOT_DP - Flat.DOT_GAP_DP, f.fontScale, withWords, titleSizes = listOf(Flat.LABEL_SP))

/**
 * The label row: a small dot in [hue] and [label] at the start, and at the end the strap's status button (with its
 * words when [top] has room) or, while all is well and [top] keeps it, [end] (a note or a pill).
 */
@Composable
internal fun FlatTopRow(label: String, hue: Color, top: TopRow, f: WidgetFrame, end: (@Composable () -> Unit)? = null) {
    val line = top.status
    if (line != null) f.spot.put((top.height - StatusButton.SIZE_DP) / 2, line)
    val start: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (WidgetRtl) {
                FontText(label, top.titleSp, Flat.Label, medium = true, maxWidthDp = f.flatWidth * 0.7f)
                Spacer(GlanceModifier.width(Flat.DOT_GAP_DP.dp))
                Dot(hue)
            } else {
                Dot(hue)
                Spacer(GlanceModifier.width(Flat.DOT_GAP_DP.dp))
                FontText(label, top.titleSp, Flat.Label, medium = true, maxWidthDp = f.flatWidth * 0.7f)
            }
        }
    }
    val after: @Composable () -> Unit = {
        if (line != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val words = top.words
                if (WidgetRtl) {
                    StatusButtonView(line, f)
                    words?.let { Spacer(GlanceModifier.width(StatusButton.WORDS_GAP_DP.dp)); FontText(it, StatusButton.WORDS_SP, Flat.Fair) }
                } else {
                    words?.let { FontText(it, StatusButton.WORDS_SP, Flat.Fair); Spacer(GlanceModifier.width(StatusButton.WORDS_GAP_DP.dp)) }
                    StatusButtonView(line, f)
                }
            }
        } else if (top.note) {
            end?.invoke()
        }
    }
    Row(GlanceModifier.fillMaxWidth().height(top.height.dp), verticalAlignment = Alignment.CenterVertically) {
        if (WidgetRtl) { after(); Spacer(GlanceModifier.defaultWeight()); start() }
        else { start(); Spacer(GlanceModifier.defaultWeight()); after() }
    }
}

/** The label's dot in [hue]. */
@Composable
internal fun Dot(hue: Color, size: Float = Flat.DOT_DP) {
    Box(GlanceModifier.size(size.dp).cornerRadius((size / 2).dp).background(ColorProvider(hue))) {}
}

/** A note at the label row's end, muted. */
@Composable
internal fun FlatNote(text: String, f: WidgetFrame) = FontText(text, Flat.LINE_SP, Flat.Muted, maxWidthDp = f.flatWidth * 0.45f)

/** Before there's anything to show: the label row, then why, muted, on as many lines as it needs. */
@Composable
internal fun FlatWaiting(label: String, hue: Color, line: String?, f: WidgetFrame) {
    FlatTopRow(label, hue, flatTop(label, null, f), f)
    Spacer(GlanceModifier.height(Flat.TOP_GAP_DP.dp))
    line?.let { FlatLines(linesLayout(LocalContext.current, it, 12f, Flat.Muted, false, f.flatWidth, 4)) }
}

/** A Large's hairline across the content. */
@Composable
internal fun FlatHairline() {
    Box(GlanceModifier.fillMaxWidth().height(1.dp).background(ColorProvider(Flat.Hairline))) {}
}

/* ------------------------------------------------------------------------------------------------ */
/* The metric layout                                                                                 */
/* ------------------------------------------------------------------------------------------------ */

/**
 * A metric widget's number block: [number] with [unit], [word] in [wordColor] at the row's end (or under the number
 * when it doesn't fit beside), then the muted [line]. [size] is the number's size on a Small; the Wide and Large take
 * theirs from [Flat]. [smallSize] overrides the Small's.
 */
internal class FlatHero(
    val number: String,
    val unit: String?,
    val word: String?,
    val wordColor: Color,
    val line: List<Pair<String, Color>>?,
    val description: String?,
    val smallSize: Float = Flat.NUMBER_SMALL,
    /** A second muted line under [line]; the first to go when short of room. */
    val below: List<Pair<String, Color>>? = null,
)

/**
 * A chart at the widget's foot (the Small) or beside the number (the Wide and Large): [draw] makes it [w] by [h] px at a
 * density, read out as [description]. At most [maxSmall] dp high on a Small, at least [min] dp or none.
 */
internal class FlatChart(
    val description: String?,
    val maxSmall: Float = 44f,
    val min: Float = 18f,
    val maxSide: Float = 112f,
    val draw: (w: Float, h: Float, density: Float, wide: Boolean) -> Bitmap,
)

/** A Large's row under the hairline: [label] muted at the start, [value] at the end, or a [bar] between them. */
internal class FlatRowItem(val label: String, val value: String?, val bar: Float? = null, val barColor: Color = Flat.Ink)

/** The label row's end: a note or a pill, and the text that stands for its width in the row's sums. */
internal class FlatEnd(val width: String, val view: @Composable () -> Unit)

/**
 * A metric widget at [f]'s size in the flat look: the label row, then the Small's number block over its chart, the
 * Wide's side by side, or the Large's with [rows] under them.
 */
@Composable
internal fun ColumnScope.FlatMetric(
    label: String, hue: Color, end: FlatEnd?, hero: FlatHero, chart: FlatChart?, rows: List<FlatRowItem>, f: WidgetFrame,
) {
    when (f.bucket) {
        WidgetSizes.Small -> FlatSmall(label, hue, end, hero, chart, f)
        else -> FlatSide(label, hue, end, hero, chart, if (f.bucket == WidgetSizes.Large) rows else emptyList(), f)
    }
}

/** The Small: the label row, the number with its word, the line, the chart at the foot. Short of room the line goes, then the chart. */
@Composable
private fun ColumnScope.FlatSmall(label: String, hue: Color, end: FlatEnd?, hero: FlatHero, chart: FlatChart?, f: WidgetFrame) {
    val context = LocalContext.current
    val w = f.flatWidth
    val top = flatTop(label, end?.width, f)
    val avail = f.flatHeight - top.height - Flat.TOP_GAP_DP
    val wordW = hero.word?.let { fontWidth(context, it, Flat.WORD_SP) + 8f } ?: 0f
    val sized = minOf(hero.smallSize, avail * 0.45f / (FlatNumeral.height(1f, hero.number)))
    val fit = FlatNumeral.measure(context, hero.number, hero.unit, sized, (w - wordW).coerceAtLeast(w * 0.5f))
    val lineH = if (hero.line != null) fontLine(context, Flat.LINE_SP) + Flat.LINE_GAP_DP else 0f
    var rest = avail - fit.height - lineH - Flat.CHART_GAP_DP
    val showLine = hero.line != null && (chart == null || rest >= 24f)
    val showBelow = showLine && hero.below != null && rest - lineH >= if (chart == null) 0f else 24f
    if (showBelow) rest -= lineH
    val chartH = chart?.let { c ->
        val room = if (showLine) rest else avail - fit.height - Flat.CHART_GAP_DP
        room.coerceAtMost(c.maxSmall).takeIf { it >= c.min }
    } ?: 0f
    FlatTopRow(label, hue, top, f, end?.view)
    Spacer(GlanceModifier.height(Flat.TOP_GAP_DP.dp))
    HeroRow(hero, fit, f, beside = true)
    if (showLine) {
        Spacer(GlanceModifier.height(Flat.LINE_GAP_DP.dp))
        ToneText(hero.line!!, Flat.LINE_SP, w)
    }
    if (showBelow) {
        Spacer(GlanceModifier.height(Flat.LINE_GAP_DP.dp))
        ToneText(hero.below!!, Flat.LINE_SP, w)
    }
    Spacer(GlanceModifier.defaultWeight())
    if (chart != null && chartH > 0f) ChartImage(chart, f.flatDrawWidth, chartH, f.density, wide = false, GlanceModifier.fillMaxWidth())
}

/** The number with its word at the row's end ([beside]), or the number alone. */
@Composable
private fun HeroRow(hero: FlatHero, fit: FlatNumeral.Fit, f: WidgetFrame, beside: Boolean) {
    val number: @Composable () -> Unit = { FlatNumber(hero.number, hero.unit, fit, f.density, hero.description) }
    val word: @Composable () -> Unit = { hero.word?.let { FontText(it, Flat.WORD_SP, hero.wordColor, medium = true) } }
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        if (WidgetRtl) {
            if (beside) word()
            Spacer(GlanceModifier.defaultWeight())
            number()
        } else {
            number()
            if (beside) { Spacer(GlanceModifier.defaultWeight()); word() }
        }
    }
}

/**
 * The Wide and Large: the label row, then the number block on the start side and the chart, larger, on the end side;
 * the Large adds [rows] under a hairline, as many as fit.
 */
@Composable
private fun ColumnScope.FlatSide(label: String, hue: Color, end: FlatEnd?, hero: FlatHero, chart: FlatChart?, rows: List<FlatRowItem>, f: WidgetFrame) {
    val context = LocalContext.current
    val w = f.flatWidth
    val top = flatTop(label, end?.width, f)
    val avail = f.flatHeight - top.height - Flat.TOP_GAP_DP
    val rowH = fontLine(context, Flat.VALUE_SP, strong = true) + Flat.ROW_PAD_DP
    var shown = rows.size
    while (shown > 0 && avail - Flat.TOP_GAP_DP - shown * (rowH + 1f) < Flat.MIN_BODY_DP) shown--
    val body = (avail - (if (shown > 0) Flat.TOP_GAP_DP + shown * (rowH + 1f) else 0f)).coerceIn(0f, Flat.MAX_BODY_DP)
    // The number block: at most half the width with a chart, the whole without.
    val blockW = if (chart != null) w * 0.48f else w
    val wordW = hero.word?.let { fontWidth(context, it, Flat.WORD_SP, false) + 8f } ?: 0f
    val base = if (f.bucket == WidgetSizes.Large) Flat.NUMBER_LARGE else Flat.NUMBER_WIDE
    val lineH = if (hero.line != null) fontLine(context, Flat.LINE_SP) + Flat.LINE_GAP_DP else 0f
    val sized = minOf(base, (body - lineH) * 0.7f / FlatNumeral.height(1f, hero.number)).coerceAtLeast(20f)
    val alone = FlatNumeral.measure(context, hero.number, hero.unit, sized, blockW)
    val beside = hero.word == null || alone.width + wordW <= blockW
    val fit = if (beside) alone else FlatNumeral.measure(context, hero.number, hero.unit, sized, blockW)
    val wordH = if (!beside && hero.word != null) fontLine(context, Flat.WORD_SP) + Flat.LINE_GAP_DP else 0f
    val showLine = hero.line != null && fit.height + wordH + lineH <= body + 0.5f
    val showBelow = showLine && hero.below != null && fit.height + wordH + 2 * lineH <= body + 0.5f
    val chartH = chart?.let { c -> body.coerceAtMost(c.maxSide).takeIf { it >= c.min } } ?: 0f
    val chartW = f.flatDrawWidth - blockW - Flat.SIDE_GAP_DP
    FlatTopRow(label, hue, top, f, end?.view)
    Spacer(GlanceModifier.height(Flat.TOP_GAP_DP.dp))
    val block: @Composable () -> Unit = {
        Column(
            GlanceModifier.width(blockW.dp).height(body.dp),
            horizontalAlignment = if (WidgetRtl) Alignment.End else Alignment.Start,
        ) {
            HeroRow(hero, fit, f, beside = beside && hero.word != null)
            if (!beside) hero.word?.let {
                Spacer(GlanceModifier.height(Flat.LINE_GAP_DP.dp))
                FontText(it, Flat.WORD_SP, hero.wordColor, medium = true, maxWidthDp = blockW)
            }
            if (showLine) {
                Spacer(GlanceModifier.height(Flat.LINE_GAP_DP.dp))
                ToneText(hero.line!!, Flat.LINE_SP, blockW)
                if (showBelow) {
                    Spacer(GlanceModifier.height(Flat.LINE_GAP_DP.dp))
                    ToneText(hero.below!!, Flat.LINE_SP, blockW)
                }
            }
        }
    }
    val hasChart = chart != null && chartH > 0f
    Row(GlanceModifier.fillMaxWidth().height(body.dp)) {
        if (WidgetRtl) {
            if (hasChart) {
                Column(GlanceModifier.defaultWeight().height(body.dp), verticalAlignment = Alignment.Bottom) {
                    ChartImage(chart!!, chartW, chartH, f.density, wide = true, GlanceModifier.fillMaxWidth())
                }
                Spacer(GlanceModifier.width(Flat.SIDE_GAP_DP.dp))
            } else {
                Spacer(GlanceModifier.defaultWeight())
            }
            block()
        } else {
            block()
            if (hasChart) {
                Spacer(GlanceModifier.width(Flat.SIDE_GAP_DP.dp))
                Column(GlanceModifier.defaultWeight().height(body.dp), verticalAlignment = Alignment.Bottom) {
                    ChartImage(chart!!, chartW, chartH, f.density, wide = true, GlanceModifier.fillMaxWidth())
                }
            }
        }
    }
    Spacer(GlanceModifier.defaultWeight())
    if (shown > 0) FlatRows(rows.take(shown), rowH, f)
}

/** The chart [hDp] high and [wDp] wide (the bitmap's size; the image fills [modifier]'s width). */
@Composable
private fun ChartImage(chart: FlatChart, wDp: Float, hDp: Float, density: Float, wide: Boolean, modifier: GlanceModifier) {
    Image(
        ImageProvider(chart.draw(wDp.coerceAtLeast(1f) * density, hDp * density, density, wide)),
        contentDescription = chart.description,
        modifier = modifier.height(hDp.dp),
        contentScale = ContentScale.FillBounds,
    )
}

/** A Large's rows, each under a hairline: the label muted, the value at the end, or a bar between them. One child. */
@Composable
internal fun FlatRows(rows: List<FlatRowItem>, rowH: Float, f: WidgetFrame) {
    Column(GlanceModifier.fillMaxWidth()) {
        rows.forEach { r ->
            Column(GlanceModifier.fillMaxWidth()) {
                FlatHairline()
                if (r.bar != null) BarRow(r, r.bar, rowH, f) else PlainRow(r, rowH, f)
            }
        }
    }
}

/** A row's label at the start and its value at the far end. */
@Composable
private fun PlainRow(r: FlatRowItem, rowH: Float, f: WidgetFrame) {
    Row(GlanceModifier.fillMaxWidth().height(rowH.dp), verticalAlignment = Alignment.CenterVertically) {
        if (WidgetRtl) {
            r.value?.let { FontText(it, Flat.VALUE_SP, Flat.Ink, strong = true, maxWidthDp = f.flatWidth * 0.4f) }
            Spacer(GlanceModifier.defaultWeight())
            FontText(r.label, Flat.ROW_SP, Flat.Muted, maxWidthDp = f.flatWidth * 0.6f)
        } else {
            FontText(r.label, Flat.ROW_SP, Flat.Muted, maxWidthDp = f.flatWidth * 0.6f)
            Spacer(GlanceModifier.defaultWeight())
            r.value?.let { FontText(it, Flat.VALUE_SP, Flat.Ink, strong = true, maxWidthDp = f.flatWidth * 0.4f) }
        }
    }
}

/** A row's label in a fixed column, its share as a bar, the value at the end. */
@Composable
private fun BarRow(r: FlatRowItem, share: Float, rowH: Float, f: WidgetFrame) {
    val track = (f.flatDrawWidth - ROW_LABEL_DP - ROW_VALUE_DP - 2 * ROW_GAP_DP).coerceAtLeast(8f)
    val bar = ImageProvider(meterBitmap(track, ROW_BAR_DP, share, r.barColor, f.density))
    Row(GlanceModifier.fillMaxWidth().height(rowH.dp), verticalAlignment = Alignment.CenterVertically) {
        if (WidgetRtl) {
            Box(GlanceModifier.width(ROW_VALUE_DP.dp), contentAlignment = Alignment.CenterStart) {
                r.value?.let { FontText(it, Flat.VALUE_SP, Flat.Ink, strong = true, maxWidthDp = ROW_VALUE_DP) }
            }
            Spacer(GlanceModifier.width(ROW_GAP_DP.dp))
            Image(bar, null, GlanceModifier.defaultWeight().height(ROW_BAR_DP.dp), contentScale = ContentScale.FillBounds)
            Spacer(GlanceModifier.width(ROW_GAP_DP.dp))
            Box(GlanceModifier.width(ROW_LABEL_DP.dp), contentAlignment = Alignment.CenterEnd) {
                FontText(r.label, Flat.ROW_SP, Flat.Muted, maxWidthDp = ROW_LABEL_DP)
            }
        } else {
            Box(GlanceModifier.width(ROW_LABEL_DP.dp), contentAlignment = Alignment.CenterStart) {
                FontText(r.label, Flat.ROW_SP, Flat.Muted, maxWidthDp = ROW_LABEL_DP)
            }
            Spacer(GlanceModifier.width(ROW_GAP_DP.dp))
            Image(bar, null, GlanceModifier.defaultWeight().height(ROW_BAR_DP.dp), contentScale = ContentScale.FillBounds)
            Spacer(GlanceModifier.width(ROW_GAP_DP.dp))
            Box(GlanceModifier.width(ROW_VALUE_DP.dp), contentAlignment = Alignment.CenterEnd) {
                r.value?.let { FontText(it, Flat.VALUE_SP, Flat.Ink, strong = true, maxWidthDp = ROW_VALUE_DP) }
            }
        }
    }
}

/** A bar row's label and value columns and the gaps around the bar, dp. */
private const val ROW_LABEL_DP = 64f
private const val ROW_VALUE_DP = 56f
private const val ROW_GAP_DP = 8f

/** A row's bar, dp. */
private const val ROW_BAR_DP = 6f

/* ------------------------------------------------------------------------------------------------ */
/* Bitmaps                                                                                           */
/* ------------------------------------------------------------------------------------------------ */

private fun fill(color: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() }

/** The flat card [w] by [h] dp with [corner] dp corners at [density]: one solid graphite, no light. */
internal fun flatCard(w: Float, h: Float, corner: Float, density: Float): Bitmap {
    val pw = w * density
    val ph = h * density
    val r = corner * density
    return renderToBitmap(pw, ph) { c -> c.drawRoundRect(0f, 0f, pw, ph, r, r, fill(Flat.Card)) }
}

/**
 * A meter [wDp] by [hDp]: the track, [share] of it in [color] from the start (the right in Arabic), both fully round.
 */
internal fun meterBitmap(wDp: Float, hDp: Float, share: Float, color: Color, density: Float): Bitmap {
    val w = (wDp * density).coerceAtLeast(1f)
    val h = hDp * density
    return renderToBitmap(w, h) { c ->
        c.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, fill(Flat.Track))
        if (share > 0f) {
            val fw = (w * share.coerceIn(0f, 1f)).coerceAtLeast(h)
            if (WidgetArabic) c.drawRoundRect(w - fw, 0f, w, h, h / 2, h / 2, fill(color))
            else c.drawRoundRect(0f, 0f, fw, h, h / 2, h / 2, fill(color))
        }
    }
}

/** Letters under a chart's columns: Alexandria in the muted grey, [sp] at the font scale. */
private fun letterPaint(context: Context, density: Float, sp: Float = 10f) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = WidgetFonts.text(context, false)
    textSize = sp * density
    color = Flat.Muted.toArgb()
    textAlign = Paint.Align.CENTER
}

/**
 * Recovery's last days as bars [w] by [h] px: each in its zone's colour, the [shown] day (the last) full and the others
 * at 40%, a small dot where a day has no score; with [letters] under them when given.
 */
internal fun recoveryBars(context: Context, w: Float, h: Float, density: Float, scores: List<Int?>, shown: Int, letters: List<String>?): Bitmap =
    renderToBitmap(w, h) { c ->
        val n = scores.size.coerceAtLeast(1)
        val paint = letters?.let { letterPaint(context, density) }
        val letterH = paint?.let { it.fontMetrics.descent - it.fontMetrics.ascent + 4f * density } ?: 0f
        val bottom = h - letterH
        val col = w / n
        val bw = minOf(col * 0.6f, 16f * density)
        scores.forEachIndexed { i, q ->
            val cx = (i + 0.5f) * col
            if (q == null) {
                val r = 1.5f * density
                c.drawCircle(cx, bottom - r, r, fill(Flat.Missing))
            } else {
                val top = (bottom - (bottom - 4f * density) * q.coerceIn(0, 100) / 100f).coerceAtMost(bottom - 3f * density)
                val color = Flat.zone(q).let { if (i == shown) it else it.copy(alpha = 0.4f) }
                c.drawRoundRect(cx - bw / 2, top, cx + bw / 2, bottom, 3f * density, 3f * density, fill(color))
            }
            if (paint != null) letters?.getOrNull(i)?.let { c.drawText(it, cx, h - paint.fontMetrics.descent, paint) }
        }
    }

/** A night's stages on four lanes, awake at the top and deep at the bottom, [w] by [h] px, from [from] to [to], starting on the right in Arabic. */
internal fun hypnogram(w: Float, h: Float, density: Float, spans: List<StageSpan>, from: Long, to: Long): Bitmap =
    renderToBitmap(w, h) { c ->
        val total = (to - from).coerceAtLeast(1L).toFloat()
        val lh = h / 4
        val inset = minOf(1.5f * density, lh / 4)
        spans.forEach { s ->
            val sw = maxOf(2f * density, w * (s.end - s.start) / total - density)
            val x = (w * (s.start - from) / total).let { if (WidgetArabic) w - it - sw else it }
            val y = Flat.lane(s.stage) * lh + inset
            c.drawRoundRect(x, y, x + sw, y + lh - 2 * inset, 2f * density, 2f * density, fill(Flat.stage(s.stage)))
        }
    }

/**
 * Today's Energy as a curve [w] by [h] px: [values] across the day (null where there's none), 2 dp in Energy's hue over
 * a 14% wash, a ringed dot at the last value and a dashed line from it to the day's end.
 */
internal fun energyCurve(w: Float, h: Float, density: Float, values: List<Float?>): Bitmap = renderToBitmap(w, h) { c ->
    val n = values.size.coerceAtLeast(2)
    fun x(i: Int) = w * (i + 0.5f) / n
    fun y(v: Float) = h - 4f * density - (h - 8f * density) * v.coerceIn(0f, 100f) / 100f
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Flat.Energy.toArgb(); style = Paint.Style.STROKE; strokeWidth = 2f * density
        strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    val wash = fill(Flat.Energy.copy(alpha = 0.14f))
    var i = 0
    while (i < values.size) {
        if (values[i] == null) { i++; continue }
        val from = i
        val stroke = Path()
        while (i < values.size && values[i] != null) {
            val p = x(i) to y(values[i]!!)
            if (i == from) stroke.moveTo(p.first, p.second) else stroke.lineTo(p.first, p.second)
            i++
        }
        val area = Path(stroke).apply { lineTo(x(i - 1), h); lineTo(x(from), h); close() }
        c.drawPath(area, wash)
        if (i - from == 1) c.drawCircle(x(from), y(values[from]!!), density, fill(Flat.Energy)) else c.drawPath(stroke, line)
    }
    val last = values.indexOfLast { it != null }
    if (last >= 0) {
        val ex = x(last)
        val ey = y(values[last]!!)
        val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Flat.Energy.copy(alpha = 0.35f).toArgb(); style = Paint.Style.STROKE; strokeWidth = density
            pathEffect = DashPathEffect(floatArrayOf(2f * density, 3f * density), 0f)
        }
        if (ex < w) c.drawLine(ex, ey, w, ey, dash)
        c.drawCircle(ex, ey, 5f * density, fill(Flat.Card))
        c.drawCircle(ex, ey, 3.2f * density, fill(Flat.Energy))
    }
}

/** The steps gauge [w] by [h] px: a half circle, the track and [progress] of it in Steps' hue, 9 dp, round caps. */
internal fun stepsGauge(w: Float, h: Float, density: Float, progress: Float): Bitmap = renderToBitmap(w, h) { c ->
    val sw = 9f * density
    val r = minOf((w - sw) / 2 - density, h - sw - 2f * density).coerceAtLeast(sw)
    val cx = w / 2
    val cy = density + sw / 2 + r
    val box = RectF(cx - r, cy - r, cx + r, cy + r)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw; strokeCap = Paint.Cap.ROUND }
    paint.color = Flat.Track.toArgb()
    c.drawArc(box, 180f, 180f, false, paint)
    if (progress > 0f) {
        paint.color = Flat.Steps.toArgb()
        c.drawArc(box, 180f, (180f * progress.coerceIn(0f, 1f)).coerceAtLeast(0.5f), false, paint)
    }
}

/** The steps gauge's height for [w] dp of width: the half circle and its caps, dp. */
internal fun gaugeHeight(w: Float): Float = (w - 9f) / 2 - 1f + 9f + 2f

/** The day's steps hour by hour [w] by [h] px: a bar an hour, Steps' hue for an hour with steps, a stub for one without. */
internal fun hourlyBars(w: Float, h: Float, density: Float, hourly: List<Float>): Bitmap = renderToBitmap(w, h) { c ->
    val hours = 24
    val top = (hourly.maxOrNull() ?: 0f).coerceAtLeast(1f)
    val col = w / hours
    val bw = (col - 2f * density).coerceAtLeast(density)
    for (i in 0 until hours) {
        val v = hourly.getOrNull(i) ?: 0f
        val bh = maxOf(2f * density, (h - density) * v / top)
        val x = i * col + (col - bw) / 2
        c.drawRoundRect(x, h - bh, x + bw, h, 1.5f * density, 1.5f * density, fill(if (v > 0f) Flat.Steps else Flat.Empty))
    }
}

/** This week's steps as bars with the days' letters under them: today full, a met day at 55%, a missed one dim, a stub to come. */
internal fun weekStepsBars(context: Context, w: Float, h: Float, density: Float, m: StepsWidgetModel): Bitmap = renderToBitmap(w, h) { c ->
    val paint = letterPaint(context, density)
    val letterH = paint.fontMetrics.descent - paint.fontMetrics.ascent + 4f * density
    val bottom = h - letterH
    val values = StepsWidgetModel.barValues(m.week, m.goal)
    val n = m.week.size.coerceAtLeast(1)
    val col = w / n
    val bw = minOf(col * 0.6f, 18f * density)
    m.week.forEachIndexed { i, d ->
        val cx = (i + 0.5f) * col
        val v = values.getOrNull(i)
        if (d.state == StepsDay.ToCome || v == null) {
            if (d.state != StepsDay.NoRecord) c.drawCircle(cx, bottom - 1.5f * density, 1.5f * density, fill(Flat.Missing))
        } else {
            run {
                val top = (bottom - (bottom - 4f * density) * v.coerceIn(0f, 1f)).coerceAtMost(bottom - 3f * density)
                val color = when (d.state) {
                    StepsDay.Today -> Flat.Steps
                    StepsDay.Met -> Flat.Steps.copy(alpha = 0.55f)
                    else -> Flat.Empty
                }
                c.drawRoundRect(cx - bw / 2, top, cx + bw / 2, bottom, 3f * density, 3f * density, fill(color))
            }
        }
        if (d.state == StepsDay.Today) paint.color = Flat.Ink.toArgb() else paint.color = Flat.Muted.toArgb()
        c.drawText(d.letter, cx, h - paint.fontMetrics.descent, paint)
    }
}

/** The sleep score's pill: [text] in the pale violet on Sleep's hue at 15%, [hDp] high, fully round. */
internal fun scorePill(context: Context, text: String, hDp: Float, density: Float): Pair<Bitmap, Float> {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = WidgetFonts.text(context, true)
        textSize = 11f * density * context.resources.configuration.fontScale
        color = Flat.SleepPill.toArgb()
    }
    val wDp = paint.measureText(text) / density + 14f
    val w = wDp * density
    val h = hDp * density
    val fm = paint.fontMetrics
    return renderToBitmap(w, h) { c ->
        c.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, fill(Flat.Sleep.copy(alpha = 0.15f)))
        c.drawText(text, 7f * density, h / 2 - (fm.ascent + fm.descent) / 2, paint)
    } to wDp
}

/**
 * Start's call, [wDp] by [hDp]: a light pill with the dark play triangle at its start (the right in Arabic) and
 * [text] beside it.
 */
internal fun startPill(context: Context, text: String, wDp: Float, hDp: Float, density: Float): Bitmap {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = WidgetFonts.text(context, true)
        textSize = START_PILL_SP * density * context.resources.configuration.fontScale
        color = Flat.Dark.toArgb()
    }
    val w = wDp * density
    val h = hDp * density
    val icon = START_ICON_DP * density
    val gap = START_GAP_DP * density
    val tw = paint.measureText(text)
    val content = icon + gap + tw
    val x0 = (w - content) / 2
    val fm = paint.fontMetrics
    val baseline = h / 2 - (fm.ascent + fm.descent) / 2
    return renderToBitmap(w, h) { c ->
        c.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, fill(Flat.Ink))
        if (WidgetArabic) {
            c.drawText(text, x0, baseline, paint)
            drawIcon(c, AppIcons.PlayFill, Flat.Dark, x0 + tw + gap, (h - icon) / 2, icon)
        } else {
            drawIcon(c, AppIcons.PlayFill, Flat.Dark, x0, (h - icon) / 2, icon)
            c.drawText(text, x0 + icon + gap, baseline, paint)
        }
    }
}

/** Start's pill's width for [text], dp. */
internal fun startPillWidth(context: Context, text: String): Float {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = WidgetFonts.text(context, true)
        textSize = START_PILL_SP * context.resources.configuration.fontScale
    }
    return paint.measureText(text) + START_ICON_DP + START_GAP_DP + 2 * START_PAD_DP
}

private const val START_PILL_SP = 13f
private const val START_ICON_DP = 14f
private const val START_GAP_DP = 8f
private const val START_PAD_DP = 16f

/**
 * A light pill [hDp] high with [text] in dark bold Alexandria in its middle (Open while a workout records, as Start's
 * pill), and its width, dp.
 */
internal fun lightPill(context: Context, text: String, hDp: Float, density: Float): Pair<Bitmap, Float> {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = WidgetFonts.text(context, true)
        textSize = START_PILL_SP * density * context.resources.configuration.fontScale
        color = Flat.Dark.toArgb()
    }
    val wDp = paint.measureText(text) / density + 2 * START_PAD_DP
    val w = wDp * density
    val h = hDp * density
    val fm = paint.fontMetrics
    return renderToBitmap(w, h) { c ->
        c.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, fill(Flat.Ink))
        c.drawText(text, (w - paint.measureText(text)) / 2, h / 2 - (fm.ascent + fm.descent) / 2, paint)
    } to wDp
}
