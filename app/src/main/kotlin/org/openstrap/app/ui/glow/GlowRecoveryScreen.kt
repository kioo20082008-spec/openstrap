package org.openstrap.app.ui.glow

import org.openstrap.app.R
import org.openstrap.app.ui.theme.AppColors
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openstrap.app.presentation.chargeShown
import org.openstrap.app.data.Healthspan
import org.openstrap.app.data.History
import org.openstrap.app.data.Recovery
import org.openstrap.app.data.RecoveryResult
import org.openstrap.app.presentation.AFTER_FIRST_NIGHT
import org.openstrap.app.ui.dashboard.DailyHistory
import org.openstrap.app.ui.dashboard.FIRST_SCORE
import org.openstrap.app.ui.dashboard.PARTIAL_DAY
import org.openstrap.app.ui.dashboard.Wear
import org.openstrap.app.ui.dashboard.DayUiState
import org.openstrap.app.ui.dashboard.InfoCopy
import org.openstrap.app.ui.dashboard.Score
import org.openstrap.app.presentation.Metric
import org.openstrap.app.ui.dashboard.FAILED_SHORT
import org.openstrap.app.ui.dashboard.RECOVERY_FAILED
import org.openstrap.app.ui.dashboard.RecoveryFailure
import org.openstrap.app.ui.dashboard.TRY_AGAIN
import org.openstrap.app.ui.dashboard.RecoveryCard
import org.openstrap.app.ui.dashboard.RecoveryFacts
import org.openstrap.app.presentation.TabCopy
import org.openstrap.app.presentation.TodayCopy
import org.openstrap.app.ui.dashboard.avg
import org.openstrap.app.ui.dashboard.recoveryCards
import org.openstrap.app.ui.theme.MetricColors
import org.openstrap.app.ui.glow.draw.CoreShape
import org.openstrap.app.ui.glow.draw.GlowStyle
import org.openstrap.app.ui.glow.draw.DotSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt
import org.openstrap.app.data.DayStat
import org.openstrap.app.presentation.RecoveryBands
import org.openstrap.app.presentation.TodayStatus
import org.openstrap.app.ui.theme.NumberFamily

/*
 * The Recovery tab (spec 5.1, the W1 look): "can I push today, and why". The score in a dial with HRV and resting
 * heart rate beside it; what drove it as bars about your normal, 30 nights of HRV, the last 7 days of Recovery, then
 * the body signals ([recoveryCards]). How the score is
 * worked out, the strap's own score and why it might be off are in the Recovery info sheet, behind the hero's (i).
 * The hero, the contributors and the Charge battery open their details on this tab's stack.
 */

// A whole tab, filling the pane like the other tab screens: nothing outside places it.
@Suppress("ModifierMissing")
@Composable
fun GlowRecoveryScreen(
    state: DayUiState,
    recovery: RecoveryResult?,
    history: DailyHistory,
    /** The tab's header, or a back header when the screen is opened from a card on another tab. */
    header: @Composable () -> Unit,
    contentPadding: PaddingValues,
    onOpenMetric: (Metric) -> Unit,
    /** Opens Recovery's or Charge's detail. */
    onOpenScore: (Score) -> Unit = {},
    /** The strap's own Recovery for the day, for the info sheet. */
    strapScore: Int? = null,
    /** Not shown here any more (Habit Age is on Today and in All metrics); kept so the tab's callers don't change. */
    healthspan: Healthspan.Outcome? = null,
    onOpenHealthspan: () -> Unit = {},
    /** Opens the profile, for Habit Age's reminder to add a birth year or sex. */
    onOpenProfile: () -> Unit = {},
    /** Scroll to the Charge card once (the All metrics Charge row); [onChargeShown] when it's there. */
    showCharge: Boolean = false,
    onChargeShown: () -> Unit = {},
    /** The day's Recovery failed to work out; null when it didn't. */
    recoveryFailure: RecoveryFailure? = null,
    /** Works Recovery out again after a failure. */
    onRetryRecovery: () -> Unit = {},
    /** How much of the day the strap was worn, for the Partial day tag on Charge ([org.openstrap.app.ui.dashboard.wear]). */
    wear: Wear? = null,
    /** The day's score is the first real one, marked once (E4). */
    firstScore: Boolean = false,
) {
    val list = rememberLazyListState()
    val signals = rememberSignals(state, history)
    val r = recovery?.takeIf { it.date == state.date }
    val failure = recoveryFailure?.takeIf { it.date == state.date && r == null }
    val learning = r?.readiness?.calibrating == true
    val firstNights = r != null && !r.charge.anchored
    val waiting = if (firstNights) AFTER_FIRST_NIGHT else NO_READING
    val slots = recoveryCards(RecoveryFacts(learning = learning, hasRecovery = r != null))
    var info by rememberSaveable { mutableStateOf(false) }
    var partialInfo by rememberSaveable { mutableStateOf(false) }
    // Built once, so the cards given it can skip (audit K11).
    val partialTag = remember { TitleTag(PARTIAL_DAY) { partialInfo = true } }
    val partial = partialTag.takeIf { wear?.partial == true }
    val isToday = state.date == java.time.LocalDate.now()
    CompositionLocalProvider(LocalGlowPaused provides { list.isScrollInProgress }, LocalEntryScreen provides "recovery") {
        GlowScreenList(contentPadding, list, focus = showCharge, onFocused = onChargeShown) {
            add(Pane.Full, GlowBlocks.HEADER) { header() }
            tabCards(slots) { card, _ ->
                when (card) {
                    RecoveryCard.Hero ->
                        if (failure != null) RecoveryFailedHero(
                            failure, recoveryHeroStyle(MetricColors.readiness), { onOpenScore(Score.Recovery) }, onRetryRecovery,
                            Modifier.fillMaxWidth().gridSize(CardSize.Wide), gap = 22.dp,
                        )
                        else RecoveryHero(
                            r, onOpen = { onOpenScore(Score.Recovery) }, onInfo = { info = true }, firstNights = firstNights,
                            noSleep = isToday && state.loaded && state.asleepSeconds == null, deleted = state.deletedSleep != null, firstScore = firstScore,
                            shown = TodayCopy.recoveryShown(r?.readiness, strapScore, waiting),
                            hrv = signals.firstOrNull { it.metric == Metric.Hrv }, resting = signals.firstOrNull { it.metric == Metric.RestingHr },
                            onOpenMetric = onOpenMetric,
                        )
                    // What drove the score, the last 30 nights of HRV and the last 7 days of Recovery, one card under another.
                    RecoveryCard.Drivers -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(GlowGrid.Gap)) {
                        DriversCard(r?.readiness, onAll = { onOpenScore(Score.Recovery) })
                        HrvNightsCard(
                            state.date, history, signals.firstOrNull { it.metric == Metric.Hrv }?.today, onOpen = { onOpenMetric(Metric.Hrv) },
                        )
                        RecoveryWeekCard(r?.readinessTrend.orEmpty(), isToday)
                    }
                    RecoveryCard.BodySignals -> SignalsList(signals, waiting, onOpenMetric)
                }
            }
        }
    }
    if (info) {
        val score = r?.readiness?.score
        InfoSheet(
            InfoCopy.of(Score.Recovery), MetricColors.readiness, score?.let(InfoCopy::recoveryBar),
            score?.let { InfoCopy.HERE }, onDismiss = { info = false }, notes = InfoCopy.recoveryNotes(r?.readiness, strapScore),
        )
    }
    if (partialInfo && wear != null) PartialDaySheet(wear, isToday, onDismiss = { partialInfo = false })
}

/* ----------------------------------------------- Hero ----------------------------------------------- */

/** The score sits in a dark pool, light all round it (spec 2.5): the core behind the number, low on the left. */
private fun recoveryHeroStyle(color: Color) = GlowStyle.Bloom.copy(
    color = color,
    coreShape = CoreShape.Radial, coreX = 0.3f, coreY = 0.72f, coreWidth = 0.75f, coreHeight = 0.6f,
    coreBlur = 30.dp, toneWidth = 16.dp, toneShift = -10f, glowStrength = 1f, bevel = 0.9f,
)

/**
 * The score: what it means for the day and what held it back, then the number and its word. Compared with yesterday
 * in the title, and the calibration caveat under the sentence while it learns. As high as its content. Before the
 * first night, or with no sleep last night, the sentence says so; the first real score is tagged once (E4). While
 * OpenStrap's own score is withheld the strap's stands in, labelled as its estimate, as on Today ([shown]).
 */
@Composable
private fun RecoveryHero(
    r: RecoveryResult?, onOpen: () -> Unit, onInfo: () -> Unit, firstNights: Boolean = false, noSleep: Boolean = false, deleted: Boolean = false, firstScore: Boolean = false,
    shown: TodayCopy.RecoveryShown? = null, hrv: BodySignal? = null, resting: BodySignal? = null, onOpenMetric: (Metric) -> Unit = {},
) {
    val ready = r?.readiness
    val score = ready?.score
    val yesterday = r?.readinessTrend?.dropLast(1)?.lastOrNull()?.second
    val alert = ready?.strainAlert == true
    // The W1 header: with a settled score, the dial and HRV and resting heart rate beside it; before one, the card that says why there's none.
    if (score != null && !firstNights && !firstScore && TabCopy.learning(ready.phase, ready.baselineNights) == null) {
        RecoveryDialHeader(
            score, TodayCopy.recoveryWord(score, alert), hrv, resting, onOpen = onOpen, onInfo = onInfo, onOpenMetric = onOpenMetric,
        )
        return
    }
    GlowCard(recoveryHeroStyle(MetricColors.readiness), Modifier.fillMaxWidth().gridSize(CardSize.Wide), onClick = onOpen) {
        Column {
            GlowHeader(
                stringResource(R.string.glow_recovery_title), trailing = score?.let { TabCopy.vsYesterday(it, yesterday) },
                tag = if (firstScore && score != null) TitleTag(FIRST_SCORE) else null,
                trailingContent = {
                    androidx.compose.foundation.layout.Spacer(Modifier.width(10.dp))
                    InfoButton(stringResource(R.string.glow_recovery_about), onInfo)
                },
            )
            HeroSentence(
                when {
                    firstNights -> TodayCopy.RECOVERY_FIRST_NIGHT
                    ready == null -> TabCopy.RECOVERY_WAITING
                    score != null -> TabCopy.recovery(score, alert, ready.contributors)
                    noSleep -> if (deleted) TabCopy.DELETED_SLEEP_SCORE else TabCopy.NO_SLEEP_SCORE
                    ready.phase == Recovery.Phase.Withheld -> TodayCopy.noScoreLine(TodayCopy.NoScore.Learning(ready.baselineNights, Recovery.SCORED_NIGHTS))
                    ready.withheld -> TodayCopy.noScoreLine(TodayCopy.NoScore.NoHeartData)
                    else -> stringResource(R.string.glow_recovery_scored_each_morning)
                },
            )
            // The strap's estimate stands in for a withheld score, under its own word.
            val figure = score ?: shown?.value?.takeIf { shown.estimate }
            if (figure != null) {
                // Before the first score the sentence already says how many nights are in, so the caveat waits for a score.
                if (score != null) ready?.let { TabCopy.learning(it.phase, it.baselineNights) }?.let { CaveatLine(it, MetricColors.readiness) }
                Spacer(Modifier.height(22.dp))
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                    HeroFigure(figure.toString(), if (score != null) TodayCopy.recoveryWord(score, alert) else shown?.word.orEmpty(), big = true)
                    // Trend dots (chart kit): the last 7 days beside the score, today the only full dot. TODO(step 6): your
                    // normal as their band ([TrendDots] draws one) needs a normal of the score, and the app keeps 7 days of it.
                    val week = r?.readinessTrend.orEmpty().map { it.second }
                    if (score != null && week.count { it != null } >= 2) {
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            TrendDots(week)
                            Text(TabCopy.LAST_7_DAYS, color = AppColors.ink.copy(alpha = 0.6f), style = GlowType.secondary)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Today's score failed to work out (spec 4.3, E5): yesterday's stays, dimmed, with the line and Try again, so the
 * hero never waits forever. The Recovery tab and Today both show it, each in its own hero [style] and [gap].
 */
@Composable
internal fun RecoveryFailedHero(
    failure: RecoveryFailure,
    style: GlowStyle,
    onOpen: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier,
    gap: Dp,
) {
    GlowCard(style, modifier, onClick = onOpen) {
        Column {
            GlowHeader(stringResource(R.string.glow_recovery_title))
            HeroSentence(RECOVERY_FAILED)
            failure.yesterday?.let { y ->
                Spacer(Modifier.height(gap))
                HeroFigure(
                    y.toString(), stringResource(R.string.glow_recovery_yesterday), big = true, modifier = Modifier.alpha(FAILED_ALPHA),
                )
            }
            Spacer(Modifier.height(gap))
            PageButton(TRY_AGAIN, onRetry, primary = true, size = ButtonSize.Hero)
        }
    }
}

/* ------------------------------------------- The W1 cards ------------------------------------------- */

/** The W1 zones of the score, the same as the day's plan on Today: green from 67, amber from 34, red below. */
private val ZoneGood = Color(0xFF3DDC84)
private val ZoneMid = Color(0xFFFFC24A)
private val ZoneLow = Color(0xFFFF5A6E)

/** The nightly HRV line. */
private val HrvLine = Color(0xFFB48CFF)

private fun recoveryZone(score: Int): Color = when {
    score >= TodayStatus.READY_FROM -> ZoneGood
    score >= TodayStatus.STEADY_FROM -> ZoneMid
    else -> ZoneLow
}

/** The header's dial: 160 dp with a 12 dp ring. */
private val HeaderDial = 160.dp
private val HeaderStroke = 12.dp

/** A solid W1 card: a bold title and a small muted note on one row, then [content]. */
@Composable
private fun RecoveryCardFrame(title: String, note: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().ringCard().padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = AppColors.ink, style = RingType.cardTitle, maxLines = 1)
            if (note != null) Text(note, color = AppColors.muted, style = GlowType.caption, maxLines = 1)
        }
        content()
    }
}

/** A muted line in a card that has nothing to draw yet. */
@Composable
private fun CardWaiting(text: String) {
    RingDivider()
    Text(text, Modifier.padding(vertical = 14.dp), color = AppColors.muted, style = GlowType.secondary)
}

/**
 * The tab's header (W1): the score in a dial, its word in the score's zone colour, and beside it HRV and resting
 * heart rate, each with your normal. The dial opens the Recovery detail, each figure its metric.
 */
@Composable
private fun RecoveryDialHeader(
    score: Int, word: String, hrv: BodySignal?, resting: BodySignal?, onOpen: () -> Unit, onInfo: () -> Unit, onOpenMetric: (Metric) -> Unit,
) {
    val hue = recoveryZone(score)
    val share = rememberSeenShare(score / 100f)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(HeaderDial).clip(CircleShape).clickable(onClick = onOpen), contentAlignment = Alignment.Center) {
            val track = AppColors.ink.copy(alpha = 0.1f)
            val ring = AppColors.readable(hue)
            Canvas(Modifier.fillMaxSize()) {
                val w = HeaderStroke.toPx()
                val arc = Size(size.width - w, size.height - w)
                val tl = Offset(w / 2, w / 2)
                drawArc(track, 0f, 360f, false, tl, arc, style = Stroke(w))
                val sweep = 360f * share.value.coerceIn(0f, 1f)
                if (sweep > 0f) drawArc(ring, -90f, sweep, false, tl, arc, style = Stroke(w, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    buildAnnotatedString {
                        append(score.toString())
                        withStyle(SpanStyle(fontSize = 18.sp, color = AppColors.muted, fontWeight = FontWeight.Bold)) { append("%") }
                    },
                    color = AppColors.ink, maxLines = 1,
                    style = TextStyle(fontFamily = NumberFamily, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 46.sp, textDirection = TextDirection.Ltr),
                )
                Text(
                    word, Modifier.padding(top = 4.dp), color = ring, maxLines = 1,
                    style = GlowType.secondary.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
        Spacer(Modifier.width(18.dp))
        Box(Modifier.weight(1f)) {
            Column(Modifier.fillMaxWidth()) {
                HeaderStat(stringResource(R.string.glow_recovery_hrv_title), hrv) { onOpenMetric(Metric.Hrv) }
                RingDivider()
                HeaderStat(stringResource(R.string.glow_recovery_resting_hr), resting) { onOpenMetric(Metric.RestingHr) }
            }
            InfoButton(stringResource(R.string.glow_recovery_about), onInfo, Modifier.align(Alignment.TopEnd))
        }
    }
}

/** One of the header's two figures: its name, the value with its unit, and your normal under it. */
@Composable
private fun HeaderStat(label: String, s: BodySignal?, onClick: () -> Unit) {
    val metric = s?.metric
    val today = s?.today
    val value = if (metric != null && today != null) metric.format(today) else null
    val normal = s?.normal
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)) {
        Text(label, color = AppColors.muted, style = GlowType.secondary, maxLines = 1)
        Ltr {
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.Bottom) {
                Text(
                    value ?: "–", color = AppColors.ink, maxLines = 1,
                    style = TextStyle(fontFamily = NumberFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, textDirection = TextDirection.Ltr),
                )
                if (value != null && metric != null && metric.unit.isNotEmpty()) {
                    Text(metric.unit, Modifier.padding(start = 4.dp, bottom = 3.dp), color = AppColors.muted, style = GlowType.caption, maxLines = 1)
                }
            }
        }
        if (metric != null && normal != null) {
            Text(
                stringResource(R.string.glow_recovery_your_normal, metric.format(normal.mean)), Modifier.padding(top = 2.dp),
                color = AppColors.muted, style = GlowType.caption, maxLines = 1,
            )
        }
    }
}

/** How many contributors the drivers card shows; the Recovery detail has them all. */
private const val DRIVER_ROWS = 4

/** The drivers card's rows first, in this order, when the night has them; the heaviest of the rest fill it up. */
private val DRIVER_FIRST = listOf(
    Recovery.Factor.HrvBalance, Recovery.Factor.RestingHr, Recovery.Factor.Sleep, Recovery.Factor.PreviousDayLoad,
)

private fun driverRows(all: List<Recovery.Contributor>): List<Recovery.Contributor> {
    val first = all.filter { it.factor in DRIVER_FIRST }.sortedBy { DRIVER_FIRST.indexOf(it.factor) }
    return (first + TabCopy.topDrivers(all - first.toSet(), DRIVER_ROWS)).take(DRIVER_ROWS)
}

/** A contributor's score where its bar is empty, and how far either side fills it. */
private const val DRIVER_CENTRE = 70f
private const val DRIVER_SPAN = 30f

/** What drove the score: the contributors that weigh most, each with a bar about your normal, its word and its figure. */
@Composable
private fun DriversCard(ready: Recovery.Readiness?, onAll: () -> Unit) {
    val rows = driverRows(ready?.contributors.orEmpty())
    RecoveryCardFrame(stringResource(R.string.glow_recovery_drivers_title), stringResource(R.string.glow_recovery_against_normal)) {
        if (rows.isEmpty()) CardWaiting(stringResource(R.string.glow_recovery_drivers_waiting))
        val hrvName = stringResource(R.string.glow_recovery_hrv_title)
        rows.forEach { c ->
            RingDivider()
            DriverRow(if (c.factor == Recovery.Factor.HrvBalance) hrvName else TabCopy.factorName(c.factor), c, onAll)
        }
    }
}

@Composable
private fun DriverRow(name: String, c: Recovery.Contributor, onClick: () -> Unit) {
    val hue = when {
        c.score >= RecoveryBands.READY_FROM -> ZoneGood
        c.score >= RecoveryBands.MODERATE_FROM -> ZoneMid
        else -> ZoneLow
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, color = AppColors.ink, style = GlowType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(TabCopy.contributorWord(c.score), color = AppColors.readable(hue), style = GlowType.caption, maxLines = 1)
        }
        DivergingBar(((c.score - DRIVER_CENTRE) / DRIVER_SPAN).coerceIn(-1f, 1f), hue)
        Spacer(Modifier.width(14.dp))
        Ltr {
            Box(Modifier.width(58.dp), contentAlignment = Alignment.CenterStart) {
                Text(
                    driverFigure(c), color = AppColors.ink, maxLines = 1,
                    style = TextStyle(fontFamily = NumberFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, textDirection = TextDirection.Ltr),
                )
            }
        }
    }
}

/** A contributor's figure: HRV as its change in percent, load as a ratio to your usual, others as their change, else its score. */
private fun driverFigure(c: Recovery.Contributor): String = when (val d = c.detail) {
    is Recovery.Detail.Hrv -> Metric.Hrv.formatChange(d.percentVsUsual.toFloat()) + "%"
    is Recovery.Detail.RestingHr -> Metric.RestingHr.formatChange(d.vsUsual)
    is Recovery.Detail.Temperature -> Metric.SkinTemperature.formatChange(d.vsUsual)
    is Recovery.Detail.Breathing -> Metric.Breathing.formatChange(d.vsUsual)
    // Yesterday's load against your usual day's, as a ratio: "1.3".
    is Recovery.Detail.Load -> if (d.usual > 0) String.format(Locale.getDefault(), "%.1f", d.yesterday.toFloat() / d.usual) else d.yesterday.toString()
    else -> c.score.toString()
}

/** A bar from the centre: [d] -1 to 1, the good side toward the start (the right in Arabic). */
@Composable
private fun DivergingBar(d: Float, hue: Color) {
    val track = AppColors.ink.copy(alpha = 0.08f)
    val tick = AppColors.ink.copy(alpha = 0.2f)
    Canvas(Modifier.width(100.dp).height(14.dp)) {
        val mid = size.width / 2
        val y = size.height / 2
        drawLine(track, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round)
        drawLine(tick, Offset(mid, 1.dp.toPx()), Offset(mid, size.height - 1.dp.toPx()), 1.dp.toPx())
        val toStart = if (layoutDirection == LayoutDirection.Rtl) 1f else -1f
        val end = mid + toStart * d * mid
        val h = 6.dp.toPx()
        var left = minOf(mid, end)
        var right = maxOf(mid, end)
        if (right - left < h) {
            if (end >= mid) right = left + h else left = right - h
        }
        drawRoundRect(hue, Offset(left, y - h / 2), Size(right - left, h), CornerRadius(h / 2))
    }
}

/** The last [History.NORMAL_DAYS] days of [metric], oldest first. */
@Composable
private fun rememberDays(metric: Metric, date: LocalDate, history: DailyHistory): List<DayStat> {
    val from = date.minusDays(History.NORMAL_DAYS - 1L)
    val stats by remember(metric, date, history) { history(metric.daily, from, date) }.collectAsStateWithLifecycle(emptyList())
    return stats
}

/**
 * The last 30 nights of HRV: the line, your normal as a band behind it, the last night ringed, and its value under
 * it. Time runs left to right in every language. Opens the HRV metric.
 */
@Composable
private fun HrvNightsCard(date: LocalDate, history: DailyHistory, today: Float?, onOpen: () -> Unit) {
    val stats = rememberDays(Metric.Hrv, date, history)
    val from = date.minusDays(History.NORMAL_DAYS - 1L)
    val points = remember(stats, date) {
        stats.filter { it.date in from..date }.sortedBy { it.date }.map { ChronoUnit.DAYS.between(from, it.date).toInt() to it.value }
    }
    val normal = remember(stats, date) { History.normal(stats, date) }
    val last = points.lastOrNull()?.takeIf { it.first == History.NORMAL_DAYS - 1 }?.second ?: today
    RecoveryCardFrame(stringResource(R.string.glow_recovery_hrv_title), stringResource(R.string.glow_recovery_last_30_nights)) {
        if (points.size < 2) CardWaiting(stringResource(R.string.glow_recovery_chart_waiting))
        else HrvNightsChart(points, normal, last, onOpen)
    }
}

@Composable
private fun HrvNightsChart(points: List<Pair<Int, Float>>, normal: History.Normal?, last: Float?, onOpen: () -> Unit) {
    val grid = AppColors.ink.copy(alpha = 0.06f)
    val band = AppColors.ink.copy(alpha = 0.05f)
    val ringFill = AppColors.glass
    val line = AppColors.readable(HrvLine)
    Ltr {
        Canvas(Modifier.fillMaxWidth().height(120.dp).padding(top = 8.dp).clickable(onClick = onOpen)) {
            val values = points.map { it.second }
            var lo = values.minOrNull() ?: 0f
            var hi = values.maxOrNull() ?: 1f
            if (normal != null) {
                lo = minOf(lo, normal.low)
                hi = maxOf(hi, normal.high)
            }
            val pad = ((hi - lo) * 0.15f).coerceAtLeast(2f)
            lo -= pad
            hi += pad
            val inset = 6.dp.toPx()
            fun x(i: Int) = inset + (size.width - 2 * inset) * i / (History.NORMAL_DAYS - 1f)
            fun y(v: Float) = inset + (size.height - 2 * inset) * (1f - (v - lo) / (hi - lo))
            listOf(0.25f, 0.5f, 0.75f).forEach { f ->
                val gy = size.height * f
                drawLine(grid, Offset(0f, gy), Offset(size.width, gy), 1.dp.toPx())
            }
            if (normal != null) drawRect(band, Offset(0f, y(normal.high)), Size(size.width, y(normal.low) - y(normal.high)))
            val path = Path()
            points.forEachIndexed { i, (day, v) -> if (i == 0) path.moveTo(x(day), y(v)) else path.lineTo(x(day), y(v)) }
            drawPath(path, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            val (endDay, endV) = points.last()
            val e = Offset(x(endDay), y(endV))
            drawCircle(ringFill, 6.dp.toPx(), e)
            drawCircle(line, 4.dp.toPx(), e)
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (normal != null) Text(stringResource(R.string.glow_recovery_band_note), color = AppColors.muted, style = GlowType.caption, maxLines = 1)
        Spacer(Modifier.weight(1f))
        if (last != null) {
            Text(stringResource(R.string.glow_recovery_tonight) + " ", color = AppColors.muted, style = GlowType.caption, maxLines = 1)
            Ltr {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        Metric.Hrv.format(last), color = AppColors.ink, maxLines = 1,
                        style = TextStyle(fontFamily = NumberFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, textDirection = TextDirection.Ltr),
                    )
                    Text(Metric.Hrv.unit, Modifier.padding(start = 4.dp), color = AppColors.muted, style = GlowType.caption, maxLines = 1)
                }
            }
        }
    }
}

/** The week's columns: the plot's height and the room above it for the values. */
private val WeekPlot = 96.dp
private val WeekHeadroom = 18.dp

/**
 * Recovery for the 7 days ending on the selected one: a column a day in the score's zone colour, the selected day
 * full and the others dimmed, its value above and its weekday under, and a dashed line at your average. Time runs left
 * to right in every language, so the selected day is on the right.
 */
@Composable
private fun RecoveryWeekCard(trend: List<Pair<LocalDate, Int?>>, isToday: Boolean) {
    val scores = trend.mapNotNull { it.second }
    val average = scores.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
    RecoveryCardFrame(TabCopy.LAST_7_DAYS, average?.let { stringResource(R.string.glow_recovery_week_avg, it) }) {
        if (scores.isEmpty()) CardWaiting(stringResource(R.string.glow_recovery_chart_waiting))
        else WeekChart(trend, average, isToday)
    }
}

@Composable
private fun WeekChart(trend: List<Pair<LocalDate, Int?>>, average: Int?, isToday: Boolean) {
    val todayLabel = stringResource(R.string.glow_recovery_today_short)
    val labels = trend.mapIndexed { i, (d, _) ->
        if (i == trend.lastIndex && isToday) todayLabel else d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault())
    }
    val dash = AppColors.muted
    val base = AppColors.ink.copy(alpha = 0.1f)
    Ltr {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().height(WeekPlot + WeekHeadroom).drawWithContent {
                    drawContent()
                    drawLine(base, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                    if (average != null) {
                        val ay = size.height - WeekPlot.toPx() * average / 100f
                        drawLine(
                            dash, Offset(0f, ay), Offset(size.width, ay), 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                        )
                    }
                },
                verticalAlignment = Alignment.Bottom,
            ) {
                trend.forEachIndexed { i, (_, v) ->
                    val selected = i == trend.lastIndex
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (v != null) {
                            Text(
                                v.toString(), color = if (selected) AppColors.ink else AppColors.muted, maxLines = 1,
                                style = TextStyle(fontFamily = NumberFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, textDirection = TextDirection.Ltr),
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                Modifier.width(24.dp).height((WeekPlot * (v.coerceIn(0, 100) / 100f)).coerceAtLeast(2.dp))
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(recoveryZone(v).copy(alpha = if (selected) 1f else 0.55f)),
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                labels.forEachIndexed { i, l ->
                    Text(
                        l, Modifier.weight(1f), color = if (i == labels.lastIndex) AppColors.ink else AppColors.muted,
                        style = GlowType.caption, textAlign = TextAlign.Center, maxLines = 1,
                    )
                }
            }
        }
    }
}

/* ------------------------------------------- Body signals ------------------------------------------- */

/** A body signal for the list: today's value and how it compares with your normal. */
private class BodySignal(
    val metric: Metric,
    val label: String,
    val accent: Color,
    val today: Float?,
    val normal: History.Normal?,
    /** Show the value as a change from your normal (skin temperature), not as a level. */
    val asDeviation: Boolean = false,
    val unit: String = "",
)

/**
 * Loads the last 30 days of each body signal, enough for its normal ([rememberNormal], keyed on the day and the
 * history, each normal worked out once per load), and the signals once per day state (audit K8).
 */
@Composable
private fun rememberSignals(state: DayUiState, history: DailyHistory): List<BodySignal> {
    val rhr = rememberNormal(Metric.RestingHr, state.date, history)
    val hrv = rememberNormal(Metric.Hrv, state.date, history)
    val skin = rememberNormal(Metric.SkinTemperature, state.date, history)
    val breath = rememberNormal(Metric.Breathing, state.date, history)
    val spo2 = rememberNormal(Metric.Spo2, state.date, history)
    val stress = rememberNormal(Metric.Stress, state.date, history)
    val rhrName = stringResource(R.string.glow_recovery_resting_hr)
    val hrvName = stringResource(R.string.glow_recovery_hrv)
    val skinName = stringResource(R.string.glow_recovery_skin_temperature)
    val breathName = stringResource(R.string.glow_recovery_breathing_rate)
    val spo2Name = stringResource(R.string.glow_recovery_blood_oxygen)
    val stressName = stringResource(R.string.glow_recovery_stress)
    return remember(state, rhr, hrv, skin, breath, spo2, stress) {
        listOf(
            BodySignal(Metric.RestingHr, rhrName, MetricColors.heart, state.restingHeartRate?.toFloat(), rhr),
            BodySignal(Metric.Hrv, hrvName, MetricColors.hrv, state.hrv.avg()?.toFloat(), hrv),
            BodySignal(
                Metric.SkinTemperature, skinName, MetricColors.temperature,
                state.skinTemperature.takeIf { it.isNotEmpty() }?.map { it.y }?.average()?.toFloat(), skin, asDeviation = true,
            ),
            BodySignal(Metric.Breathing, breathName, MetricColors.sleepLight, state.breathRate.avg()?.toFloat(), breath),
            BodySignal(Metric.Spo2, spo2Name, MetricColors.spo2, state.spo2.avg()?.toFloat(), spo2, unit = "%"),
            BodySignal(Metric.Stress, stressName, MetricColors.stress, state.stress.avg()?.toFloat(), stress),
        )
    }
}

/**
 * Body signals against your normal, each opening its metric. Skin temperature shows as its change from your normal,
 * since the level depends on fit and room. [waiting] is what a row with no reading says.
 */
@Composable
private fun SignalsList(signals: List<BodySignal>, waiting: String, onOpen: (Metric) -> Unit) {
    ListPanel(title = stringResource(R.string.glow_recovery_body_signals), note = stringResource(R.string.glow_recovery_against_normal)) {
        signals.forEachIndexed { i, s ->
            val direction = History.status(s.today, s.normal)
            val value = s.today?.let { v ->
                if (s.asDeviation && s.normal != null) s.metric.formatChange(v - s.normal.mean)
                else s.metric.format(v) + s.unit
            }
            ListRow(
                s.label, s.accent, value,
                if (s.today == null) waiting else TodayCopy.normalWord(direction),
                offNormal = direction != null && direction != 0, onClick = { onOpen(s.metric) }, divider = i > 0,
                icon = s.metric.rowIcon(),
            )
        }
    }
}
