package dev.roelstevens.rsvp

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.res.Configuration
import android.graphics.Insets
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout

/** The room between the drawn widget and the status or navigation bar, in dp. */
private const val WIDGET_GAP = 8

/** The size in dp that the drawing takes when the home screen told none. */
private const val UNKNOWN_WIDTH_DP = 250
private const val UNKNOWN_HEIGHT_DP = 300

/**
 * The Edit screen as the app screen opens it. There is no home screen behind it, so it shows the wallpaper and
 * draws the widget itself on it, at its size, in the room the panel leaves free. Each drawing of the widget
 * shows here too. The drawing is only to look at: it takes no tap, and TalkBack skips it.
 */
class AppEditActivity : EditActivity() {

    private var area: FrameLayout? = null
    private var drawing: AppWidgetHostView? = null

    override fun onResume() {
        // Before the screen asks for a drawing, which it does as it comes to the front
        CalendarWidgetProvider.onDrawn = { id, views ->
            if (id == widgetId) runOnUiThread { drawing?.updateAppWidget(views) }
        }
        super.onResume()
    }

    override fun onPause() {
        CalendarWidgetProvider.onDrawn = null
        super.onPause()
    }

    override fun behindPanel(root: FrameLayout) {
        val info = widgets.getAppWidgetInfo(widgetId) ?: return
        val view = AppWidgetHostView(this).apply {
            setAppWidget(widgetId, info)
            // As on the home screen, which keeps its own room around a widget
            setPadding(0, 0, 0, 0)
        }
        val (width, height) = widgetSizeDp(widgets.getAppWidgetOptions(widgetId))
        // Takes the taps on the drawing, so that they open nothing
        val cover = object : FrameLayout(this) {
            override fun onInterceptTouchEvent(event: MotionEvent) = true
        }
        cover.isClickable = true
        cover.isFocusable = false
        cover.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        cover.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        cover.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        cover.layoutParams = FrameLayout.LayoutParams(dp(width), dp(height), Gravity.CENTER_HORIZONTAL)
        drawing = view
        area = FrameLayout(this).also {
            it.addView(cover)
            root.addView(it, 0)
        }
    }

    override fun panelPlaced(atTop: Boolean, height: Int, bars: Insets) {
        val free = area ?: return
        free.layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply {
            topMargin = if (atTop) height else bars.top + dp(WIDGET_GAP)
            bottomMargin = if (atTop) bars.bottom + dp(WIDGET_GAP) else height
        }
        // Against the far side from the panel: a widget that is too tall goes under the panel
        val cover = free.getChildAt(0)
        cover.layoutParams = (cover.layoutParams as FrameLayout.LayoutParams).apply {
            gravity = Gravity.CENTER_HORIZONTAL or if (atTop) Gravity.BOTTOM else Gravity.TOP
        }
    }

    /** Returns the widget's width and height in dp, as the screen is held now. */
    private fun widgetSizeDp(options: Bundle): Pair<Int, Int> {
        val upright = resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val width = options.getInt(
            if (upright) AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH,
        )
        val height = options.getInt(
            if (upright) AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,
        )
        return (width.takeIf { it > 0 } ?: UNKNOWN_WIDTH_DP) to (height.takeIf { it > 0 } ?: UNKNOWN_HEIGHT_DP)
    }
}
