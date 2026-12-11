package org.openstrap.app.widget

import org.openstrap.app.R
import org.openstrap.app.data.DetailRoutes
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.glance.LocalContext
import androidx.glance.appwidget.GlanceAppWidget
import org.openstrap.app.data.WidgetKind
import androidx.compose.ui.graphics.Color
import org.openstrap.app.i18n.Strings
import org.openstrap.app.ui.glow.draw.GlowMood
import java.time.LocalDate

/**
 * The Recovery widget (widgets spec 3.4): this morning's score and word in the same spot every day, with what's
 * behind it, in the flat look ([FlatMetric]). The whole widget opens the Recovery screen.
 */
class RecoveryWidget : LoadingWidget<RecoveryWidget.Shown>(WidgetKind.Recovery) {
    override fun shown(data: WidgetData, context: Context): Shown = load(data)

    override fun sample(): Shown = Shown(WidgetSamples.recovery(LocalDate.now()), GlowMood.Day)

    @Composable
    override fun Content(data: Shown) = RecoveryContent(data)

    /** What the widget shows and the light it's lit in. */
    data class Shown(val model: RecoveryWidgetModel, val mood: GlowMood)

    companion object {
        /**
         * Today's Recovery, worked out as the app does ([org.openstrap.app.data.HealthRepository.recovery]), and
         * yesterday's while this morning's isn't in. The mood from the moment then ([widgetMood]).
         */
        internal fun load(data: WidgetData): Shown {
            val read = checkNotNull(data.recovery) { "not read for Recovery" }
            val model = RecoveryWidgetModel.from(read.today, read.yesterday)
            return Shown(model, widgetMood(data, read.today?.let { read.todayResult?.usualBedtime }))
        }
    }
}

/** The Recovery widget's receiver. The first one placed stops Moment leading with Recovery (spec 3.1). */
class RecoveryWidgetReceiver : PlacedWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RecoveryWidget()
}

/* ------------------------------------------------------------------------------------------------ */
/* Layout                                                                                            */
/* ------------------------------------------------------------------------------------------------ */

/**
 * The widget at the size Glance lays out, in the flat look ([FlatMetric], the owner's WG2 mockup): the label with
 * Recovery's dot, the score with "%" and its word in the zone's colour, "HRV 72 · Resting 52", and the last seven
 * days as bars in their zones' colours. The Wide lays the score and the bars side by side, the Large adds the night's
 * figures as rows. Any size the launcher gives lands on one of the three ([WidgetSizes.bucket]).
 */
@Composable
private fun RecoveryContent(data: RecoveryWidget.Shown) {
    val model = data.model
    val context = LocalContext.current
    val open = openMetric(context, DetailRoutes.RECOVERY, model.date)
    FlatWidget(open, BITMAP_EXTRA) { frame ->
        val score = model.score
        if (score == null) {
            FlatWaiting(RecoveryWidgetModel.TITLE, Flat.Recovery, model.waiting, frame)
            return@FlatWidget
        }
        val zone = Flat.zone(score.toIntOrNull() ?: 0)
        val hero = FlatHero(score, "%", model.word, zone, recoveryLine(model), model.scoreDescription)
        val days = model.days
        val chart = if (days.count { it != null } < 1) null else FlatChart(
            context.getString(R.string.system_widget_recovery_week_description), maxSmall = 44f,
        ) { w, h, d, wide -> recoveryBars(context, w, h, d, days, days.lastIndex, model.dayLetters.takeIf { wide && it.size == days.size }) }
        // The note ("This morning", "Yesterday") at the label row's end on the Wide and Large, and on the Small only
        // while yesterday's score stands in.
        val note = model.note?.takeIf { frame.bucket != WidgetSizes.Small || it == RecoveryWidgetModel.YESTERDAY }
        FlatMetric(
            RecoveryWidgetModel.TITLE, Flat.Recovery, note?.let { n -> FlatEnd(n) { FlatNote(n, frame) } }, hero, chart,
            model.figures.map { FlatRowItem(it.label, it.value) }, frame,
        )
    }
}

/** "HRV 72 · Resting 52", the numbers in ink; null without either. */
private fun recoveryLine(m: RecoveryWidgetModel): List<Pair<String, Color>>? {
    val parts = listOfNotNull(
        m.hrvValue?.let { Strings.app.get(R.string.system_widget_flat_hrv) to it },
        m.restingValue?.let { Strings.app.get(R.string.system_widget_flat_resting) to it },
    )
    if (parts.isEmpty()) return null
    return parts.flatMapIndexed { i, (label, value) ->
        listOfNotNull(if (i > 0) " · " to Flat.Muted else null, "$label " to Flat.Muted, value to Flat.Ink)
    }
}

/* ------------------------------------------------------------------------------------------------ */
/* Bitmaps                                                                                           */
/* ------------------------------------------------------------------------------------------------ */

/** Room for the number, the bars and the lines beside the backgrounds, in the bitmap budget. */
private const val BITMAP_EXTRA = 1.25
