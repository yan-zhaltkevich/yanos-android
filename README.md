# YanOS for Android

The native Android app of [YanOS](https://github.com/yan-zhaltkevich/yanos-next): your files, music and apps in one
calm place on every device. Written in Kotlin with Jetpack Compose. Only the App Store's mini-apps run in a web view,
each in its own sealed box, as they do in the web app.

- **Home**: a greeting, what is playing, your Drive, your app collection and what YanOS offers.
- **App Store**: categories, search, featured and new apps, an app page with screenshots, *Get* to add an app to your
  collection, and mini-apps that open full screen with the YanOS SDK (language, theme, their own storage, haptics).
- **Drive**: folders, search, upload from the phone, rename, move, delete, new folder, send to Telegram, photos
  with pinch to zoom, video, and any other file handed to the app that opens it.
- **Music**: every song plays in the background, with the screen off, from the lock screen, the notification shade,
  headphones, Bluetooth and the car. Upload songs from the phone. *Download all music* (or single songs) to play them
  with no internet, and edit a song's title, artist, album, year, genre, track number and cover right in its MP3 file.
- **Offline**: with no internet YanOS still opens with your account and music library, says so above the tab bar, and
  plays every downloaded song (and every song the player's cache holds whole).
- **Settings**: your account, Telegram (link and unlink), light, dark or system theme with five accent colours,
  the app's language, updates from GitHub Releases, Developer (publish a mini-app from a ZIP) and admin+.

## Install

Download `yanos-<version>.apk` from [Releases](https://github.com/yan-zhaltkevich/yanos-android/releases) and open it on
the phone (Android 10 or newer). After that YanOS looks for new versions there by itself, and *Settings → Updates*
installs them.

## How it works

- **Sign-in.** The system Google account sheet (Credential Manager) gives a Google ID token, Firebase Auth turns it
  into a YanOS account, and every call to the [YanOS API](https://github.com/yan-zhaltkevich/yanos-next/blob/main/worker/src/api.js)
  carries the Firebase ID token, exactly as the web app does. Firebase keeps the session and refreshes the token.
- **Telegram.** Drive and Music keep their files in your own chat with the YanOS bot. If Telegram is not linked yet,
  the app opens the bot with a one-time link and notices by itself when you press *Link*.
- **Playback.** `PlaybackService` is a Media3 `MediaSessionService` running ExoPlayer as a foreground service of the
  `mediaPlayback` type. It takes audio focus, pauses when headphones are unplugged and holds a network wake lock while
  it plays. The queue holds `yanos://track/<id>`; right before a song loads, the app asks the API for a signed link
  (`GET /v1/drive/<id>/url`) and streams it. Played songs stay in a 1 GB disk cache keyed by the song's id, so they
  play again without the network.
- **Mini-apps.** A WebView shows a small page of the app's own (`https://appassets.androidplatform.net/host/`) that
  holds the mini-app in an iframe with the same sandbox as the web app. The YanOS bridge
  (`WebViewCompat.addWebMessageListener`) is given to that page only, never to the mini-app's frame: the mini-app
  speaks the SDK's `postMessage` to the page, and the page relays it. So a mini-app gets exactly what it gets on the
  web (`hello`, its own `storage`, `haptic`, `close`, the `theme` event) and nothing of your Drive or account.
- **Uploads.** Files stream from the phone to `POST /v1/drive/upload` with their length and a progress bar; Telegram
  takes at most 50 MB from a bot, so bigger files are refused before they are sent.
- **Updates.** The app reads the newest release of this repository from the GitHub API, downloads its `.apk` and hands
  it to the system installer (`PackageInstaller`); you confirm the install. Android installs it only if it is signed
  with the same key as the copy on the phone.
- **Offline music.** Downloads run in WorkManager (only over Wi-Fi unless you allow mobile data) into the app's own
  storage, `files/offline/music/<id>`, with a cover per song (from the file's ID3 tag, or Telegram's preview) and the
  last library as JSON. A downloaded song is read from the phone and never streamed again; a song already played comes
  out of the player's cache instead of the network, and its cache copy is dropped, so nothing is stored twice.
- **Editing tags.** `data/Id3.kt` reads and writes ID3 v2.2, 2.3 and 2.4 (keeping every frame it does not edit, and
  the audio byte for byte). The edited MP3 replaces the old one in place (`PUT /v1/drive/<id>/content`): the song keeps
  its id, place and date, Telegram reads the new title and artist from it, and the old message leaves the chat.
- **Covers for Telegram.** Telegram makes no preview from a song's cover when a bot sends it, so the app sends one
  along (a 320 px JPEG put in front of the file, `x-thumb-size` bytes long) when it uploads or edits a song.
- **Limits.** Telegram hands bots files up to 20 MB, so bigger files show as *open in Telegram* (imported files kept
  in pieces open fine).
- **Frosted bars.** The tab bar, the player and the upload and offline bars blur what scrolls under them
  ([Haze](https://github.com/chrisbanes/haze), RenderEffect on Android 12 and newer, plain glass before).
- **Words.** The interface uses the web app's own text in all seven languages: `tools/import-strings.mjs` turns
  `yanos-next/web/lang/*.js` into `values*/strings_web.xml`. Text only this app has is in `strings.xml`.

## Build

Requirements: JDK 17 or newer and the Android SDK (platform 36). Then:

```bash
./gradlew assembleDebug
```

Tests (the ID3 editor against hand-made tags of every version):

```bash
./gradlew testDebugUnitTest
```

The APK is in `app/build/outputs/apk/debug/`. Install it with `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

Google sign-in only works for an APK signed with a certificate registered for `app.yanos.android` in the Firebase
project `yanos-app` (Project settings → Your apps → SHA certificate fingerprints). To build against your own YanOS,
register an Android app in your Firebase project and change the values in
[`Config.kt`](app/src/main/java/app/yanos/android/Config.kt): they are public identifiers, not secrets.

Release builds are signed with a key kept outside the repository: put `storeFile`, `storePassword`, `keyAlias` and
`keyPassword` in `~/.android-keys/yanos-android.properties` (or pass `-Pyanos.signing=/path/to/file`), then run
`./gradlew assembleRelease`.

## Layout

| Path | What it is |
| --- | --- |
| `Config.kt` | Where YanOS lives: the API address and the Firebase project's public identifiers. |
| `data/Auth.kt` | Google sign-in through Credential Manager and Firebase Auth. |
| `data/Api.kt` | The YanOS API client (OkHttp): account, Telegram, Drive, music, apps, app storage, admin+. |
| `data/Prefs.kt` | Theme and accent colour, kept on the phone. |
| `data/Uploads.kt` | Uploads from the phone to Drive and Music, with progress. |
| `data/Updates.kt` | The update check on GitHub Releases and the installer. |
| `data/Offline.kt`, `data/MusicDownloads.kt` | Music on the phone for offline, the network state, the download job. |
| `data/Id3.kt`, `data/Retag.kt` | MP3 tags: reading, writing, and putting the edited file in place of the old one. |
| `apps/MiniAppActivity.kt` | A mini-app in its sealed box, and the SDK bridge. |
| `play/PlaybackService.kt` | The media session service: background playback, recovery from failed songs. |
| `play/Tracks.kt` | Song addresses, signed links, the disk cache. |
| `play/PlayerConnection.kt` | The screens' MediaController. |
| `ui/` | Compose screens: the tabs (Home, App Store, Drive, Music, Settings), the player, the viewers. |
| `tools/import-strings.mjs` | Copies the web app's words into Android string resources. |

The roadmap is in [docs/PLAN.md](docs/PLAN.md).

## License

[MIT](LICENSE)
