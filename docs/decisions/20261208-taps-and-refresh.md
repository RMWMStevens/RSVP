# Taps, time left and refresh

Source: the features "Staying current and taps", "Maintenance pass 2026-12-22" and "Pixel findings", and the health check of 2026-12-23. Only Roel's decisions are here.

## 1. What does a tap on the widget do?

**Decision:** every tap opens Google Calendar; a tap that does nothing is a bug (Roel, 2026-12-08, from a note line).

**Alternatives:** Not recorded, to fill in with Roel.

**Why:** a tap that does nothing feels broken. **Undo:** easy.

## 2. What does an event that is on show?

**Decision:** its time left: "15 min left", and "1h05m left" from an hour up (Roel, 2026-12-08, from a note line).

**Alternatives:** Not recorded, to fill in with Roel.

**Why:** the time left is what matters while an event is on. **Undo:** easy.

**Replaced by** [record 4 of the settings](20261222-settings.md#4-which-time-does-an-event-show) (2026-12-22): a widget's settings can show other times and leave the time left out.

## 3. Does the refresh button also sync?

**Decision:** yes, it also asks the phone to sync (Roel, 2026-12-08, from a note line).

**Alternatives:** Not recorded, to fill in with Roel.

**Why:** reading the list again does not bring in what the phone has not fetched yet. **Undo:** easy.

## 4. What happens on a tap when Google Calendar is not there?

**Decision:** design it first; at that time the tap made the app crash (Roel, 2026-12-22, from the autopilot question).

**Alternatives**
- **Design it first (chosen):** decide between a message and opening another calendar app.
- **A short message now:** "Google Calendar is not on this phone", no crash.
- **Leave it:** the crash stays.

**Why:** not recorded, to fill in with Roel. **Undo:** easy.

**Built (2026-12-22):** the tap opens the same day or event in another calendar app, or says that there is none.

## 5. When does the widget follow a new text or display size?

**Decision:** RSVP redraws it itself (Roel, 2026-12-22, from the autopilot question).

**Alternatives**
- **Redraw from the app (chosen):** the widget fits the new size without waiting for an event or midnight.
- **Say it in the README:** a known limit, no code.
- **Design it first:** weigh other ways before anything changes.

**Why:** not recorded, to fill in with Roel. **Undo:** easy.

## 6. How fast does the widget follow a change in the calendars?

**Decision:** within about a second: signals that come in a row join one redraw (Roel, 2026-12-23, from the health note pick).

**Alternatives**
- **Join them (chosen):** a flood of signals caps at about one redraw a second.
- **Redraw at once per signal, as before:** any app can send the signals in a loop and spend the battery.

**Why:** the calendar signal is not protected, so any app can send it, and one redraw costs about 21 ms of CPU. **Undo:** easy: redraw at once again.

## 7. Does the widget have a refresh button?

**Decision:** hidden for now, in the widget and in its picture in the widget list; the code stays behind one constant (Roel, 2026-12-25, from his note).

**Alternatives:** No other options were weighed: Roel's wish.

**Why:** misleading: an event made on calendar.google.com came in really late, also after the Google Calendar app showed it, and tapping refresh for a minute or two did not help. Roel sees later whether he still needs it. **Undo:** one constant, plus the icon back in the picture (`calendar_widget_preview.xml`) and three `dateRoom` tests in `WidgetSizeTest.kt`.
