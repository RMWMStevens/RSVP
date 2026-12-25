# Setup steps

Source: the features "Setup step for Pause app activity if unused" and "Pixel findings". Only Roel's decisions are here.

## 1. How do you stop Android from taking calendar access away?

**Decision:** a step in the app's setup opens the right settings page, and shows as done once the switch there is off (Roel, 2026-12-23, from a note line).

**Alternatives**
- **A step in the app (chosen):** no PC needed, and the app shows whether it is done.
- **A command from the PC after each install, as before:** easy to forget, and Android does not document it.

**Why:** an app that is not used for months can lose calendar access, and an app cannot turn this off itself. **Undo:** easy: remove the step.

## 2. How does the app screen show the setup?

**Decision:** as a list of three steps with ticks: allow calendar access, keep calendar access, add a widget (Roel, 2026-12-23, from the autopilot question).

**Alternatives**
- **A setup list (chosen):** clearer at the first install, but it rebuilds the screen and stays there when all is done.
- **One message with a button in the old screen,** which becomes one line with a tick: the smallest change.

**Why:** not recorded, to fill in with Roel. **Undo:** easy: only the app screen changes.

## 3. How does someone learn to pick calendars?

**Decision:** a step 4 on the app screen, "Pick your calendars", with a button that opens the settings of the first widget without a ticked calendar, and the widget says "Tap to pick your calendars" (Roel, 2026-12-25, from his note).

**Alternatives:** No other options were weighed: Roel's wish.

**Why:** his home screen is locked; he held the widget and tapped the pen, and neither the widget nor the app said how. **Undo:** easy: remove the step and the text.
