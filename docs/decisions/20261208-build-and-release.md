# Build and release

Sources: the features "Walking skeleton" and "Resize to any reasonable size". Only Roel's decisions are here.

## 1. What is the app written in?

**Decision:** Kotlin (Roel, 2026-12-08, from a note line).

**Alternatives**
- **Kotlin (chosen):** the usual language for Android; widgets need no extra runtime.
- **C# with .NET for Android:** Roel knows it, but every widget update would start the .NET runtime first.

**Why:** Roel wants a fast, light, Android-native widget. **Undo:** a rewrite.

## 2. How does the app get on the phone?

**Decision:** built from a private GitHub repo and installed from the PC over USB; the Play Store only if Android leaves no other way (Roel, 2026-12-08, from a note line).

**Alternatives**
- **GitHub and a USB install (chosen):** no store, no developer account, no fee.
- **Play Store:** $25 once and an ID check.

**Why:** the app is for Roel's own phone. **Undo:** easy: publish to the store later.

## 3. What is the app's ID?

**Decision:** `dev.roelstevens.rsvp` (Roel, 2026-12-08, from a note line).

**Alternatives:** Not recorded, to fill in with Roel.

**Why:** Roel's own domain, reversed. **Undo:** not possible without uninstalling the app.

## 4. Which phone gets which builds?

**Decision:** every test build goes to the ASUS Zenfone 9; the Pixel 11 gets only releases (Roel, 2026-12-08, from a note line).

**Alternatives:** Not recorded, to fill in with Roel.

**Why:** the Pixel is Roel's daily phone. **Undo:** easy.

## 5. Where is the backup of the release key?

**Decision:** in Roel's private cloud storage (STACK), in its own folder for RSVP (Roel, 2026-12-08, from a note line).

**Alternatives:** Not recorded, to fill in with Roel.

**Why:** a lost key means uninstalling the app to update it, which removes the widget. **Undo:** easy: move the copy.

## 6. When does the build pipeline run?

**Decision:** not yet: it is set up, but it only starts by hand, and nobody starts it for now (Roel, 2026-12-21, from a note line).

**Alternatives**
- **Set up, by hand only (chosen):** uses no paid build minutes; no release is made until Roel says so.
- **On each merge to the main branch:** a release for every change, at the cost of build minutes.

**Why:** Roel does not want to use any build minutes now. **Undo:** easy: add the automatic start.

## 7. How is a tablet tested?

**Decision:** once on Roel's Samsung tablet, uninstalled afterwards (Roel, 2026-12-22, from the autopilot question). A fold is not tested.

**Alternatives**
- **Roel's Samsung tablet (chosen):** a real launcher.
- **Android's emulator on the PC:** about 2.6 GB to install.
- **Only the phone:** no tablet launcher.

**Why:** not recorded, to fill in with Roel. **Undo:** nothing to undo.
