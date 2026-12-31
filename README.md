# Pocket Notes

An Android app for keeping articles, podcasts, recipes, videos and images in one place. Share a link to it from any app,
and it saves the link with its picture and title.

## Install

You need a phone with Android 8 or newer.

1. On your phone, [download Pocket Notes](https://github.com/Akrishna87/pocket-notes-releases/raw/main/pocket-notes.apk).
2. Open the downloaded file. If Android asks, allow your browser to install apps.
3. Tap **Install**.

## Update

The app tells you when there is a new version. Tap **Download**, then install it over the app you have. Don't uninstall the
app first, because that deletes what you saved.

## Saving

In YouTube, WhatsApp or any other app, tap **Share** and choose **Pocket Notes**. This works for links and for
images. You can also tap **Save** in the app, then paste a link or choose images from your phone.

The app keeps its own copy of each image, so you can delete the original. Large photos are made smaller to save space.

## Your links and images

Your links and images are stored on your phone. To keep a copy, open **Settings** in the app and tap **Back up automatically**. Choose a
place once, such as Google Drive, and the app updates your backup there every day.

## Reading offline

The app keeps the text and pictures of your unread articles on your phone, so you can read them without internet. A small
arrow in the list marks the ones that are ready. Some sites don't allow it, and those articles still open from their website.

## Browser

Articles, recipes, YouTube videos and Twitter (X) posts open inside the app. Tap the arrow at the top right to open a page in another app
instead. Podcasts open in your podcast app, so that they keep playing when the screen is off.

## Suggestions

The app asks which languages you know and where you live, and suggests things that fit. You can change both in **Settings**.
Open **Suggestions**, pick the types you like, and tap **Save** on anything you want to keep. Once you have saved 10 links,
suggestions follow what you save. The app works that out on your phone and doesn't send your links anywhere.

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

Raise `versionCode` and `versionName` on `main`, then run the **Release** workflow under Actions. It tests and builds the app,
signs it, installs it over the published version on an emulator, and then replaces `pocket-notes.apk` and `latest.json` in
one commit. The app reads `latest.json` and tells people about the new version.

The workflow needs two secrets: `RELEASE_KEYSTORE_B64`, the key file as base64, and `RELEASE_KEYSTORE_PASSWORD`. It stops
when the key is not the one that signed 0.11.0.

## Where things are

- `data/`: the database, link clean-up, and reading previews from pages. `PreviewWorker` fills in previews
  later when a link was saved offline.
- `data/Backup.kt`: the backup file format. A new column on `SavedLink` also needs adding there.
- `data/ImageStore.kt`: the app's copies of saved images. In the database, an image has a key such as `image:<sha256>` in
  place of a web address. `data/BackupFiles.kt` writes plain JSON, or a zip file once there are images.
- `data/AutoBackup.kt`: the daily backup. `data/Reminders.kt`: the alarm and notification for reminders.
- `data/OfflineArticles.kt`: keeps articles for reading offline, one folder per link, outside the database and backups.
  `data/Article.kt` finds the article on a page, using Readability4J (Apache License 2.0).
- `data/SuggestionSources.kt`: where suggestions come from, by language and place (public feeds, no keys).
- `data/Suggestions.kt`: reading those feeds, and the order suggestions are shown in.
- `data/SiteLogos.kt`: logos for links without a photo. They come from the site itself, never from a logo service, so no one
  else learns what people save.
- `data/Updates.kt`: looks for a newer version in `latest.json`.
- `ui/Theme.kt`: every colour, font, shape and kind style.
- `ui/Cover.kt`: the drawn cover for links without a photo. `ui/Motion.kt`: how things move between screens.
- `ui/BrowserScreen.kt`: the browser. It shows pages as they are, with no added JavaScript interface, no ad blocking and no
  background play, because YouTube's terms and Google Play's WebView rules depend on that. `placeToOpen` in
  `data/LinkUrl.kt` decides what opens in it.
- `ui/`: the screens. `ShareActivity` shows the save sheet over other apps.

Fonts are Figtree and Newsreader (for reading articles), under the SIL Open Font License (see `licenses/`).
