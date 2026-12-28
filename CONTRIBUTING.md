# Contributing

Bug reports, ideas and pull requests are welcome. See [ROADMAP.md](ROADMAP.md) for what's planned.

## Translations

Every language is one file in [`app/src/main/assets/translations/`](app/src/main/assets/translations), named after the language code: `nl.json` for Dutch, `de.json` for German, `fr.json` for French. Aerial picks the file that matches the TV's language; texts without a translation stay in English.

### Adding a language

1. Copy `nl.json` to `<your language code>.json`.
2. Replace each Dutch value with your translation. Leave the English keys on the left exactly as they are.
3. Open a pull request. You don't need Android Studio or any Kotlin.

```json
{
  "Settings": "Einstellungen",
  "{0} seconds": "{0} Sekunden",
  "Rename {0}": "{0} umbenennen"
}
```

Things to keep in mind:

- **Placeholders.** `{0}`, `{1}` stand for a number or a name. Keep every placeholder from the key in your translation; you can move them to wherever your language needs them. A test checks this, so a missing one shows up in the pull request.
- **Length.** Tiles and rows are narrow on a TV. Short words beat precise ones.
- **Leave out what you're unsure of.** A missing line falls back to English; a wrong one is worse.
- **Testing on a device.** On Android 13 and newer you can switch only Aerial to your language: `adb shell cmd locale set-app-locales nl.julian.aerial --locales de-DE`, then restart Aerial.

### When you add a text to the app

Write it in English in the code, as usual: Aerial's `Text` translates it as it's drawn. Then add it to `nl.json`, so translators find it there. Texts with a number or a name in them become keys with placeholders: `"$n seconds"` in the code is `"{0} seconds"` in the file.

## Code

Run `./gradlew :app:assembleDebug :app:testDebugUnitTest` before opening a pull request; GitHub Actions runs the same on every push. Keep changes focused, match the style of the code around them, and make anything new a setting that's off by default (see the rules at the top of the roadmap).

### Building and testing

Build a release APK and install it over adb:

```sh
./gradlew :app:assembleRelease -PlocalSign
adb install -r app/build/outputs/apk/release/app-release.apk
```

`-PlocalSign` signs the build with your local debug key. Without it the release build is unsigned.

Run the unit tests with `./gradlew :app:testDebugUnitTest`.

The focus tests walk the home screen, Settings, a folder and the setup wizard with real D-pad presses, on an emulator or TV connected over adb: `./gradlew :app:connectedDebugAndroidTest`. They put the device's settings back afterwards, but Gradle uninstalls Aerial when they finish, so use a test device.

GitHub Actions builds and tests every push. When a `v*` tag is pushed it also signs a release APK and attaches it to the release, but only if the repository has these secrets: `KEYSTORE_BASE64` (the keystore, base64-encoded), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Use the same key as earlier releases, or the new APK won't install over the old one.

Before a release, check that it didn't get slower. With a release build made as above and an emulator running (Android 12 or newer, 1.5 GB of memory like a small TV):

```sh
scripts/speedcheck.py --serial emulator-5554
```

It installs the last release and your build in turns, and compares how long they take to start, the processor time for starting and moving around, slow frames and memory. It takes about 5 minutes and fails when something got clearly worse. It removes Aerial from the emulator, and refuses to run on a real TV.

Test versions come first: tag `v0.10.0-beta1` and publish it as a GitHub pre-release. Only TVs with Settings › System › Test versions on are offered it. After a few good days, release the same code as `0.10.0`. Each needs its own, higher `versionCode`.

Debug builds have test hooks for the emulator. They all go through one receiver:

```sh
adb shell am broadcast -n nl.julian.aerial/.debug.FakeMediaReceiver -a <action>
```

`play`, `pause` and `stop` control a fake track for Now Playing. `input-on` and `input-off` add or remove a fake TV input. Post a test notification with `adb shell cmd notification post -t 'Title' tag 'Text'`.
