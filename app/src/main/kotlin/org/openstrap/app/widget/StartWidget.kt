package org.openstrap.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.cornerRadius
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.flow.first
import org.openstrap.app.MainActivity
import org.openstrap.app.R
import org.openstrap.app.data.WidgetKind
import org.openstrap.app.data.WorkoutRecorder
import org.openstrap.app.data.Workouts
import org.openstrap.app.device.WorkoutState
import org.openstrap.app.ui.glow.draw.EdgeKind
import org.openstrap.app.ui.glow.draw.EdgeStatus
import org.openstrap.app.ui.glow.draw.GlowMood
import org.openstrap.app.ui.glow.draw.drawIcon
import org.openstrap.app.ui.glow.draw.renderToBitmap
import org.openstrap.app.ui.glow.draw.edgeLight
import org.openstrap.app.ui.theme.AppIcons
import org.openstrap.app.ui.theme.MetricColors
import org.openstrap.app.ui.theme.SportIcons
import java.time.Instant
import java.time.ZoneId

/**
 * The Start a workout widget (widgets spec 3.5), the one action widget: home screen to Ready in one tap. The usual
 * sport with its play button at every size, the next four as tiles on the Wide, this week and the usual's last on the
 * Large; while a workout records, that workout with Open. An edge card lit from the right, toward Start, in heart ink
 * and the moment's mood. Play, a tile or the widget opens Ready with that sport, All sports the sport picker.
 */
class StartWidget : LoadingWidget<StartWidget.Shown>(WidgetKind.Start) {
    override fun shown(data: WidgetData, context: Context): Shown = load(data)

    override fun sample(): Shown = Shown(WidgetSamples.start(Instant.now(), ZoneId.systemDefault()), GlowMood.Day)

    @Composable
    override fun Content(data: Shown) = StartContent(data)

    /** What the widget shows and the light it's lit in. */
    data class Shown(val model: StartWidgetModel, val mood: GlowMood)

    companion object {
        /**
         * Every workout as the workout lists read them ([Workouts.listed]), the Outdoor or Indoor side last chosen per
         * sport and whether location is on, as Ready reads them, and the workout recording then. The mood from the
         * moment then ([widgetMood]).
         */
        internal fun load(data: WidgetData): Shown {
            val read = checkNotNull(data.start) { "not read for Start" }
            val recording = (read.state as? WorkoutState.Recording)?.let { r ->
                val w = r.workout
                StartRecordingInput(w.sportType, w.start, WorkoutRecorder.activeSeconds(w, data.now.epochSecond), r.paused)
            }
            val model = StartWidgetModel.from(read.workouts.orEmpty(), read.sides, read.location, recording, data.now, data.zone)
            return Shown(model, widgetMood(data, data.usualBedtime))
        }
    }
}

/** The Start widget's receiver. */
class StartWidgetReceiver : PlacedWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StartWidget()
}

/* ------------------------------------------------------------------------------------------------ */
/* Taps                                                                                              */
/* ------------------------------------------------------------------------------------------------ */

/** Ready with [sport] (spec 4), as a launcher shortcut opens it. */
internal fun openReady(context: Context, sport: Int): Intent =
    Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_READY_SPORT, sport).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)

/** Ready on the sport picker: All sports. */
internal fun openSportPicker(context: Context): Intent =
    Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_READY_PICK, true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)

/** The live screen of the workout recording, as its notification opens it. */
internal fun openLiveWorkout(context: Context): Intent =
    Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_SHOW_WORKOUT, true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)

/* ------------------------------------------------------------------------------------------------ */
/* Layout                                                                                            */
/* ------------------------------------------------------------------------------------------------ */

/** Heart ink, as Ready's hero: the light toward Start. */
private val Ink = MetricColors.heart

/** The name in the usual row: Body 500. */
private val NameStyle = WidgetType.body.copy(fontWeight = FontWeight.Medium)

/** Open's word, black on its white pill. */
private val OpenStyle = WidgetType.body.copy(color = ColorProvider(Color.Black), fontWeight = FontWeight.Medium)

/** Back to the card's 20 dp side padding, for every row but the tile captions, which may run into it. */
private val Inset = GlanceModifier.padding(horizontal = StartLayout.CAPTION_BLEED_DP.dp)

/**
 * The widget at the size Glance lays out, lit from the right ([EdgeKind.Live]'s edge). The whole widget opens Ready
 * with the usual, or the live screen while a workout records.
 */
@Composable
private fun StartContent(data: StartWidget.Shown) {
    val m = data.model
    val context = LocalContext.current
    val open = if (m.recording != null) openLiveWorkout(context) else openReady(context, m.usual.sportType)
    // The side padding is half the card's, so the tile captions can run into it; everything else pads back ([Inset]).
    // While a workout records, the recording is the news and the live screen shows the strap: no status line.
    EdgeWidget(
        edgeLight(EdgeStatus.Usual, EdgeKind.Live), Ink, data.mood, open, BITMAP_EXTRA,
        sidePadding = WidgetSizes.PADDING_DP - StartLayout.CAPTION_BLEED_DP, showStatus = m.recording == null,
    ) { frame ->
        val rec = m.recording
        // Start has no title row, so with the strap status (spec 5) the Wide and Large get "Start a workout" above the
        // usual row, the status button at its right; the Small gets a title row too ([StatusSmallContent]).
        val top = if (rec != null || frame.bucket == WidgetSizes.Small) null
        else StartLayout.statusTop(m, frame.status, frame.bucket, frame.contentWidth, frame.contentHeight, frame.fontScale)
        when {
            rec != null && frame.bucket == WidgetSizes.Small -> Column(GlanceModifier.fillMaxWidth().defaultWeight().then(Inset)) { SmallRecording(m, rec, frame) }
            rec != null && frame.bucket == WidgetSizes.Wide -> WideRecording(m, rec, frame)
            rec != null -> LargeRecording(m, rec, frame)
            frame.bucket == WidgetSizes.Small -> Column(GlanceModifier.fillMaxWidth().defaultWeight().then(Inset)) { SmallContent(m, frame) }
            frame.bucket == WidgetSizes.Wide -> WideContent(m, frame, top)
            else -> LargeContent(m, frame, top)
        }
    }
}

/**
 * Small: the usual's tile, then its name and "Your usual" with play at the foot, as the mockup has it. When the name
 * won't fit beside play, play moves up beside a bigger tile. One line each, never wrapped. The spare height is shared above, between and below, so nothing leaves a hole.
 */
@Composable
private fun ColumnScope.SmallContent(m: StartWidgetModel, f: WidgetFrame) {
    val sport = m.usual
    f.status?.let { return StatusSmallContent(m, it, f) }
    val fit = StartLayout.small(sport, listOf(StartWidgetModel.USUAL), false, f.contentWidth, f.contentHeight, f.fontScale)
    val sz = fit.sizes
    val words: @Composable () -> Unit = {
        if (WidgetRtl) {
            FontText(fit.words.name, WidgetText.BODY_SP, Color.White, strong = true)
            fit.words.line?.let { FontText(it, WidgetText.SECONDARY_SP, RingWidget.Muted) }
        } else {
            Text(fit.words.name, style = NameStyle, maxLines = 1)
            fit.words.line?.let { Text(it, style = WidgetType.secondary, maxLines = 1) }
        }
    }
    Gap()
    if (fit.actionTop) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (WidgetRtl) {
                Action(m, sz, f)
                Spacer(GlanceModifier.defaultWeight())
                if (fit.tile) UsualTile(sport, false, sz, f.density)
                return@Row
            }
            if (fit.tile) UsualTile(sport, false, sz, f.density)
            Spacer(GlanceModifier.defaultWeight())
            Action(m, sz, f)
        }
        Gap()
        Column(GlanceModifier.fillMaxWidth(), horizontalAlignment = if (WidgetRtl) Alignment.End else Alignment.Start) { words() }
    } else {
        UsualTile(sport, false, sz, f.density)
        Gap()
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (WidgetRtl) {
                Action(m, sz, f)
                Spacer(GlanceModifier.width(StartLayout.SMALL_GAP_DP.dp))
                Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.End) { words() }
                return@Row
            }
            Column(GlanceModifier.defaultWeight()) { words() }
            Spacer(GlanceModifier.width(StartLayout.SMALL_GAP_DP.dp))
            Action(m, sz, f)
        }
    }
    Gap()
}

/**
 * Small with the strap status (spec 5), as the other widgets' Smalls: "Start a workout" (or "Start") with the status
 * button at the top right, then the usual's tile with play right beside it, then the name over "Your usual". Half a
 * gap above and below, a gap between.
 */
@Composable
private fun ColumnScope.StatusSmallContent(m: StartWidgetModel, line: StatusLine, f: WidgetFrame) {
    val fit = StartLayout.statusSmall(m.usual, line, f.contentWidth, f.contentHeight, f.fontScale)
    val edge = fit.spread.edge(f.drawContentHeight)
    Spacer(GlanceModifier.height(edge.dp))
    TopRowView(fit.title.orEmpty(), null, fit.top, f, edge)
    Gap()
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        UsualTile(m.usual, false, fit.sizes, f.density)
        Spacer(GlanceModifier.width(StartLayout.STATUS_PLAY_GAP_DP.dp))
        Action(m, fit.sizes, f)
    }
    Gap()
    Column(GlanceModifier.fillMaxWidth()) {
        Text(fit.words.name, style = NameStyle, maxLines = 1)
        fit.words.line?.let { Text(it, style = WidgetType.secondary, maxLines = 1) }
    }
    Spacer(GlanceModifier.height(edge.dp))
}

/**
 * Wide: the usual row over the tiles, at the largest sizes that keep four sports, the spare height shared above,
 * between and below.
 */
@Composable
private fun ColumnScope.WideContent(m: StartWidgetModel, f: WidgetFrame, top: TopRow?) {
    val b = StartLayout.wide(m, f.contentWidth, f.contentHeight, f.fontScale, top?.height ?: 0f)
    if (top != null) {
        // The status title row (spec 5); the gap above it fixed at its share so the card knows where the button is.
        val gap = b.gap(f.drawContentHeight)
        Spacer(GlanceModifier.height(gap.dp))
        StatusTitle(top, f, gap)
    }
    Gap()
    UsualRow(m, b, f)
    b.tiles?.let {
        Gap()
        TileRow(it, f)
    }
    Gap()
}

/**
 * Large: the Wide, a hairline, then This week and the usual sport's last, the spare height shared between them all.
 */
@Composable
private fun ColumnScope.LargeContent(m: StartWidgetModel, f: WidgetFrame, top: TopRow?) {
    val b = StartLayout.large(m, f.contentWidth, f.contentHeight, f.fontScale, top?.height ?: 0f)
    // Half a gap above and below, at the cell's real height: the padding already frames the block.
    val edge = b.edgeGap(f.drawHeight - 2 * WidgetSizes.PADDING_DP)
    Spacer(GlanceModifier.height(edge.dp))
    if (top != null) {
        StatusTitle(top, f, edge)
        Gap()
    }
    UsualRow(m, b, f)
    Gap()
    b.tiles?.let {
        TileRow(it, f)
        Gap()
    }
    Hairline()
    Gap()
    b.figures?.let { Figures(m, it) }
    Spacer(GlanceModifier.height(edge.dp))
}

/** "Start a workout" with the strap status button and its words at the right (spec 5), [above] dp under the content's top. */
@Composable
private fun StatusTitle(top: TopRow, f: WidgetFrame, above: Float) {
    Column(GlanceModifier.fillMaxWidth().then(Inset)) { TopRowView(StartWidgetModel.TITLE, null, top, f, above) }
}

/**
 * The usual's tile in its hue, its name over "Your usual · Tuesday, 5.2 km" (the location mark when GPS is on), and the
 * light Start pill; or the workout recording.
 */
@Composable
private fun UsualRow(m: StartWidgetModel, b: StartLayout.Block, f: WidgetFrame) {
    val context = LocalContext.current
    val sport = m.usual
    val words = b.row.words
    val pill = if (m.recording == null) startPillWidth(context, StartWidgetModel.START) else 0f
    val room = (f.contentWidth - b.sizes.tile - 2 * StartLayout.ROW_GAP_DP - (if (pill > 0f) pill else b.sizes.action(m.recording != null, f.fontScale)))
        .coerceAtLeast(48f)
    val name = if (fontWidth(context, sport.name, NAME_SP, strong = true) <= room) sport.name else words.name
    val last = m.lastLine.takeIf { m.recording == null && it != StartWidgetModel.NONE_YET }
    val markW = if (words.mark) StartLayout.MARK_DP + StartLayout.MARK_GAP_DP else 0f
    val line = words.line?.let { l ->
        last?.let { "$l · $it" }?.takeIf { fontWidth(context, it, LINE_SP) + markW <= room } ?: l
    }
    val text: @Composable () -> Unit = {
        Column(horizontalAlignment = if (WidgetRtl) Alignment.End else Alignment.Start) {
            FontText(name, NAME_SP, Flat.Ink, strong = true, maxWidthDp = room)
            line?.let { l ->
                Spacer(GlanceModifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val mark: @Composable () -> Unit = {
                        if (words.mark) Image(
                            ImageProvider(iconBitmap(SportIcons.Location, Flat.Muted, StartLayout.MARK_DP, f.density)),
                            contentDescription = null,
                            modifier = GlanceModifier.size(StartLayout.MARK_DP.dp),
                            contentScale = ContentScale.FillBounds,
                        )
                    }
                    if (WidgetRtl) {
                        mark()
                        if (words.mark) Spacer(GlanceModifier.width(StartLayout.MARK_GAP_DP.dp))
                        FontText(l, LINE_SP, Flat.Muted, maxWidthDp = room - markW)
                    } else {
                        FontText(l, LINE_SP, Flat.Muted, maxWidthDp = room - markW)
                        if (words.mark) Spacer(GlanceModifier.width(StartLayout.MARK_GAP_DP.dp))
                        mark()
                    }
                }
            }
        }
    }
    Row(GlanceModifier.fillMaxWidth().then(Inset), verticalAlignment = Alignment.CenterVertically) {
        if (WidgetRtl) {
            Action(m, b.sizes, f, pill = true)
            Spacer(GlanceModifier.width(StartLayout.ROW_GAP_DP.dp))
            Spacer(GlanceModifier.defaultWeight())
            text()
            Spacer(GlanceModifier.width(StartLayout.ROW_GAP_DP.dp))
            UsualTile(sport, false, b.sizes, f.density)
        } else {
            UsualTile(sport, false, b.sizes, f.density)
            Spacer(GlanceModifier.width(StartLayout.ROW_GAP_DP.dp))
            text()
            Spacer(GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(StartLayout.ROW_GAP_DP.dp))
            Action(m, b.sizes, f, pill = true)
        }
    }
}

/** The usual row's name and line, sp. */
private const val NAME_SP = 15f
private const val LINE_SP = 11f

/* ------------------------------------------------------------------------------------------------ */
/* Recording                                                                                         */
/* ------------------------------------------------------------------------------------------------ */

/**
 * Small while recording: the sport's tile and Open in the top row, then the live timer, the sport's name and, room
 * allowing, "Since 11:58" ("Paused" while paused, which always keeps its line). The spare height shared above, between and below.
 */
@Composable
private fun ColumnScope.SmallRecording(m: StartWidgetModel, r: StartRecording, f: WidgetFrame) {
    val fit = StartLayout.smallRecording(r, f.contentWidth, f.contentHeight, f.fontScale)
    Gap()
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (fit.tile >= StartLayout.MIN_TILE_DP) UsualTile(r.sport, true, StartLayout.Sizes(fit.tile, fit.open, 0f), f.density)
        Spacer(GlanceModifier.defaultWeight())
        Action(m, fit.sizes, f)
    }
    Gap()
    Column(GlanceModifier.fillMaxWidth()) {
        Timer(r, fit.timerSp)
        Text(fit.name, style = NameStyle, maxLines = 1)
        if (fit.since == StartLayout.SincePlace.Under) Text(if (r.paused) r.status else r.since, style = WidgetType.secondary, maxLines = 1)
    }
    Gap()
}

/** Wide while recording: the sport's row with "Recording" and Open, then the timer as the hero. */
@Composable
private fun ColumnScope.WideRecording(m: StartWidgetModel, r: StartRecording, f: WidgetFrame) {
    val fit = StartLayout.wideRecording(r, f.contentWidth, f.contentHeight, f.fontScale)
    Gap()
    RecordingRow(m, r, fit, f)
    Gap()
    TimerRow(r, fit)
    Gap()
}

/** Large while recording: the Wide's, then the hairline and the week's figures, secondary to the timer. */
@Composable
private fun ColumnScope.LargeRecording(m: StartWidgetModel, r: StartRecording, f: WidgetFrame) {
    val fit = StartLayout.largeRecording(r, m, f.contentWidth, f.contentHeight, f.fontScale)
    val edge = fit.edgeGap(f.drawHeight - 2 * WidgetSizes.PADDING_DP)
    Spacer(GlanceModifier.height(edge.dp))
    RecordingRow(m, r, fit, f)
    Gap()
    TimerRow(r, fit)
    Gap()
    Hairline()
    Gap()
    fit.figures?.let { Figures(m, it) }
    Spacer(GlanceModifier.height(edge.dp))
}

/** The sport's tile, its name over the red dot and "Recording" (white and "Paused" while paused), and Open. */
@Composable
private fun RecordingRow(m: StartWidgetModel, r: StartRecording, fit: StartLayout.Recording, f: WidgetFrame) {
    Row(GlanceModifier.fillMaxWidth().then(Inset), verticalAlignment = Alignment.CenterVertically) {
        UsualTile(r.sport, true, fit.sizes, f.density)
        Spacer(GlanceModifier.width(StartLayout.ROW_GAP_DP.dp))
        Column(GlanceModifier.defaultWeight()) {
            Text(fit.name, style = NameStyle, maxLines = 1)
            if (fit.status) Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    ImageProvider(dotBitmap(if (r.paused) Color.White.copy(alpha = 0.5f) else Ink, f.density)),
                    contentDescription = null,
                    modifier = GlanceModifier.size(StartLayout.DOT_DP.dp),
                    contentScale = ContentScale.FillBounds,
                )
                Spacer(GlanceModifier.width(StartLayout.DOT_GAP_DP.dp))
                Text(r.status, style = WidgetType.secondary, maxLines = 1)
            }
        }
        Spacer(GlanceModifier.width(StartLayout.ROW_GAP_DP.dp))
        Action(m, fit.sizes, f)
    }
}

/** The timer, with "Since 11:58" beside it (on its baseline side) or under it, where the layout found room. */
@Composable
private fun TimerRow(r: StartRecording, fit: StartLayout.Recording) {
    when (fit.since) {
        StartLayout.SincePlace.Beside -> Row(GlanceModifier.fillMaxWidth().then(Inset), verticalAlignment = Alignment.Bottom) {
            Timer(r, fit.timerSp)
            Spacer(GlanceModifier.width(StartLayout.SINCE_GAP_DP.dp))
            Text(r.since, style = WidgetType.secondary, maxLines = 1)
        }
        StartLayout.SincePlace.Under -> Column(GlanceModifier.fillMaxWidth().then(Inset)) {
            Timer(r, fit.timerSp)
            Text(r.since, style = WidgetType.secondary, maxLines = 1)
        }
        StartLayout.SincePlace.None -> Box(GlanceModifier.fillMaxWidth().then(Inset)) { Timer(r, fit.timerSp) }
    }
}

/**
 * The live timer: a RemoteViews Chronometer, which ticks on its own with no widget updates, h:mm:ss or mm:ss, at
 * [sp] (so the system font scales it). Its base puts the workout's active time at now; paused, it stands still.
 */
@Composable
private fun Timer(r: StartRecording, sp: Float) {
    val context = LocalContext.current
    val views = RemoteViews(context.packageName, R.layout.widget_chronometer).apply {
        val base = StartRecording.chronometerBase(SystemClock.elapsedRealtime(), System.currentTimeMillis(), r)
        setChronometer(R.id.widget_chronometer, base, null, !r.paused)
        setTextViewTextSize(R.id.widget_chronometer, TypedValue.COMPLEX_UNIT_SP, sp)
    }
    AndroidRemoteViews(views)
}

/** The Large's hairline, padded back to 20 dp outside the line: a background would fill a padding of its own. */
@Composable
private fun Hairline() {
    Box(GlanceModifier.fillMaxWidth().then(Inset)) {
        Box(GlanceModifier.fillMaxWidth().height(1.dp).background(ColorProvider(Flat.Hairline))) {}
    }
}

/**
 * Play, light with a dark triangle (the Wide's and Large's light Start pill when [pill]), opening Ready with the usual;
 * or Open while a workout records.
 */
@Composable
private fun Action(m: StartWidgetModel, sz: StartLayout.Sizes, f: WidgetFrame, pill: Boolean = false) {
    val context = LocalContext.current
    if (m.recording != null) {
        val w = StartLayout.openWidth(f.fontScale)
        Box(
            GlanceModifier.size(w.dp, sz.play.dp)
                .background(ImageProvider(pillBitmap(w, sz.play, f.density)), ContentScale.FillBounds)
                .clickable(actionStartActivity(openLiveWorkout(context))),
            contentAlignment = Alignment.Center,
        ) { Text(StartWidgetModel.OPEN, style = OpenStyle, maxLines = 1) }
        return
    }
    if (pill) {
        val word = StartWidgetModel.START
        val w = startPillWidth(context, word)
        val h = minOf(sz.play, PILL_DP)
        Image(
            ImageProvider(startPill(context, word, w, h, f.density)),
            contentDescription = m.usual.action,
            modifier = GlanceModifier.size(w.dp, h.dp).clickable(actionStartActivity(openReady(context, m.usual.sportType))),
            contentScale = ContentScale.FillBounds,
        )
        return
    }
    Image(
        ImageProvider(playBitmap(sz, f.density)),
        contentDescription = m.usual.action,
        modifier = GlanceModifier.size(sz.play.dp).clickable(actionStartActivity(openReady(context, m.usual.sportType))),
        contentScale = ContentScale.FillBounds,
    )
}

/** The usual's tile at [sz]. A tap starts it too, or opens the workout recording. */
@Composable
private fun UsualTile(sport: StartSport, recording: Boolean, sz: StartLayout.Sizes, density: Float) {
    val context = LocalContext.current
    val tap = if (recording) openLiveWorkout(context) else openReady(context, sport.sportType)
    Image(
        ImageProvider(tileBitmap(SportIcons.of(sport.shownType), sz.tile, sz.tileCorner, sz.icon, density, USUAL_HUE.copy(alpha = 0.12f), USUAL_HUE)),
        contentDescription = null,
        modifier = GlanceModifier.size(sz.tile.dp).clickable(actionStartActivity(tap)),
        contentScale = ContentScale.FillBounds,
    )
}

/**
 * The next sports and All sports as flat tiles side by side, each its name in the middle, as wide as the others, a
 * tap opening Ready with that sport (All sports the sport picker). At most nine children in the row (Glance drops a
 * row's children past ten).
 */
@Composable
private fun TileRow(tiles: StartLayout.Tiles, f: WidgetFrame) {
    val context = LocalContext.current
    val opens = tiles.sports.map { openReady(context, it.sportType) } + openSportPicker(context)
    val actions = tiles.sports.map { it.action } + StartWidgetModel.ALL_SPORTS_ACTION
    val captions = tiles.captions
    val n = captions.size
    val h = minOf(tiles.height, TILE_ROW_DP)
    val w = ((f.contentWidth - (n - 1) * TILE_GAP_DP) / n.coerceAtLeast(1)).coerceAtLeast(24f)
    val order = (0 until n).let { if (WidgetRtl) it.reversed() else it.toList() }
    Row(GlanceModifier.fillMaxWidth().then(Inset)) {
        order.forEachIndexed { k, i ->
            if (k > 0) Spacer(GlanceModifier.width(TILE_GAP_DP.dp))
            Box(
                GlanceModifier.defaultWeight().height(h.dp).cornerRadius(TILE_RADIUS_DP.dp).background(ColorProvider(Flat.Tile))
                    .clickable(actionStartActivity(opens[i])).semantics { contentDescription = actions[i] },
                contentAlignment = Alignment.Center,
            ) { FontText(captions[i], TILE_SP, Flat.Label, maxWidthDp = w - 8f) }
        }
    }
}

/** The next sports' tiles: their height at most, the gap between them, their corner, their names' size. */
private const val TILE_ROW_DP = 40f
private const val TILE_GAP_DP = 8f
private const val TILE_RADIUS_DP = 13f
private const val TILE_SP = 11.5f

/** The Start pill's height at most, dp. */
private const val PILL_DP = 44f

/** The usual sport's tile: Steps' blue, its icon in it on the hue at 12%. */
private val USUAL_HUE = Flat.Steps

/** This week and the usual's last: side by side, Caption over Body, or a row each when a value won't fit half. */
@Composable
private fun Figures(m: StartWidgetModel, fit: StartLayout.Figures) {
    when (fit.layout) {
        StartLayout.FigureLayout.Side -> Row(GlanceModifier.fillMaxWidth().then(Inset)) {
            FigureCell(StartWidgetModel.THIS_WEEK, m.weekLine, GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(StartLayout.FIGURE_GAP_DP.dp))
            FigureCell(m.lastLabel, m.lastLine, GlanceModifier.defaultWeight())
        }
        StartLayout.FigureLayout.Rows -> Column(GlanceModifier.fillMaxWidth().then(Inset)) {
            FigureRow(StartWidgetModel.THIS_WEEK, m.weekLine)
            Spacer(GlanceModifier.height(StartLayout.FIGURE_ROW_GAP_DP.dp))
            FigureRow(m.lastLabel, m.lastLine)
        }
        StartLayout.FigureLayout.Stacked -> Column(GlanceModifier.fillMaxWidth().then(Inset)) {
            FigureCell(StartWidgetModel.THIS_WEEK, m.weekLine, GlanceModifier.fillMaxWidth())
            Spacer(GlanceModifier.height(StartLayout.FIGURE_ROW_GAP_DP.dp))
            FigureCell(m.lastLabel, m.lastLine, GlanceModifier.fillMaxWidth())
        }
    }
}

/** A figure as a row: its Caption on the left, the value on the right. */
@Composable
private fun FigureRow(label: String, value: String) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = WidgetType.caption, maxLines = 1)
        Spacer(GlanceModifier.defaultWeight())
        Text(value, style = WidgetType.body, maxLines = 1)
    }
}

/* ------------------------------------------------------------------------------------------------ */
/* Bitmaps                                                                                           */
/* ------------------------------------------------------------------------------------------------ */

/** Room for the tiles, play and the mark beside the backgrounds, in the bitmap budget. */
private const val BITMAP_EXTRA = 1.3

/**
 * A sport's tile [sizeDp] square: [background] (the flat tile by default) with [cornerDp] corners, the icon in [ink] at
 * [iconDp] in the middle.
 */
internal fun tileBitmap(
    icon: ImageVector, sizeDp: Float, cornerDp: Float, iconDp: Float, density: Float,
    background: Color = RingWidget.Card, ink: Color = Color.White,
): Bitmap {
    val s = sizeDp * density
    val r = cornerDp * density
    val i = iconDp * density
    return renderToBitmap(s, s) { c ->
        c.drawRoundRect(0f, 0f, s, s, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = background.toArgb() })
        drawIcon(c, icon, ink, (s - i) / 2, (s - i) / 2, i)
    }
}

/** The play button at [sz]: Energy's hue with the dark play triangle. */
private fun playBitmap(sz: StartLayout.Sizes, density: Float): Bitmap = playBitmap(sz.play, sz.playIcon, density)

/**
 * The play button [sizeDp] across with its triangle [iconDp]: the flat look's one main call to action, a light circle
 * with the play icon in dark ink, as the Start pill.
 */
internal fun playBitmap(sizeDp: Float, iconDp: Float, density: Float): Bitmap {
    val s = sizeDp * density
    val i = iconDp * density
    return renderToBitmap(s, s) { c ->
        c.drawCircle(s / 2, s / 2, s / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Flat.Ink.toArgb() })
        drawIcon(c, AppIcons.PlayFill, Flat.Dark, (s - i) / 2, (s - i) / 2, i)
    }
}

/** Open's white pill, [w] by [h] dp, fully round. */
internal fun pillBitmap(w: Float, h: Float, density: Float): Bitmap {
    val pw = w * density
    val ph = h * density
    return renderToBitmap(pw, ph) { c ->
        c.drawRoundRect(0f, 0f, pw, ph, ph / 2, ph / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Flat.Ink.toArgb() })
    }
}

/** The recording dot, [color], [StartLayout.DOT_DP] across. */
internal fun dotBitmap(color: Color, density: Float): Bitmap {
    val s = StartLayout.DOT_DP * density
    return renderToBitmap(s, s) { c -> c.drawCircle(s / 2, s / 2, s / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() }) }
}
