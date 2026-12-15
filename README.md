<div align="center">

# glasshome

**A home screen for Android TV and Google TV in the style of Apple's tvOS 27: Liquid Glass, a full-screen Top Shelf, and Control Center.**

[**Download**](https://github.com/ambercaravalho/glasshome/releases/latest) · [Quickstart](#quickstart) · [Features](#features) · [Documentation](#documentation)

[![CI](https://github.com/ambercaravalho/glasshome/actions/workflows/ci.yml/badge.svg)](https://github.com/ambercaravalho/glasshome/actions/workflows/ci.yml) [![Release](https://img.shields.io/github/v/release/ambercaravalho/glasshome?include_prereleases)](https://github.com/ambercaravalho/glasshome/releases) [![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

<!-- Screenshots: add the PNGs to docs/images/ and uncomment this table.
<table>
  <tr>
    <td align="center"><img src="docs/images/home.png" alt="Home with the Top Shelf behind the top row on its glass platter" width="400"><br><sub><b>Top Shelf and Liquid Glass</b></sub></td>
    <td align="center"><img src="docs/images/control-center.png" alt="Control Center grown out of the status pill" width="400"><br><sub><b>Control Center</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/rows.png" alt="Lower rows over the blurred picture, with the focused app's name" width="400"><br><sub><b>More rows</b></sub></td>
    <td align="center"><img src="docs/images/screensaver.png" alt="The screensaver with a photo, its title and credit, and the time" width="400"><br><sub><b>Screensaver</b></sub></td>
  </tr>
</table>
-->

</div>

> [!NOTE]
> glasshome is not affiliated with Apple. It started as a fork of [CleanYourTV](https://github.com/Gathin23/cleanyourtv) and keeps only the launcher and the tools that install it; for debloat lists and restoring a TV, use the upstream project.

## Why glasshome

- **It looks like tvOS 27.** Glass that shows what is behind it and bends it at the edge, Apple's continuous corners, a full-screen Top Shelf, and focus that springs up with a shadow.
- **Quiet on the network.** No analytics, and no background work: its one service is an empty notification listener that lets Now Playing see what's playing. glasshome goes online only for the screensaver's photos while it shows, a Top Shelf connector's content while Home is on screen, and a once-a-day check for a new glasshome, all over https.
- **Safe to install.** The install script disables the stock launcher only once glasshome is confirmed as Home, and puts the stock one back if anything goes wrong.

## Quickstart

You need an Android TV or Google TV on Android 8.0 or newer with Network debugging on, and a computer with Python 3.

1. **Set up the tools.** Clone this repository and run `python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt`.
2. **Install.** Download `glasshome-<version>.apk` from [Releases](https://github.com/ambercaravalho/glasshome/releases/latest) and run `APK=<path to the apk> TV_HOST=<tv ip> tvos/build-and-install.sh`, or leave out `APK=` to build from source (that needs JDK 17 and the Android SDK).
3. **Make it yours.** Press Home on the remote. The first time, a short setup walks through the Top Shelf for your apps, Live TV, permissions, the screensaver and updates. Later, open Control Center from the time and choose Home Settings: rename and hide apps, and pick the screensaver's photo source and categories.

The [setup guide](docs/setup.md) covers every install route and what to do if something goes wrong.

## Features

| Part | What it does |
| --- | --- |
| **Top Shelf** | The focused top-row app fills the screen with a backdrop painted in the colors of its banner or icon (deep greens for Spotify, reds for Netflix), with its name at the top left. Backdrops cross-fade. |
| **Top Shelf content** | Connectors fill an app's Top Shelf with a row of cards in sections, like Up Next. The focused card fills the screen, and OK opens it in the app. Choose one per app in Home Settings; connectors are interchangeable, and new ones plug in without changing Home. The Stremio connector shows Continue Watching and your Library once you sign in with a code, or what's popular, and resumes playback in Stremio Origin. The YouTube connector shows the newest videos of the channels you list, your search topics, and what's trending, with no account, in TizenTube, YouTube and SmartTube. Spotify, YouTube Music, Deezer, Aurral and other music apps show your ListenBrainz listening (Now Playing, Recently Played and your top albums), or ListenBrainz's top albums of the week, and OK plays the song in the app. Live TV shows what's on your channels now, with posters from Gracenote's guide for your ZIP or postal code and provider, and OK tunes to the channel. The Play Store shows what Google Play's TV store features, without the apps you have, and TV Settings has a card for each everyday settings screen. |
| **Liquid Glass** | Glass shows what is behind it, partly sharp and partly blurred under a grey tint, and bends it inward at the edge. Its rim is lit from above, and its corners are Apple's continuous ones. The status pill and the overlays see Home as drawn, and the pill turns light or dark with what is under it. |
| **Glass platter** | The top row sits on one clear glass platter. A focused app springs up to 1.2x with a shadow. Cards are 16:9, the shape of a TV banner, so banners show whole. |
| **More rows** | Down scrolls the next row up to the top and blurs the picture behind it; the focused app's name shows under it, and the top of the screen fades back into the blur under the status pill. |
| **Status pill** | Top right: the time and, unless `inputs_pill` is false, Inputs, which lists the HDMI ports under the names given in the TV's settings, AV and Live TV. OK on the time opens Control Center, which grows out of it. |
| **Now Playing** | While an app plays something, a waveform in the status pill opens what's playing: the cover, title and artist (OK opens the app), how far through it is, and previous, play/pause and next. It reads the TV's media sessions only while Home is on screen. |
| **Control Center** | Time and date, the network, Inputs, Picture, the screensaver, TV Settings, Home Settings and Edit Home Screen. |
| **Setup** | On a new install, a few pages pick the Top Shelf for each of your apps, the TV's Live TV app and its listings, any missing permission, the screensaver, performance and updates. Set Up Again in Home Settings runs it once more. |
| **Home Settings** | Full screen, like Settings on an Apple TV: every setting, app names and hidden apps, changed on the TV and in effect as soon as you go back to Home. |
| **Software Update** | Under About in Home Settings: checks GitHub once a day while Home is on screen, then downloads, verifies and installs a new release when you choose. About also shows the version, a QR code of this project, and the licences. |
| **App menu** | Hold OK (or press Menu) on an app: Move (it jiggles; the arrows carry it up, down, left and right as the others slide aside, and OK or Back puts it down), Hide from Home, Rename, App Info. |
| **Screensaver** | High-resolution photos from Wikimedia Commons featured pictures, Unsplash, the NASA Image Library or the Art Institute of Chicago, in the categories you choose, with a slow pan and zoom, a long cross-fade, each photo's title and credit, and the time. It starts after `idle_screensaver_minutes`, from Control Center, or with Back on Home. |

For what glasshome doesn't do, see [Known limitations](docs/user-guide.md#known-limitations).

## Documentation

| Guide | Covers |
| --- | --- |
| [Setup](docs/setup.md) | Installing, updating, going back to the stock launcher, and troubleshooting |
| [User guide](docs/user-guide.md) | The remote, every part of Home, Home Settings and its `config.json` keys, and the screensaver's photo sources |
| [Architecture](docs/architecture.md) | How the launcher's classes, the glass, the Top Shelf backdrops and the screensaver's photos fit together |
| [Development](docs/development.md) | Building, testing, and releasing |
| [Changelog](CHANGELOG.md) | Release notes |
| [Known limitations](docs/user-guide.md#known-limitations) | What glasshome doesn't do, and why |

## Contributing

Bug reports and pull requests are welcome. [Development](docs/development.md) explains how to build the launcher, run the checks, and cut a release; please [open an issue](https://github.com/ambercaravalho/glasshome/issues) before starting on anything large.

## License

[MIT](LICENSE). The Inter typeface is under the SIL Open Font License, see [`tvos/FONT-LICENSE-INTER-OFL.txt`](tvos/FONT-LICENSE-INTER-OFL.txt).

glasshome is an independent project and is not affiliated with or endorsed by Apple Inc. or Google LLC.
