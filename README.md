# OTR Player

An Android app for finding, playing and keeping track of Old Time Radio shows. Its catalog
lists about 213,000 episodes of 2,300 shows. Nearly 23,000 of them, from 215 shows, can be played.
It needs Android 8.0 or later.

## Features

**Find something to hear**

- Browse and search the whole catalog without a connection. Search covers show names and episode
  titles.
- See which episodes can be played, which survive but have no audio in the app, and which aren't
  known to survive. Lists can be limited to what's playable.
- Choose between recordings when an episode has more than one.

**Listen**

- Stream episodes, or download single episodes or whole shows to play offline. Downloads wait for
  Wi-Fi unless you allow mobile data.
- Keep listening with the screen off, using the controls in the notification, on the lock screen or
  on a headset.
- Carry on to the show's next playable episode automatically, or turn that off.
- Change the playback speed (0.75x to 2x) without changing the pitch.
- Set a sleep timer for 15 to 90 minutes or the end of the episode.

**Keep track**

- Resume any episode where you stopped. The Listening tab lists the ones you've started.
- Episodes are marked as heard when you finish them, or by hand. Each show displays how many of its
  playable episodes you've heard and can play the next unheard one.
- Mark shows and episodes as favorites, and look back through your listening history.
- Export your history and favorites to a file and restore them later. Both are kept when an app
  update brings a new catalog.

## Sources

The catalog and the audio both come from the work of the
[Old Time Radio Researchers](https://otrr.org/) (OTRR):

- **Catalog:** the database of [OTTER](https://otrr.org/pg02b_otter.htm), OTRR's Windows program
  for looking up shows and episodes. `otter.sqlite` is a converted copy;
  [reference/otter-db-format.md](reference/otter-db-format.md) describes the original format.
- **Audio:** OTRR's "Singles" sets in archive.org's
  [Old Time Radio collection](https://archive.org/details/oldtimeradio). The app streams and
  downloads them directly from archive.org.

## Build and install

You need JDK 21 and the Android SDK (platform 37.1). Put the SDK's path in `local.properties` as
`sdk.dir=...`, or set `ANDROID_HOME`.

```sh
./gradlew installDebug      # test version, installed beside the real app with its own data
./gradlew installRelease    # the real app
./gradlew test lint         # unit tests and lint
./gradlew connectedDebugAndroidTest   # tests that need an emulator or device
```

Increase `versionCode` in `app/build.gradle.kts` for each release you install.

## Signing key: back this up

Release builds are signed with a key kept outside this repository:

```
~/.config/otr-player/release.jks
~/.config/otr-player/keystore.properties    (its password)
```

**Keep a copy of both files somewhere safe, such as a password manager.** Android only updates an
app signed with the same key. If the key is lost, the app must be uninstalled before a new build
can be installed, which erases the listening history on the phone. Exporting the history from the
app's settings first makes that recoverable.

To build on another computer, copy both files to the same place, or set `OTR_PLAYER_SIGNING` to
the path of `keystore.properties`. Without them, release builds are left unsigned.

## Releasing on GitHub

The **Release** workflow tests and builds the app, then publishes a GitHub release with the signed
APK and a list of the commits since the last release. Raise `versionCode` and `versionName` in
`app/build.gradle.kts` and push, then start it from the repository's Actions tab or with
`gh workflow run release.yml`. It stops if that version has already been released.

It needs the signing key in two repository secrets, set once:

```sh
base64 -w0 ~/.config/otr-player/release.jks | gh secret set KEYSTORE_BASE64
gh secret set KEYSTORE_PROPERTIES < ~/.config/otr-player/keystore.properties
```

## Catalog

`app/src/main/assets/catalog.db` is generated and committed. See
[tools/catalog/README.md](tools/catalog/README.md) for rebuilding it or fixing a wrong link.
