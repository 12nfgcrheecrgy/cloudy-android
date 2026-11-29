# AGENTS.md

## Code map

- `MainActivity` sets the Compose content; `CloudyApp` is the app container (manual DI): `settings` (DataStore), `netease` (API), `account` (who is signed in), `player` (queue + Media3 controller), `download`, `localLibrary`, `recognizer`, `sleepTimer`.
- `data/netease`: the NetEase API, ported call by call from the desktop `internal/netease`. `Eapi.kt` seals requests (AES-128-ECB, MD5 digest, 52-char device ID). `NeteaseClient.kt` is the whole surface; `SessionCookieJar` keeps MUSIC_U/__csrf/NMTID; `SessionStore` encrypts them with the Keystore (falling back to plain prefs). `Models.kt` mirrors the Go structs (`@SerialName` for the wire names; arrays are non-null with defaults).
- `data/store/SettingsRepository.kt`: the stored choices, the counterpart of the desktop settings.json.
- `player`: `PlaybackService` (Media3 session + stream cache), `PlayerRepository` (queue, generation counters, local files, fades), `FloatingLyricsService` (desktop lyrics overlay), `SleepTimer`.
- `lyrics/LyricsParser.kt`: LRC/YRC, ported from the desktop `internal/lyrics`.
- `recognition`: the audio fingerprint ported from the desktop's recognition library (KISS FFT, peaks, zlib+AES, adaptive durations) plus `Recognizer` (mic + match API).
- `audio/AudioEffects.kt`: system equalizer/bass boost on the player's audio session.
- `ui`: `CloudyNavHost` (routes and bottom bar), `theme` (appearance and accent), `pages/*` (one file per page, named after the desktop page it follows), `components` (shared row, backdrop).

## Threads

State lives in `StateFlow`s changed on the main thread. Blocking work runs on `Dispatchers.IO` and returns via coroutines. Generation counters (`playGen`, `lyricsGen`, `accountGen`) drop replies a newer action made stale — the desktop's pattern, and the fix for its #150/#152/#153/#156 bugs.

## Tests

JVM tests only (`app/src/test`). Cover logic that can actually break: the eapi sealing (decrypt round-trip), the LRC/YRC parser (expectations taken from the desktop's Go tests), the fingerprint (structure recovered by decryption, adaptive buckets, resampling), settings mapping, time/byte formatting. Do not test Compose layouts or wording.

Run `./gradlew :app:testDebugUnitTest`, then `./gradlew :app:assembleDebug`. CI: `.github/workflows/build.yml`.

## The interface

The desktop's settings design carries over: a row is its name and one control, controls are a switch, a segmented control, a value with ⌄, or an accent action; corners 8/14/20/26. Colors come from `MaterialTheme.colorScheme`; the player page may take its colours from the cover. Don't add another look without saying why.

## Android notes

- minSdk 26, target 35. AGSL (silk backdrop) needs 33+; the palette wash is the fallback.
- Media3's `SessionToken(Context, ComponentName)` is `@UnstableApi`: opt in with `@androidx.annotation.OptIn(UnstableApi::class)`.
- `SessionStore` and the DataStore read fall back rather than crash at start.
- Release signing reads `keystore.properties` (ignored); without it the release build is unsigned.
