# Pocket Notes

An Android app for keeping articles, podcasts, recipes and videos in one place. Share a link to it from any app, and
it saves the link with its picture and title.

## Install

You need a phone with Android 8 or newer.

1. On your phone, [download Pocket Notes](https://github.com/Akrishna87/pocket-notes-releases/raw/main/pocket-notes.apk).
2. Open the downloaded file. If Android asks, allow your browser to install apps.
3. Tap **Install**.

## Update

The app tells you when there is a new version. Tap **Download**, then install it over the app you have. Don't uninstall the
app first, because that deletes your saved links.

## Your links

Your links are stored on your phone. To keep a copy, open **Settings** in the app and tap **Back up automatically**. Choose a
place once, such as Google Drive, and the app updates your backup there every day.

## Reminders

Under **Remind me**, pick a time when you save a link, or later on the link's own page.

# For developers

## Build

You need JDK 21 and the Android SDK (platform 37.2).

```sh
./gradlew :app:testDebugUnitTest   # unit tests
./gradlew :app:assembleDebug       # app/build/outputs/apk/debug
```

Release builds are signed when you pass `-PpocketNotesKeystore=<path>` and
`-PpocketNotesKeystorePassword=<password>`. Always use the same key: Android only installs an update over
the app, keeping its links, when the key matches.

## Publish a version

Raise `versionCode` and `versionName`, build a signed release, and in one commit replace `pocket-notes.apk` and set
`version` in `latest.json`. The app reads `latest.json` and tells people about the new version.

## Where things are

- `data/`: the database, link clean-up, and reading previews from pages. `PreviewWorker` fills in previews
  later when a link was saved offline.
- `data/Backup.kt`: the backup file format. A new column on `SavedLink` also needs adding there.
- `data/AutoBackup.kt`: the daily backup. `data/Reminders.kt`: the alarm and notification for reminders.
- `data/Updates.kt`: looks for a newer version in `latest.json`.
- `ui/Theme.kt`: every colour, font, shape and kind style.
- `ui/`: the screens. `ShareActivity` shows the save sheet over other apps.

Fonts are Newsreader and Instrument Sans, under the SIL Open Font License (see `licenses/`).
