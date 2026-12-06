# SoundFound

[![License: Unlicense](https://img.shields.io/badge/license-Unlicense-blue.svg)](https://unlicense.org)

An Android app that checks your favourite artists for new albums, EPs and
singles every day at a time you choose and sends a notification. The artist
list is imported from a plain TXT file — one name per line.

Everything runs on the phone: no server, no always-on PC, no account.

## Features

- **Three sources**: iTunes, Yandex Music (public API, no token) and Deezer;
  MusicBrainz as an optional extra. Sources are merged and duplicates are
  dropped by artist, title and year.
- **Last 24 hours**: the “Releases” tab shows only what came out in the past
  day, while everything still to come lives in a separate “Upcoming” tab.
  Both are sorted by release date.
- **Duplicate merging**: the same release from different platforms is shown
  once, even when titles differ by suffixes like “- Single” or
  “(Deluxe Edition)”.
- **Fixed check time**: an `AlarmManager` exact alarm plus a backup
  WorkManager job. The schedule is restored after a reboot, and the main screen
  shows when the next check is due.
- **No internet — the check moves an hour ahead** and retries automatically
  (up to 23 times) until the connection comes back.
- **Search and filters**: find a release by title or artist, and narrow the
  feed to albums, EPs or singles. The artist tab has a search field too.
- **Your preferred service**: settings let you choose where a release card
  opens — Auto, Yandex Music, iTunes or Deezer. The tag on the card shows the
  service that will open. Yandex deep links open the app, not the browser.
- **30-second previews**: tap the play button on a card to listen to an excerpt
  without leaving the app (provided by iTunes or Deezer).
- **Notifications** about new releases, failed checks and artists from the TXT
  list that could not be found. The number of new releases is passed as the
  notification badge, so launchers that support counts show it on the icon.
- **Album artwork** right in the release list.
- **Home-screen widget** with the latest releases and a refresh button.
- **Serverless Telegram digest**: the app calls the Bot API itself. You only
  need a bot token and a chat_id, both obtainable from the settings screen.
- **Export and backup**: the artist list as TXT, a full JSON copy, and a
  restore that merges data.
- **Themes**: system, light and dark (graphite with a teal accent); wallpaper
  colours (Material You) on Android 12+.
- **Two languages**: English and Russian, chosen on the first launch and
  switchable in Settings → Language. Notifications, the widget and the Telegram
  digest follow the same choice.
- **What's new**: after installing an update the app shows what changed in the
  new version, and the full version history is available in Settings → Updates.
- **Links**: the app website and the GitHub page open straight from Settings.
- **Anonymous install counter**: Settings → Statistics shows how many people
  installed the app. It is one anonymous empty request on first launch and can
  be switched off.
- **Back button**: pressing Back in Settings returns to the main screen instead
  of closing the app.
- **Event log**: checks, imports, errors, Telegram and updates are written to
  a text file; the log can be viewed in the app and saved as TXT
  (Settings → Data → “Event log”).
- **Self-update**: the app checks GitHub Releases, shows an “Update available”
  banner and installs the new version right from the app (asking for the
  install permission when needed).

## Ready-to-install APK

The latest build is on the
[Releases](https://github.com/Superomanello/SoundFound/releases/latest) page.
The APK is signed with a permanent release key, so updates install over the
previous version.

Requires Android 8.0 or newer (`minSdk 26`).

## Data sources

| Source | Status | Notes |
|---|---|---|
| **iTunes Search API** | on | No key needed, works reliably from Russia |
| **Yandex Music** | on | Public `api.music.yandex.net` API, no token, best catalogue for Russia |
| **Deezer** | optional | The catalogue can be incomplete from a Russian IP |
| **MusicBrainz** | optional | Blocked by some providers; enable it if it loads for you |

## TXT format

One artist per line. Empty lines and lines starting with `#` are ignored.
Encoding: UTF-8 or Windows-1251.

```
Metallica
Kino
Zemfira
# this is a comment
```

See `artists_example.txt` for a sample file.

## How to use

1. Install the APK and allow notifications.
2. Tap **“Import TXT”** and pick a file — the app looks up every artist in the
   catalogue and stores its ID.
3. In settings, choose the daily check time and, if you like, allow exact
   alarms.
4. Tap **“Check”** to fetch fresh releases immediately.
5. After that the check runs on its own every day at the chosen time.

Settings also let you pick sources, theme, the Telegram digest, export/backup
and update checks.

## Telegram digest

1. Create a bot with `@BotFather` and copy the token.
2. Paste the token into the app settings.
3. Send `/start` to the bot and tap **“Get chat_id”**.
4. Enable “Send the digest to Telegram”.

No server needed: the phone itself sends an HTTPS request to
`api.telegram.org`.

## Known limitations

- On Xiaomi, Huawei, Samsung and similar ROMs with aggressive battery saving,
  you have to allow autostart and background work, otherwise the system may
  delay the check.
- iTunes rate-limits requests, so importing and checking a large list
  (100+ artists) takes a few minutes. The app shows progress.
- If an artist is not found, it is not added — check the spelling.
- MusicBrainz may be unreachable with a particular provider. The other
  sources keep working.

## Building from source

You need JDK 17+ (tested on JDK 21) and the Android SDK with platform 35.

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.10.7-hotspot'
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SDK_ROOT=$env:ANDROID_HOME
& 'E:\backup_logs\ReleaseRadar\.tools\gradle-8.9\bin\gradle.bat' `
  -p 'E:\backup_logs\ReleaseRadar' :app:assembleRelease --no-daemon
```

The output is `app\build\outputs\apk\release\app-release.apk`.

Signing needs a `keystore.properties` file in the project root:

```properties
storeFile=keystore/release.keystore
storePassword=...
keyAlias=releaseradar
keyPassword=...
```

The key and passwords are **not** published in the repository. In CI they are
passed through the `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and
`KEY_PASSWORD` environment variables.

## Project structure

```
app/src/main/java/ru/releaseradar/
  MainActivity.kt          — entry point, themes, edge-to-edge
  RadarApp.kt              — Application class, log and notification channels
  App.kt                   — Compose UI and the settings screen
  Models.kt                — Artist, Release, release identity and dedupe
  Store.kt                 — JSON storage for the lists
  Settings.kt              — preferences in SharedPreferences
  Network.kt               — connectivity check
  ReleaseApi.kt            — iTunes, Yandex, Deezer, MusicBrainz
  ReleaseChecker.kt        — compares against seen releases, finds new ones
  Scheduler.kt             — exact alarm and backup job
  AlarmReceiver.kt         — receives the alarm
  BootReceiver.kt          — restores the schedule after a reboot
  CheckWorker.kt           — WorkManager background check
  Notifier.kt              — channels and notifications
  PreviewPlayer.kt         — 30-second preview playback
  Telegram.kt              — digest through the Bot API
  AppLog.kt                — the event log file
  Stats.kt                 — anonymous install counter and download stats
  Backup.kt                — JSON export and restore
  UpdateChecker.kt         — GitHub Releases lookup
  UpdateInstaller.kt       — downloads and installs the APK
  ReleaseWidgetProvider.kt — the widget
```

## License

Released into the public domain under the [Unlicense](LICENSE).

You can copy, modify, publish, use, compile, sell and distribute this software,
in source or binary form, for any purpose — no permission, no payment and no
attribution required.

Third-party libraries keep their own licenses: AndroidX and Jetpack Compose are
licensed under Apache-2.0, Kotlin under Apache-2.0, OkHttp under Apache-2.0.

