package org.openstrap.app.ui.glow

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.Canvas
import org.openstrap.app.ui.theme.AppColors
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.res.stringResource
import org.openstrap.app.R
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openstrap.app.presentation.LevelWord
import org.openstrap.app.ui.theme.AppIcons
import org.openstrap.app.ui.theme.AppPalette
import org.openstrap.app.ui.theme.NumberFamily

/** One line of the daily plan: done lines are ticked and struck through. */
@androidx.compose.runtime.Immutable
internal data class PlanItem(val title: String, val note: String, val done: Boolean, val onClick: (() -> Unit)? = null)

// The theme's colours ([AppColors]), read on each use so a theme switch shows at once.
private val Track: Color get() = AppColors.ink.copy(alpha = 0.15f)
private val Muted: Color get() = AppColors.muted
private val PlanSurface: Color get() = AppColors.glass
private val PlanEdge: Color get() = AppColors.hairline

/**
 * The redesign's Today hero: Energy as a round flask ([EnergyFlask]) with its name and level word, the day's plan,
 * then Energy at waking, Recovery and Sleep in one pane of glass, and the plan's card. Tapping the flask opens the
 * Energy detail; Recovery opens from its figure. The figures are laid out start to end, so in Arabic Energy at waking
 * sits on the right and Sleep on the left.
 */
@Composable
internal fun DialsHero(
    energy: FlaskModel, recovery: Int?, sleep: Int?,
    labels: Triple<String, String, String>,
    planTitle: String, planNote: String, planChip: String?, plan: List<PlanItem>,
    onEnergy: () -> Unit, onRecovery: () -> Unit, onSleep: () -> Unit,
    modifier: Modifier = Modifier,
    /** What a card with no figure says in place of its level word ("After your first night"); null says nothing. */
    emptyNote: String? = null,
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val energyTitle = stringResource(R.string.glow_today_energy_title)
        // Three dials side by side (the W1 design): Sleep, Recovery and Energy, each with its level word under its
        // name, so the hue is never the only thing that says it. Start to end, so in Arabic Sleep sits on the right.
        Row(
            Modifier.riseOnShow(0).fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top,
        ) {
            Dial(
                labels.third, sleep?.toString(), "%", (sleep ?: 0) / 100f, RingColors.Sleep, DialSize, DialStroke, DialNumber, onSleep,
                note = if (sleep == null) emptyNote else LevelWord.of(sleep), modifier = Modifier.weight(1f),
            )
            Dial(
                labels.second, recovery?.toString(), "%", (recovery ?: 0) / 100f, RingColors.Recovery, DialSize, DialStroke, DialNumber, onRecovery,
                note = if (recovery == null) emptyNote else LevelWord.of(recovery), modifier = Modifier.weight(1f),
            )
            Dial(
                energyTitle, energy.level?.toString(), null, (energy.level ?: 0) / 100f, RingColors.Energy, DialSize, DialStroke, DialNumber, onEnergy,
                note = if (energy.level == null) emptyNote else energy.word, modifier = Modifier.weight(1f),
            )
        }
        // One card for what to do with the day, then its list: Energy's bar and the plan's own header said it all again.
        Spacer(Modifier.height(10.dp))
        AdviceCard(planTitle, planNote, planChip, Modifier.riseOnShow(2))
        if (plan.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.riseOnShow(3)) { PlanCard(plan) }
        }
    }
}

@Composable
private fun Dial(
    label: String, value: String?, unit: String?, share: Float, color: Color, size: Dp, stroke: Dp, number: TextUnit, onClick: () -> Unit,
    note: String? = null, modifier: Modifier = Modifier,
) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // Shrinks with its third on a narrow phone, staying round.
        Box(Modifier.widthIn(max = size).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = stroke.toPx()
                val arc = Size(this.size.width - w, this.size.height - w)
                val tl = Offset(w / 2, w / 2)
                drawArc(Track, 0f, 360f, false, tl, arc, style = Stroke(w))
                val sweep = 360f * share.coerceIn(0f, 1f)
                if (sweep > 0f) drawArc(AppColors.readable(color), -90f, sweep, false, tl, arc, style = Stroke(w, cap = StrokeCap.Round))
            }
            Text(
                buildAnnotatedString {
                    append(value ?: "–")
                    if (value != null && unit != null) withStyle(SpanStyle(fontSize = number * 0.4f, color = Muted, fontWeight = FontWeight.Bold)) { append(unit) }
                },
                color = AppColors.ink, maxLines = 1,
                style = TextStyle(fontFamily = NumberFamily, fontWeight = FontWeight.ExtraBold, fontSize = number, textDirection = TextDirection.Ltr),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(label, color = AppColors.ink, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
        if (note != null) Text(note, color = Muted, style = GlowType.caption, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
    }
}

/** What to do with the day (the W1 design): a dark card, the title with the plan's chip beside it, the note under. */
@Composable
private fun AdviceCard(title: String, note: String, chip: String?, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().ringCard().padding(horizontal = 18.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = AppColors.ink, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            if (chip != null) StatusPill(chip, RingColors.Recovery)
        }
        Spacer(Modifier.height(6.dp))
        Text(note, color = Muted, style = MaterialTheme.typography.bodyMedium)
    }
}

/** The W1 dials: three across a phone, each 104 dp with an 8 dp ring. */
private val DialSize = 104.dp
private val DialStroke = 8.dp
private val DialNumber = 28.sp

@Composable
private fun PlanCard(items: List<PlanItem>) {
    // The advice card above already says the plan's title and note: this is only its list.
    Column(Modifier.fillMaxWidth().ringCard().padding(horizontal = 18.dp)) {
        items.forEachIndexed { i, item ->
            if (i > 0) RingDivider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).let { m -> item.onClick?.let { m.clickable(onClick = it) } ?: m }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title, color = if (item.done) Muted else AppColors.ink,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold, textDecoration = if (item.done) TextDecoration.LineThrough else null),
                    )
                    Text(item.note, color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.width(12.dp))
                Tick(item.done)
            }
        }
    }
}

@Composable
private fun Tick(done: Boolean) {
    Canvas(Modifier.size(26.dp)) {
        val r = size.minDimension / 2
        if (done) {
            drawCircle(RingColors.Energy, r)
            val p = Path().apply {
                moveTo(size.width * 0.30f, size.height * 0.52f)
                lineTo(size.width * 0.44f, size.height * 0.66f)
                lineTo(size.width * 0.71f, size.height * 0.38f)
            }
            drawPath(p, OnHueInk, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round))
        } else drawCircle(AppColors.raised, r)
    }
}

/** What the coach card can open: a breathing session, and Start a workout. Provided by the activity. */
val LocalOpenBreathe = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> { {} }

/** The strap's battery and whether it's charging, for the coach's charging tip. */
val LocalStrapBattery = androidx.compose.runtime.compositionLocalOf<Pair<Int?, Boolean>> { null to false }

/**
 * The coach ([org.openstrap.app.presentation.Coach]): the one or two things your readings say right now, each with
 * the numbers behind it, rewritten as the readings change. Live while heart rate streams from the strap.
 */
@Composable
internal fun CoachCard(tips: List<org.openstrap.app.presentation.Coach.Tip>, live: Boolean, onWorkout: () -> Unit) {
    val breathe = LocalOpenBreathe.current
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).ringCard().padding(horizontal = 18.dp, vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(androidx.compose.ui.res.stringResource(org.openstrap.app.R.string.coach_title), Modifier.weight(1f), color = AppColors.ink, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            if (live) {
                val blink = androidx.compose.animation.core.rememberInfiniteTransition(label = "live")
                val a by blink.animateFloat(1f, 0.25f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(700), androidx.compose.animation.core.RepeatMode.Reverse), label = "a")
                Box(Modifier.size(8.dp).clip(CircleShape).background(RingColors.Energy.copy(alpha = a)))
                Spacer(Modifier.width(6.dp))
                Text(androidx.compose.ui.res.stringResource(org.openstrap.app.R.string.coach_live), color = AppColors.readable(RingColors.Energy), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
        if (tips.isEmpty()) {
            RingDivider()
            Text(androidx.compose.ui.res.stringResource(org.openstrap.app.R.string.coach_all_good), Modifier.padding(vertical = 14.dp), color = Muted, style = MaterialTheme.typography.bodyMedium)
        }
        tips.take(2).forEach { t ->
            RingDivider()
            Spacer(Modifier.height(12.dp))
            // One hue a tone, from the rings palette: a warning in Energy's, calm in Sleep's, good in Recovery's.
            val tone = when (t.tone) {
                org.openstrap.app.presentation.Coach.Tone.Warn -> RingColors.Energy
                org.openstrap.app.presentation.Coach.Tone.Calm -> RingColors.Sleep
                org.openstrap.app.presentation.Coach.Tone.Good -> RingColors.Recovery
            }
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 7.dp).size(9.dp).clip(CircleShape).background(tone))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.title, color = AppColors.ink, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                    Spacer(Modifier.height(3.dp))
                    Text(t.body, color = Muted, style = MaterialTheme.typography.bodyMedium)
                    val action = when (t.action) {
                        org.openstrap.app.presentation.Coach.Action.Breathe -> org.openstrap.app.R.string.coach_breathe_action to breathe
                        org.openstrap.app.presentation.Coach.Action.Workout -> org.openstrap.app.R.string.coach_workout_action to onWorkout
                        org.openstrap.app.presentation.Coach.Action.None -> null
                    }
                    if (action != null) {
                        Spacer(Modifier.height(10.dp))
                        Box(
                            Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(tone).clickable(onClick = action.second).padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                androidx.compose.ui.res.stringResource(action.first),
                                color = OnHueInk, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        RingDivider()
        CoachAiLink()
    }
}
