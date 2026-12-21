<p align="center"><img src="art/logo.svg" width="140" alt="Aerial logo: a sunrise over Earth seen from orbit"></p>

# Aerial: an Android TV launcher with Apple TV aerials

[![Latest release](https://img.shields.io/github/v/release/Gulianrdgd/aerial-tv-launcher?label=release)](https://github.com/Gulianrdgd/aerial-tv-launcher/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Gulianrdgd/aerial-tv-launcher/total)](https://github.com/Gulianrdgd/aerial-tv-launcher/releases)
[![License: GPL-3.0](https://img.shields.io/github/license/Gulianrdgd/aerial-tv-launcher)](LICENSE)
![Android TV](https://img.shields.io/badge/Android%20TV-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)

Aerial is a custom launcher (home screen replacement) for Android TV and Google TV. Slow aerial video plays behind everything, the way it does on an Apple TV, and the panels on top follow Material You: their colours are picked from whatever clip is on screen. It has no ads and no sponsored rows.

Aerial is free forever. I use it on my own TV, and I'm not going to pay myself for it.

[Download the latest APK](https://github.com/Gulianrdgd/aerial-tv-launcher/releases/latest/download/aerial.apk) and see [Install](#install) for how to get it onto your TV.

![Aerial Android TV launcher home screen with an aerial video background](docs/screenshots/home.png)

## Features

- A bold clock on the aerial with the date and a two-hour rain forecast, a six-app dock with each app's own banner, a Continue Watching row from your streaming apps, quick settings, and the rest of your apps. Hold OK on an app to move, pin, rename, hide or uninstall it, or to give it your own artwork.
- A Top Shelf above the dock with picks from the app you've selected, and a Live TV row with your channels and what's on now.
- Search across apps, inputs, live channels and Continue Watching.
- A screensaver: after two minutes without input the panels fade and the aerial plays full screen, much like Chromecast's ambient mode, with its name, the time, the weather and whatever is playing. It can also be the TV's own Android screensaver, so it shows over any app.
- Aerials you choose: cities, nature, underwater or space, day clips by day and night clips after sunset, in 4K HDR on TVs that support it. Hold OK on a clip to like or skip it.
- Your own backgrounds: photos and videos from a USB stick, SD card or Immich, or the address of a video, a live stream or a web folder.
- What's playing, with album art and play controls, and a panel for notifications. Hold OK on a notification to stop seeing that kind.
- Jellyfin (Continue watching, Next up) and Plex (On Deck) rows, and Home Assistant buttons, after you sign in.
- HDMI ports by the names you gave them. You can pin an input such as "HDMI 2 · PlayStation" to the dock.
- Kids mode: only the apps you choose, during the hours you allow, with a PIN for the rest.
- Guest mode: one press hides Continue Watching, recent apps, notifications and your own photos until you turn it off.
- A Privacy page in Settings with what Aerial can access and every server it connects to, and how to turn off what you don't want.
- A forecast by the hour or day, night mode that dims the panels, a sleep timer, picture off with sound still playing, status icons, burn-in protection, and an app or input that opens when the TV turns on.

Everything added since 0.2 is off until you turn it on. [ROADMAP.md](ROADMAP.md) lists what's there and what's planned.

![Aerial screensaver with clip name, time and weather](docs/screenshots/screensaver.png)

![Input switcher listing HDMI ports](docs/screenshots/inputs.png)

## Aerials

There are 289 clips, at 1080p or 4K on the Apple ones, from Apple's TV screensaver, from Fire TV and from community collections. Each one is tagged as city, nature, underwater or space, so you can pick the scenery in Settings or in the quick settings row.

Clips stream when they're shown and nothing is downloaded ahead. The last one or two clips stay in a 300 MB cache, so the screen comes up straight away after a restart and still has something to play when you're offline.

## Settings

![Aerial settings: categories on the left, the Looks settings on the right](docs/screenshots/settings.png)

Settings open from the gear in the top bar. The categories are on the left and their settings on the right, with the path at the top. A choice lists all its options at once, and on/off settings have a switch.

![Aerial's setup on first start, at the Aerials step](docs/screenshots/setup.png)

On first start a short setup asks about the Home button, the aerials, the clock and weather, and access. You can run it again from Settings › System.

Weather comes from Open-Meteo, which needs no account. Aerial guesses your city from the TV's timezone, and you can type a different one.

## Install

Aerial installs as a normal APK, but two things need a one-time adb command from a computer: notification access, for Now Playing and the notifications panel, and on some TVs switching off the stock launcher so the Home button opens Aerial. That makes adb the best way to install it. If you have no computer, see [Without a computer](#without-a-computer).

### With adb (recommended)

1. On the TV, open Settings, then System (or Device Preferences), then About, and select the build number seven times. Developer options now appear in Settings. Turn on USB debugging there. On Android 11 and newer some TVs call it Wireless debugging and want you to pair first with `adb pair <ip>:<port>`.
2. With your computer on the same network as the TV, connect and accept the prompt on the TV:

   ```sh
   adb connect <your TV's IP address>
   ```

3. Download and install Aerial. The last line compiles it right away: Android otherwise runs an app installed over adb in its slow interpreter until a maintenance job gets to it, which on a TV that's always on can take days. Compiled, Settings opened in about half the time on a Philips TV.

   ```sh
   curl -L -o aerial.apk https://github.com/Gulianrdgd/aerial-tv-launcher/releases/latest/download/aerial.apk
   adb install -r aerial.apk
   adb shell cmd package compile -m speed -f nl.julian.aerial
   ```

4. Let Aerial show what's playing and your notifications (see [Permissions](#permissions)):

   ```sh
   adb shell cmd notification allow_listener nl.julian.aerial/nl.julian.aerial.media.LauncherListenerService
   ```

To update, run the three commands in step 3 again. Your settings stay.

### Make it your home screen

The first time you open Aerial, a short setup walks you through this. On most TVs it opens the TV's own setting, where you choose Aerial as the Home app.

Some TVs, Philips among them, keep opening the stock launcher when you press Home. Switch it off for your user over adb, after Aerial is installed so the TV always has a home screen:

```sh
adb shell pm disable-user --user 0 com.google.android.tvlauncher
```

`adb shell pm enable com.google.android.tvlauncher` brings it back.

### Without a computer

You can install Aerial on the TV itself. Afterwards, Aerial can do what the adb commands above do, on the TV itself: Settings › System › Set up without a computer. It turns on Now Playing and notifications and compiles Aerial. If you choose, it also turns on the Remote buttons service and switches off the stock launcher.

It needs the TV's **network debugging**: open the TV's settings, About, select Build seven times, then turn on Network debugging in Developer options (on Fire TV: ADB debugging). Wireless debugging, the pairing-code kind from Android 11, isn't used. When you select Set up, the TV asks "Allow USB debugging?" for a computer: that's Aerial; choose Allow. Aerial runs only those steps and disconnects. Developer options › Revoke debugging authorisations takes the permission back.

- **Downloader app:** install Downloader (free, from AFTVnews) from the Play Store on your TV, open it and enter `github.com/Gulianrdgd/aerial-tv-launcher/releases/latest/download/aerial.apk`. When the TV asks, let Downloader install apps from unknown sources, then choose Install.
- **USB stick:** download [aerial.apk](https://github.com/Gulianrdgd/aerial-tv-launcher/releases/latest/download/aerial.apk) on a computer and copy it to the stick. Plug it into the TV and open the file with a file manager app such as X-plore or File Commander. Allow the file manager to install apps when asked.

### Clean up your TV (optional)

Many TVs ship with ad services, telemetry and preinstalled apps you may not want. [CleanYourTV](https://github.com/Gathin23/cleanyourtv) (MIT licence) disables them over adb from a computer with `pm disable-user`, so nothing is uninstalled and its restore script can undo the changes. Its `examples/` folder holds debloat lists that people tested on specific TV models.

Before you use it, or any similar tool:

- It also installs its own home screen and makes it the default, so choose Aerial again afterwards under Default home app.
- Install Aerial before disabling the stock launcher, so the TV always has a home screen.
- Disabling a package the TV depends on can cause problems. Apply lists in small batches and keep the restore script at hand.
- A firmware update can bring removed packages back and reset the Home app.
- CleanYourTV lists Samsung, LG, Roku, Vizio and Hisense VIDAA TVs as unsupported, because they don't offer adb access.

## Permissions

Continue Watching asks for access the first time you select it, through the usual Android dialog.

Now Playing and notifications need notification access. Android TV has no screen to grant that, so do it on the TV with [Set up without a computer](#without-a-computer), or once over adb:

```sh
adb shell cmd notification allow_listener nl.julian.aerial/nl.julian.aerial.media.LauncherListenerService
```

## Development

The app is written in Kotlin with Jetpack Compose and `androidx.tv:tv-material`. Video plays through Media3 ExoPlayer, settings are stored with DataStore, and the colour schemes come from Material Color Utilities.

Build a release APK and install it over adb:

```sh
./gradlew :app:assembleRelease -PlocalSign
adb install -r app/build/outputs/apk/release/app-release.apk
```

`-PlocalSign` signs the build with your local debug key. Without it the release build is unsigned.

Run the unit tests with `./gradlew :app:testDebugUnitTest`.

The focus tests walk the home screen, Settings, a folder and the setup wizard with real D-pad presses, on an emulator or TV connected over adb: `./gradlew :app:connectedDebugAndroidTest`. They put the device's settings back afterwards, but Gradle uninstalls Aerial when they finish, so use a test device.

GitHub Actions builds and tests every push. When a `v*` tag is pushed it also signs a release APK and attaches it to the release, but only if the repository has these secrets: `KEYSTORE_BASE64` (the keystore, base64-encoded), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Use the same key as earlier releases, or the new APK won't install over the old one.

Debug builds have test hooks for the emulator. They all go through one receiver:

```sh
adb shell am broadcast -n nl.julian.aerial/.debug.FakeMediaReceiver -a <action>
```

`play`, `pause` and `stop` control a fake track for Now Playing. `input-on` and `input-off` add or remove a fake TV input. Post a test notification with `adb shell cmd notification post -t 'Title' tag 'Text'`.

## Translations

Aerial is in English, Dutch, French, German, Italian, Portuguese and Spanish. Each language is one JSON file of English texts and their translations, so adding yours needs no code: see [CONTRIBUTING.md](CONTRIBUTING.md).

## Licence

GPL-3.0. The aerial list and the approach to video playback come from [couchy-launcher](https://github.com/conreo/couchy-launcher). See [NOTICE](NOTICE) for that and for the bundled font and icons.
