package org.openstrap.app.ui.glow

import androidx.compose.foundation.layout.FlowRow
import org.openstrap.app.R
import org.openstrap.app.ui.theme.AppColors
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalResources
import org.openstrap.app.presentation.dotFormat
import org.openstrap.app.presentation.Ranges
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import org.openstrap.app.ui.dashboard.SleepNight
import org.openstrap.app.ui.theme.NumberFamily
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import org.openstrap.app.data.SleepHistory
import org.openstrap.app.presentation.ChartPoint
import org.openstrap.app.presentation.StageSpan
import org.openstrap.app.presentation.AFTER_FIRST_NIGHT
import org.openstrap.app.ui.dashboard.DayUiState
import org.openstrap.app.ui.dashboard.Detail
import org.openstrap.app.ui.dashboard.InfoCopy
import org.openstrap.app.ui.dashboard.Score
import org.openstrap.app.ui.dashboard.DayViewModel
import org.openstrap.app.ui.dashboard.LocalGoals
import org.openstrap.app.presentation.Metric
import org.openstrap.app.presentation.SLEEP_NAMES
import org.openstrap.app.ui.dashboard.SleepCard
import org.openstrap.app.ui.dashboard.SleepFacts
import org.openstrap.app.ui.dashboard.SleepWindows
import org.openstrap.app.presentation.TabCopy
import org.openstrap.app.ui.dashboard.nightVitals
import org.openstrap.app.ui.dashboard.sleepCards
import org.openstrap.app.ui.dashboard.sleepWeek
import org.openstrap.app.ui.theme.AppIcons
import org.openstrap.app.ui.theme.MetricColors
import org.openstrap.app.ui.glow.draw.StageBarLook
import org.openstrap.app.ui.glow.draw.GlowMood
import org.openstrap.app.ui.glow.draw.GlowStyle
import org.openstrap.app.ui.glow.draw.EdgeKind

/*
 * The Sleep tab (spec 5.2): "how did I sleep, and is it trending right". The night glows with its stages, the
 * vitals while asleep as a list, then the week's regularity, breathing disturbances and naps as edge cards
 * ([sleepCards]). Always in the night mood. What shaped the score and the night's charts are in the Sleep score's
 * detail ([SleepScoreDetail]), which the hero opens; the vitals open scoped to the night, regularity and naps their
 * own details, and breathing disturbances its info sheet.
 */
@Composable
fun GlowSleepScreen(
    state: DayUiState,
    /** The tab's header, or a back header when the screen is opened from a card on another tab. */
    header: @Composable () -> Unit,
    contentPadding: PaddingValues,
    /** Opens a detail over the tab: the Sleep score's, a night vital's scoped to the night, regularity's or the naps'. */
    onOpen: (Detail) -> Unit,
    /** The nightly model, for regularity and breathing disturbances. */
    recovery: org.openstrap.app.data.RecoveryResult? = null,
    /** Brings back a night the user deleted, the strap's own session given: the hero's Restore. */
    onRestore: (org.openstrap.app.data.db.SleepSession) -> Unit = {},
) {
    val list = rememberLazyListState()
    val rec = recovery?.takeIf { it.date == state.date }
    val breathing = rec?.breathingDisturbances
    // Before the strap has seen a night, cards keep their shape and wait (spec 4.3): breathing disturbances too.
    val firstNights = rec != null && !rec.charge.anchored && state.sleep == null
    val slots = sleepCards(SleepFacts(breathing = breathing != null || firstNights, naps = state.naps.isNotEmpty(), hasNight = state.sleep != null))
    var breathingInfo by rememberSaveable { mutableStateOf(false) }
    // The Sleep tab is always at night (spec 2.6): calm glow, light from below only.
    CompositionLocalProvider(LocalGlowPaused provides { list.isScrollInProgress }, LocalGlowMood provides GlowMood.Night, LocalEntryScreen provides "sleep") {
        GlowScreenList(contentPadding, list) {
            full { header() }
            // With naps and a breathing summary the two are a Small pair; alone, either is a Wide.
            val pair = (breathing != null || firstNights) && state.naps.isNotEmpty()
            tabCards(slots) { card, m ->
                when (card) {
                    SleepCard.Hero -> NightHero(state, rec, firstNights, onRestore) { onOpen(Detail.OfScore(Score.Sleep)) }
                    SleepCard.Vitals -> VitalsList(state, firstNights) { onOpen(Detail.OfMetric(it, night = true)) }
                    SleepCard.Regularity -> RegularityCard(state, rec?.regularity, firstNights) { onOpen(Detail.OfScore(Score.Regularity)) }
                    SleepCard.Breathing -> when {
                        breathing != null -> if (pair) BreathingSmall(breathing, m) { breathingInfo = true } else BreathingCard(breathing) { breathingInfo = true }
                        // Waiting for the first night: the same card, a dim dash and when it fills.
                        pair -> SmallCard(
                            MetricColors.sleepLight, stringResource(R.string.glow_sleep_breathing_title), null, null, AFTER_FIRST_NIGHT, m,
                            waiting = true,
                        )
                        else -> EdgeCard(MetricColors.sleepLight, Modifier.fillMaxWidth(), kind = EdgeKind.Value) {
                            EdgeTitle(
                                stringResource(R.string.glow_sleep_breathing_title), stringResource(R.string.glow_sleep_early_estimate),
                            )
                            EdgeValue(null, null, AFTER_FIRST_NIGHT)
                        }
                    }
                    SleepCard.Naps -> NapsCard(state, if (pair) m else Modifier.fillMaxWidth().height(GlowGrid.UnitHeight)) { onOpen(Detail.OfScore(Score.Naps)) }
                }
            }
        }
    }
    if (breathingInfo && breathing != null) InfoSheet(
        InfoCopy.BREATHING_DISTURBANCES, MetricColors.sleepLight, null, InfoCopy.breathingLine(breathing, state.date == LocalDate.now()),
        onDismiss = { breathingInfo = false },
    )
}

/* ------------------------------------------------------------------------------------------------ */

/** Sleep glows midnight blue. */
internal val SleepGlow = GlowStyle.Midnight.copy(
    color = MetricColors.sleepDeep,
    coreX = 0.5f, coreY = 0.6f, coreWidth = 1.1f, coreHeight = 0.9f,
)


/**
 * The night in the W1 design: the score's dial with time asleep and efficiency beside it, then the stages, where the
 * score came from and the last seven nights, each a solid card. Tapping the dial or the score's parts opens the Sleep
 * score's detail ([onOpen]). No night to show keeps the card that says why, with Restore for a night the user deleted
 * ([onRestore]).
 */
@Composable
private fun NightHero(
    state: DayUiState, rec: org.openstrap.app.data.RecoveryResult?, firstNights: Boolean,
    onRestore: (org.openstrap.app.data.db.SleepSession) -> Unit, onOpen: () -> Unit,
) {
    val session = state.sleep
    val isToday = state.date == LocalDate.now()
    if (session != null) {
        val asleep = state.asleepSeconds ?: (session.end - session.start)
        val result = state.sleepScore
        val needMinutes = result?.needMinutes ?: rec?.sleepNeed ?: (LocalGoals.current.sleepSeconds / 60).toInt()
        val inBed = (session.end - session.start).coerceAtLeast(1L)
        // Efficiency only with stages: without them time asleep is the whole time in bed.
        val efficiency = state.sleepBreakdown?.let { (asleep * 100 / inBed).toInt().coerceIn(0, 100) }
        Column(Modifier.fillMaxWidth()) {
            SleepDialHeader(result?.total ?: session.score, asleep, needMinutes, efficiency, TabCopy.woke(session.wakeCount), onOpen)
            if (state.sleepStages.isNotEmpty() || state.sleepBreakdown != null) {
                Spacer(Modifier.height(12.dp))
                StagesCard(state, session)
            }
            if (result != null) {
                Spacer(Modifier.height(12.dp))
                ScorePartsCard(result, onOpen)
            }
            NightsCard(state, needMinutes, rec)
        }
        return
    }
    // No night to show: the card says why (and Restore for a night the user deleted).
    GlowCard(SleepGlow, Modifier.fillMaxWidth().gridSize(CardSize.Wide), onClick = onOpen) {
        Column {
            GlowHeader(stringResource(R.string.glow_sleep_last_night))
            // Nothing said until the night has loaded, so a cold start doesn't open on "No sleep recorded".
            val deleted = state.deletedSleep
            if (state.loaded) HeroSentence(
                if (firstNights) TabCopy.FIRST_NIGHT_SLEEP else TabCopy.noNight(state.naps.isNotEmpty(), isToday, deleted = deleted != null),
            )
            if (state.loaded && deleted != null) {
                Spacer(Modifier.height(20.dp))
                PageButton(
                    stringResource(R.string.glow_sleep_restore), { onRestore(deleted.strap) },
                    icon = org.openstrap.app.ui.theme.AppIcons.ArrowCounterClockwise,
                )
            }
        }
    }
}

/**
 * Stages as the glow hypnogram, rows Awake to Deep, each stage a band in its own colour (spec 2.7, every hypnogram),
 * with start and end times underneath. Shared with Today and the Sleep detail; [compact] leaves the names and times out.
 * [kept], the user's own times for a sleep they moved, dims the strap's stages outside it.
 */
@Composable
internal fun GlowSleepStages(spans: List<StageSpan>, height: Dp, compact: Boolean = false, kept: LongRange? = null) {
    val start = spans.minOf { it.start }
    val end = spans.maxOf { it.end }.coerceAtLeast(start + 1)
    val rows = DayViewModel.SLEEP_STAGE_ROWS
    val byRow = rows.entries.associate { it.value to (SLEEP_NAMES[it.key] ?: "") }
    val names = (0 until rows.size).map { byRow[it] ?: "" }
    val mirror = sleepStartsRight()
    val stages = remember(spans, mirror) {
        sleepHypnogramStages(spans).let { all -> if (mirror) all.map { GlowStage(1f - it.to, 1f - it.from, it.row) }.sortedBy { it.from } else all }
    }
    val resources = LocalResources.current
    fun at(f: Float) = clock(start + ((end - start) * f).toLong())
    // Compact, as on Today's Last night card, the rows are too close for their names and the card's title has the times.
    val colors = SleepRowColors
    GlowHypnogram(
        stages, names, height = height,
        labels = if (compact) emptyList() else listOf(clock(start), clock(end)).let { if (mirror) it.reversed() else it },
        showNames = !compact, namesAtEnd = mirror && !compact,
        rowColors = colors,
        kept = kept?.let {
            val from = (it.first - start).toFloat() / (end - start)
            val to = (it.last - start).toFloat() / (end - start)
            if (mirror) 1f - to..1f - from else from..to
        },
    ) { st ->
        val mins = (((end - start) * (st.to - st.from)) / 60).toInt().coerceAtLeast(1)
        resources.getString(R.string.glow_sleep_stage_span, names[st.row], Ranges.of(at(if (mirror) 1f - st.to else st.from), at(if (mirror) 1f - st.from else st.to)), mins)
    }
}

/**
 * A night's stage [spans] as hypnogram stages: rows Awake (0) to Deep ([DayViewModel.SLEEP_STAGE_ROWS]), times as
 * fractions of the night. The Sleep tab's, Today's and the Sleep widget's hypnogram.
 */
internal fun sleepHypnogramStages(spans: List<StageSpan>): List<GlowStage> {
    if (spans.isEmpty()) return emptyList()
    val start = spans.minOf { it.start }
    val end = spans.maxOf { it.end }.coerceAtLeast(start + 1)
    val rows = DayViewModel.SLEEP_STAGE_ROWS
    return spans.map { GlowStage((it.start - start).toFloat() / (end - start), (it.end - start).toFloat() / (end - start), rows[it.stage] ?: 0) }
}

/** Each hypnogram row's stage colour, Awake at the top, Deep at the foot: the W1 stage colours, as the Sleep tab's. */
internal val SleepRowColors: List<Color> = DayViewModel.SLEEP_STAGE_ROWS.let { rows ->
    (0 until rows.size).map { row -> w1StageColor(rows.entries.first { it.value == row }.key) }
}

/** The vitals while asleep against your previous nights, each opening its metric scoped to the night. */
@Composable
private fun VitalsList(state: DayUiState, firstNights: Boolean, onOpen: (Metric) -> Unit) {
    ListPanel(title = stringResource(R.string.glow_sleep_vitals_title), note = stringResource(R.string.glow_sleep_vitals_note)) {
        // One row a metric: the lowest and the average heart rate open the same detail, so only the lowest is listed.
        nightVitals(state, firstNights).distinctBy { it.metric }.forEachIndexed { i, v ->
            ListRow(
                v.label, v.color, v.value, v.status,
                offNormal = v.direction != null && v.direction != 0, onClick = { onOpen(v.metric) }, divider = i > 0,
                icon = v.metric.rowIcon(),
            )
        }
    }
}

/**
 * Sleep regularity: how alike the week's sleep and wake times were, the usual times, and each night's bed and wake as
 * bars. Lit from the top like a night sky. Tapping opens its detail ([onOpen]), where a night can be picked and the
 * method is in the info sheet.
 */
@Composable
private fun RegularityCard(state: DayUiState, reg: org.openstrap.app.data.SleepRegularity.Result?, firstNights: Boolean, onOpen: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val w = sleepWeek(state, LocalGoals.current.sleepSeconds, reg, zone)
    EdgeCard(MetricColors.sleepDeep, Modifier.fillMaxWidth().gridSize(CardSize.Wide), kind = EdgeKind.Sleep, onClick = onOpen) {
        EdgeTitle(stringResource(R.string.glow_sleep_regularity_title), stringResource(R.string.glow_sleep_last_7_nights))
        EdgeValue(
            reg?.sri?.roundToInt()?.toString(), null,
            when {
                w != null -> TabCopy.regularity(reg)
                firstNights -> AFTER_FIRST_NIGHT
                else -> stringResource(R.string.glow_sleep_regularity_none)
            },
            // Waiting for the first night it keeps its shape with the dim dash (spec 4.3).
            waiting = firstNights && w == null,
        )
        if (w != null) {
            w.usual?.let { u ->
                Text(
                    TabCopy.usualTimes(SleepHistory.clockMinutes(u.bedtime), SleepHistory.clockMinutes(u.wake)),
                    color = AppColors.ink.copy(alpha = GlowType.SECONDARY_ALPHA), style = GlowType.secondary, modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            SleepWindows(w.nights, w.usual, zone)
        }
    }
}

/**
 * Breathing disturbances: the strap's count of dips in blood oxygen per hour asleep, against your own nights. No
 * severity words: those are apnea bands, and this is a wellness estimate, marked early until checked on hardware.
 * A value against your usual, so lit from below. The app has only the night's count and your usual, no history of
 * nights, so tapping opens its info sheet ([onInfo]) rather than a detail.
 */
@Composable
private fun BreathingCard(b: org.openstrap.app.data.Recovery.BreathingDisturbances, onInfo: () -> Unit) {
    // As high as its content: a number and a line, so a unit high would leave an empty band under them (spec 2.4).
    EdgeCard(MetricColors.sleepLight, Modifier.fillMaxWidth(), kind = EdgeKind.Value, onClick = onInfo) {
        EdgeTitle(stringResource(R.string.glow_sleep_breathing_title), stringResource(R.string.glow_sleep_early_estimate))
        EdgeValue(dotFormat("%.1f", b.perHour), stringResource(R.string.glow_sleep_an_hour), TabCopy.breathing(b))
    }
}

/** Breathing disturbances as a Small beside the naps: the count an hour and your usual. Lit from below, a value. */
@Composable
private fun BreathingSmall(b: org.openstrap.app.data.Recovery.BreathingDisturbances, modifier: Modifier, onInfo: () -> Unit) =
    SmallCard(
        MetricColors.sleepLight, stringResource(R.string.glow_sleep_breathing_title), dotFormat("%.1f", b.perHour),
        stringResource(R.string.glow_sleep_an_hour), TabCopy.breathingShort(b), modifier,
        onClick = onInfo,
    )

/**
 * The day's naps as a Small (a Wide when alone): the time napped, a strip of the latest nap's stages and when it was.
 * Earlier in the day, so lit from the left. Tapping opens the naps' detail ([onOpen]), with each nap's heart rate.
 */
@Composable
private fun NapsCard(state: DayUiState, modifier: Modifier, onOpen: () -> Unit) {
    val naps = state.naps.sortedBy { it.start }
    if (naps.isEmpty()) return
    val stages = state.napStages[naps.last().start].orEmpty()
    SmallCard(
        MetricColors.sleepDeep, TabCopy.napsTitle(naps.size), clockDuration(naps.sumOf { it.end - it.start }), null,
        TabCopy.naps(naps.size, clock(naps.first().start)), modifier, kind = EdgeKind.Earlier, onClick = onOpen,
        extra = if (stages.isEmpty()) null else ({ StageStrip(stages, Modifier.padding(top = 8.dp)) }),
    )
}

/* ------------------------------------------------ W1 ------------------------------------------------ */

/** The W1 stage colours, deep to awake: deep the darkest violet, REM the palest, awake amber. Fills, never text. */
internal fun w1StageColor(stage: Int): Color = when (stage) {
    org.openstrap.app.data.db.SleepStage.DEEP -> Color(0xFF4A3AD1)
    org.openstrap.app.data.db.SleepStage.REM -> Color(0xFFC7BCFF)
    org.openstrap.app.data.db.SleepStage.AWAKE -> Color(0xFFFFC24A)
    else -> Color(0xFF8C7BFF)
}

/** The stage bar and legend's order, from the start: deep, light, REM, awake. */
private val W1StageOrder = listOf(
    org.openstrap.app.data.db.SleepStage.DEEP, org.openstrap.app.data.db.SleepStage.LIGHT,
    org.openstrap.app.data.db.SleepStage.REM, org.openstrap.app.data.db.SleepStage.AWAKE,
)

/** A night that met your need, in the good green Today's vitals use. */
private val MetNeed = Color(0xFF3DDC84)

private val W1Figure: TextStyle get() = TextStyle(fontFamily = NumberFamily, fontWeight = FontWeight.Bold, textDirection = TextDirection.Ltr)

/** A W1 solid card with 18 dp inside, tappable when [onClick] is given. */
@Composable
private fun W1Card(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().ringCard().let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(18.dp),
        content = content,
    )
}

/** A card's bold title and its small muted note on one row. */
@Composable
private fun W1TitleRow(title: String, note: String?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = AppColors.ink, style = GlowType.body.copy(fontWeight = FontWeight.Bold), maxLines = 1)
        if (note != null) Text(note, color = AppColors.muted, style = GlowType.caption.copy(fontSize = 12.sp), maxLines = 1)
    }
}

/** The score in a 160 dp sleep-violet dial with its word, and beside it time asleep against your need, then efficiency. */
@Composable
private fun SleepDialHeader(score: Int?, asleep: Long, needMinutes: Int, efficiency: Int?, woke: String?, onOpen: () -> Unit) {
    val hue = AppColors.readable(RingColors.Sleep)
    val track = AppColors.ink.copy(alpha = 0.1f)
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(Modifier.size(160.dp).clip(CircleShape).clickable(onClick = onOpen), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = 12.dp.toPx()
                val arc = Size(size.width - w, size.height - w)
                val tl = Offset(w / 2, w / 2)
                drawArc(track, 0f, 360f, false, tl, arc, style = Stroke(w))
                val sweep = 360f * ((score ?: 0) / 100f).coerceIn(0f, 1f)
                if (sweep > 0f) drawArc(hue, -90f, sweep, false, tl, arc, style = Stroke(w, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(score?.toString() ?: "–", color = AppColors.ink, maxLines = 1, style = W1Figure.copy(fontSize = 44.sp, lineHeight = 48.sp))
                if (score != null) Text(
                    TabCopy.sleepScoreLine(score), Modifier.padding(top = 4.dp), color = hue, maxLines = 1, style = GlowType.caption.copy(fontSize = 12.sp),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            HeaderStat(
                stringResource(R.string.glow_sleep_w1_duration), clockDuration(asleep),
                stringResource(R.string.glow_sleep_w1_need, clockDuration(needMinutes * 60L)),
            )
            if (efficiency != null) {
                RingDivider()
                HeaderStat(stringResource(R.string.glow_sleep_w1_efficiency), "$efficiency%", woke)
            }
        }
    }
}

@Composable
private fun HeaderStat(label: String, value: String, note: String?) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(label, color = AppColors.muted, style = GlowType.caption.copy(fontSize = 12.sp), maxLines = 1)
        Text(value, Modifier.padding(top = 2.dp), color = AppColors.ink, maxLines = 1, style = W1Figure.copy(fontSize = 22.sp, lineHeight = 26.sp))
        if (note != null) Text(note, Modifier.padding(top = 2.dp), color = AppColors.muted, style = GlowType.caption, maxLines = 2)
    }
}

/** Sleep stages: the hypnogram on four lanes with its time axis, then the night's time in each stage as one bar, and the legend. */
@Composable
private fun StagesCard(state: DayUiState, session: org.openstrap.app.data.db.SleepSession) {
    val spans = state.sleepStages
    val byStage = state.sleepBreakdown?.byStage ?: spans.groupBy { it.stage }.mapValues { (_, v) -> v.sumOf { it.end - it.start } }
    val totals = W1StageOrder.mapNotNull { st -> (byStage[st] ?: 0L).takeIf { it >= 60 }?.let { st to it } }
    W1Card {
        W1TitleRow(stringResource(R.string.glow_sleep_w1_stages_title), stringResource(R.string.glow_sleep_w1_times, clock(session.start), clock(session.end)))
        if (spans.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Ltr { W1Hypnogram(spans) }
        }
        if (totals.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().height(28.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                totals.forEach { (stage, seconds) ->
                    val c = w1StageColor(stage)
                    BoxWithConstraints(
                        Modifier.weight(seconds.toFloat()).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(c).padding(horizontal = 7.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        // The time inside only when it fits.
                        if (maxWidth >= 30.dp) Text(
                            clockDuration(seconds), color = if (c.luminance() > 0.5f) OnHueInk else Color.White, maxLines = 1,
                            style = W1Figure.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                totals.forEach { (stage, _) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(w1StageColor(stage)))
                        Spacer(Modifier.width(5.dp))
                        Text(SLEEP_NAMES[stage].orEmpty(), color = AppColors.muted, style = GlowType.caption, maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * The night on four lanes, awake at the top to deep at the foot: each stage a rounded block in its colour, thin
 * connectors between lanes, recessive lane lines, then bedtime, every other hour and waking under it. Starts on the
 * right in Arabic ([sleepStartsRight]).
 */
@Composable
private fun W1Hypnogram(spans: List<StageSpan>) {
    val stages = remember(spans) { sleepHypnogramStages(spans).sortedBy { it.from } }
    val start = spans.minOf { it.start }
    val end = spans.maxOf { it.end }.coerceAtLeast(start + 1)
    val zone = ZoneId.systemDefault()
    // Every other whole hour inside the night, as fractions of it, with the hour on the phone's clock.
    val ticks = remember(start, end) {
        var t = Instant.ofEpochSecond(start).atZone(zone).truncatedTo(java.time.temporal.ChronoUnit.HOURS).plusHours(1)
        buildList {
            while (t.toEpochSecond() < end) {
                val h = t.hour
                val shown = if (org.openstrap.app.presentation.ClockSetting.use24Hour) h else (h + 11) % 12 + 1
                add((t.toEpochSecond() - start).toFloat() / (end - start) to org.openstrap.app.presentation.dotFormat("%d", shown))
                t = t.plusHours(2)
            }
        }
    }
    val edges = clock(start) to clock(end)
    val measurer = rememberTextMeasurer()
    val axis = GlowType.caption.copy(color = AppColors.muted, fontFamily = NumberFamily, textDirection = TextDirection.Ltr)
    val grid = AppColors.ink.copy(alpha = 0.06f)
    val connector = AppColors.ink.copy(alpha = 0.22f)
    val rows = DayViewModel.SLEEP_STAGE_ROWS
    val rowColor = (0 until rows.size).map { row -> w1StageColor(rows.entries.first { it.value == row }.key) }
    val resources = LocalResources.current
    val described = remember(spans) {
        stages.joinToString("; ") { st ->
            val mins = (((end - start) * (st.to - st.from)) / 60).toInt().coerceAtLeast(1)
            val name = SLEEP_NAMES[rows.entries.firstOrNull { it.value == st.row }?.key ?: 0].orEmpty()
            resources.getString(
                R.string.glow_sleep_stage_span, name,
                Ranges.of(clock(start + ((end - start) * st.from).toLong()), clock(start + ((end - start) * st.to).toLong())), mins,
            )
        }
    }
    val mirror = sleepStartsRight()
    Canvas(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = described }) {
        val axisH = 20.dp.toPx()
        val plotH = size.height - axisH
        val lane = plotH / rows.size
        val inset = 5.dp.toPx()
        fun x(f: Float) = f.coerceIn(0f, 1f).let { if (mirror) 1f - it else it } * size.width
        fun mid(row: Int) = lane * row + lane / 2
        for (row in 0 until rows.size) drawLine(grid, Offset(0f, mid(row)), Offset(size.width, mid(row)), 1.dp.toPx())
        stages.zipWithNext { a, b ->
            if (a.row != b.row) drawLine(connector, Offset(x(a.to), mid(a.row)), Offset(x(a.to), mid(b.row)), 1.dp.toPx())
        }
        stages.forEach { s ->
            val left = minOf(x(s.from), x(s.to))
            val w = (maxOf(x(s.from), x(s.to)) - left - 1.dp.toPx()).coerceAtLeast(3.dp.toPx())
            drawRoundRect(rowColor[s.row], Offset(left, lane * s.row + inset), Size(w, lane - 2 * inset), CornerRadius(4.dp.toPx()))
        }
        val y = plotH + 4.dp.toPx()
        val first = measurer.measure(edges.first, axis)
        val last = measurer.measure(edges.second, axis)
        val atLeft = if (mirror) last else first
        val atRight = if (mirror) first else last
        drawText(atLeft, topLeft = Offset(0f, y))
        drawText(atRight, topLeft = Offset(size.width - atRight.size.width, y))
        val gap = 8.dp.toPx()
        ticks.forEach { (f, label) ->
            val t = measurer.measure(label, axis)
            val left = x(f) - t.size.width / 2
            // An hour too close to bedtime or waking gives way to them.
            if (left > atLeft.size.width + gap && left + t.size.width < size.width - atRight.size.width - gap) drawText(t, topLeft = Offset(left, y))
        }
    }
}

/** Where the score came from: duration, continuity and regularity, each its weight, figure, meter and reason. */
@Composable
private fun ScorePartsCard(r: org.openstrap.app.data.SleepScore.Result, onOpen: () -> Unit) {
    val score = org.openstrap.app.data.SleepScore
    W1Card(onClick = onOpen) {
        W1TitleRow(stringResource(R.string.glow_sleep_w1_parts_title), stringResource(R.string.glow_sleep_w1_parts_note))
        Spacer(Modifier.height(6.dp))
        RingDivider()
        ScorePart(
            stringResource(R.string.glow_sleep_w1_duration), score.DURATION_WEIGHT, r.duration,
            stringResource(R.string.glow_sleep_w1_duration_reason, clockDuration(r.asleepMinutes * 60L), clockDuration(r.needMinutes * 60L)),
        )
        RingDivider()
        ScorePart(
            stringResource(R.string.glow_sleep_w1_continuity), score.CONTINUITY_WEIGHT, r.continuity,
            r.wasoMinutes.let { waso ->
                val woke = r.awakenings
                when {
                    waso == null -> stringResource(R.string.glow_sleep_w1_needs_stages)
                    woke == null -> stringResource(R.string.glow_sleep_w1_waso, waso)
                    else -> stringResource(R.string.glow_sleep_w1_waso_awakenings, waso, score.AWAKENING_MIN_MINUTES, woke)
                }
            },
        )
        RingDivider()
        ScorePart(
            stringResource(R.string.glow_sleep_w1_regularity), score.REGULARITY_WEIGHT, r.regularity,
            r.midpointShiftMinutes?.let { stringResource(R.string.glow_sleep_w1_midpoint, it) }
                ?: stringResource(R.string.glow_sleep_w1_needs_nights, score.REGULARITY_MIN_NIGHTS),
        )
    }
}

@Composable
private fun ScorePart(name: String, weight: Float, value: Float?, reason: String) {
    val hue = AppColors.readable(RingColors.Sleep)
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString {
                    append(name)
                    withStyle(SpanStyle(color = AppColors.muted, fontSize = 12.sp)) { append(" · ${(weight * 100).roundToInt()}%") }
                },
                Modifier.weight(1f), color = AppColors.ink, style = GlowType.body, maxLines = 1,
            )
            Text(value?.roundToInt()?.toString() ?: "–", color = AppColors.ink, maxLines = 1, style = W1Figure.copy(fontSize = 17.sp))
        }
        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(AppColors.ink.copy(alpha = 0.1f))) {
            if (value != null) Box(Modifier.fillMaxWidth((value / 100f).coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(hue))
        }
        Text(reason, Modifier.padding(top = 6.dp), color = AppColors.muted, style = GlowType.caption)
    }
}

/**
 * The last seven nights' time asleep as columns against your need (the dashed line), nights that met it in green and
 * last night at full strength, oldest on the left; then the sleep balance, the average nightly shortfall behind
 * Readiness' Sleep balance. Nothing when none of the nights has sleep.
 */
@Composable
private fun NightsCard(state: DayUiState, needMinutes: Int, rec: org.openstrap.app.data.RecoveryResult?) {
    val week = state.nights.takeLast(SleepHistory.WEEK_NIGHTS)
    if (week.none { it.session != null }) return
    // Sleep balance scores 100 less SLEEP_DEBT_POINTS_PER_HOUR an hour of average shortfall: read back to minutes a night.
    val shortfall = rec?.readiness?.contributors?.firstOrNull { it.factor == org.openstrap.app.data.Recovery.Factor.SleepBalance }
        ?.let { ((100 - it.score) * 60f / org.openstrap.app.data.Recovery.SLEEP_DEBT_POINTS_PER_HOUR).roundToInt().coerceAtLeast(0) }
    Spacer(Modifier.height(12.dp))
    W1Card {
        W1TitleRow(stringResource(R.string.glow_sleep_w1_nights_title), stringResource(R.string.glow_sleep_w1_need_line, clockDuration(needMinutes * 60L)))
        Spacer(Modifier.height(12.dp))
        Ltr { NightColumns(week, needMinutes * 60L, state.date == LocalDate.now()) }
        if (shortfall != null) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.glow_sleep_w1_balance), Modifier.weight(1f), color = AppColors.muted, style = GlowType.caption.copy(fontSize = 12.sp))
                Text(if (shortfall > 0) "−$shortfall" else "0", color = AppColors.ink, maxLines = 1, style = W1Figure.copy(fontSize = 17.sp))
                Text(" " + stringResource(R.string.glow_sleep_w1_per_night), color = AppColors.muted, style = GlowType.caption.copy(fontSize = 12.sp), maxLines = 1)
            }
        }
    }
}

@Composable
private fun NightColumns(week: List<SleepNight>, needSeconds: Long, lastIsToday: Boolean) {
    val measurer = rememberTextMeasurer()
    val ink = AppColors.ink
    val muted = AppColors.muted
    val faint = AppColors.ink.copy(alpha = 0.35f)
    val base = AppColors.ink.copy(alpha = 0.1f)
    val sleepHue = AppColors.readable(RingColors.Sleep)
    val metHue = AppColors.readable(MetNeed)
    val figure = GlowType.caption.copy(fontFamily = NumberFamily, fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Ltr)
    val day = GlowType.caption
    val labels = week.mapIndexed { i, n ->
        if (i == week.lastIndex && lastIsToday) org.openstrap.app.presentation.DayWords.TODAY
        else org.openstrap.app.presentation.DayWords.weekdayShort(n.date)
    }
    Canvas(Modifier.fillMaxWidth().height(140.dp)) {
        val n = week.size
        val labelH = 20.dp.toPx()
        val baseY = size.height - labelH
        val room = 18.dp.toPx()
        val top = maxOf(week.maxOf { it.asleepSeconds ?: 0L }, needSeconds).coerceAtLeast(1L)
        fun y(s: Long) = baseY - (baseY - room) * s / top.toFloat()
        val slot = size.width / n
        val bw = minOf(24.dp.toPx(), slot * 0.6f)
        val r = 4.dp.toPx()
        val tops = week.mapIndexed { i, night ->
            val cx = slot * (i + 0.5f)
            val last = i == n - 1
            val s = night.asleepSeconds?.takeIf { it > 0 }
            if (s == null) {
                drawCircle(faint, 2.5.dp.toPx(), Offset(cx, baseY - 4.dp.toPx()))
                null
            } else {
                val t = y(s)
                val c = (if (s >= needSeconds) metHue else sleepHue).copy(alpha = if (last) 1f else 0.55f)
                drawPath(
                    Path().apply {
                        addRoundRect(RoundRect(Rect(cx - bw / 2, t, cx + bw / 2, baseY), topLeft = CornerRadius(r), topRight = CornerRadius(r)))
                    },
                    c,
                )
                Triple(cx, t, s)
            }
        }
        drawLine(
            muted, Offset(0f, y(needSeconds)), Offset(size.width, y(needSeconds)), 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
        )
        drawLine(base, Offset(0f, baseY), Offset(size.width, baseY), 1.dp.toPx())
        week.indices.forEach { i ->
            val last = i == n - 1
            val cx = slot * (i + 0.5f)
            val d = measurer.measure(labels[i], day.copy(color = if (last) ink else faint), maxLines = 1)
            drawText(d, topLeft = Offset(cx - d.size.width / 2, baseY + 4.dp.toPx()))
            tops[i]?.let { (x, t, s) ->
                val l = measurer.measure(clockDuration(s), figure.copy(color = if (last) ink else muted))
                drawText(l, topLeft = Offset(x - l.size.width / 2, (t - l.size.height - 2.dp.toPx()).coerceAtLeast(0f)))
            }
        }
    }
}
