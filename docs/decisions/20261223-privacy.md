# Privacy

Source: the feature "Say on the app screen that nothing leaves the phone". Only Roel's decisions are here.

## 1. Does the app say that RSVP sends nothing from your phone?

**Decision:** one sentence on the app screen says that RSVP sends nothing from your phone (Roel, 2026-12-23, from a note line).

**Alternatives:** No other options were weighed: Roel's wish.

**Why:** a person who installs the APK without the repo cannot read the promise there. **Undo:** easy: remove the sentence.

## 2. How is the sentence worded?

**Decision:** "RSVP sends nothing from your phone: it has no internet access." (Roel, 2026-12-24, from the autopilot question).

**Alternatives**
- **"RSVP sends nothing from your phone: it has no internet access." (chosen):** the exact claim; it stays true when a refresh makes a calendar account sync.
- **"Nothing leaves your phone: RSVP has no internet access.":** broader than the code guarantees, because that sync can upload.

**Why:** the refresh button calls `ContentResolver.requestSync` (`CalendarWidgetProvider.kt:380`), and that sync can upload changes made on the phone. **Undo:** easy: change the string.
