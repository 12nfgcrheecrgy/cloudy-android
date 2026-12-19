# AGENTS.md

## Code map

- `MainActivity` sets the Compose content; `CloudyApp` is the app container (manual DI): `settings` (DataStore), `netease` (API), `account` (who is signed in), `player` (queue + Media3 controller), `download`, `localLibrary`, `recognizer`, `sleepTimer`, `db` (Room ledger/analysis/recognition/jobs), `listenLog`, `together`, `updates`.
- `data/netease`: the NetEase API, ported call by call from the desktop `internal/netease`. `Eapi.kt` seals requests (AES-128-ECB, MD5 digest, 52-char device ID). `NeteaseClient.kt` is the whole surface; `SessionCookieJar` keeps MUSIC_U/__csrf/NMTID; `SessionStore` encrypts them with the Keystore (falling back to plain prefs). `Models.kt` mirrors the Go structs (`@SerialName` for the wire names; arrays are non-null with defaults).
- `data/store/SettingsRepository.kt`: the stored choices, the counterpart of the desktop settings.json.
- `player`: `PlaybackService` (Media3 session + stream cache), `PlayerRepository` (queue, generation counters, local files, fades), `FloatingLyricsService` (desktop lyrics overlay), `SleepTimer`.
- `lyrics/LyricsParser.kt`: LRC/YRC, ported from the desktop `internal/lyrics`.
- `lyrics/OtherWordLyrics.kt`: when NetEase has only line-timed lyrics, the AMLL TTML database supplies word timing; failure keeps NetEase's lines.
- `recognition`: the audio fingerprint ported from the desktop's recognition library (KISS FFT, peaks, zlib+AES, adaptive durations) plus `Recognizer` (mic, MediaProjection system audio on Android 10+, match API), `SystemCaptureService` (a mediaProjection foreground service) and the `SystemCapture` state shared with the recognition page.
- `data/local/LocalLibrary.kt`: scans MediaStore and imports files the user picks; formats the system cannot open (WMA, AIFF, DSD and anything FFmpeg knows) are converted to PCM WAV by `dev.ffmpegkit-maintained:ffmpeg-kit-audio`, and the imported files are listed in `local-imports.json`. `LocalMusicPage` has the 导入 action.
- `speech/VoskSpeech.kt`: podcast captions on Android — FFmpeg makes 16 kHz mono PCM, a Vosk small Chinese model (`vosk-model-small-cn-0.22`, downloaded on first use, about 44 MB) runs offline, word times become caption lines, and `CaptionStore` saves them per programme; the podcast page offers 字幕 on each episode.
- `audio/AudioEngine.kt`: the Media3 AudioProcessor chain — ten-band EQ, presets, 8D/360°, bass, wide/stage, voice, reverb, preamp and soft limit — configured from settings and auto-picked by song tags for 智能音效/情绪调音. `PlaybackService` puts it in a custom `AudioSink`; the old system `AudioEffects.kt` is no longer attached.
- `audio/AudioAnalysis.kt`: a tap processor after the effects, feeding live spectrum/waterfall and approximate LUFS, BPM and key to the analysis page.
- `player/MiniWindowService.kt`: the floating mini player (overlay); `FloatingLyricsService.kt` is the desktop-lyrics overlay and follows the desktop lyrics settings.
- `data/listen/ListenLogRepository.kt`: local listening ledger in Room, weekly report, and NetEase's play log (setting-controlled).
- `data/together/TogetherRepository.kt`: one NetEase 一起听 room, polling/heartbeat, remote command application with echo suppression, and local play/pause/song/seek reporting.
- `updates/UpdateRepository.kt`: GitHub Releases check, ABI APK choice, download and FileProvider install; an empty repo shows "未配置更新源".
- `diagnostics/CrashLog.kt`: uncaught exceptions saved to `crash.log`, shown/copied from About.
- `ui/kit/Kit.kt`: the settings-row and control kit (toggles, segmented, value+⌄, accent action, sliders, empty/error states). Rows use long-press for the desktop hover description.
- `ui`: `CloudyNavHost` (routes and bottom bar), `theme` (appearance and accent), `pages/*` (one file per page, named after the desktop page it follows), `components` (shared row, backdrop).
- `ui/pages`: new pages include `StylePage`, `RadarPage`, `RadioPage`, `HistoryPage`, `ListenPage`, `UserPage`, `WikiPage`, `MessagesPage`, `ChatPage`, `TogetherPage`, `AnalysisPage`, `ThanksPage`.
- `docs/desktop-parity-1.5.2.md`: the feature matrix against desktop 1.5.2, including platform differences.

## Threads

State lives in `StateFlow`s changed on the main thread. Blocking work runs on `Dispatchers.IO` and returns via coroutines. Generation counters (`playGen`, `lyricsGen`, `accountGen`) drop replies a newer action made stale — the desktop's pattern, and the fix for its #150/#152/#153/#156 bugs.

## Tests

JVM tests only (`app/src/test`). Cover logic that can actually break: the eapi sealing (decrypt round-trip), the LRC/YRC parser (expectations taken from the desktop's Go tests), the fingerprint (structure recovered by decryption, adaptive buckets, resampling), settings mapping, time/byte formatting. Do not test Compose layouts or wording.

Run `./gradlew :app:testDebugUnitTest`, then `./gradlew :app:assembleDebug`. CI: `.github/workflows/build.yml`.

## The interface

The desktop's settings design carries over: a row is its name and one control, controls are a switch, a segmented control, a value with ⌄, or an accent action; corners 8/14/20/26. Colors come from `MaterialTheme.colorScheme`; the player page may take its colours from the cover. Don't add another look without saying why.

The desktop's hover descriptions become a long press on the row name on touch devices. The settings are grouped into Play, Sound, Lyrics/Now Playing, Appearance, Home, Downloads/Cache, and About/Updates; use `ui/kit`'s `SettingRow`/`SegmentedControl`/`ChoiceControl`/`ActionControl`/`SliderSetting` and `KitPage` rather than Material's default look. Playback-page backdrops are in `ui/components/NowPlayingBackdrop.kt`; lyric styles and the karaoke sweep are in `ui/components/Stage.kt`.

## Android notes

- minSdk 26, target 35. AGSL (silk backdrop) needs 33+; the palette wash is the fallback.
- Media3's `SessionToken(Context, ComponentName)` is `@UnstableApi`: opt in with `@androidx.annotation.OptIn(UnstableApi::class)`.
- `SessionStore` and the DataStore read fall back rather than crash at start.
- Release signing reads `keystore.properties` (ignored); without it the release build is unsigned.
