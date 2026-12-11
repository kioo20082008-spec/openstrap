package org.openstrap.app.ui.device

import androidx.activity.compose.BackHandler
import org.openstrap.app.ui.theme.AppColors
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import org.openstrap.app.device.ConnectionState
import org.openstrap.app.device.SyncState
import org.openstrap.app.ui.glow.ROW_CARET_ALPHA
import org.openstrap.app.ui.glow.TapCaret
import org.openstrap.app.ui.theme.AppIcons
import org.openstrap.app.ui.theme.MetricColors
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import org.openstrap.app.ui.glow.RingColors
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.openstrap.app.BuildConfig
import org.openstrap.app.R
import org.openstrap.app.data.ai.AiKeyState
import org.openstrap.app.data.settings.AppTheme
import org.openstrap.app.data.settings.BackupState
import org.openstrap.app.data.settings.Goals
import org.openstrap.app.data.settings.HealthConnectAuto
import org.openstrap.app.data.settings.UserProfile
import org.openstrap.app.health.HcAvailability
import org.openstrap.app.i18n.Strings
import org.openstrap.app.presentation.AiCopy
import org.openstrap.app.presentation.SelfCheckCopy
import org.openstrap.app.presentation.DayWords
import org.openstrap.app.presentation.Units
import java.util.concurrent.TimeUnit.MINUTES
import org.openstrap.app.ui.dashboard.ScreenList
import org.openstrap.app.ui.glow.GlowLayout
import org.openstrap.app.ui.glow.GlowType
import org.openstrap.app.update.UpdateCopy
import org.openstrap.app.ui.glow.PageRow

/** The Goals row's value: "8,000 steps, 300 active kcal, 8 active hours". */
fun goalsLine(goals: Goals, locale: java.util.Locale = java.util.Locale.getDefault(), strings: Strings = Strings.app): String =
    strings.format(
        R.string.you_goals_line,
        strings.plural(R.plurals.you_goals_steps, goals.steps, Units.count(goals.steps.toLong(), locale)),
        strings.format(R.string.you_goals_active_kcal, Units.count(goals.calories.toLong(), locale)),
        strings.plural(R.plurals.you_goals_active_hours, goals.activeHours, goals.activeHours),
    )

/** The Sleep goal row's value, with the sleep need Recovery uses beside it: "7 h 30. Your sleep need is 8 h". */
fun sleepGoalLine(goals: Goals, needMinutes: Int, strings: Strings = Strings.app): String =
    strings.format(
        R.string.you_sleep_goal_line,
        Units.duration(MINUTES.toSeconds(goals.sleepMinutes.toLong())),
        Units.duration(MINUTES.toSeconds(needMinutes.toLong())),
    )

/**
 * The auto sync row's value: on and when it last wrote, by [DayWords.at] ("On. Last synced 10:42", "yesterday 10:42",
 * "Tuesday 10:42", "Tue 12 Oct 10:42"), off, or stopped by itself and why. [now] in epoch seconds. Stopped with
 * Health Connect gone says to install it where the Play Store has it ([availability]).
 */
fun healthConnectLine(
    auto: HealthConnectAuto,
    now: Long,
    zone: java.time.ZoneId,
    locale: java.util.Locale = java.util.Locale.getDefault(),
    availability: HcAvailability = HcAvailability.AVAILABLE,
    strings: Strings = Strings.app,
): String {
    if (!auto.on) return strings.get(
        when (auto.stopped) {
            HealthConnectAuto.Stopped.PERMISSIONS -> R.string.you_hc_line_stopped_permissions
            HealthConnectAuto.Stopped.UNAVAILABLE ->
                if (availability == HcAvailability.INSTALLABLE) R.string.you_hc_line_stopped_install
                else R.string.you_hc_line_stopped_unavailable
            null -> R.string.you_hc_line_off
        },
    )
    val last = auto.lastSynced ?: return strings.get(R.string.you_hc_line_on)
    return strings.format(R.string.you_hc_line_last, DayWords.at(last, now, zone, locale = locale))
}

/** The You page's Health Connect row: on and when it last wrote, off, or stopped and why, in a few words. */
fun healthConnectSummary(
    auto: HealthConnectAuto,
    now: Long,
    zone: java.time.ZoneId,
    locale: java.util.Locale = java.util.Locale.getDefault(),
    availability: HcAvailability = HcAvailability.AVAILABLE,
    strings: Strings = Strings.app,
): String =
    when {
        auto.on && auto.lastSynced != null -> healthConnectLine(auto, now, zone, locale, strings = strings)
        auto.on -> strings.get(R.string.you_value_on)
        auto.stopped == HealthConnectAuto.Stopped.PERMISSIONS -> strings.get(R.string.you_hc_summary_stopped_permissions)
        auto.stopped == HealthConnectAuto.Stopped.UNAVAILABLE -> strings.get(
            if (availability == HcAvailability.INSTALLABLE) R.string.you_hc_summary_stopped_install
            else R.string.you_hc_summary_stopped_unavailable,
        )
        else -> strings.get(R.string.you_value_off)
    }

/**
 * The You page (spec 3.4), from the avatar on any tab: who you are and what happens to your data, things visited
 * monthly. A page like the Strap page rather than a sheet, because most rows open pages of their own and Back from
 * those should come back here. Every row shows its current value under its name; the theme is picked in place.
 */
@Composable
fun YouPage(
    profile: UserProfile,
    goals: Goals,
    /** The sleep need Recovery uses, in minutes: the profile's own or the one for your age. */
    sleepNeedMinutes: Int,
    logLines: Int,
    contentPadding: PaddingValues,
    onProfile: () -> Unit,
    /** Your max heart rate once worked out, said on the Heart rate zones row, which opens that page. */
    maxHeartRate: Int?,
    onHeartZones: () -> Unit,
    onGoals: () -> Unit,
    /** The weekly goal, personal bests and badges (workouts spec 3.5). */
    onGoalsAndBests: () -> Unit,
    onWeeklyReport: () -> Unit,
    /** Auto sync to Health Connect, said on its row; the row opens the Health Connect page. */
    healthConnectAuto: HealthConnectAuto,
    /** Whether Health Connect is there or can be installed, for the row's stopped wording. */
    healthConnectAvailability: HcAvailability,
    onHealthConnect: () -> Unit,
    /** Automatic backup, said on its row; the row opens the Backup page. */
    backup: BackupState,
    onBackup: () -> Unit,
    /** Sleep and naps deleted in the last 7 days; the Deleted sleep row shows only when there are any. */
    deletedSleep: Int,
    onDeletedSleep: () -> Unit,
    /** New versions from GitHub, said on its row; the row opens the Updates page. */
    updates: org.openstrap.app.update.UpdateState,
    installedVersion: String,
    /** A new version the Updates page hasn't shown yet: a dot after the row's name. */
    updateWaiting: Boolean,
    onUpdates: () -> Unit,
    onDiagnostics: () -> Unit,
    onSampleData: (() -> Unit)?,
    onBack: () -> Unit,
    /** The row whose page is open beside the list on a wide screen, by its key in [PageRowKeys], or null. */
    selected: String? = null,
    /** The colour theme, picked in place on the Appearance card; a pick applies at once. */
    appTheme: AppTheme = AppTheme.Default,
    onAppTheme: (AppTheme) -> Unit = {},
    /** The smart assistant's key and switch, said on its row; the row opens its settings page. */
    aiState: AiKeyState = AiKeyState(enabled = false, hasKey = false, masked = ""),
    onAi: () -> Unit = {},
    /** The self-check's switch ([org.openstrap.app.data.selfcheck.SelfLearning]), said on its row; the row opens its page. */
    selfCheckOn: Boolean = true,
    onSelfCheck: () -> Unit = {},
    /** The paired strap's name, null when none is paired; said on the strap card under the profile. */
    strapName: String? = null,
    /** The strap's connection and sync, for the strap card's line and battery ring. */
    strapConnection: ConnectionState = ConnectionState.NotPaired,
    strapSync: SyncState = SyncState.Idle,
    /** When the strap was last connected (epoch seconds), null when not seen this run. */
    strapLastSeen: Long? = null,
    /** Opens the Strap page; null leaves the strap card out. */
    onStrap: (() -> Unit)? = null,
) {
    BackHandler(onBack = onBack)
    // The W1 settings look: the profile as a card of its own, the strap under it, then sections named over flat cards
    // of rows, each row with its icon on a tile of its hue, and the theme chosen in place from four small previews.
    ScreenList(contentPadding, gutter = GlowLayout.Gutter) {
        item { RingsHeader(stringResource(R.string.you_title), onBack) }
        item { ProfileCard(profile.summary(), onProfile, selected == PageRowKeys.PROFILE) }
        if (onStrap != null) item { StrapCard(strapName, strapConnection, strapSync, strapLastSeen, onStrap) }
        item { RingsSection(stringResource(R.string.you_section_health_goals)) }
        item {
            RingsRows {
                RingsRow(
                    org.openstrap.app.ui.workout.HeartZonesCopy.TITLE, org.openstrap.app.ui.workout.HeartZonesCopy.youLine(maxHeartRate), onClick = onHeartZones,
                    below = true, divider = false, selected = selected == PageRowKeys.HEART_ZONES, icon = AppIcons.Heart, hue = RowHue.red,
                )
                RingsRow(
                    stringResource(R.string.you_row_goals), goalsLine(goals), onClick = onGoals, below = true,
                    icon = AppIcons.Target, hue = RowHue.cyan,
                )
                RingsRow(
                    stringResource(R.string.you_row_goals_and_bests),
                    pluralStringResource(R.plurals.you_goals_and_bests_line, goals.workoutsPerWeek, goals.workoutsPerWeek),
                    onClick = onGoalsAndBests,
                    below = true, selected = selected == PageRowKeys.GOALS_AND_BESTS, icon = AppIcons.FlagCheckered, hue = RowHue.amber,
                )
                RingsRow(
                    stringResource(R.string.you_row_weekly_report), stringResource(R.string.you_weekly_report_line), onClick = onWeeklyReport,
                    below = true, selected = selected == PageRowKeys.WEEKLY_REPORT, icon = AppIcons.ChartBar, hue = RowHue.violet,
                )
            }
        }
        item { RingsSection(stringResource(R.string.you_section_your_data)) }
        item {
            RingsRows {
                // Read again whenever either changes, so "today" and "yesterday" follow the last one.
                val now = remember(healthConnectAuto, backup) { System.currentTimeMillis() / 1000 }
                val zone = java.time.ZoneId.systemDefault()
                RingsRow(
                    stringResource(R.string.you_row_health_connect),
                    healthConnectSummary(healthConnectAuto, now, zone, availability = healthConnectAvailability), onClick = onHealthConnect,
                    below = true, divider = false, selected = selected == PageRowKeys.HEALTH_CONNECT,
                    icon = AppIcons.Refresh04, hue = RowHue.green,
                )
                RingsRow(
                    stringResource(R.string.you_row_backup), BackupCopy.summary(backup, now, zone), onClick = onBackup, below = true,
                    selected = selected == PageRowKeys.BACKUP, icon = AppIcons.CloudArrowDown, hue = RowHue.grey,
                )
                if (deletedSleep > 0) RingsRow(
                    stringResource(R.string.you_row_deleted_sleep), org.openstrap.app.ui.dashboard.SleepCopy.deletedCount(deletedSleep),
                    onClick = onDeletedSleep, below = true, selected = selected == PageRowKeys.DELETED_SLEEP,
                    icon = AppIcons.Moon, hue = RowHue.violet,
                )
                RingsRow(
                    stringResource(R.string.ai_title), AiCopy.rowSummary(aiState), onClick = onAi, below = true,
                    selected = selected == PageRowKeys.AI, icon = AppIcons.Brain02, hue = RowHue.violet,
                )
                RingsRow(
                    stringResource(R.string.selfcheck_title), SelfCheckCopy.rowSummary(selfCheckOn), onClick = onSelfCheck, below = true,
                    selected = selected == PageRowKeys.SELF_CHECK, icon = AppIcons.Brain, hue = RowHue.coral,
                )
            }
        }
        item { RingsSection(stringResource(R.string.you_row_appearance)) }
        item { AppearanceCard(appTheme, onAppTheme) }
        item { RingsSection(stringResource(R.string.you_section_help)) }
        item {
            RingsRows {
                val now = remember(updates) { System.currentTimeMillis() / 1000 }
                RingsRow(
                    stringResource(R.string.you_row_updates), UpdateCopy.summary(updates, installedVersion, now), onClick = onUpdates,
                    below = true, divider = false, selected = selected == PageRowKeys.UPDATES, dot = updateWaiting,
                    icon = AppIcons.DownloadSimple, hue = RowHue.cyan,
                )
                RingsRow(
                    stringResource(R.string.you_row_diagnostics), pluralStringResource(R.plurals.you_diagnostics_line, logLines, logLines),
                    onClick = onDiagnostics, below = true, selected = selected == PageRowKeys.DIAGNOSTICS,
                    icon = AppIcons.Bug, hue = RowHue.grey,
                )
                if (onSampleData != null) RingsRow(
                    stringResource(R.string.you_row_sample_data), stringResource(R.string.you_row_sample_data_note), onClick = onSampleData,
                    below = true, icon = AppIcons.Flask, hue = RowHue.grey,
                )
            }
        }
        item {
            Text(
                stringResource(R.string.you_footer, BuildConfig.VERSION_NAME),
                Modifier.fillMaxWidth().riseIn().padding(top = 4.dp),
                color = AppColors.muted, style = GlowType.secondary, textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * The profile at the top of the You page: a person in a 56 dp circle, "Your profile" in bold and the age, height and
 * weight under it, the caret at the end. Opens the profile; tinted while it's open beside the list.
 */
@Composable
private fun ProfileCard(summary: String, onClick: () -> Unit, selected: Boolean) {
    RingsCard(
        Modifier.semantics { this.selected = selected },
        color = if (selected) AppColors.raised else AppColors.glass, onClick = onClick,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(if (AppColors.light) AppColors.control else AppColors.raised), contentAlignment = Alignment.Center) {
                Icon(AppIcons.User, null, Modifier.size(26.dp), tint = AppColors.ink)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.you_profile_card_title), color = AppColors.ink, style = RingsType.cardTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(summary, color = AppColors.muted, style = GlowType.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(10.dp))
            TapCaret(ROW_CARET_ALPHA)
        }
    }
}

/**
 * The strap under the profile: its battery as a small green ring, its name and the Strap page's state line with the
 * battery, the caret at the end. Opens the Strap page.
 */
@Composable
private fun StrapCard(name: String?, connection: ConnectionState, sync: SyncState, lastSeen: Long?, onClick: () -> Unit) {
    // A clock that moves on, so "Synced 2 min ago" stays true while the page is open.
    val now by produceState(System.currentTimeMillis() / 1000) {
        while (true) { kotlinx.coroutines.delay(30_000); value = System.currentTimeMillis() / 1000 }
    }
    val battery = (connection as? ConnectionState.Connected)?.batteryPercent
    val state = strapStateLine(connection, sync, lastSeen, now)
    RingsCard(onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RingsGauge(
                (battery ?: 0) / 100f,
                if (battery != null) AppColors.readable(MetricColors.battery(battery)) else AppColors.muted,
                Modifier.size(44.dp), stroke = 5.dp,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(name ?: stringResource(R.string.you_strap_title), color = AppColors.ink, style = GlowType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (battery != null) stringResource(R.string.you_strap_card_line, state, battery) else state,
                    color = AppColors.muted, style = GlowType.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            TapCaret(ROW_CARET_ALPHA)
        }
    }
}

/**
 * Appearance in place (W1): the four themes as small previews, each its page with two cards in its own colours and
 * its name under it, the chosen one outlined in the ink; a pick applies at once. Then the note that widgets keep their look.
 */
@Composable
private fun AppearanceCard(selected: AppTheme, onPick: (AppTheme) -> Unit) {
    RingsCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AppTheme.entries.forEach { theme ->
                val on = theme == selected
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .selectable(on, role = Role.RadioButton) { if (!on) onPick(theme) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeTile(theme, on)
                    Text(
                        themeName(theme), color = if (on) AppColors.ink else AppColors.muted, style = GlowType.secondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Text(stringResource(R.string.you_appearance_note), color = AppColors.muted, style = GlowType.secondary)
    }
}

/** One theme in miniature, in its own colours whatever the theme showing: its page and two card bars, edged in the ink when [on]. */
@Composable
private fun ThemeTile(theme: AppTheme, on: Boolean) {
    val t = AppColors.of(theme)
    val edge = if (on) AppColors.ink else AppColors.ink.copy(alpha = 0.08f)
    Canvas(Modifier.fillMaxWidth().height(58.dp)) {
        val r = CornerRadius(14.dp.toPx())
        drawRoundRect(t.page, cornerRadius = r)
        val side = 10.dp.toPx()
        val bar = Size(size.width - side * 2, 10.dp.toPx())
        val barR = CornerRadius(4.dp.toPx())
        drawRoundRect(t.glass, Offset(side, 14.dp.toPx()), bar, barR)
        drawRoundRect(t.glass, Offset(side, 30.dp.toPx()), bar, barR)
        val w = (if (on) 2.dp else 1.dp).toPx()
        drawRoundRect(edge, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(r.x - w / 2), style = Stroke(w))
    }
}
