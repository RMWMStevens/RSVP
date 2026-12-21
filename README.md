# RSVP

A home screen calendar widget for Android 12 and newer. So far it shows today's date; a tap opens Google Calendar at today. Decisions: [`docs/decisions/`](docs/decisions/README.md).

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

The debug build has its own app ID (`dev.roelstevens.rsvp.debug`) and the name "RSVP debug", so it never replaces a release. With more than one device, set `ANDROID_SERIAL` first. Open the app and press **Add widget**.

## Release

`.github/workflows/ci.yml` is started by hand only (**Actions → CI → Run workflow**). It tests, builds, signs and checks the certificate, and on `main` attaches `rsvp-{version}.apk` to a GitHub release. The first run needs:

- the secret `RSVP_KEYSTORE_BASE64`: the release keystore, Base64-encoded;
- the secret `RSVP_KEYSTORE_PASSWORD`;
- the repo variable `RSVP_CERT_SHA256`: the SHA-256 fingerprint of the release certificate.

The release APK asks for no permissions.

## Font

The date uses Chakra Petch (SIL Open Font License, `app/src/main/assets/chakra-petch-OFL.txt`).
