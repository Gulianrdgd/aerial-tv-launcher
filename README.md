<p align="center"><img src="art/logo.svg" width="140" alt="Aerial logo: a sunrise over Earth seen from orbit"></p>

# Aerial: an Android TV launcher with Apple TV aerials

[![Latest release](https://img.shields.io/github/v/release/Gulianrdgd/aerial-tv-launcher?label=release)](https://github.com/Gulianrdgd/aerial-tv-launcher/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Gulianrdgd/aerial-tv-launcher/total)](https://github.com/Gulianrdgd/aerial-tv-launcher/releases)
[![License: GPL-3.0](https://img.shields.io/github/license/Gulianrdgd/aerial-tv-launcher)](LICENSE)
![Android TV](https://img.shields.io/badge/Android%20TV-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)

Aerial is a free, open source launcher for Android TV and Google TV. It replaces the TV's home screen with your own apps on top of slow aerial video, including the clips from Apple TV's screensaver. The colours follow Material You and come from whatever clip is on screen. There are no ads and no sponsored rows.

I use it on my own TV, and I'm not going to pay myself for it.

[Download the latest APK](https://github.com/Gulianrdgd/aerial-tv-launcher/releases/latest/download/aerial.apk), then see [Install](#install).

![Aerial, an Android TV launcher: clock, weather, apps and Continue Watching over an aerial video of Hawaii](docs/screenshots/home.png)

## Features

- A dock and grid for your apps. Hold OK on one to move, pin, rename or hide it, or to give it your own artwork.
- Continue Watching from your streaming apps, plus rows for Jellyfin, Plex and live TV.
- An aerial screensaver after two minutes without input, with the time, the weather and what's playing. It can also be the TV's own screensaver.
- 289 aerial videos of cities, nature, underwater and space, in 1080p, or 4K HDR where the clip and your TV support it. You can also use your own photos and videos from USB, an SD card, Immich or a link.
- Now Playing controls, notifications, search, and HDMI inputs by the names you gave them.
- A weather forecast from Open-Meteo, which needs no account.
- Kids mode with chosen apps, hours and a PIN, and a guest mode that hides what you've been watching.
- Home Assistant buttons, a sleep timer, night mode and burn-in protection.
- A Privacy page that lists what Aerial can access and every server it connects to.

Most extras are off until you turn them on in Settings. [ROADMAP.md](ROADMAP.md) has the full list and what's planned.

![Aerial screensaver on Android TV with the place, time and weather](docs/screenshots/screensaver.png)

![Aerial settings with ready-made looks, colours and corners](docs/screenshots/settings.png)

Clips stream as they play. They stay on the TV in a cache of 2 GB at most, which always leaves a quarter of the storage free. Once a few are there those play again, with a new one every half hour, so there's less to download and something to show when you're offline.

## Install

Aerial needs Android 8.0 or newer. Installing with adb from a computer is best, because Now Playing and notifications need a permission most TVs have no setting for. [Without a computer](#without-a-computer) works too.

### With adb

1. On the TV, open Settings › System › About and select the build number seven times. Then turn on USB debugging in Developer options. Some TVs call it Wireless debugging and need `adb pair <ip>:<port>` first.
2. With the computer on the same network, run these and accept the prompt on the TV:

   ```sh
   adb connect <your TV's IP address>
   curl -L -o aerial.apk https://github.com/Gulianrdgd/aerial-tv-launcher/releases/latest/download/aerial.apk
   adb install -r aerial.apk
   adb shell cmd package compile -m speed -f nl.julian.aerial
   ```

   The last line compiles Aerial, so it runs at full speed straight away.
3. Give it [notification access](#permissions).

To update, open Settings › System on the TV (the alerts tell you when to): when there is a new version, it's at the top, and selecting it downloads and installs it. Turn on Test versions there to get new versions a few days early. Or run the same commands again. Your settings stay.

### Without a computer

1. Install the free Downloader app from the Play Store and enter `github.com/Gulianrdgd/aerial-tv-launcher/releases/latest/download/aerial.apk`. Or copy [aerial.apk](https://github.com/Gulianrdgd/aerial-tv-launcher/releases/latest/download/aerial.apk) to a USB stick and open it with a file manager on the TV. Allow installs from unknown sources when the TV asks.
2. Turn on Network debugging in the TV's Developer options (ADB debugging on Fire TV). The Wireless debugging option with a pairing code doesn't work for this.
3. In Aerial, open Settings › System › Set up without a computer. The TV asks "Allow USB debugging?" for a computer. That's Aerial, so choose Allow.

Aerial then turns on notification access and compiles itself. It can also turn on the remote buttons and switch off the stock launcher if you choose that. Turn Network debugging off again when it's done.

### Make it your home screen

The setup on first start helps you choose Aerial as the Home app. Some TVs, Philips among them, keep opening the stock launcher. Once Aerial is installed, switch the stock one off:

```sh
adb shell pm disable-user --user 0 com.google.android.tvlauncher
```

To bring it back, run `adb shell pm enable com.google.android.tvlauncher`.

To disable preinstalled apps and ad services as well, there's [CleanYourTV](https://github.com/Gathin23/cleanyourtv). Work in small batches and keep its restore script at hand, because some TVs depend on those packages. It installs its own home screen, so choose Aerial again afterwards.

## Permissions

Now Playing and notifications need notification access. Use [Set up without a computer](#without-a-computer), or run this once:

```sh
adb shell cmd notification allow_listener nl.julian.aerial/nl.julian.aerial.media.LauncherListenerService
```

Continue Watching asks for access on the TV the first time you select it.

## Contributing

Aerial is written in Kotlin with Jetpack Compose for TV and Media3 ExoPlayer. [CONTRIBUTING.md](CONTRIBUTING.md) explains how to build and test it. It's in English, Dutch, French, German, Italian, Portuguese and Spanish, and adding a language needs no code.

## Licence

GPL-3.0. The aerial list and the approach to video playback come from [couchy-launcher](https://github.com/conreo/couchy-launcher). See [NOTICE](NOTICE) for that and for the bundled font and icons.
