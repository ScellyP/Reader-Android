package com.scell.novelreader.redesign.data

/** One paragraph's vertical extent, in the same coordinates as the visible pane (top of the pane = [paneTop]). */
class Span(val top: Float, val bottom: Float)

/**
 * Smart scroll (computeSmartScrollPx in assets/reader.js): instead of moving a fixed number of lines, find the
 * paragraph that is cut off at the edge of the screen and scroll just far enough to bring it fully into view,
 * so a tap never leaves you in the middle of a sentence. Returns null when nothing is cut off at that edge
 * (the caller then scrolls the fixed distance).
 */
object SmartScroll {
    /** Tolerance so a paragraph that is already aligned (or off by a rounding amount) is not "cut off". */
    const val EPSILON = 4f

    /**
     * @param spans every paragraph, top to bottom
     * @return pixels to scroll: positive = down, negative = up
     */
    fun delta(spans: List<Span>, paneTop: Float, paneBottom: Float, scrollingDown: Boolean): Float? {
        if (spans.isEmpty()) return null
        if (scrollingDown) {
            // The paragraph straddling the bottom edge. The last match wins (a paragraph taller than the screen
            // could otherwise match earlier ones too). It is moved up until its top reaches the top of the pane.
            var target: Span? = null
            for (p in spans) if (p.top < paneBottom - EPSILON && p.bottom > paneBottom + EPSILON) target = p
            return target?.let { it.top - paneTop }
        }
        // The paragraph straddling the top edge (the first match), scrolled up until its bottom reaches the bottom of the pane.
        val target = spans.firstOrNull { it.top < paneTop - EPSILON && it.bottom > paneTop + EPSILON } ?: return null
        return target.bottom - paneBottom
    }
}
