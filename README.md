# glasshome

A home screen for Android TV and Google TV made to look like the Apple tvOS 27 home screen: Liquid Glass, a
full-screen Top Shelf, and Control Center. It started as a fork of [CleanYourTV](https://github.com/Gathin23/cleanyourtv);
this copy keeps only the launcher and the few tools that install it and push its settings. For debloat lists,
restoring a TV and the rest, use the upstream project. glasshome is not affiliated with Apple.

The launcher is in [`tvos/`](tvos/): plain Java, package `io.github.ambercaravalho.glasshome`, `minSdk` 26
(Android 8.0), no network permission, AndroidX RecyclerView and DynamicAnimation only, and the Inter typeface.

| Part | What it does |
|---|---|
| **Top Shelf** | The focused top-row app's key image fills the screen, with its name (or its title art) at the top left. An app without one shows a landscape photo, titled with its caption, that changes every `shelf_rotation_minutes`. Pictures cross-fade. |
| **Liquid Glass** | Glass shows what is behind it, partly sharp and partly blurred under a grey tint, and bends it inward at the edge. Its rim is lit from above, and its corners are Apple's continuous ones. The status pill and the overlays see Home as drawn, and the pill turns light or dark with what is under it. |
| **Glass platter** | The top row sits on one clear glass platter. A focused app springs up to 1.2x with a shadow and a light rim, then sways gently; a glare follows the D-pad across it, and a press toward an edge tilts it. |
| **More rows** | Down scrolls the next row up to the top and blurs the picture behind it; the focused app's name shows under it, and the top of the screen fades back into the blur under the status pill. |
| **Status pill** | Top right: the time and, unless `inputs_pill` is false, Inputs, which lists the HDMI ports under the names given in the TV's settings, AV and Live TV. OK on the time opens Control Center, which grows out of it. |
| **Control Center** | Time and date, the network, Inputs, Picture, the screensaver, Settings, Edit Home Screen and Hidden Apps. |
| **App menu** | Hold OK (or press Menu) on an app: Move (it jiggles; the arrows carry it, OK or Back puts it down), Hide from Home, App Info. |
| **Screensaver** | The landscape photos with a slow pan and zoom and a long cross-fade, the place name and the time. It starts after `idle_screensaver_minutes`, from Control Center, or with Back on Home. |

## Setup

You need Python 3, JDK 17, and the Android SDK with platform 34 and build-tools 34.0.0. The tools talk to the TV
over network ADB, so turn on Network debugging (or USB debugging plus `adb tcpip 5555`) on the TV first.

```sh
python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt
```

## Build and install

```sh
TV_HOST=<tv ip> tvos/build-and-install.sh
```

The script builds the APK, installs it, makes it Home, and then disables the stock launcher. It disables the stock
launcher only after it has confirmed the new launcher is Home, and rolls back if that fails. Variables:

| Variable | What it does |
|---|---|
| `SKIP_BUILD=1` | Install the APK already built, without running Gradle. |
| `STOCK_LAUNCHER=<package>` | Name the stock launcher yourself, when the script does not recognise it. |
| `STOCK_LAUNCHER=none` | Disable nothing: install the launcher and leave the stock one as it is. |

If the TV still has the launcher from before the rename (`com.gathin.tvhome`) as Home, the script installs this one
beside it and disables nothing. Once glasshome is Home, uninstall `com.gathin.tvhome` from the TV's app settings
and push your theme again, since it lived in the old package's folder.

Each [release](https://github.com/ambercaravalho/glasshome/releases) also has a built APK. It is signed with a debug
key, so a TV that has an APK built on another machine needs that one uninstalled first.

To build and run the checks without a TV, run this in `tvos/`:

```sh
./gradlew --no-daemon testReleaseUnitTest lintRelease assembleRelease
```

## Settings and pictures

`tools/theme.sh <folder>` pushes a folder's `config.json` and `wallpapers/` to the TV and restarts Home. Every key
is optional:

| Key | Default | What it changes |
|---|---|---|
| `apps_order` | this TV's apps | Packages in the order they come first; the rest follow alphabetically. Moving an app on the TV overrides it until the list changes. |
| `hidden_apps` | `com.vt.tv.ai_sense`, `com.vt.tv.singlelisten` | Packages left off Home. Hide and Show on the TV adjust it. |
| `labels` | none | Package to the name shown instead of the app's own. |
| `live_tv_package` | `com.vt.tv.tvcenter` | The TV's Live TV app, which HDMI and the tuner open through. |
| `shelf_rotation_minutes` | 15 | How often the fallback landscape changes; 0 keeps one. |
| `idle_screensaver_minutes` | 3 | Idle time on Home before the screensaver; 0 is off. |
| `back_opens_screensaver` | true | Back on the first row starts the screensaver. |
| `grid_dim` | 45 | Percent of black over the blurred picture behind the lower rows. |
| `inputs_pill` | true | Inputs in the status pill beside the time. Apple has none; Control Center has Inputs either way. |

`config.json` must be a JSON object of 64 KB or less. In `wallpapers/`, `shelf-<package>.jpg` is that app's Top
Shelf image (1920x1080, no text or logo: the launcher draws the name), and `title-<package>.png` is optional title
art drawn instead of the name (a transparent wordmark, shown at up to 40% of the screen's width and 20% of its
height). Every other picture is a landscape for the fallback and the screensaver, named in `captions.txt` as
`file<TAB>Place - credit`.

With Android's animator duration scale off, Home doesn't animate: no springs, sway or morphs. With high-contrast
text on, the glass is frosted and more opaque.

```sh
TV_HOST=<tv ip> tools/theme.sh work/mytheme     # push a theme folder
TV_HOST=<tv ip> tools/theme.sh --reset          # back to the built-in defaults
```

`work/` is ignored by git, so your theme and its pictures stay local.

## Tools

| File | What it is |
|---|---|
| `tools/tv.py` | The ADB client the scripts use. `TV_HOST=<tv ip> tools/venv/bin/python tools/tv.py "<shell command>"` runs one command; `--help` lists the rest. |
| `tools/b64push.py` | Copies a file to the TV over the ADB shell. |
| `tools/theme.sh` | Pushes a theme (above). |
| `tools/theme_restart.py` | Restarts Home after a theme push. |

## Licence

MIT, see [`LICENSE`](LICENSE). The Inter typeface is under the SIL Open Font License, see
[`tvos/FONT-LICENSE-INTER-OFL.txt`](tvos/FONT-LICENSE-INTER-OFL.txt).
