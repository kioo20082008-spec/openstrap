package org.openstrap.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.glance.LocalContext
import androidx.glance.appwidget.GlanceAppWidget
import androidx.compose.ui.graphics.Color
import org.openstrap.app.R
import org.openstrap.app.data.DayWindow
import org.openstrap.app.data.DetailRoutes
import org.openstrap.app.i18n.Strings
import org.openstrap.app.data.WidgetKind
import org.openstrap.app.ui.glow.draw.GlowMood
import java.time.LocalDate

/**
 * The Energy widget (widgets spec 3.6): Energy now, the body battery Recovery works out minute by minute, with a
 * flat look ([FlatMetric]); the Large adds what the day recharged and drained. The whole widget opens the Energy detail.
 */
class EnergyWidget : LoadingWidget<EnergyWidget.Shown>(WidgetKind.Energy) {
    override fun shown(data: WidgetData, context: Context): Shown = load(data)

    override fun sample(): Shown = Shown(WidgetSamples.energy(LocalDate.now()), GlowMood.Day)

    @Composable
    override fun Content(data: Shown) = EnergyContent(data)

    /** What the widget shows and the light it's lit in. */
    data class Shown(val model: EnergyWidgetModel, val mood: GlowMood)

    companion object {
        /**
         * Today's Energy from the same Recovery result Today reads ([org.openstrap.app.data.HealthRepository.recovery]),
         * so the widget and the app show one number. The mood from the moment now ([widgetMood]).
         */
        internal fun load(data: WidgetData): Shown {
            val read = checkNotNull(data.energy) { "not read for Energy" }
            val today = data.now.atZone(data.zone).toLocalDate()
            val dayStart = DayWindow.of(today, data.zone).from
            return Shown(
                EnergyWidgetModel.from(today, read.charge, dayStart = dayStart, now = data.now.epochSecond),
                widgetMood(data, read.usualBedtime ?: data.usualBedtime),
            )
        }
    }
}

/** The Energy widget's receiver. */
class EnergyWidgetReceiver : PlacedWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = EnergyWidget()
}

/* ------------------------------------------------------------------------------------------------ */
/* Layout                                                                                            */
/* ------------------------------------------------------------------------------------------------ */

/**
 * The widget at the size Glance lays out, in the flat look ([FlatMetric], the owner's WG2 mockup): the label with
 * Energy's dot, the level with its band ("Full"), "Woke at 91 · down 9", and today's curve from midnight with a ringed
 * dot at now and a dashed line on to the day's end. The Wide lays them side by side, the Large adds what the day
 * recharged and drained as rows.
 */
@Composable
private fun EnergyContent(data: EnergyWidget.Shown) {
    val m = data.model
    val context = LocalContext.current
    val open = openMetric(context, DetailRoutes.ENERGY, m.date)
    FlatWidget(open, BITMAP_EXTRA) { frame ->
        val number = m.number
        if (number == null || m.now == null) {
            FlatWaiting(m.title, Flat.Energy, m.waiting, frame)
            return@FlatWidget
        }
        val hero = FlatHero(number, null, m.band, Flat.EnergyWord, energyLine(m, m.now), m.description)
        val curve = m.curve
        val chart = if (curve.count { it != null } < 2) null else FlatChart(m.description, maxSmall = 50f) { w, h, d, _ -> energyCurve(w, h, d, curve) }
        FlatMetric(m.title, Flat.Energy, null, hero, chart, m.figures.map { FlatRowItem(it.label, it.value) }, frame)
    }
}

/** "Woke at 91 · down 9" ("Started at" after a night with the strap off, "up" when it's higher now), the numbers in ink. */
private fun energyLine(m: EnergyWidgetModel, now: Int): List<Pair<String, Color>>? {
    val wake = m.wakeValue ?: return null
    val strings = Strings.app
    val woke = strings.get(if (m.startEstimate) R.string.system_widget_flat_started_at else R.string.system_widget_flat_woke_at)
    val change = wake - now
    val moved = if (change >= 0) R.string.system_widget_flat_down else R.string.system_widget_flat_up
    return listOf(
        "$woke " to Flat.Muted, wake.toString() to Flat.Ink, " · " to Flat.Muted,
        "${strings.get(moved)} " to Flat.Muted, kotlin.math.abs(change).toString() to Flat.Ink,
    )
}

/* ------------------------------------------------------------------------------------------------ */
/* Bitmaps                                                                                           */
/* ------------------------------------------------------------------------------------------------ */

/** Room for the dots and the bar beside the backgrounds, in the bitmap budget. */
private const val BITMAP_EXTRA = 1.25
