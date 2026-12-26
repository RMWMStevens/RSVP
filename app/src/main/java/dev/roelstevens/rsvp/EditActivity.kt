package dev.roelstevens.rsvp

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Insets
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.format.DateFormat
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Space
import android.widget.Switch
import android.widget.TextView
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private const val TAB = "tab"
private const val TOP = "top"
private const val TALL = "tall"
private const val SHOWN_LABEL = "shownLabel"

/** The share of the screen's height that the panel takes, at normal and at large text. */
private const val PANEL_SHARE = 0.54f
private const val PANEL_SHARE_LARGE = 0.62f
/** The share when the handle has pulled the panel up. */
private const val PANEL_SHARE_TALL = 0.91f

/** From this text size on, and on a screen lower than this, all under the top bar scrolls. */
private const val LARGE_TEXT = 1.5f
private const val SHORT_SCREEN_DP = 600

private enum class Tab(val title: Int) { CALENDARS(R.string.calendars), LOOK(R.string.tab_look), EVENTS(R.string.tab_events) }

/**
 * The Edit screen of one widget: a panel over the home screen, so that the widget itself shows what each
 * change does. Every change is saved and drawn at once. The home screen opens it from the widget's menu; the
 * widget's "Tap to pick your calendars" and the app screen's step 4 open it too.
 */
class EditActivity : Activity() {

    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private val store by lazy { SettingsStore(preferences(this)) }
    private val widgets by lazy { getSystemService(AppWidgetManager::class.java) }
    private val access = AccessRequest(this)
    private val zone = ZoneId.systemDefault()

    /** What the phone's storage held when the screen came to the front. */
    private var data = CalendarData(false, null, null)

    private var tab = Tab.CALENDARS
    private var atTop = false
    private var tall = false

    private var bars: Insets = Insets.NONE
    private var dialog: AlertDialog? = null
    /** The dialogs of a held label, which open over [dialog]. */
    private var holdDialog: AlertDialog? = null
    private var shownChoices: List<String> = emptyList()
    /**
     * The label picked under Show, which the boxes under Calendars stand for; null for all. The screen keeps it
     * also when no calendar has it anymore, though the widget then shows all.
     */
    private var shownLabel: String? = null
    /** Each calendar's box under Calendars. */
    private val calendarBoxes = mutableMapOf<PhoneCalendar, CheckBox>()

    /** While the handle is dragged: the panel's height, and where the drag started. */
    private var dragHeight: Int? = null
    private var dragFrom = 0f
    private var dragStartHeight = 0

    private lateinit var panel: LinearLayout
    private lateinit var handle: ImageButton
    private lateinit var move: ImageButton
    private lateinit var showRow: FlowLayout
    /** The (i) of Show, whose text quotes the name of "all". */
    private lateinit var showInfo: InfoButton
    private lateinit var result: View
    private lateinit var body: LinearLayout
    private val tabs = mutableListOf<Button>()

    private val isToday by lazy {
        widgetId in widgets.getAppWidgetIds(ComponentName(this, TodayWidgetProvider::class.java))
    }
    private val settings get() = store.settings(widgetId)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId !in placed()) {
            finish()
            return
        }
        // Also when Back closes the screen: the widget stays
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        savedInstanceState?.let {
            tab = Tab.entries[it.getInt(TAB)]
            atTop = it.getBoolean(TOP)
            tall = it.getBoolean(TALL)
            shownLabel = it.getString(SHOWN_LABEL)
        }
        // Up to Android 14 a window stays clear of the system bars unless asked; from 15 it never does
        @Suppress("DEPRECATION")
        window.setDecorFitsSystemWindows(false)
        setContentView(screen())
    }

    override fun onResume() {
        super.onResume()
        // Removed while the screen was away
        if (widgetId !in placed()) {
            finish()
            return
        }
        data = CalendarWidgetProvider.read(this, System.currentTimeMillis(), zone, MAX_DAYS)
        val filter = filter()
        shownLabel = filter.shown ?: shownLabel?.takeIf { it !in filter.choices }
        showChoices()
        showTab()
        // Every widget: access that was just given here is for all of them, and nothing else tells them
        CalendarWidgetProvider.redrawLater(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(TAB, tab.ordinal)
        outState.putBoolean(TOP, atTop)
        outState.putBoolean(TALL, tall)
        outState.putString(SHOWN_LABEL, shownLabel)
    }

    override fun onDestroy() {
        holdDialog?.dismiss()
        dialog?.dismiss()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        access.answered(requestCode, grantResults)
    }

    private fun placed(): List<Int> = CalendarWidgetProvider.placed(this, widgets).toList()

    // The screen

    private fun screen(): View {
        val large = resources.configuration.fontScale >= LARGE_TEXT
        panel = column().apply {
            // A tap on the panel must not close the screen
            isClickable = true
            // Clickable would make it a keyboard stop that does nothing
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        panel.addView(topBar())
        val fixed = column()
        // Its text comes with the choices, as it quotes the name of "all"
        showInfo = InfoButton(this, getString(R.string.show), "")
        fixed.addView(infoRow(heading(getString(R.string.show), 16f), showInfo))
        fixed.addView(showInfo.box, panelBoxParams())
        showRow = choiceRow()
        fixed.addView(showRow)
        fixed.addView(softText(getString(R.string.hold_hint)))
        // No visible line says what a change did. TalkBack still reads each change: a 1 dp view with only a
        // content description, the trick `widget_body.xml` has for the date. IMPORTANT_FOR_ACCESSIBILITY_YES,
        // because under AUTO the first non-empty description switches the view to YES and sends a subtree
        // event, not a content-description event (AOSP View.setContentDescription)
        result = View(this).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            layoutParams = LinearLayout.LayoutParams(dp(1), dp(1))
        }
        fixed.addView(result)
        fixed.addView(tabBar(large))
        fixed.addView(View(this).apply { setBackgroundColor(colour(R.attr.editOutline)) }, LinearLayout.LayoutParams(MATCH_PARENT, dp(1)))

        body = column().apply { setPadding(0, dp(4), 0, dp(16)) }
        val rest = LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)
        // With large text, and with the phone on its side, the fixed part leaves the tab almost no height
        if (large || resources.configuration.screenHeightDp < SHORT_SCREEN_DP) {
            val both = column()
            both.addView(fixed)
            both.addView(body)
            panel.addView(ScrollView(this).apply { addView(both) }, rest)
        } else {
            panel.addView(fixed)
            panel.addView(ScrollView(this).apply { addView(body) }, rest)
        }

        val root = FrameLayout(this)
        root.addView(panel)
        root.setOnClickListener { finish() }
        // Clickable would make the whole screen a keyboard stop, where Enter closes it. Back and Done do that
        root.isFocusable = false
        root.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        root.setOnApplyWindowInsetsListener { _, insets ->
            bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            placePanel()
            insets
        }
        handle = panelHandle()
        placeHandle()
        placePanel()
        return root
    }

    /** The layout params of an (i) box in the panel: full width, with the room the mockup gives it. */
    private fun panelBoxParams() = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
        topMargin = dp(4)
        bottomMargin = dp(6)
    }

    /** Puts the panel at the bottom or the top of the screen, clear of the system bars. */
    private fun placePanel() {
        val height = dragHeight ?: panelHeight(tall)
        panel.layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, height, if (atTop) Gravity.TOP else Gravity.BOTTOM)
        panel.setBackgroundResource(if (atTop) R.drawable.edit_panel_top else R.drawable.edit_panel)
        panel.setPadding(
            dp(16) + bars.left,
            dp(8) + if (atTop) bars.top else 0,
            dp(16) + bars.right,
            if (atTop) dp(8) else bars.bottom,
        )
        move.contentDescription = getString(if (atTop) R.string.move_bottom else R.string.move_top)
        handle.contentDescription = getString(if (tall) R.string.panel_shorter else R.string.panel_taller)
        // The panel is always dark, so the system bars take light icons in both phone themes.
        // Null until the panel is in the window: the insets call this again then
        panel.windowInsetsController?.setSystemBarsAppearance(
            0,
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
        )
    }

    /** The panel's height in pixels, low or pulled up, clear of the system bars. */
    private fun panelHeight(pulledUp: Boolean): Int {
        val share = when {
            pulledUp -> PANEL_SHARE_TALL
            resources.configuration.fontScale >= LARGE_TEXT -> PANEL_SHARE_LARGE
            else -> PANEL_SHARE
        }
        val height = (resources.displayMetrics.heightPixels * share).toInt() + if (atTop) bars.top else bars.bottom
        // A share of the height can reach under the bar on the other side on a short screen; stay clear of it
        return height.coerceAtMost(
            windowManager.currentWindowMetrics.bounds.height() - if (atTop) bars.bottom else bars.top
        )
    }

    /**
     * The handle that pulls the panel up and lets it down again: a short line in a 44 dp touch area. A tap
     * toggles, a drag follows the finger and snaps to low or pulled up when it is let go.
     */
    private fun panelHandle(): ImageButton {
        return ImageButton(this).apply {
            // The line is the image, at its own size; the button gives TalkBack the role
            scaleType = ImageView.ScaleType.CENTER
            setImageDrawable(GradientDrawable().apply {
                cornerRadius = dp(2).toFloat()
                setColor(colour(R.attr.editTextSoft))
                setSize(dp(40), dp(4))
            })
            background = null
            setOnClickListener {
                tall = !tall
                placePanel()
            }
            setOnTouchListener { view, event ->
                // A tap goes through performClick, so that TalkBack's tap does the same; a drag does not
                if (event.actionMasked == MotionEvent.ACTION_UP && dragHeight == null) view.performClick()
                else dragHandle(event)
                true
            }
        }
    }

    /** Puts the handle at the panel's upper edge at the bottom of the screen, at its lower edge at the top. */
    private fun placeHandle() {
        panel.removeView(handle)
        val params = LinearLayout.LayoutParams(dp(96), dp(44))
        params.gravity = Gravity.CENTER_HORIZONTAL
        // Overlaps the next view by 14 dp, as in the mockup, so it costs 30 dp of the panel. At the bottom
        // that view is the top bar, with no button in the middle; at the top the handle lies over the list
        // and takes the touch
        if (atTop) {
            params.topMargin = -dp(14)
            panel.addView(handle, params)
        } else {
            params.bottomMargin = -dp(14)
            panel.addView(handle, 0, params)
        }
    }

    /** Lets the handle follow the finger while it is dragged, and snaps to the nearer height when it is let go. */
    private fun dragHandle(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragFrom = event.rawY
                dragStartHeight = panel.height
            }
            MotionEvent.ACTION_MOVE -> {
                val moved = event.rawY - dragFrom
                if (dragHeight == null && abs(moved) < dp(8).toFloat()) return
                // At the bottom the panel grows when the finger goes up, at the top when it goes down
                val grown = if (atTop) moved else -moved
                dragHeight = (dragStartHeight + grown).toInt()
                    .coerceIn(panelHeight(false), panelHeight(true))
                placePanel()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragHeight?.let { tall = it > (panelHeight(false) + panelHeight(true)) / 2 }
                dragHeight = null
                placePanel()
            }
        }
    }

    private fun topBar(): View {
        val bar = row()
        val name = widgetNames().getValue(widgetId)
        // What TalkBack calls the screen: the theme shows no title bar
        title = name
        bar.addView(heading(name, 18f), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        move = ImageButton(this).apply {
            setImageResource(R.drawable.move_panel)
            imageTintList = ColorStateList.valueOf(colour(R.attr.editAccent))
            background = selectable(android.R.attr.selectableItemBackgroundBorderless)
            setOnClickListener {
                atTop = !atTop
                placeHandle()
                placePanel()
            }
        }
        bar.addView(move, LinearLayout.LayoutParams(dp(48), dp(48)))
        bar.addView(textButton(getString(R.string.done)) { finish() })
        return bar
    }

    private fun tabBar(large: Boolean): View {
        // At large text the three names do not fit next to each other
        val bar = if (large) FlowLayout(this) else row()
        for (each in Tab.entries) {
            val button = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
                setText(each.title)
                isAllCaps = false
                textSize = 14f
                setBackgroundResource(R.drawable.edit_tab)
                setTextColor(stateColours(android.R.attr.state_selected, colour(R.attr.editAccent), colour(R.attr.editTextSoft)))
                contentDescription = getString(R.string.tab, getString(each.title))
                minHeight = dp(48)
                setOnClickListener {
                    tab = each
                    showTab()
                }
            }
            tabs += button
            if (large) bar.addView(button) else bar.addView(button, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        return bar
    }

    private fun filter() = loadWidget(store, data, widgetId, System.currentTimeMillis(), zone).first.filter

    /** The filter: all, and each label a calendar on the phone has. */
    private fun showChoices() {
        val filter = filter()
        val all = filter.names.all ?: getString(R.string.all)
        showInfo.setText(getString(R.string.show_more, all))
        val names = listOf(all) + sortedLabels(filter.choices + listOfNotNull(shownLabel), filter.names.me)
        val chosen = names.indexOf(shownLabel ?: all)
        updateCalendarBoxes()
        if (names == shownChoices) {
            for (index in names.indices) (showRow.getChildAt(index) as RadioButton).isChecked = index == chosen
            return
        }
        shownChoices = names
        showRow.removeAllViews()
        addChoices(showRow, names, chosen) { index ->
            shownLabel = names[index].takeIf { index > 0 }
            store.setShow(widgetId, shownLabel)
            val events = count()
            say(resources.getQuantityString(R.plurals.label_events, events, names[index], events))
        }
        for (index in names.indices) {
            showRow.getChildAt(index).setOnLongClickListener {
                editName(names[index].takeIf { index > 0 })
                true
            }
        }
    }

    // Holding a label renames or removes it

    /** Returns the name of "all" in this widget's set. */
    private fun allName() = store.names(widgetId).all ?: getString(R.string.all)

    /** Returns the labels that the calendars on the phone have; every saved label when they can't be read. */
    private fun usedLabels(): Collection<String> {
        val picked = store.labels(widgetId)
        return data.calendars?.let { labelsInUse(it, picked, store.names(widgetId).me) } ?: picked.values.flatten()
    }

    /**
     * Opens the dialog of a held [label], null for "all". [listed] are labels that an open dialog shows, so a
     * new name can't be one of them either. [changed] runs after a change with the new name, null when removed.
     */
    private fun editName(label: String?, listed: Collection<String> = emptyList(), changed: (String?) -> Unit = {}) {
        val before = label ?: allName()

        fun done(message: String, name: String?) {
            namesChanged(message)
            changed(name)
        }

        fun rename(input: String): String? {
            val names = store.names(widgetId)
            // The label picked under Show is taken too, also when no calendar has it
            val labels = usedLabels() + listed + listOfNotNull(shownLabel)
            // "me" is spelled as your own calendars start with it, also while no calendar has it
            val name = if (label == null) {
                ownAllName(input)
            } else {
                normalizeLabel(input, listOfNotNull(names.me?.takeIf { it != label }))
            }
            val fault = if (label == null) {
                allNameFault(name, labels + listOfNotNull(names.me))
            } else {
                labelFault(name.orEmpty(), labels.filter { it != label }, names.all)
            }
            if (fault != null) return faultText(fault, name)
            if (label == null) store.setAllName(widgetId, name) else store.changeLabel(widgetId, label, name)
            if (label != null && label == shownLabel) shownLabel = name
            done(getString(R.string.renamed, before, name ?: getString(R.string.all)), name)
            return null
        }

        val remove = label?.let {
            {
                store.changeLabel(widgetId, it, null)
                if (it == shownLabel) shownLabel = null
                done(getString(R.string.removed, it), null)
            }
        }
        holdDialog = nameDialog(
            title = getString(R.string.rename_title, before),
            name = before,
            note = if (label == null) {
                getString(R.string.all_reset_note, getString(R.string.all))
            } else {
                getString(R.string.remove_note)
            },
            rename = ::rename,
            remove = remove,
        )
    }

    private fun faultText(fault: NameFault, name: String?) = when (fault) {
        NameFault.LENGTH -> getString(R.string.label_refused)
        NameFault.TAKEN -> getString(R.string.label_taken, name)
    }

    /** Draws the new names: on the calendars' label buttons, and in Show and the widgets through [say]. */
    private fun namesChanged(message: String) {
        val labels = store.labels(widgetId)
        val me = store.names(widgetId).me
        // In place, so that the list stays where it is scrolled to
        data.calendars?.forEach { calendar ->
            body.findViewWithTag<Button>(calendar.id)?.let { showLabels(it, calendar, labelsOf(calendar, labels, me)) }
        }
        say(message, store.sharing(widgetId, placed()))
    }

    /** Holds a calendar's label button: its label, or a list to pick from. False without a label: then a tap. */
    private fun holdLabels(calendar: PhoneCalendar): Boolean {
        val me = store.names(widgetId).me
        val labels = sortedLabels(labelsOf(calendar, store.labels(widgetId), me), me)
        when (labels.size) {
            0 -> return false
            1 -> editName(labels.single())
            else -> holdDialog = AlertDialog.Builder(this)
                .setTitle(R.string.pick_label)
                .setItems(labels.toTypedArray()) { _, index -> editName(labels[index]) }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        return true
    }

    /** Draws the widgets that changed and lets TalkBack read what the change did. */
    private fun say(message: String, changed: List<Int> = listOf(widgetId)) {
        CalendarWidgetProvider.drawSoon(this, changed)
        showChoices()
        // Null first: setContentDescription sends no event when the text equals the old one, so a repeated
        // message would stay silent
        result.contentDescription = null
        result.contentDescription = message
    }

    /** Returns how many events the widget lists now. */
    private fun count(): Int {
        val content = loadWidget(store, data, widgetId, System.currentTimeMillis(), zone).second.content
        val agenda = (content as? WidgetContent.Events)?.agenda ?: return 0
        return if (isToday) todayEvents(agenda).size else agenda.sections.sumOf { it.events.size }
    }

    private fun save(change: WidgetSettings.() -> WidgetSettings) = store.save(widgetId, settings.change())

    private fun showTab() {
        tabs.forEachIndexed { index, button -> button.isSelected = index == tab.ordinal }
        body.removeAllViews()
        calendarBoxes.clear()
        when (tab) {
            Tab.CALENDARS -> calendarsTab()
            Tab.LOOK -> lookTab()
            Tab.EVENTS -> eventsTab()
        }
    }

    // Calendars and their labels

    private fun calendarsTab() {
        if (!data.access) {
            body.addView(text(getString(R.string.needs_access), 16f))
            body.addView(textButton(getString(R.string.allow_access)) { access.ask() })
            return
        }
        val calendars = data.calendars
        if (calendars == null) {
            body.addView(text(getString(R.string.cannot_read), 16f))
            return
        }
        val others = placed() - widgetId
        if (others.isNotEmpty()) body.addView(labelSourceRow())
        val ticked = settings.calendars
        val labels = store.labels(widgetId)
        val me = store.names(widgetId).me
        calendars.groupBy { it.account }.forEach { (account, ofAccount) ->
            body.addView(softText(account).apply {
                isAccessibilityHeading = true
                setPadding(0, dp(12), 0, 0)
            })
            ofAccount.forEach {
                val has = labelsOf(it, labels, me)
                body.addView(calendarRow(it, checked(it, ticked, has), has))
            }
        }
    }

    /** Whether [calendar]'s box is checked: ticked when Show is all, else when it has the label Show picks. */
    private fun checked(calendar: PhoneCalendar, ticked: Set<Long>, labels: Set<String>) =
        shownLabel?.let { it in labels } ?: calendar.tickedIn(ticked)

    private fun updateCalendarBoxes() {
        val ticked = settings.calendars
        val labels = store.labels(widgetId)
        val me = store.names(widgetId).me
        calendarBoxes.forEach { (calendar, box) -> box.isChecked = checked(calendar, ticked, labelsOf(calendar, labels, me)) }
    }

    /** Ticks or unticks [calendar], or with a label under Show gives it that label or takes it off. */
    private fun boxTapped(calendar: PhoneCalendar, on: Boolean) {
        val label = shownLabel
        if (label == null) {
            save { copy(calendars = if (on) calendars + calendar.ids else calendars - calendar.ids) }
            val message = if (on) R.plurals.calendar_on else R.plurals.calendar_off
            val events = count()
            say(resources.getQuantityString(message, events, calendar.name, events))
            return
        }
        // A calendar that gets the label is ticked too, else its events would not show
        if (on) save { copy(calendars = calendars + calendar.ids) }
        val now = labelsOf(calendar, store.labels(widgetId), store.names(widgetId).me)
        saveLabels(calendar, if (on) now + label else now - label)
    }

    /** Saves [labels] for [calendar], and says under which labels it shows now. */
    private fun saveLabels(calendar: PhoneCalendar, labels: Set<String>) {
        // Under every ID, so that a label taken off does not come back through a copy
        calendar.ids.forEach { store.setLabels(widgetId, it, labels) }
        // Drawing switches the filter off when no calendar has its label: back on when one has it again
        shownLabel?.let { store.setShow(widgetId, it) }
        body.findViewWithTag<Button>(calendar.id)?.let { showLabels(it, calendar, labels) }
        val names = sortedLabels(labels, store.names(widgetId).me)
        val message = if (names.isEmpty()) {
            getString(R.string.shows_only_all, calendar.name, allName())
        } else {
            val joined = names.reduce { first, next -> getString(R.string.label_join, first, next) }
            getString(R.string.shows_under, calendar.name, joined)
        }
        say(message, store.sharing(widgetId, placed()))
    }

    private fun calendarRow(calendar: PhoneCalendar, checked: Boolean, labels: Set<String>): View {
        val line = row()
        val box = CheckBox(this).apply {
            text = if (calendar.synced) calendar.name else twoLines(calendar.name, getString(R.string.not_synced))
            textSize = 16f
            setTextColor(colour(R.attr.editText))
            isChecked = checked
            minHeight = dp(48)
            setCompoundDrawablesRelativeWithIntrinsicBounds(dot(calendar.color), null, null, null)
            compoundDrawablePadding = dp(8)
            // A click listener, so that updateCalendarBoxes() can set a box without saving anything
            setOnClickListener { boxTapped(calendar, isChecked) }
        }
        calendarBoxes[calendar] = box
        line.addView(box, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val button = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            isAllCaps = false
            textSize = 14f
            setBackgroundResource(R.drawable.edit_choice)
            setTextColor(colour(R.attr.editTextSoft))
            setPadding(dp(14), dp(4), dp(14), dp(4))
            minHeight = dp(48)
            minimumHeight = dp(48)
            minWidth = dp(56)
            minimumWidth = dp(56)
            maxWidth = (resources.displayMetrics.widthPixels * 0.4f).toInt()
        }
        showLabels(button, calendar, labels)
        // The label dialog finds the button by this: the tab can be built again while the dialog is open
        button.tag = calendar.id
        button.setOnClickListener { labelsDialog(calendar) }
        button.setOnLongClickListener { holdLabels(calendar) }
        line.addView(button)
        return line
    }

    private fun showLabels(button: Button, calendar: PhoneCalendar, labels: Set<String>) {
        val names = sortedLabels(labels, store.names(widgetId).me).joinToString()
        button.text = names.ifEmpty { getString(R.string.add_label) }
        button.contentDescription =
            getString(R.string.labels_spoken, calendar.name, names.ifEmpty { getString(R.string.none) })
    }

    private fun dot(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color or 0xFF000000.toInt())
        setStroke(dp(1), colour(R.attr.editOutline))
        setSize(dp(12), dp(12))
    }

    /** Ticks the labels of [calendar], and adds new ones. */
    private fun labelsDialog(calendar: PhoneCalendar) {
        val content = column().apply { setPadding(dp(24), dp(8), dp(24), 0) }
        val list = column()
        content.addView(list)
        val boxes = mutableMapOf<String, CheckBox>()

        fun current() = labelsOf(calendar, store.labels(widgetId), store.names(widgetId).me)

        val holdHint = softText(getString(R.string.hold_hint))

        /**
         * Shows a box for each label in use and each of [kept]; holding one renames or removes it. A label that
         * was unticked is kept until the dialog closes, also when it is renamed.
         */
        fun relist(kept: Collection<String>) {
            list.removeAllViews()
            boxes.clear()
            sortedLabels(usedLabels() + kept, store.names(widgetId).me).forEach { label ->
                boxes[label] = CheckBox(this).apply {
                    text = label
                    textSize = 16f
                    minHeight = dp(48)
                    isChecked = label in current()
                    setOnCheckedChangeListener { _, checked ->
                        saveLabels(calendar, if (checked) current() + label else current() - label)
                    }
                    setOnLongClickListener {
                        editName(label, boxes.keys.toList()) { relist(boxes.keys - label + listOfNotNull(it)) }
                        true
                    }
                    list.addView(this)
                }
            }
            holdHint.visibility = if (boxes.isEmpty()) View.GONE else View.VISIBLE
        }
        relist(emptyList())
        content.addView(holdHint)

        val input = nameField().apply { hint = getString(R.string.new_label) }

        /** Ticks the typed label. Returns false, with the reason at the field, when it is not allowed. */
        fun add(): Boolean {
            val known = boxes.keys + listOfNotNull(shownLabel, store.names(widgetId).me)
            val label = normalizeLabel(input.text.toString(), known)
            // A label that is there already is ticked, not refused
            val fault = labelFault(label, emptyList(), store.names(widgetId).all)
            if (fault != null) {
                input.error = faultText(fault, label)
                return false
            }
            if (label !in boxes) relist(boxes.keys + label)
            boxes.getValue(label).isChecked = true
            input.text.clear()
            return true
        }
        input.onDone { add() }
        val line = row()
        line.addView(input, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        line.addView(textButton(getString(R.string.add)) { add() })
        content.addView(line)
        val ruleInfo = InfoButton(this, getString(R.string.more_about_labels), getString(R.string.label_rule_more, allName()))
        content.addView(infoRow(softText(getString(R.string.label_rule)), ruleInfo))
        content.addView(ruleInfo.box, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = dp(12)
        })

        val shown = AlertDialog.Builder(this)
            .setTitle(getString(R.string.labels_of, calendar.name))
            .setView(ScrollView(this).apply { addView(content) })
            .setPositiveButton(R.string.done, null)
            .show()
        dialog = shown
        // Done keeps a label that is typed and not added yet. Set after show(), so that the dialog can stay open
        shown.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (input.text.isBlank() || add()) shown.dismiss()
        }
    }

    /** Returns each placed widget's name, numbered when there are more of its kind. */
    private fun widgetNames(): Map<Int, String> = listOf(
        CalendarWidgetProvider::class.java to R.string.events_widget,
        TodayWidgetProvider::class.java to R.string.today_widget,
    ).flatMap { (provider, title) ->
        val ids = widgets.getAppWidgetIds(ComponentName(this, provider)).sorted()
        ids.mapIndexed { index, id ->
            val name = getString(title)
            id to if (ids.size == 1) name else getString(R.string.numbered_widget, name, index + 1)
        }
    }.toMap()

    /** Returns the first other widget with the same labels, null when this widget's are its own. */
    private fun labelSource(): Int? = store.sharing(widgetId, placed()).firstOrNull { it != widgetId }

    private fun labelSourceRow(): View {
        val source = labelSource()?.let { getString(R.string.labels_same, widgetNames()[it]) }
            ?: getString(R.string.labels_own)
        val lines = column().apply {
            addView(text(getString(R.string.labels), 16f))
            addView(softText(source))
        }
        val arrow = softText("›").apply {
            textSize = 24f
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        return row().apply {
            minimumHeight = dp(48)
            setPadding(0, dp(4), dp(8), dp(4))
            background = selectable(android.R.attr.selectableItemBackground)
            isFocusable = true
            // TalkBack reads the two lines and calls the row a button
            accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = Button::class.java.name
                }
            }
            setOnClickListener { labelSourceDialog() }
            addView(lines, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(arrow)
        }
    }

    private fun labelSourceDialog() {
        val group = RadioGroup(this).apply { setPadding(dp(24), dp(8), dp(24), 0) }
        val names = widgetNames()
        val calendars = data.calendars.orEmpty()
        val own = RadioButton(this)
        val choices = mutableListOf<Pair<RadioButton, Int?>>()

        fun choice(button: RadioButton, other: Int?, title: String, hint: String) {
            button.id = View.generateViewId()
            button.text = twoLines(title, hint)
            button.textSize = 16f
            button.minHeight = dp(56)
            group.addView(button)
            choices += button to other
        }

        choice(own, null, getString(R.string.labels_own), getString(R.string.labels_own_hint))
        for (other in placed() - widgetId) {
            val ticked = store.settings(other).calendars
            val theirs = filterOf(calendars, ticked, store.labels(other), null, store.names(other)).stepped
            val hint = if (theirs.isEmpty()) {
                getString(R.string.labels_empty_hint)
            } else {
                getString(R.string.labels_same_hint, theirs.joinToString())
            }
            choice(RadioButton(this), other, getString(R.string.labels_same, names[other]), hint)
        }
        val source = labelSource()
        group.check(choices.firstOrNull { it.second == source }?.first?.id ?: own.id)
        group.setOnCheckedChangeListener { _, checked ->
            val other = choices.first { it.first.id == checked }.second
            val message = if (other == null) {
                store.ownLabels(widgetId)
                getString(R.string.labels_now_own)
            } else {
                store.shareLabels(widgetId, other)
                getString(R.string.labels_now_same, names[other])
            }
            // A label the new set has no calendar for is no longer picked
            shownLabel = shownLabel?.takeIf { it in usedLabels() }
            // Drawing may have switched the filter off: on again when the new set has the label
            store.setShow(widgetId, shownLabel)
            say(message)
            showTab()
        }
        dialog = AlertDialog.Builder(this)
            .setTitle(R.string.labels)
            .setView(ScrollView(this).apply { addView(group) })
            .setPositiveButton(R.string.done, null)
            .show()
    }

    // Look

    private fun lookTab() {
        body.addView(heading(getString(R.string.style), 16f))
        val styles = WidgetStyle.entries
        val names = styles.map {
            getString(
                when (it) {
                    WidgetStyle.SYNTH -> R.string.style_synth
                    WidgetStyle.CLASSIC -> R.string.style_classic
                    WidgetStyle.SUNSET -> R.string.style_sunset
                    WidgetStyle.TICKET -> R.string.style_ticket
                    WidgetStyle.BOARD -> R.string.style_board
                    WidgetStyle.MATERIAL -> R.string.style_material
                    WidgetStyle.METRO -> R.string.style_metro
                    WidgetStyle.RSVP -> R.string.style_rsvp
                },
            )
        }
        val flow = choiceRow()
        addChoices(flow, names, settings.look.style.ordinal) { index ->
            save { copy(look = look.copy(style = styles[index])) }
            say(getString(R.string.style_now, names[index]))
        }
        body.addView(flow)

        percentSlider(
            R.string.background, BACKGROUND_RANGE, settings.look.background,
            InfoButton(this, getString(R.string.more_about_the_background), getString(R.string.background_more)),
        ) { value ->
            save { copy(look = look.copy(background = value)) }
            val needsMore = hasShadow(value) && settings.look.style.plates == null
            say(getString(if (needsMore) R.string.background_light else R.string.background_readable, value))
        }
        fun size(title: Int, range: Percent, value: Int, change: Look.(Int) -> Look) =
            percentSlider(title, range, value) {
                save { copy(look = look.change(it)) }
                say(getString(R.string.size_now, getString(title), it))
            }
        size(R.string.space_around_events, SPACE, settings.look.space) { copy(space = it) }
        // The today widget has no day headings
        if (!isToday) size(R.string.space_above_a_day, DAY_SPACE, settings.look.daySpace) { copy(daySpace = it) }
        size(R.string.event_text_size, EVENT_TEXT, settings.look.eventText) { copy(eventText = it) }
        // The today widget has no date
        if (!isToday) size(R.string.date_text_size, DATE_TEXT, settings.look.dateText) { copy(dateText = it) }
    }

    /**
     * Adds [title] with its value and a slider over [range]. A move tells [changed] the new value. With
     * [info], the (i) stands after the title and its box between the title row and the slider.
     */
    private fun percentSlider(title: Int, range: Percent, value: Int, info: InfoButton? = null, changed: (Int) -> Unit) {
        val line = row()
        if (info == null) {
            line.addView(heading(getString(title), 16f), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        } else {
            line.addView(heading(getString(title), 16f))
            line.addView(info.button)
            line.addView(Space(this), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        val percent = text(getString(R.string.percent, value), 16f)
        line.addView(percent)
        body.addView(line)
        if (info != null) body.addView(info.box, panelBoxParams())
        val slider = SeekBar(this).apply {
            max = (range.max - range.min) / range.step
            progress = (value - range.min) / range.step
            minHeight = dp(48)
            contentDescription = getString(title)
            // Else TalkBack reads the share of the slider, not the value
            stateDescription = getString(R.string.percent, value)
        }
        slider.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val moved = range.min + progress * range.step
                    percent.text = getString(R.string.percent, moved)
                    bar.stateDescription = getString(R.string.percent, moved)
                    changed(moved)
                }

                override fun onStartTrackingTouch(bar: SeekBar) = Unit

                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            },
        )
        body.addView(slider, matchWidth())
    }

    // Events

    private fun eventsTab() {
        if (!isToday) daysAhead()
        val time = settings.time
        body.addView(heading(getString(R.string.place_of_time), 16f))
        // Both parts of "Time of an event" stay in the tab and only their visibility changes, so that a tap
        // on Left or Right keeps the button that was tapped, for TalkBack and keyboard users
        val leftPart = column()
        val rightPart = column()
        lateinit var leftTimeLeft: Switch
        lateinit var rightTimeLeft: Switch
        lateinit var timeInfo: InfoButton
        var syncingTimeLeft = false

        /** Saves the shared "Time left" value, sets the other part's switch, and lets [announce] say it. */
        fun timeLeftChanged(source: Switch, checked: Boolean, announce: () -> Unit) {
            if (syncingTimeLeft) return
            save { copy(time = this.time.copy(left = checked)) }
            syncingTimeLeft = true
            (if (source === leftTimeLeft) rightTimeLeft else leftTimeLeft).isChecked = checked
            syncingTimeLeft = false
            announce()
        }

        val places = choiceRow()
        val placeNames = listOf(getString(R.string.left), getString(R.string.right))
        addChoices(places, placeNames, if (time.right) 1 else 0) { index ->
            save { copy(time = this.time.copy(right = index == 1)) }
            say(getString(if (index == 1) R.string.time_place_right else R.string.time_place_left))
            // The choices under "Time of an event" follow the place; its (i) has meaning only on Left
            leftPart.visibility = if (index == 1) View.GONE else View.VISIBLE
            rightPart.visibility = if (index == 1) View.VISIBLE else View.GONE
            timeInfo.show(index != 1)
        }
        body.addView(places)

        timeInfo = InfoButton(this, getString(R.string.more_about_the_time), getString(R.string.time_more))
        body.addView(infoRow(heading(getString(R.string.time_of_event), 16f), timeInfo))
        body.addView(timeInfo.box, panelBoxParams())
        run {
            // The Left part: Automatic or Choose, and the switches that Choose shows
            val switches = column()
            val flow = choiceRow()
            val names = listOf(getString(R.string.automatic), getString(R.string.choose))
            addChoices(flow, names, if (time.automatic) 0 else 1) { index ->
                save { copy(time = this.time.copy(automatic = index == 0)) }
                switches.visibility = if (index == 0) View.GONE else View.VISIBLE
                say(getString(if (index == 0) R.string.time_automatic else R.string.time_choose))
            }
            leftPart.addView(flow)

            fun part(title: Int, on: Boolean, change: TimeSetting.(Boolean) -> TimeSetting) =
                switches.addView(switch(title, on) { checked ->
                    save { copy(time = this.time.change(checked)) }
                    val now = settings.time
                    say(getString(if (now.start || now.end || now.left) R.string.time_changes else R.string.no_times))
                })
            part(R.string.start_time, time.start) { copy(start = it) }
            part(R.string.end_time, time.end) { copy(end = it) }
            leftTimeLeft = switch(R.string.time_left, time.left) { checked ->
                timeLeftChanged(leftTimeLeft, checked) {
                    val now = settings.time
                    say(getString(if (now.start || now.end || now.left) R.string.time_changes else R.string.no_times))
                }
            }
            switches.addView(leftTimeLeft)
            switches.visibility = if (time.automatic) View.GONE else View.VISIBLE
            leftPart.addView(switches)
        }
        run {
            // The Right part: the start, with or without the length, and the time left of an event that is on
            val flow = choiceRow()
            val names = listOf(getString(R.string.start), getString(R.string.start_length))
            addChoices(flow, names, if (time.length) 1 else 0) { index ->
                save { copy(time = this.time.copy(length = index == 1)) }
                say(getString(if (index == 1) R.string.time_shows_length else R.string.time_shows_start))
            }
            rightPart.addView(flow)
            rightTimeLeft = switch(R.string.time_left, time.left) { checked ->
                timeLeftChanged(rightTimeLeft, checked) {
                    say(getString(if (checked) R.string.time_left_shows else R.string.time_left_keeps))
                }
            }
            rightPart.addView(rightTimeLeft)
        }
        leftPart.visibility = if (time.right) View.GONE else View.VISIBLE
        rightPart.visibility = if (time.right) View.VISIBLE else View.GONE
        timeInfo.show(!time.right)
        body.addView(leftPart)
        body.addView(rightPart)

        if (!isToday) {
            body.addView(switch(R.string.location_switch, settings.location) { checked ->
                save { copy(location = checked) }
                say(getString(if (checked) R.string.location_on else R.string.location_off))
            })
        }
        body.addView(switch(R.string.ended_switch, settings.ended) { checked ->
            save { copy(ended = checked) }
            say(getString(if (checked) R.string.ended_on else R.string.ended_off))
        })
        body.addView(switch(R.string.all_day_switch, settings.allDay) { checked ->
            val before = count()
            save { copy(allDay = checked) }
            sayDifference(before, if (checked) R.plurals.all_day_added else R.plurals.all_day_removed)
        })
        body.addView(switch(R.string.invites_switch, settings.invites) { checked ->
            val before = count()
            save { copy(invites = checked) }
            sayDifference(before, if (checked) R.plurals.invites_added else R.plurals.invites_removed)
        })
    }

    private fun sayDifference(before: Int, message: Int) {
        val difference = abs(count() - before)
        say(resources.getQuantityString(message, difference, difference))
    }

    private fun daysAhead() {
        body.addView(heading(getString(R.string.days_ahead), 16f))
        val line = row()
        val shown = text("", 16f).apply {
            gravity = Gravity.CENTER
            minWidth = dp(88)
        }
        lateinit var fewer: Button
        lateinit var more: Button

        fun show() {
            val days = settings.days
            shown.text = resources.getQuantityString(R.plurals.days, days, days)
            fewer.isEnabled = days > 1
            more.isEnabled = days < MAX_DAYS
        }

        fun step(by: Int) {
            save { copy(days = (days + by).coerceIn(1, MAX_DAYS)) }
            show()
            val locale = resources.configuration.locales[0]
            val last = dayOf(System.currentTimeMillis(), zone).plusDays(settings.days.toLong())
            val day = last.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale))
            val events = count()
            say(resources.getQuantityString(R.plurals.shows_up_to, events, day, events))
        }
        fewer = roundButton(R.string.minus, R.string.day_fewer) { step(-1) }
        more = roundButton(R.string.plus, R.string.day_more) { step(1) }
        line.addView(fewer, LinearLayout.LayoutParams(dp(48), dp(48)))
        line.addView(shown)
        line.addView(more, LinearLayout.LayoutParams(dp(48), dp(48)))
        body.addView(line)
        show()
    }

    // Views

    private fun choiceRow() = FlowLayout(this).also { it.gap = dp(8) }

    /** The title row of an (i): the title, then the (i) right after it, wrapping below it when they do not fit. */
    private fun infoRow(title: View, info: InfoButton) = FlowLayout(this).apply {
        gap = dp(2)
        addView(title)
        addView(info.button)
    }

    private fun switch(title: Int, on: Boolean, change: (Boolean) -> Unit) = Switch(this).apply {
        setText(title)
        textSize = 16f
        setTextColor(colour(R.attr.editText))
        minHeight = dp(48)
        isChecked = on
        setOnCheckedChangeListener { _, checked -> change(checked) }
    }

    private fun roundButton(sign: Int, spoken: Int, tap: () -> Unit) =
        Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            setText(sign)
            textSize = 24f
            setTextColor(stateColours(android.R.attr.state_enabled, colour(R.attr.editText), colour(R.attr.editOutline)))
            contentDescription = getString(spoken)
            setBackgroundResource(R.drawable.edit_choice)
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            setPadding(0, 0, 0, 0)
            setOnClickListener { tap() }
        }

    private fun textButton(title: String, tap: () -> Unit) =
        Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = title
            isAllCaps = false
            textSize = 15f
            setTextColor(colour(R.attr.editAccent))
            minHeight = dp(48)
            minimumHeight = dp(48)
            setOnClickListener { tap() }
        }

    private fun text(content: String, size: Float) = TextView(this).apply {
        text = content
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(colour(R.attr.editText))
    }

    private fun softText(content: String) = text(content, 14f).apply { setTextColor(colour(R.attr.editTextSoft)) }

    /**
     * [title] and [hint] on two lines, as [R.string.two_lines] joins them: the hint at 14 sp in the soft
     * colour, so that a second line does not look like its first.
     */
    private fun twoLines(title: String, hint: String): SpannableString {
        val full = SpannableString(getString(R.string.two_lines, title, hint))
        val from = title.length + 1
        full.setSpan(RelativeSizeSpan(14f / 16f), from, full.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        full.setSpan(ForegroundColorSpan(colour(R.attr.editTextSoft)), from, full.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return full
    }

    private fun heading(content: String, size: Float) = text(content, size).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        isAccessibilityHeading = true
        setPadding(0, dp(8), 0, dp(4))
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun row() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }

    private fun matchWidth() = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
}
