# Build and release

Source: the features "Walking skeleton", "Resize to any reasonable size" and "Copyright notice and public readiness", "Maintenance pass 2026-12-30", and the health check of 2026-12-23. Only Roel's decisions are here.

## 1. What is the app written in?

**Decision:** Kotlin (Roel, 2026-12-08, from a note line).

**Alternatives**
- **Kotlin (chosen):** the usual language for Android; widgets need no extra runtime.
- **C# with .NET for Android:** Roel knows it, but every widget update would start the .NET runtime first.

**Why:** Roel wants a fast, light, Android-native widget. **Undo:** a rewrite.

## 2. How does the app get on the phone?

**Decision:** built from its GitHub repo and installed from the PC over USB; the Play Store only if Android leaves no other way (Roel, 2026-12-08, from a note line).

**Alternatives**
- **GitHub and a USB install (chosen):** no store, no developer account, no fee.
- **Play Store:** $25 once and an ID check.

**Why:** the app is for Roel's own phone. **Undo:** easy: publish to the store later.

## 3. What is the app's ID?

**Decision:** `dev.roelstevens.rsvp` (Roel, 2026-12-08, from a note line).

**Alternatives:** Not recorded, to fill in with Roel.

**Why:** Roel's own domain, reversed. **Undo:** not possible without uninstalling the app.

## 4. Which phone gets which builds?

**Decision:** every test build goes to the ASUS Zenfone 9; the Pixel 9 Pro gets only releases (Roel, 2026-12-08, from a note line).

**Alternatives:** Not recorded, to fill in with Roel.

**Why:** the Pixel is Roel's daily phone. **Undo:** easy.

## 5. Where is the backup of the release key?

**Decision:** in Roel's private storage (Roel, 2026-12-08, from a note line).

**Alternatives:** Not recorded, to fill in with Roel.

**Why:** a lost key means uninstalling the app to update it, which removes the widget. **Undo:** easy: move the copy.

## 6. When does the build pipeline run?

**Decision:** not yet: it is set up, but it only starts by hand, and nobody starts it for now (Roel, 2026-12-21, from a note line).

**Alternatives**
- **Set up, by hand only (chosen):** uses no paid build minutes; no release is made until Roel says so.
- **On each merge to the main branch:** a release for every change, at the cost of build minutes.

**Why:** Roel does not want to use any build minutes now. **Undo:** easy: add the automatic start.

**Replaced by** [record 9](#9-which-checks-run-by-themselves) (2026-12-22): the tests now run by themselves while the repo is public; a release still starts by hand only, and Roel asked for the first one on 2026-12-23.

## 7. How is a tablet tested?

**Decision:** once on Roel's Samsung tablet, uninstalled afterwards (Roel, 2026-12-22, from the autopilot question). A fold is not tested.

**Alternatives**
- **Roel's Samsung tablet (chosen):** a real launcher.
- **Android's emulator on the PC:** about 2.6 GB to install.
- **Only the phone:** no tablet launcher.

**Why:** not recorded, to fill in with Roel. **Undo:** nothing to undo.

## 8. Who may see and reuse the code?

**Decision:** the repo goes public, with a copyright notice, no open licence and no outside code merged (Roel, 2026-12-22, from a note line).

**Alternatives**
- **Public, all rights reserved (chosen):** others may view and fork on GitHub, not reuse.
- **Public with an open licence:** others may reuse and sell it.
- **Stay private:** paid build minutes.

**Why:** only for the free build minutes. **Undo:** private again is one setting, but copies others made stay.

## 9. Which checks run by themselves?

**Decision:** tests and lint while the repo is public; a faster build without tests when it is private (Roel, 2026-12-22, from a note line).

**Alternatives**
- **Full when public, fast when private (chosen):** tests run by themselves only when they are free.
- **By hand only:** no build minutes, but nothing runs the tests by itself.

**Why:** build minutes are free in a public repo. **Undo:** easy: change the pipeline.

**Replaces** [record 6](#6-when-does-the-build-pipeline-run), for the tests.

## 10. Does the release job run build code next to the signing key?

**Decision:** no: two jobs. `build` has no secrets and a read-only token and uploads the unsigned APK; `release` holds the secrets, runs no Gradle and only signs, checks and publishes (Roel, 2026-12-23, from the health note pick).

**Alternatives**
- **Two jobs (chosen):** a bad plugin can change the APK, but not take the key.
- **One job, as before:** a bad plugin or action could read the key at the sign step and sign fake updates.

**Why:** with the key, someone can sign an APK that installs as an update over the real one. **Undo:** easy: merge the jobs again.

## 11. What watches the app's dependencies?

**Decision:** Dependabot, weekly, for Gradle and GitHub Actions (Roel, 2026-12-23, from the health note pick).

**Alternatives**
- **Dependabot (chosen):** a newer version of a library, plugin or action opens a pull request. Alerts for known holes in Gradle packages also need the repo setting Automatic dependency submission.
- **Nothing, as before:** GitHub's alerts do not see Gradle packages, so a known hole gives no alert.

**Why:** without a watcher nobody hears of a newer version, and GitHub's alerts see no Gradle packages until Automatic dependency submission is on. **Undo:** easy: remove `dependabot.yml`.

## 12. Is the release APK shrunk?

**Decision:** yes: R8 with resource shrinking, without the kotlin compiler metadata files, and `mapping.txt` attached to each release (Roel, 2026-12-23, from the health note pick and the autopilot answer).

**Alternatives**
- **Shrunk (chosen):** the APK drops from 2.46 MB to about 0.29 MB.
- **Not shrunk, as before:** 2.46 MB, most of it the Kotlin library.

**Why:** a smaller APK downloads and installs faster; the mapping file keeps crash reports readable. **Undo:** easy: turn R8 off.

## 13. Does the script that measures contrast in screenshots stay?

**Decision:** no, it is deleted (Roel, 2026-12-30, from the autopilot question).

**Alternatives**
- **Delete it (chosen):** the colours are already checked by a test.
- **Keep it and fix its folder:** it still fits only the screenshots of 2026-12-25.

**Why:** it pointed at a folder on one PC and fitted one set of pictures. **Undo:** easy: take it from the history.
