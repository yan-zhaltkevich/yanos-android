# Plan

YanOS for Android grows in slices. Each one ships on its own and leaves the app better than it was.

## 1. Sign-in and music in the background (0.1, done)

- Google sign-in (Credential Manager + Firebase Auth, project `yanos-app`).
- Linking Telegram from the app.
- Music: the whole library with covers, search, *Play* and *Shuffle*, a mini player and a full player.
- Media3 playback in a foreground service: lock screen, notification, headphones, Bluetooth, audio focus.
- A disk cache for songs already played.
- The interface in English, Russian, Ukrainian, Polish, German, Spanish and Chinese; light and dark follow the system.

## 2. All of YanOS (0.2, done)

- Five tabs like the web app: Home, App Store, Drive, Music, Settings.
- The App Store with the collection, and mini-apps full screen with the YanOS SDK.
- Drive: browse, search, upload, rename, move, delete, new folder, send to Telegram, view photos and videos.
- Settings: Telegram link and unlink, theme and accent colour, language, updates from GitHub, Developer, admin+.
- The web app's own words in all seven languages.

## 3. Offline music and tags (0.3, this version)

- *Download all music*, or single songs, over Wi-Fi only or not; new songs come down by themselves.
- Offline: YanOS opens with the saved account and library and plays what is on the phone.
- Covers read from the files themselves.
- Edit a song's tags and cover in the MP3 file; the new file replaces the old one in YanOS and Telegram.
- The API replaces a file's content in place (`PUT /v1/drive/<id>/content`), so an edited song keeps its id and place,
  and takes a cover in front of an uploaded song as Telegram's preview.

## 4. Music, finished

- Resume where you left off after a restart (`onPlaybackResumption`, the last queue on disk).
- Offline playlists: keep chosen songs on the phone.
- *Send to Telegram* for songs over 20 MB (`POST /v1/drive/<id>/send`).
- Upload in the background with WorkManager, so it carries on when the app is closed.

## 5. Photo sync

- WorkManager uploads new photos and videos from the gallery into `Photos/<year>/<month>` in Drive.
- Choices: Wi-Fi only, only while charging, which folders.
- API work needed first: a content fingerprint in the file's meta so a reinstall does not upload everything again.
  Telegram takes at most 50 MB from a bot in one go, so bigger videos need uploads in pieces.

## 6. Video

- Picture in picture.
- Telegram gives bots files up to 20 MB, so a longer video plays only if it is stored in 19 MB pieces (the import
  already stores big files this way; uploads will have to as well).

## 7. Release

- A release signing key (kept outside the repository) and its SHA-1 in Firebase.
- Signed APKs on GitHub Releases, built by GitHub Actions (the app already checks for them and installs them).
