package org.openstrap.app.widget

import androidx.compose.ui.graphics.Color

/*
 * The rings theme's widget colours and flat card, which Start and Moment still wear. The metric widgets and the
 * summary wear the fill look ([FillContent]).
 */

/** The rings theme's widget colours, now the flat look's ([Flat]). Widgets stay dark whatever the app's theme. */
internal object RingWidget {
    /** Tiles and the status button inside the card: the flat look's tile. */
    val Card = Flat.Tile

    /** Secondary text. */
    val Muted = Flat.Muted

    /** Dark ink, on a hue. */
    val Ink = Flat.Dark

    /** The metric hues. */
    val Energy = Flat.Energy
    val Recovery = Flat.Recovery
    val Sleep = Flat.Sleep
    val SleepText = Flat.SleepPill
    val Steps = Flat.Steps

    /** The ring's stroke as a share of its diameter (the mockup's 13 in 100) and its track's alpha. */
    const val STROKE = 0.13f
    const val TRACK_ALPHA = 0.30f

    /** The title's sizes, largest first, and the word under it. */
    val TITLE_SIZES = listOf(15f, 13f, 12f)
    const val WORD_SP = 12f
    const val LINE_LABEL_SP = 12f
    const val LINE_VALUE_SP = 13f
    const val LINE_GAP_DP = 6f
    const val RING_GAP_DP = 12f
    const val BELOW_GAP_DP = 10f
    const val MIN_RING_DP = 48f
    const val MAX_RING_DP = 140f
}

/** A figure: a [label] in grey with its [value] at the far end, or the label alone; [dot] marks it (unused by the fill look). */
internal data class RingLine(val label: String, val value: String? = null, val dot: Color? = null)
