# OTR Player

A personal Android app for finding, playing and keeping track of Old Time Radio shows. The
catalog comes from `otter.sqlite`; the audio comes from the Old Time Radio Researchers' sets on
archive.org.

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
