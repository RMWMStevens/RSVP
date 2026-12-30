![RSVP logo](docs/logo.svg)

# RSVP

A home screen calendar widget for Android 12 and newer. It shows today's date and the events of the coming days (14 until you change it) from the calendars you pick in the widget's [settings](#settings). It only reads calendars and has no internet access.

I built it because the calendar widget I used for years no longer seems to be updated; [Credits](#credits) has the full story. To run it, install the APK from the [releases page](https://github.com/RMWMStevens/RSVP/releases) ([Release](#release) has the install command), open the app and follow the steps on its screen. [Build](#build) has how to build it yourself.

## How it behaves

An event that's on shows its time left, unless the widget's settings turn that off, and one with a location shows it under its title. A title, location or calendar name longer than 50 characters is cut, with "…" at the end. A tap on an event opens that event, a message about access opens RSVP, "Tap to pick your calendars" opens the settings, and a tap anywhere else but the label button opens Google Calendar. When Google Calendar is off or not installed, a tap that would open it opens the same day or event in another calendar app, or says there's none. The widget redraws when an event starts or ends, each minute while it shows a time left, at midnight, after a change in the calendars, the clock, the time zone, the language, or the text or display size, and after a restart. It follows what the phone's own calendar sync brings. Decisions: [`docs/decisions/`](docs/decisions/README.md).

## Settings

Each widget has its own settings. Press and hold it, then tap the pencil or gear: a see-through screen opens over the home screen, and each change shows in the widget behind it at once. Or open the app and press **Edit** under "Your widgets", which also works with a locked home screen: the settings open with the widget drawn on the wallpaper above them, and **Done** goes back to the app. Widgets are called "Widget #1", "Widget #2" and so on, one count over both kinds, in the order they were added. A new widget is placed without the settings and starts with the calendars, look and event settings you changed last. A handle at the edge of the settings panel pulls it up over most of the screen and down again; a tap on it does the same as a drag.

- **Show:** all events, or one label. Every label a calendar on the phone has is listed, also from calendars that aren't ticked; one that no ticked calendar has shows "No events for …". With a label picked, the boxes under Calendars stand for that label: a box is checked when the calendar has it, checking adds it (and ticks the calendar), unchecking takes it off. The label stays picked while the settings are open, also when its last calendar loses it.
- **Calendars:** which calendars show, and each calendar's labels (at most 8 characters, such as "Me" or "Work"). Labels start with a capital, also ones saved without one. A new widget starts without labels; a widget from version 0.1.6 or older keeps "Me" on your own calendars. Giving a calendar a label ticks it, so "All" shows it; taking a label off leaves the tick. The label dialog lists the labels that calendars have; type a new one to add it. A widget has its own labels, or shares another widget's. A Google calendar that several of your accounts have is listed once, with its events once.
- **Rename and remove:** hold a label, on a Show choice, on a calendar's label button (with several labels you pick one) or in a calendar's label dialog. A new name shows on every calendar that has the label and in the filter, also in widgets that share these labels; a change of case only works too. Where your own calendars start with "Me", a new name for it stays their start label. Remove takes the label off every calendar, and a filter on it goes back to "All". Holding "All" gives it an own name (at most 8 characters, not a label's name), which the button, Show and the help texts use, and also the first day heading of a widget without a top bar; an empty name brings "All" back.
- **Look:** the style, the background, and four sliders (the today widget has no date or day headings): the space around events (20 to 140%, 60% until you change it), the space above a day heading (20 to 140%, 40%), the text size of events (80 to 130%, 100%) and of the date (60 to 130%, 80%). 100% is the style's own size, and 16 dp for the space above a day heading. An event row keeps a height of 44 dp at any space; a day heading may be lower, but not under 24 dp.
- **Events:** how many days ahead (1 to 30), the place of the time, which time an event shows, and switches for the location, today's ended events, all-day events and invitations not answered. The place of the time is Left (above the title, or before it in Ticket, Board and the today widget) or Right (at the end of the title's first line). With Right, "Time of an event" is the start, or the start with the length ("14:00 (1h)"), and a switch "Time left" shows the time left of an event that's on instead of the start. The today widget has no days ahead or location.

When a ticked calendar has a label, or a label is on, the top bar has a button with the filter that's on; a tap shows the next label. The button steps through the labels of ticked calendars only, but shows a picked label that only other calendars have.

## Size

A new widget is 4 x 5 cells. You can resize it down to one row and two columns, and up to the whole page. The layout follows its size in dp, not its number of cells (`WidgetSize.kt`):

| Size | What changes |
|---|---|
| under 200 dp wide | no date or label button; the first day heading names the filter |
| under 220 dp wide | narrow rows: less padding, with the time setting on Automatic (the default) an event that is on shows only its time left, a long word breaks with a hyphen, a location gets two lines, and an event of several days that is on is headed "Until …" |
| from 600 dp wide | two lists: what is on and the first day left, later days right |
| lower than `155 + 45 x text scale` dp (200 dp at normal text) | no date, label button or location; the first day heading names the filter |

In this file, text scale and text size (as in "130% text size") both mean the phone's font size times **Text size of events**. From 130% a location gets two lines at any width.

With the place of the time on Right, the time stands above the title instead when there's no room for it at the right: in a list under 220 dp wide, under 280 dp with the length, or from 130% text. The today widget keeps the time at the right end of its one line; under 280 dp wide with the length on, only the start shows there, so the time stays on one line. With the time at the right, a row with a one-line title and no location is 44 dp tall at the start values, with the space around it. With Right the whole row opens the event.

In the top bar a date that doesn't fit loses its weekday, then gets smaller. Where a long label leaves it no room, the date is left out.

On a tablet or a fold, where the launcher tells the sizes of several screens or rotations, an update holds a drawing for each of those sizes, and Android picks one. Sizes with the same layout get the same drawing, made for the narrowest of them, so on a wider one some texts are cut a bit early. The narrowest size is always drawn, then the current screen's size, then each other layout, then the remaining sizes. Each size is kept while the update stays within 400 KB; one that would pass the limit is dropped, so a later size can still fit. From about 0.5 MB one update can make Android drop the home screen as listener, and then no app's widgets update. A launcher that tells only the current size (seen on a Samsung Galaxy Tab S7 FE) has RSVP draw again after a turn.

## RSVP today

A second widget with only today's events, one line per event: the time, then the title. With the place of the time on Right, the title comes first and the time stands at the right end of the line. With the time setting on Automatic (the default) the time is "All day", the time left or the start time. With today's ended events on, an event that's over says "Ended". It has no date, label button or location line. An event opens that event; free space and "No more events today" open Google Calendar.

A new one is 4 x 2 cells. You can resize it down to one row and two columns, and up to the whole page. Narrower than 220 dp, or from 130% text size, each event takes the first widget's two lines, under 220 dp as a narrow row. It redraws together with the first widget. Add it with **Add today widget** in the app.

## Look

Eight styles, picked per widget with a background from 0 to 95%. The background fades out over the widget's last 4 dp; Metro's stays a sharp rectangle.

| Style | Look |
|---|---|
| **RSVP** | Synth in the logo's colours: an orange-to-red line, the date's glow, the day lines and the time-left label in orange, a dark navy background, and every text in the website's font, Chakra Petch |
| **Synth** (the default) | glowing borders and a pill in the event's colour, a pink-to-cyan line; today's cards lighter with a thicker border, and a bar against the card's side in place of the pill for what is on now |
| **Classic** | a pill, but no border, glow or lines |
| **Sunset** | plum cards, a date from yellow to pink, a sunset edge on today's cards |
| **Ticket** | a ticket per event: a stub in the event's colour with the time, paper with the title |
| **Board** | a departures board: a flap per word of the date, times in their own column, a lamp in the event's colour |
| **Material** | colours from the wallpaper, light or dark with the phone's theme; a day's events join into a group |
| **Metro** | flat square tiles, today's in cobalt blue, light or dark with the phone's theme |

In Synth, Classic and RSVP the text stands on the wallpaper: below 65% background it has a dark shadow. In the other five every text stands on a plate of its own, so it meets WCAG AA on any wallpaper at any background. The refresh button's code stays behind one constant (`SHOW_REFRESH` in `WidgetSize.kt`); the widget list's picture (`calendar_widget_preview.xml`) has none whatever it says, and three `dateRoom` tests in `WidgetSizeTest.kt` expect it hidden. Ticket and Board put the time beside the title from 220 dp wide and under 130% text size. With the place of the time on Right their time column goes: Ticket keeps a narrow band in the event's colour, Board its lamp. `WidgetStyle.kt` and `Plates.kt` hold what differs per style, and `WidgetStyleTest.kt` calculates the contrast.

Synth, RSVP and Sunset draw the date and day headings as images in Chakra Petch, because a home screen doesn't load an app's own font; Board draws its date as an image too. RSVP draws every other text of a widget as an image as well. Those images of one update stay under two thirds of Android's limit for a widget's images (6 x screen width x height in bytes): from the row that would pass it, the rows have the phone's font. A letter the font lacks shows in the phone's font. The PNG images come from [`tools/make_images.py`](tools/make_images.py) and are committed; run it again only to change them.

The app screen, every widget's settings panel and their dialogs wear RSVP's own colours: Synth in the logo's colours, dark in both phone themes. The texts on the app screen and in the settings stay short: at most 80 characters in sight, a longer explanation behind an (i) button whose string in `strings.xml` ends in `_more` (`StringsTest` reads the file).

## Build

Needs JDK 21 and the Android SDK (platform 37.0, build-tools 37.0.0). Point `JAVA_HOME` at JDK 21 and `ANDROID_HOME` at the SDK (or set `sdk.dir` in `local.properties`), then:

```
./gradlew build
```

This runs the unit tests and Android lint and builds both variants. A Kotlin or lint warning fails it; the lint checks for newer versions of Gradle and libraries are off.

## Test on a phone

```
./gradlew installDebug
```

The debug build has its own app ID (`dev.roelstevens.rsvp.debug`) and the name "RSVP debug", so it never replaces a release. It also takes a message from adb that draws the widgets with made-up events on a plain backdrop, for screenshots (see `app/src/debug/.../TestWidgetReceiver.kt`). With more than one device, set `ANDROID_SERIAL` first. Open the app, allow access to your calendars, press **Add widget**, then tick the calendars to show in the widget's [settings](#settings).

## After installing

Open the app and follow the steps on its screen: allow access to your calendars, keep that access, add a widget, and pick its calendars. Once a widget is placed, the app screen lists it with an **Edit** button. Android can take calendar access away when you don't use RSVP for months; the step for it opens the App info page, where the switch under "Unused app settings" stops that.

## CI

`.github/workflows/ci.yml` follows the repo's visibility. Public: `./gradlew build` and the tests of the wiki script run on each pull request and each push to `main`. Private: it runs only when started by hand (**Actions → CI → Run workflow**), and only builds the release variant, without tests (lint checks only for fatal errors).

## Wiki

The GitHub wiki is generated from `README.md` and `docs/`, on each push to `main` that changes them: `.github/workflows/wiki.yml` runs `.github/scripts/wiki-from-docs.py` (tests: `.github/scripts/tests/test-wiki-from-docs.py`). Change the docs, never the wiki: an edit made in the wiki is overwritten on the next run.

## Release

`.github/workflows/release.yml` is started by hand only, on `main` (**Actions → Release → Run workflow**). Its `build` job tests and builds with a read-only token and no secrets, and uploads the unsigned APK. Its `release` job holds the signing secrets, runs no build code, signs, checks the certificate, and attaches `rsvp-{version}.apk` and `mapping.txt` (R8's name mapping, for readable crash reports) to a GitHub release. The release variant is shrunk with R8. The first run needs, with both secrets in the `release` environment (limit its deployment branches to `main`):

- the secret `RSVP_KEYSTORE_BASE64`: the release keystore, Base64-encoded. It holds one key, with the same password as the keystore;
- the secret `RSVP_KEYSTORE_PASSWORD`;
- the repo variable `RSVP_CERT_SHA256`: the SHA-256 fingerprint of the release certificate.

The release APK asks to read calendars and to set exact alarms, nothing else.

To install or update it from the PC over USB, run `adb install -r rsvp-{version}.apk`. After a first install, follow the steps under [After installing](#after-installing).

## Credits

RSVP is based on the calendar widget by Francisco Franco, [Calendar Widget Agenda Planner](https://play.google.com/store/apps/details?id=com.franco.agenda) (also called Home Agenda). I used it for years. Thank you, Francisco!

I really appreciate his work. I only rebuilt the widget because it no longer seems to be updated (the last update I know of is from July 2025), and on my phone a tap on its top bar no longer opens Google Calendar. RSVP is written from scratch and has none of its code.

Do you use and like RSVP? Then please support Francisco: buy [his widget on Google Play](https://play.google.com/store/apps/details?id=com.franco.agenda), or try his new one, [Super Agenda](https://play.google.com/store/apps/details?id=com.franco.superagenda).

## Licence

All rights reserved: see [`LICENSE`](LICENSE). Code from others is not merged. The font keeps the SIL Open Font License ([`OFL.txt`](app/src/main/assets/OFL.txt)); the Gradle wrapper and the Kotlin libraries in the app keep the Apache License 2.0 ([`Apache-2.0.txt`](app/src/main/assets/Apache-2.0.txt)).
