# Architecture

How the launcher in [`tvos/`](../tvos) is put together: its classes, how Liquid Glass is drawn, and how a theme gets from your computer to the TV.

- [Overview](#overview)
- [Classes](#classes)
- [Liquid Glass](#liquid-glass)
- [Themes on the TV](#themes-on-the-tv)
- [No network access](#no-network-access)
- [Installing as Home](#installing-as-home)

## Overview

glasshome is one Android app, `io.github.ambercaravalho.glasshome`, written in plain Java with `minSdk` 26. Its only libraries are AndroidX RecyclerView and DynamicAnimation, and its UI is set in Inter. `MainActivity` answers the `HOME` intent and draws everything on Home; `SettingsActivity` is Home Settings, and `AerialActivity` is the screensaver. The design target is the Apple tvOS 27 home screen: `HomeMetrics` holds that screenshot's geometry, measured on a 960x540 dp screen, and scales it to the TV.

## Classes

All in [`tvos/app/src/main/java/io/github/ambercaravalho/glasshome/`](../tvos/app/src/main/java/io/github/ambercaravalho/glasshome).

| Area | Classes | What they do |
| --- | --- | --- |
| Home | `MainActivity`, `HomeMetrics`, `TopShelf`, `AppCardView`, `ScrollEdge` | The grid, scrolling and menus; the geometry; the full-screen key image and its title; one app card; the fade under the status pill over lower rows. |
| Glass | `LiquidGlassDrawable`, `GlassRecipe`, `GlassBackdrop`, `GlassShape`, `SmoothCorner`, `LensProfile`, `LensMesh`, `PlatterDecoration`, `VibrantFill`, `HomeSnapshot` | The glass surface, its mix, what it sees, its outline, its edge lensing, the top-row platter, controls on glass, and pictures of Home for glass that sits on Home. |
| Overlays | `ControlCenter`, `GlassMenu`, `FocusTrap`, `GlassMorph`, `Motion` | Control Center and the context menus, the layer that keeps D-pad focus inside them, the morph that opens them out of their control, and whether to animate at all. |
| Home Settings | `SettingsActivity`, `HomeSettings`, `SettingsPage`, `SettingsItem` | The full-screen settings and its stack of pages; which pages and rows there are and what each writes; a page; a row. |
| Screensaver | `AerialActivity` | The landscapes with a slow pan and zoom, the place name and the time. |
| Theme | `Config`, `ThemeFiles`, `ThemeProvider`, `Captions` | The `config.json` keys and defaults, the files a theme may contain, the provider `theme.sh` writes through, and `captions.txt`. |
| TV state | `Apps`, `Inputs`, `Order`, `Network`, `SystemIntents` | The leanback apps, the HDMI and other sources, the saved app order, the network tile, and the TV's own settings screens. |

## Liquid Glass

Glass shows a mix of what is behind it, sharp and blurred, under a tint, and bends it inward along the edge. None of that is blurred per frame: each picture is turned into two small copies once, when it is decoded.

```mermaid
flowchart LR
  picture["Top Shelf picture or a snapshot of Home"] --> backdrop["GlassBackdrop: a softened quarter-size copy and a wide eighth-size blur"]
  backdrop --> drawable["LiquidGlassDrawable"]
  recipe["GlassRecipe: sharp, blurred and tint shares"] --> drawable
  shape["GlassShape and SmoothCorner: continuous corners"] --> drawable
  lens["LensProfile and LensMesh: the edge band"] --> drawable
  drawable --> surfaces["Platter, status pill, Control Center, menus"]
```

- **What it sees.** Glass over the Top Shelf samples `GlassBackdrop`'s copies of the current picture. The status pill and the overlays sit on Home itself, so `HomeSnapshot` takes a quarter-scale picture of Home whenever something settles, never per frame, and blurs it on a worker thread.
- **The mix.** `GlassRecipe` says how much of the backdrop shows sharp, how much blurred, and how much flat tint. The Regular weights were measured on iOS 27 glass, since Apple publishes none. As glass materialises, it starts as the plain backdrop and the blur and tint come in.
- **The shape.** `GlassShape` uses Apple's continuous corners from `SmoothCorner` when there is room, and a capsule when there isn't.
- **The edge.** `LensProfile` describes how content is pulled inward in a band about half a corner radius deep, and `LensMesh` turns that into a triangle mesh for `Canvas.drawVertices`, rebuilt only when the size changes.
- **Controls on glass** are `VibrantFill`s, flat fills that take their colour from the glass under them; glass never samples glass.

`SmoothCorner`, `LensProfile`, `LensMesh` and `GlassRecipe` are plain arithmetic, so the JVM unit tests check them without a TV.

## Themes on the TV

```mermaid
flowchart LR
  folder["Theme folder: config.json and wallpapers"] --> themeSh["tools/theme.sh"]
  themeSh --> b64push["tools/b64push.py: copy over the ADB shell"]
  b64push --> staged["/data/local/tmp"]
  staged -->|"content write"| provider["ThemeProvider"]
  staged -->|"cp, where the shell may"| files["App's files folder"]
  provider --> files
  files --> config["Config, TopShelf, Captions"]
  themeSh --> restart["tools/theme_restart.py: restart Home"]
```

The launcher reads its theme from its external files folder, `/sdcard/Android/data/io.github.ambercaravalho.glasshome/files/`. Some firmware locks the ADB shell out of `Android/data`, so `theme.sh` writes through `ThemeProvider` first and falls back to copying. The provider only accepts callers holding `WRITE_SECURE_SETTINGS`, which the ADB shell has and ordinary apps can't get, and only the file names `ThemeFiles` allows. `Config` overlays `config.json` on its built-in defaults; a missing or badly typed key keeps its default, and a file over 64 KB is ignored.

Home Settings writes the same file from the TV. `HomeSettings` builds each page afresh from the settings, and a row asks `SettingsActivity` for a change. The activity makes it on one writer thread: it reads `config.json`, sets the one key with `Config.with` or `Config.withLabel`, keeping every other key, and replaces the file atomically. When Home comes back, `MainActivity.applyConfig()` reads the file on that same thread, so it sees the last change, and puts every setting into effect without a restart. `HomeSettings`, `SettingsPage` and `SettingsItem` are plain Java, so the unit tests walk the whole page tree.

## No network access

The launcher has no `INTERNET` permission, no analytics, and no services, alarms or polling. Its permissions are `ACCESS_NETWORK_STATE` and `ACCESS_WIFI_STATE` for Control Center's network tile, and `ACCESS_FINE_LOCATION`, which Android 10 and newer require to read the Wi-Fi network's name. Everything it shows comes from the TV or from your theme.

## Installing as Home

[`tvos/build-and-install.sh`](../tvos/build-and-install.sh) does the handover in an order that can't leave the TV without a Home: it installs glasshome, starts it, then disables the stock launcher, sets glasshome as the Home activity, and checks where Home ended up. If Home isn't glasshome, it enables the stock launcher again and sets it back. [Setup](setup.md#troubleshooting) lists what each of its errors means.
