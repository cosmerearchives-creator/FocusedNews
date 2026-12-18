# FocusedNews

An Android app for tightly focused news search: type keywords and get only the articles about them.

## How it works

- `core/` is a plain Kotlin library (no Android needed). It parses the search, sends it to every
  news source at once, then merges, de-duplicates, filters and ranks the results.
- `app/` is the Android app (Kotlin + Jetpack Compose): a search box, a "mention every keyword"
  switch, and a list of results that open in the browser.

### Search syntax

| Type | Meaning |
|---|---|
| `climate policy` | both words |
| `"electric cars"` | exact phrase |
| `tesla OR rivian` | either word |
| `-opinion` | leave out articles with this word |

### News sources

| Source | Key needed | Notes |
|---|---|---|
| [GDELT DOC 2.0](https://blog.gdeltproject.org/gdelt-doc-2-0-api-debuts/) | No | Worldwide news, about the last 3 months |
| [The Guardian Open Platform](https://open-platform.theguardian.com/access/) | Yes, free | Full archive. Free key is for non-commercial use |

Without a Guardian key the app searches GDELT only.

## Build

Requirements: JDK 17+ and, for the app, the Android SDK (Android Studio installs it).

```sh
./gradlew :core:test                 # core library tests, JDK only
./gradlew :app:assembleDebug         # debug APK, needs the Android SDK
```

If no Android SDK is found (`ANDROID_HOME` or `sdk.dir` in `local.properties`), the build
includes only `:core`.

### Guardian API key

Get a free key at https://open-platform.theguardian.com/access/ and add it to
`local.properties` (never commit it):

```
guardian.apiKey=YOUR_KEY
```

or set the `GUARDIAN_API_KEY` environment variable when building. For GitHub Actions, add it as a
repository secret named `GUARDIAN_API_KEY`.

Note: a key built into an APK can be extracted. That is fine for personal use. Before publishing
on the Play Store, move the key to a small server that proxies the requests.

## CI

`.github/workflows/build.yml` runs the core and app unit tests and builds a debug APK on every
push. The APK is attached to each run as an artifact.

## Install and auto-update (GitHub Releases + Obtainium)

Every push to `main` builds a signed APK and publishes it on the
[Releases page](https://github.com/cosmerearchives-creator/FocusedNews/releases).
On the phone, install [Obtainium](https://github.com/ImranR98/Obtainium), add this repository's
URL as an app, and it installs FocusedNews and keeps it updated.

Release signing needs two repository secrets (Settings → Secrets and variables → Actions):

- `RELEASE_KEYSTORE_BASE64`: the release keystore, base64-encoded
- `RELEASE_KEYSTORE_PASSWORD`: its password (store and key use the same one, alias `focusednews`)

Keep a private backup of the keystore. If it is lost, phones must uninstall and reinstall the app
once to accept a new key.
