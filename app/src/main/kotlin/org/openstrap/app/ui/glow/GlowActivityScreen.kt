package org.openstrap.app.ui.glow

import org.openstrap.app.R
import org.openstrap.app.ui.theme.AppColors
import org.openstrap.app.presentation.Ranges
import org.openstrap.app.presentation.LoadBand
import org.openstrap.app.presentation.Units
import org.openstrap.app.presentation.Vo2maxCopy
import org.openstrap.app.presentation.TimeOfDay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import org.openstrap.app.data.Activity
import org.openstrap.app.data.RecoveryResult
import org.openstrap.app.data.WorkoutAnalysis
import org.openstrap.app.data.Workouts
import org.openstrap.app.ui.dashboard.ActivityCard
import org.openstrap.app.presentation.ActivityCopy
import org.openstrap.app.ui.dashboard.ActivityHistory
import org.openstrap.app.ui.dashboard.Detail
import org.openstrap.app.ui.dashboard.Score
import org.openstrap.app.ui.dashboard.ActivityFacts
import org.openstrap.app.ui.dashboard.DayUiState
import org.openstrap.app.ui.dashboard.LocalGoals
import org.openstrap.app.ui.dashboard.CaloriesCopy
import org.openstrap.app.presentation.Metric
import org.openstrap.app.ui.dashboard.PARTIAL_DAY
import org.openstrap.app.ui.dashboard.Wear
import org.openstrap.app.presentation.TabCopy
import org.openstrap.app.presentation.TodayCopy
import org.openstrap.app.ui.dashboard.activityCards
import org.openstrap.app.ui.components.pressClickable
import org.openstrap.app.ui.theme.AppIcons
import org.openstrap.app.ui.theme.MetricColors
import org.openstrap.app.ui.theme.SportIcons
import org.openstrap.app.ui.workout.ZONE_COLORS
import org.openstrap.app.ui.glow.draw.drawHourPills
import org.openstrap.app.ui.glow.draw.hourPills
import androidx.compose.foundation.layout.BoxWithConstraints
import org.openstrap.app.ui.glow.draw.GlowStyle
import org.openstrap.app.ui.glow.draw.EdgeStatus
import org.openstrap.app.ui.glow.draw.EdgeKind
import org.openstrap.app.ui.glow.draw.DotSize
import org.openstrap.app.ui.glow.draw.level
import org.openstrap.app.presentation.topSports
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import org.openstrap.app.data.Recovery
import org.openstrap.app.data.Weeks
import org.openstrap.app.ui.theme.NumberFamily

/** Heart points' weekly aim: 100 or more over the last seven days. */
private const val HEART_POINTS_TARGET = ActivityCopy.HEART_POINTS_TARGET

/** Workouts the list shows, the day's first, before "All workouts". */
private const val LISTED_WORKOUTS = 5

/*
 * The Activity tab (spec 5.3, the W1 look since Dec 2026): "how much did I move and train". The steps dial with active
 * minutes and Load beside it, the day's steps hour by hour against your usual, the day's meters, the workouts, fitness
 * against fatigue, then Start a workout, Heart points and the fitness facts ([activityCards]). Every card and row opens
 * its detail; the method behind each number is in their info sheets. Workouts under way and the morning check-in live
 * on Today.
 */
@Composable
fun GlowActivityScreen(
    state: DayUiState,
    recovery: RecoveryResult?,
    workouts: List<WorkoutAnalysis>,
    /** Each day's Heart points, for today's total until the strap's own comes. */
    activity: ActivityHistory,
    header: @Composable () -> Unit,
    contentPadding: PaddingValues,
    onOpenMetric: (Metric) -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onAllWorkouts: () -> Unit,
    onEditProfile: () -> Unit,
    onStartWorkout: (Int) -> Unit = {},
    onAllSports: () -> Unit = {},
    suggestion: org.openstrap.app.data.WorkoutSuggestions.Suggestion? = null,
    onSaveSuggestion: () -> Unit = {},
    onDismissSuggestion: () -> Unit = {},
    onAddWorkout: () -> Unit = {},
    /** Not shown on this tab any more (the heart rate card is on Today); kept so the tab's callers don't change. */
    liveHeartRate: Int? = null,
    /** Not used on this tab any more; kept so the tab's callers don't change. */
    history: org.openstrap.app.ui.dashboard.DailyHistory? = null,
    /** Opens a detail over the tab: the Activity details behind the Small pair, Load and the Today list. */
    onOpen: (org.openstrap.app.ui.dashboard.Detail) -> Unit = {},
    /** Your usual steps by the end of each hour ([org.openstrap.app.data.UsualSteps]); null until there's a usual. */
    usualSteps: List<Float>? = null,
    /** How much of the day the strap was worn, for the Partial day tag ([org.openstrap.app.ui.dashboard.wear]). */
    wear: Wear? = null,
) {
    val open = { s: Score -> onOpen(Detail.OfScore(s)) }
    val list = rememberLazyListState()
    val isToday = state.date == LocalDate.now()
    // Your three most used first, as on a phone; a wider card goes on with the rest you use, then the everyday sports,
    // one tile per sport whichever kind.
    val sports = remember(workouts) {
        val shown = topSports(workouts).map { it.sportType }.toMutableList()
        (topSports(workouts, MORE_BY_USE).map { it.sportType } + Workouts.EVERYDAY).forEach { t ->
            if (shown.none { Workouts.tileType(it) == Workouts.tileType(t) }) shown += t
        }
        shown.toList()
    }
    val stored = activity.heartPointsOn(state.date)
    val heartPoints = state.pai?.total ?: stored[state.date]?.total
    val r = recovery?.takeIf { it.date == state.date }
    val goals = LocalGoals.current
    val slots = activityCards(ActivityFacts(isToday = isToday, suggestion = suggestion != null))
    // A partial day lowers the steps and the day's totals: those two cards carry the tag (spec 4.3).
    var partialInfo by rememberSaveable { mutableStateOf(false) }
    // Built once, so the cards given it can skip (audit K11).
    val partialTag = remember { TitleTag(PARTIAL_DAY) { partialInfo = true } }
    val partial = partialTag.takeIf { wear?.partial == true }
    if (partialInfo && wear != null) PartialDaySheet(wear, isToday, onDismiss = { partialInfo = false })
    CompositionLocalProvider(LocalGlowPaused provides { list.isScrollInProgress }, LocalEntryScreen provides "activity") {
        GlowScreenList(contentPadding, list) {
            add(Pane.Full, GlowBlocks.HEADER) { header() }
            // The W1 sections (Dec 2026): the steps dial with active minutes and Load, the day hour by hour, the day's
            // meters, the workouts and fitness against fatigue. The older cards they don't replace follow.
            add(Pane.Full, "w1-hero") { ActivityDialHero(state.steps, goals.steps, r, { onOpenMetric(Metric.Steps) }, open) }
            add(Pane.Full, "w1-hourly") { HourlyStepsCard(state.hourlySteps, usualSteps, isToday) { onOpenMetric(Metric.Steps) } }
            add(Pane.Full, "w1-meters") {
                DayMetersCard(state, r, goals.steps, goals.calories, partial, onEditProfile, { onOpenMetric(Metric.Steps) }, open)
            }
            add(Pane.Full, "w1-workouts") {
                WorkoutsList(
                    state.date, workouts, suggestion?.takeIf { isToday }, onOpenWorkout, onAllWorkouts, onAddWorkout,
                    onSaveSuggestion, onDismissSuggestion,
                )
            }
            r?.loadTrends?.takeIf { it.size >= 2 }?.let { trends ->
                add(Pane.Full, "w1-fitness") { FitnessFatigueCard(trends) { open(Score.Load) } }
            }
            tabCards(slots.filter { it.card !in W1_REPLACED }) { card, m ->
                when (card) {
                    ActivityCard.Start -> StartCard(sports, onStartWorkout, onAllSports)
                    ActivityCard.HeartPoints -> SmallCard(
                        MetricColors.heart, stringResource(R.string.glow_activity_heart_points),
                        heartPoints?.roundToInt()?.toString(), null,
                        heartPoints?.let { TabCopy.heartPoints(it.roundToInt(), HEART_POINTS_TARGET) } ?: AFTER_NEXT_SYNC, m,
                        onClick = { open(Score.HeartPoints) },
                    )
                    ActivityCard.Facts -> DayFactsList(r, workouts, isToday, open)
                    // Drawn by the W1 sections above.
                    ActivityCard.Steps, ActivityCard.ActiveMinutes, ActivityCard.Load, ActivityCard.Workouts -> Unit
                }
            }
        }
    }
}

/* ----------------------------------------------- Start ---------------------------------------------- */

/**
 * Start a workout (spec 5.3): a Wide edge card in the neutral light from below, its title, then your three most used
 * sports as 64 dp tiles with their names under them and All sports after them. Words with the icons, since an icon
 * alone doesn't say "start". On a wider card (unfolded) as many more tiles as fit at a phone's spacing, your other
 * sports and then the everyday ones ([sports] in that order). A sport opens Ready with it chosen ([onStart]); All
 * sports opens Choose with every sport. The tiles are the buttons, so the card itself opens nothing and has no caret.
 * Today only.
 */
@Composable
private fun StartCard(sports: List<Int>, onStart: (Int) -> Unit, onAllSports: () -> Unit) {
    // Unlit (its look), with the heart-red light travelling round its border, as on Today.
    EdgeCard(EdgeNeutral, Modifier.fillMaxWidth().movingBorder(MetricColors.heart), kind = EdgeKind.Value) {
        EdgeTitle(stringResource(R.string.glow_activity_start_workout), null)
        Spacer(Modifier.height(GlowLayout.TitleGap))
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            // Four on a phone; wider, as many as fit at a phone's column, so the tiles never spread apart, centred.
            val columns = maxOf(4, ((maxWidth + StartTileGap) / (StartTileColumn + StartTileGap)).toInt())
            Row(
                Modifier.widthIn(max = StartTileColumn * columns + StartTileGap * (columns - 1)).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(StartTileGap),
            ) {
                sports.take(columns - 1).forEach { type ->
                    SportTile(SportIcons.of(type), Workouts.sportName(type), Modifier.weight(1f), outdoor = type in Workouts.OUTDOOR) {
                        onStart(type)
                    }
                }
                SportTile(
                    AppIcons.MoreHorizontalCircle01, stringResource(R.string.glow_activity_all_sports), Modifier.weight(1f),
                    outdoor = false, onClick = onAllSports,
                )
            }
        }
    }
}

/** A tile's column on a phone: four tiles and their gaps in 344 dp. */
private val StartTileColumn = 80.dp
private val StartTileGap = 8.dp

/** How many sports by use a wide Start card offers before the everyday ones pad it. */
private const val MORE_BY_USE = 8


/* ------------------------------------------------ Facts --------------------------------------------- */

/**
 * The day's fitness facts: VO2 max and time to recover, each opening its detail. Calories and distance are in the W1
 * meters card ([DayMetersCard]); active minutes and Load beside the steps dial.
 */
@Composable
private fun DayFactsList(r: RecoveryResult?, workouts: List<WorkoutAnalysis>, isToday: Boolean, open: (Score) -> Unit) {
    val note = if (isToday) stringResource(R.string.glow_activity_so_far) else null
    ListPanel(title = stringResource(R.string.glow_activity_more_facts), note = note) {
        // The latest workout the strap read VO2 max from; the estimate from your profile otherwise.
        val fromWorkouts = remember(workouts) {
            workouts.sortedByDescending { it.workout.start }
                .firstNotNullOfOrNull { w -> (w.workout.vo2max ?: w.effect?.vo2max?.roundToInt())?.takeIf { it > 0 } }
        }
        val est = r?.vo2max
        ListRow(
            stringResource(R.string.glow_activity_vo2max), MetricColors.heart,
            fromWorkouts?.toString() ?: est?.let { Vo2maxCopy.estimate(it.low, it.high) },
            when {
                fromWorkouts != null -> stringResource(R.string.glow_activity_vo2max_from_workouts)
                est != null -> est.band?.let { stringResource(R.string.glow_activity_vo2max_band, Vo2maxCopy.band(it)) }
                    ?: stringResource(R.string.glow_activity_vo2max_estimated)
                else -> stringResource(R.string.glow_activity_vo2max_after_workout)
            },
            divider = false, onClick = { open(Score.Vo2Max) }, icon = Score.Vo2Max.rowIcon(),
        )
        val recover = latestRecoveryEstimate(workouts)?.let { w ->
            val now = System.currentTimeMillis() / 1000
            TodayCopy.recoverText(TodayCopy.recoverLeft(w.end, w.recoveryMinutes ?: 0, now), now, ZoneId.systemDefault())
        }
        // Recovered is the whole answer: no number, no dash.
        ListRow(
            stringResource(R.string.glow_activity_time_to_recover), MetricColors.load, recover?.first,
            recover?.second ?: stringResource(R.string.glow_activity_no_recent_workout), dash = recover?.first != null,
            onClick = { open(Score.Recover) }, icon = Score.Recover.rowIcon(),
        )
    }
}

/* ---------------------------------------------- Workouts -------------------------------------------- */

/**
 * The W1 workouts card: the day's workouts and the latest before it, each as [W1WorkoutRow] (its day and length, average
 * heart rate, Load and a zone bar), a workout to save when the strap noticed one, then ways to add one and to see them
 * all. The note counts the workouts so far this week.
 */
@Composable
private fun WorkoutsList(
    date: LocalDate, workouts: List<WorkoutAnalysis>, suggestion: org.openstrap.app.data.WorkoutSuggestions.Suggestion?,
    onOpen: (Long) -> Unit, onAll: () -> Unit, onAdd: () -> Unit, onSave: () -> Unit, onDismiss: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    fun dayOf(a: WorkoutAnalysis) = Instant.ofEpochSecond(a.workout.start).atZone(zone).toLocalDate()
    // Newest first within the day too, as under every day before it.
    // Worked out once per list of workouts and day: the list grows with every workout you've done.
    val (week, shown) = remember(workouts, date) {
        val today = workouts.filter { dayOf(it) == date }.sortedByDescending { it.workout.start }
        val before = workouts.filter { dayOf(it) < date }.sortedByDescending { it.workout.start }
        val from = Weeks.start(date)
        workouts.count { dayOf(it) in from..date } to (today + before.take((LISTED_WORKOUTS - today.size).coerceAtLeast(0)))
    }
    val now = LocalDate.now()
    W1Card(stringResource(R.string.glow_activity_recent_workouts), pluralStringResource(R.plurals.glow_activity_workouts_week, week, week)) {
        suggestion?.let { SuggestionRow(it, onSave, onDismiss, divider = true) }
        if (shown.isEmpty()) ListRow(
            stringResource(R.string.glow_activity_no_workouts), MetricColors.heart, null,
            stringResource(R.string.glow_activity_no_workouts_note), dash = false,
        )
        shown.forEach { a -> W1WorkoutRow(a, TabCopy.workoutDay(dayOf(a), now)) { onOpen(a.workout.start) } }
        PageRow(stringResource(R.string.glow_activity_add_workout), onClick = onAdd)
        PageRow(stringResource(R.string.glow_activity_all_workouts), onClick = onAll)
    }
}

/**
 * A workout in the W1 card: the sport (with "Auto-detected" when the strap logged it by itself), its day and length
 * under it, its average heart rate and Load at the end, and an 8 dp zone bar under the row when it has zone times.
 */
@Composable
private fun W1WorkoutRow(a: WorkoutAnalysis, day: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).topHairline(true, RowHairline).padding(vertical = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        a.sportName, color = AppColors.ink, style = GlowType.body.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!a.startedByYou) {
                        Spacer(Modifier.width(6.dp))
                        OutlineTag(TabCopy.AUTO_DETECTED)
                    }
                }
                Text(
                    stringResource(R.string.glow_activity_day_time, day, Units.duration(a.activeSeconds)),
                    color = AppColors.muted, style = GlowType.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            WorkoutFigure(stringResource(R.string.glow_activity_hr_short), a.workout.averageHeartRate?.takeIf { it > 0 }?.toString())
            Spacer(Modifier.width(16.dp))
            WorkoutFigure(stringResource(R.string.glow_activity_load), a.workout.trainingLoad?.takeIf { it > 0 }?.toString())
        }
        if (a.zoneSeconds.any { it > 0 }) {
            ZoneBar(a.zoneSeconds, ZONE_COLORS, Modifier.fillMaxWidth().padding(top = 10.dp), height = 8.dp, gap = 2.dp, corner = 2.dp, ends = 2.dp)
        }
    }
}

/** A workout's small figure: its name in Caption over the number. */
@Composable
private fun WorkoutFigure(name: String, value: String?) {
    Column {
        Text(name, color = AppColors.muted, style = GlowType.caption, maxLines = 1)
        Text(value ?: EMPTY_FIGURE, color = AppColors.ink, style = FigureStyle.copy(fontSize = 17.sp), maxLines = 1)
    }
}

/** A day's header in a workout list: small dim text, no hairline. */
@Composable
internal fun WorkoutDayHeader(text: String) {
    Text(
        text, color = AppColors.ink.copy(alpha = 0.5f), style = GlowType.secondary.copy(fontSize = 12.sp),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp),
    )
}

/** The effort light's tile, as the mock draws it: 38 dp, 12 dp corners, a shade above the panel. */
private val EffortTile = 38.dp
private val EffortShape = RoundedCornerShape(12.dp)
private val EffortSurface: Color get() = AppColors.inset
private val EffortGap = 12.dp

/**
 * A workout as a list row: its sport's toned white icon on the effort light (a heart-red glow as strong as the
 * workout's Load against your [usual], [Workouts.effort]), the sport with "Auto-detected" when the strap logged
 * it by itself, the sport's one fact and the start time ([TabCopy.workoutFact]), and the duration in dots. A thin zone
 * bar under it, lined up with the name. [divider] draws the hairline above.
 */
@Composable
internal fun WorkoutRow(a: WorkoutAnalysis, usual: Float?, divider: Boolean, onClick: () -> Unit) {
    val fact = TabCopy.workoutFact(
        TabCopy.sportFact(a.workout.sportType), a.distanceMeters, a.distanceFromSteps,
        a.workout.exerciseSeconds?.toLong(), a.sets, a.workout.averageHeartRate,
    )
    val start = Instant.ofEpochSecond(a.shownStart).atZone(ZoneId.systemDefault())
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .topHairline(divider, RowHairline),
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            EffortLight(SportIcons.of(a.workout.sportType), Workouts.effort(a.workout.trainingLoad, usual))
            Spacer(Modifier.width(EffortGap))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        a.sportName, color = AppColors.ink, style = GlowType.body,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!a.startedByYou) {
                        Spacer(Modifier.width(6.dp))
                        OutlineTag(TabCopy.AUTO_DETECTED)
                    }
                }
                Text(
                    TabCopy.workoutLine(fact, TimeOfDay.format(start.toLocalTime())),
                    color = AppColors.ink.copy(alpha = 0.6f), style = GlowType.secondary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(workoutClock(a.activeSeconds), color = AppColors.ink, style = GlowType.rowValue, maxLines = 1)
            Spacer(Modifier.width(RowCaretGap))
            TapCaret(ROW_CARET_ALPHA)
        }
        // Zone bar (chart kit): how the workout's time was spent, thin under its row, lined up with its name.
        ZoneBar(a.zoneSeconds, ZONE_COLORS, Modifier.padding(start = EffortTile + EffortGap, bottom = 10.dp), height = 4.dp)
    }
}

/**
 * The effort light: the sport's icon on a small dark tile, a soft heart-red glow behind it, centred a little low as
 * light from below would be. [effort] (0..1) sets the glow's strength.
 */
@Composable
private fun EffortLight(icon: androidx.compose.ui.graphics.vector.ImageVector, effort: Float) {
    Box(
        Modifier
            .size(EffortTile)
            .clip(EffortShape)
            // The rings design: no glow; how hard it was is how much of the hue the flat tile takes.
            .background(RingColors.Energy.copy(alpha = 0.15f + 0.25f * effort.coerceIn(0f, 1f))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = AppColors.readable(RingColors.Energy), modifier = Modifier.size(RowIcon))
    }
}

/** A stretch nobody started, as a row with Save: when it was and how hard. */
@Composable
private fun SuggestionRow(s: org.openstrap.app.data.WorkoutSuggestions.Suggestion, onSave: () -> Unit, onDismiss: () -> Unit, divider: Boolean) {
    Column {
        ListRow(
            stringResource(R.string.glow_activity_suggestion), ZONE_COLORS[s.zone], null,
            stringResource(R.string.glow_activity_suggestion_line, Ranges.times(s.start, s.end), s.zone + 1, s.averageHeartRate),
            dash = false, divider = divider, icon = AppIcons.Heartbeat,
        )
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PageButton(stringResource(R.string.glow_save), onSave, Modifier.weight(1f), primary = true, size = ButtonSize.Row)
            PageButton(stringResource(R.string.glow_activity_not_a_workout), onDismiss, Modifier.weight(1f), size = ButtonSize.Row, onCard = true)
        }
    }
}

/* ------------------------------------------------ W1 ------------------------------------------------ */

/** The cards the W1 sections draw in their place: the steps hero, the active minutes and Load cards, the workouts list. */
private val W1_REPLACED = setOf(ActivityCard.Steps, ActivityCard.ActiveMinutes, ActivityCard.Load, ActivityCard.Workouts)

/** The W1 hues of the day's meters and the fitness chart, as the approved mockup draws them. */
private val ActiveHue = Color(0xFF3DDC84)
private val KcalHue = Color(0xFFFF8A7A)
private val DistanceHue = Color(0xFFB48CFF)
private val FitnessHue = Color(0xFF4FA3FF)
private val FatigueHue = Color(0xFFFF8A7A)

private val HeroDial = 160.dp
private val HeroStroke = 12.dp
private val W1Pad = 18.dp
private const val EMPTY_FIGURE = "–"
private val HourLabels = listOf("00", "06", "12", "18", "24")

/** A W1 figure: the number face, bold, laid out left to right. */
private val FigureStyle: TextStyle
    get() = TextStyle(fontFamily = NumberFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, textDirection = TextDirection.Ltr)

/** A W1 card: solid, 18 dp in, a bold title with an optional [tag] and a muted [note] on one row, then [content]. */
@Composable
private fun W1Card(
    title: String, note: String? = null, tag: TitleTag? = null, onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().ringCard()
            .let { m -> if (onClick != null) m.clickable(onClick = onClick) else m }
            .padding(horizontal = W1Pad, vertical = 6.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title, color = AppColors.ink, style = RingType.cardTitle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (tag != null) OutlineTag(tag.text, Modifier.padding(start = 8.dp), onClick = tag.onClick)
            }
            if (note != null) {
                Spacer(Modifier.width(12.dp))
                Text(note, color = AppColors.muted, style = GlowType.caption, maxLines = 1)
            }
        }
        content()
    }
}

/**
 * The W1 header: today's steps on a 160 dp dial in the steps hue against the step goal, what's left under the number
 * (or that the goal is met), and beside it active minutes over the last 7 days and today's Load, each opening its detail.
 */
@Composable
private fun ActivityDialHero(steps: Int, goal: Int, r: RecoveryResult?, onSteps: () -> Unit, open: (Score) -> Unit) {
    val n = remember { java.text.NumberFormat.getIntegerInstance(java.util.Locale.US) }
    val share = rememberSeenShare(if (goal > 0) steps / goal.toFloat() else 0f)
    val hue = AppColors.readable(RingColors.Steps)
    val track = AppColors.ink.copy(alpha = 0.1f)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(HeroDial).clip(CircleShape).clickable(onClick = onSteps), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(HeroDial)) {
                val w = HeroStroke.toPx()
                val arc = Size(size.width - w, size.height - w)
                val tl = Offset(w / 2, w / 2)
                drawArc(track, 0f, 360f, false, tl, arc, style = Stroke(w))
                val sweep = 360f * share.value.coerceIn(0f, 1f)
                if (sweep > 0f) drawArc(hue, -90f, sweep, false, tl, arc, style = Stroke(w, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val text = n.format(steps)
                val big = when {
                    text.length >= 6 -> 28.sp
                    text.length == 5 -> 32.sp
                    else -> 40.sp
                }
                Text(text, color = AppColors.ink, maxLines = 1, style = FigureStyle.copy(fontWeight = FontWeight.ExtraBold, fontSize = big))
                Spacer(Modifier.height(4.dp))
                Text(
                    if (steps >= goal) stringResource(R.string.glow_activity_goal_met)
                    else stringResource(R.string.glow_activity_steps_left, n.format(goal - steps)),
                    color = hue, style = GlowType.caption.copy(fontSize = 12.sp), maxLines = 1,
                )
            }
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            val a = r?.activity
            HeroStat(
                stringResource(R.string.glow_activity_active_minutes), a?.weekEquivalent?.toString(),
                a?.let { TabCopy.activeMinutes(it.weekEquivalent, Activity.MVPA_WEEKLY_TARGET) } ?: NO_READING,
            ) { open(Score.ActiveMinutes) }
            RingDivider()
            HeroStat(
                stringResource(R.string.glow_activity_load_today_title), r?.load?.roundToInt()?.toString(),
                if (r == null) NO_READING else TabCopy.loadUsual(r.chronicLoad?.takeIf { it > 0f }),
            ) { open(Score.Load) }
        }
    }
}

/** One of the two figures beside the steps dial: its name, the number, and a short line under it. */
@Composable
private fun HeroStat(title: String, value: String?, note: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)) {
        Text(title, color = AppColors.muted, style = GlowType.secondary, maxLines = 1)
        Text(value ?: EMPTY_FIGURE, color = AppColors.ink, style = FigureStyle, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
        Text(note, color = AppColors.muted, style = GlowType.caption, maxLines = 2, modifier = Modifier.padding(top = 2.dp))
    }
}

/**
 * Today's steps hour by hour: 24 columns (9 dp at most, rounded tops, the current hour full and the rest softer), your
 * usual steps in each hour as a dashed line when there's a usual ([usual] is its running total by the end of each hour),
 * a faint line at now, and the hours under it. Time runs left to right in every language.
 */
@Composable
private fun HourlyStepsCard(hourly: List<Float>, usual: List<Float>?, isToday: Boolean, onClick: () -> Unit) {
    val perHour = remember(usual) {
        usual?.takeIf { it.size == 24 }?.let { u -> List(24) { h -> (u[h] - if (h == 0) 0f else u[h - 1]).coerceAtLeast(0f) } }
    }
    val now = if (isToday) java.time.LocalTime.now() else null
    val bar = AppColors.readable(RingColors.Steps)
    val line = AppColors.muted
    val marker = AppColors.ink.copy(alpha = 0.25f)
    val base = AppColors.ink.copy(alpha = 0.1f)
    W1Card(
        stringResource(R.string.glow_activity_hourly_title),
        note = if (perHour != null) stringResource(R.string.glow_activity_hourly_note) else null, onClick = onClick,
    ) {
        Ltr {
            Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp)) {
                Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                    val hours = 24
                    val slot = size.width / hours
                    val bw = minOf(9.dp.toPx(), slot * 0.7f)
                    val bottom = size.height - 1.dp.toPx()
                    val top = 8.dp.toPx()
                    val peak = maxOf(hourly.maxOrNull() ?: 0f, perHour?.maxOrNull() ?: 0f, 1f)
                    fun y(v: Float) = bottom - (bottom - top) * (v / peak)
                    hourly.take(hours).forEachIndexed { h, v ->
                        if (v <= 0f) return@forEachIndexed
                        val cx = (h + 0.5f) * slot
                        val t = y(v)
                        val radius = CornerRadius(minOf(3.dp.toPx(), bw / 2, bottom - t))
                        val shape = Path().apply {
                            addRoundRect(RoundRect(cx - bw / 2, t, cx + bw / 2, bottom, topLeftCornerRadius = radius, topRightCornerRadius = radius))
                        }
                        drawPath(shape, bar.copy(alpha = if (now != null && h != now.hour) 0.7f else 1f))
                    }
                    perHour?.let { u ->
                        val path = Path()
                        u.forEachIndexed { h, v -> if (h == 0) path.moveTo((h + 0.5f) * slot, y(v)) else path.lineTo((h + 0.5f) * slot, y(v)) }
                        drawPath(
                            path, line,
                            style = Stroke(
                                1.5.dp.toPx(), join = StrokeJoin.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                            ),
                        )
                    }
                    if (now != null) {
                        val x = size.width * (now.hour + now.minute / 60f) / hours
                        drawLine(marker, Offset(x, 0f), Offset(x, bottom), 1.dp.toPx())
                    }
                    drawLine(base, Offset(0f, bottom), Offset(size.width, bottom), 1.dp.toPx())
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    HourLabels.forEach { Text(it, color = AppColors.muted, style = GlowType.caption, maxLines = 1) }
                }
            }
        }
    }
}

/**
 * The day's meters: steps, active minutes (the last 7 days), active calories and distance, each its name, its figure
 * over its goal and a 6 dp meter in its hue where there's a goal. Steps and calories are the false-step-corrected
 * figures the rest of the tab shows. Each row opens its detail; calories asks for your profile while it can't be worked out.
 */
@Composable
private fun DayMetersCard(
    state: DayUiState, r: RecoveryResult?, stepGoal: Int, kcalGoal: Int, tag: TitleTag?,
    onEditProfile: () -> Unit, onSteps: () -> Unit, open: (Score) -> Unit,
) {
    val n = remember { java.text.NumberFormat.getIntegerInstance(java.util.Locale.US) }
    fun share(v: Int, goal: Int) = if (goal > 0) v / goal.toFloat() else null
    W1Card(stringResource(R.string.glow_activity_today), tag = tag) {
        MeterRow(
            stringResource(R.string.glow_activity_steps), n.format(state.steps), n.format(stepGoal).takeIf { stepGoal > 0 },
            share(state.steps, stepGoal), RingColors.Steps, onClick = onSteps,
        )
        val a = r?.activity
        MeterRow(
            stringResource(R.string.glow_activity_active_minutes), a?.weekEquivalent?.toString(), Activity.MVPA_WEEKLY_TARGET.toString(),
            a?.let { share(it.weekEquivalent, Activity.MVPA_WEEKLY_TARGET) }, ActiveHue,
            note = stringResource(R.string.glow_activity_last_7_days),
        ) { open(Score.ActiveMinutes) }
        val e = r?.calories
        val active = e?.activeKcal?.roundToInt()
        val noProfile = e == null && r != null
        MeterRow(
            stringResource(R.string.glow_activity_active_kcal), active?.let { n.format(it) }, n.format(kcalGoal).takeIf { kcalGoal > 0 },
            active?.let { share(it, kcalGoal) }, KcalHue,
            note = if (noProfile) stringResource(R.string.glow_activity_add_profile_to_see) else null,
            onClick = if (noProfile) onEditProfile else { { open(Score.Calories) } },
        )
        // Ours from step length and height when we can; the strap's own figure otherwise. Always approximate.
        val distance = a?.distanceMeters ?: state.distanceMeters?.toFloat()
        MeterRow(
            stringResource(R.string.glow_activity_distance), distance?.let { Units.distance(it, Units.Precision.Day) }, null, null, DistanceHue,
            note = distance?.let { ActivityCopy.distanceSource(a?.distanceMeters != null) },
        ) { open(Score.Distance) }
        Spacer(Modifier.height(6.dp))
    }
}

/** A meter row: [name] (and a [note] under it), the figure and "/ goal" at the end, then a 6 dp meter when there's a [share]. */
@Composable
private fun MeterRow(
    name: String, value: String?, goal: String?, share: Float?, hue: Color, note: String? = null, onClick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).topHairline(true, RowHairline).padding(vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(name, color = AppColors.ink, style = GlowType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (note != null) Text(note, color = AppColors.muted, style = GlowType.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            Text(value ?: EMPTY_FIGURE, color = AppColors.ink, style = FigureStyle.copy(fontSize = 17.sp, textDirection = TextDirection.Content), maxLines = 1)
            if (value != null && goal != null) {
                Spacer(Modifier.width(4.dp))
                Text(
                    stringResource(R.string.glow_activity_out_of, goal), color = AppColors.muted, style = GlowType.secondary,
                    maxLines = 1, modifier = Modifier.padding(bottom = 1.dp),
                )
            }
        }
        if (share != null) FillBar(share, hue, Modifier.fillMaxWidth().padding(top = 8.dp), height = 6.dp)
    }
}

/**
 * Fitness (the 42-day load) and fatigue (the 7-day) over the last 6 weeks as two 2 dp lines on one axis, each ending
 * in a ringed dot, with three recessive gridlines and the legend under it. Up to yesterday: the run Load's balance
 * word comes from ([RecoveryResult.loadTrends]). Opens the Load detail.
 */
@Composable
private fun FitnessFatigueCard(trends: List<Pair<LocalDate, Recovery.LoadTrend>>, onClick: () -> Unit) {
    val fit = AppColors.readable(FitnessHue)
    val fat = AppColors.readable(FatigueHue)
    val grid = AppColors.ink.copy(alpha = 0.06f)
    val ring = AppColors.glass
    W1Card(stringResource(R.string.glow_activity_fitness_fatigue), note = stringResource(R.string.glow_activity_last_6_weeks), onClick = onClick) {
        Ltr {
            Canvas(Modifier.fillMaxWidth().padding(top = 4.dp).height(120.dp)) {
                val pad = 8.dp.toPx()
                val values = trends.flatMap { listOf(it.second.ctl, it.second.atl) }
                val min = values.minOrNull() ?: 0f
                val max = values.maxOrNull() ?: 1f
                val spread = (max - min).coerceAtLeast(1f)
                val lo = min - spread * 0.15f
                val hi = max + spread * 0.15f
                fun x(i: Int) = pad + (size.width - 2 * pad) * i / (trends.size - 1f)
                fun y(v: Float) = pad + (size.height - 2 * pad) * (1 - (v - lo) / (hi - lo))
                for (k in 1..3) {
                    val gy = pad + (size.height - 2 * pad) * k / 4f
                    drawLine(grid, Offset(0f, gy), Offset(size.width, gy), 1.dp.toPx())
                }
                fun series(color: Color, pick: (Recovery.LoadTrend) -> Float) {
                    val path = Path()
                    trends.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(i), y(pick(p.second))) else path.lineTo(x(i), y(pick(p.second))) }
                    drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    val end = Offset(x(trends.lastIndex), y(pick(trends.last().second)))
                    drawCircle(ring, 6.dp.toPx(), end)
                    drawCircle(color, 4.dp.toPx(), end)
                }
                series(fit) { it.ctl }
                series(fat) { it.atl }
            }
        }
        Legend(
            listOf(stringResource(R.string.glow_activity_fitness_42) to fit, stringResource(R.string.glow_activity_fatigue_7) to fat),
            Modifier.padding(top = 10.dp, bottom = 14.dp), swatch = RoundedCornerShape(2.dp),
        )
    }
}
