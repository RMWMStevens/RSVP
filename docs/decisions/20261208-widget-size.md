# The widget's size

Source: the features "Resizable widget" and "Resize to any reasonable size", and the health check of 2026-12-23. Only Roel's decisions are here.

## 1. How wide is the widget?

**Decision:** nearly as wide as the screen (Roel, 2026-12-08, from a note line).

**Alternatives:** Not recorded, to fill in with Roel.

**Why:** not recorded, to fill in with Roel. **Undo:** easy; a placed widget keeps its size.

## 2. How narrow can the first widget get?

**Decision:** 2 columns, without the date and the refresh button (Roel, 2026-12-22, from a note line).

**Alternatives**
- **2 columns (chosen):** no room for the date and the refresh button.
- **3 columns:** the minimum before; the top bar stays.

**Why:** the widget refreshes by itself. **Undo:** easy.

## 3. What does a widget of one row show?

**Decision:** only the next event, without date and refresh button (Roel, 2026-12-22, from a note line).

**Alternatives**
- **The next event (chosen):** the rest is a scroll away.
- **2 rows as the smallest size:** always room for more.
- **Only the date:** no event without a tap.

**Why:** not recorded, to fill in with Roel. **Undo:** easy.

## 4. How big is a new first widget?

**Decision:** 4 x 5 cells (Roel, 2026-12-22, from a note line).

**Alternatives**
- **4 x 5 (chosen):** most of a page.
- **4 x 1:** one row.

**Why:** not recorded, to fill in with Roel. **Undo:** easy; a placed widget keeps its size.

## 5. How far must the widgets resize?

**Decision:** to any size a user could reasonably expect, on a phone, tablet and fold (Roel, 2026-12-22, from a note line).

**Alternatives:** No other options were weighed: Roel's wish.

**Why:** Roel's wish. **Undo:** easy: raise the smallest size.

## 6. What does the first widget do from 600 dp wide?

**Decision:** two lists side by side: what is on and the first day left, later days right (Roel, 2026-12-22, from the autopilot question).

**Alternatives**
- **Two lists (chosen):** each scrolls by itself.
- **One list, stretched:** long rows with much empty room.

**Why:** more events without scrolling. **Undo:** easy.

## 7. What happens to a long title at 2 columns?

**Decision:** it is shown whole (Roel, 2026-12-22, from the autopilot question).

**Alternatives**
- **Whole (chosen):** a long title makes a tall row.
- **At most 3 lines, then "…":** more events on screen.

**Why:** nothing is lost, also with large text. **Undo:** easy.

**Replaced by** [record 9](#9-how-long-can-a-title-location-or-calendar-name-be) (2026-12-23): texts are cut to 50 characters everywhere, also at 2 columns.

## 8. What does an event that is on show at 2 columns?

**Decision:** what a setting in the widget's Edit screen says: start and/or end time, with or without the time left, or none. The default was left to Claude (Roel, 2026-12-22, from the autopilot question). The choices are in [settings record 4](20261222-settings.md#4-which-time-does-an-event-show). Automatic, the default, shows only the time left in a narrow row.

**Alternatives**
- **A setting (chosen)**
- **Only the time left:** saves a line.
- **Start, end and time left:** the same as on a wide widget.

**Why:** not recorded, to fill in with Roel. **Undo:** easy.

## 9. How long can a title, location or calendar name be?

**Decision:** cut to 50 characters, with "…" when longer (Roel picked a cap in the health note of 2026-12-23; the number is Claude's choice, set from a measurement on the Zenfone the same day).

**Alternatives**
- **Cut at 50 characters (chosen):** measured with 100 made-up events whose title, location and calendar name all reach the cap, with letters that take 3 bytes in UTF-8, the most per character: the largest update of one size is 333,104 bytes (Board style, measured 2026-12-25 at b168b857 with the time on the right and the length on), under the ~0.5 MB where Android can drop the home screen. On a tablet or fold each size adds its rows again; one update now holds only the sizes that fit within 400 KB, measured on the parcel while it is built, so combined sizes stay under the ~0.5 MB.
- **Cut at 150 characters:** with those 3-byte letters the same list measured 479,616 bytes, too close to ~0.5 MB. With 1-byte letters it measured 329,616 bytes, but a text can hold any script.
- **Shown whole, as record 7 said:** a very long text can crash the app or stop widget updates of all apps.

**Why:** from about 0.5 MB one update can make Android drop the home screen as listener, and then widgets of all apps stop updating. The cap counts characters, and one character takes up to 3 bytes in UTF-8, so the measurement uses the most expensive letters. **Undo:** easy: raise the cap.

**Replaces** [record 7](#7-what-happens-to-a-long-title-at-2-columns).
