# Setup

How to put glasshome on a TV, keep it up to date, and get out of trouble if the install doesn't go to plan.

- [Requirements](#requirements)
- [1. Turn on network debugging](#1-turn-on-network-debugging)
- [2. Set up the tools](#2-set-up-the-tools)
- [3. Install](#3-install)
- [Script variables](#script-variables)
- [Updating](#updating)
- [Coming from com.gathin.tvhome](#coming-from-comgathintvhome)
- [Going back to the stock launcher](#going-back-to-the-stock-launcher)
- [Troubleshooting](#troubleshooting)

## Requirements

| What | Needed for | Notes |
| --- | --- | --- |
| An Android TV or Google TV on Android 8.0 (SDK 26) or newer | Everything | The script checks the SDK before it builds or pushes anything |
| [Python 3](https://www.python.org/downloads/) | Every install | The tools talk to the TV over network ADB through [`tools/tv.py`](../tools/tv.py); no `adb` binary is needed |
| JDK 17 and the [Android SDK](https://developer.android.com/studio#command-tools) with platform 34 and build-tools 34.0.0 | Building from source only | Not needed to install a release APK |

## 1. Turn on network debugging

In the TV's **Settings**, open **About** (under **Device Preferences** on Android TV, **System** on Google TV) and select the build number seven times to unlock Developer options. Then, under **Developer options**, turn on **Network debugging** (on some TVs it's **Wireless debugging**, or USB debugging plus `adb tcpip 5555` from a computer). Note the TV's IP address from its network settings.

The first time a tool connects, the TV asks whether to allow debugging from this computer; choose **Always allow**.

> [!TIP]
> Leave debugging on after the install: updates use it.

## 2. Set up the tools

```sh
git clone https://github.com/ambercaravalho/glasshome.git
cd glasshome
python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt
```

## 3. Install

Both routes go through [`tvos/build-and-install.sh`](../tvos/build-and-install.sh). It installs the APK, starts glasshome, and only once glasshome is confirmed as Home does it disable the stock launcher. If Home ends up anywhere else, it puts the stock launcher back. It also grants the location permission for the Wi-Fi name in Control Center, allows glasshome to install its own updates, and turns on the notification access that Now Playing needs to see what's playing.

**From a release (recommended).** Download `glasshome-<version>.apk` from [Releases](https://github.com/ambercaravalho/glasshome/releases/latest), check it against the SHA-256 in the release notes if you like, then run:

```sh
APK=~/Downloads/glasshome-1.9.0.apk TV_HOST=<tv ip> tvos/build-and-install.sh
```

**From source.** With JDK 17 and the Android SDK installed:

```sh
TV_HOST=<tv ip> tvos/build-and-install.sh
```

Press Home on the remote to see it. On a first install, Home opens a short [setup](user-guide.md#setup): the Top Shelf for the apps you have, Live TV, any permission still missing, the screensaver, performance and updates. To change anything later, open Control Center from the time at the top right and choose **Home Settings**; the [user guide](user-guide.md#home-settings) explains every row, including the screensaver's photo sources, and **Set Up Again** runs the setup once more.

## Script variables

| Variable | What it does |
| --- | --- |
| `TV_HOST=<tv ip>` | The TV to install on. Required. |
| `APK=<path>` | Install this APK (a downloaded release) instead of building one. Implies `SKIP_BUILD=1`. |
| `SKIP_BUILD=1` | Install the APK already built in `tvos/app/build/outputs/apk/release/`, without running Gradle. |
| `STOCK_LAUNCHER=<package>` | Name the stock launcher yourself, when the script does not recognise it. |
| `STOCK_LAUNCHER=none` | Disable nothing: install the launcher and leave the stock one as it is. |

The script recognises these stock launchers: `com.google.android.tvlauncher`, `com.google.android.apps.tv.launcherx`, `com.google.android.leanbacklauncher`, `com.mitv.tvhome` and `com.droidlogic.mboxlauncher`.

## Updating

A release install can update itself: open Home Settings, then **About**, then **Software Update**, and choose **Download and Install** (see [About and updates](user-guide.md#about-and-updates)). glasshome checks GitHub once a day while Home is on screen and tells you when there is a new version.

Or run the same command again with the new APK, or with a fresh checkout when you build from source; a build from source updates only this way. When glasshome is already Home, the script installs over it and disables nothing. Your settings and the screensaver's photos stay.

> [!NOTE]
> Version 1.3.0 removed themes. The first time it starts, it moves your `config.json` into its private storage and deletes the old theme pictures; `tools/theme.sh` is gone, and every setting is changed in Home Settings.

## Coming from com.gathin.tvhome

That is this launcher's package from before the rename. If it is Home, the script installs glasshome beside it and disables nothing. Once glasshome is Home, uninstall `com.gathin.tvhome` from the TV's app settings. Its settings stayed in the old package's folder, so set them again in Home Settings.

## Going back to the stock launcher

> [!WARNING]
> Don't uninstall glasshome while the stock launcher is disabled: the TV would be left with no Home. Bring the stock launcher back first.

1. Find the stock launcher the script disabled. It printed it as `Stock launcher: <package>`, and this lists the disabled packages:
   ```sh
   TV_HOST=<tv ip> tools/venv/bin/python tools/tv.py "pm list packages -d"
   ```
2. Enable it again:
   ```sh
   TV_HOST=<tv ip> tools/venv/bin/python tools/tv.py "pm enable --user 0 <stock launcher>"
   ```
3. Press Home on the remote. If the TV asks which app to use, choose the stock launcher and **Always**.
4. On the TV, uninstall glasshome from the app settings (**Settings → Apps**, then glasshome and **Uninstall**).

## Troubleshooting

When the script stops with an error, it says whether it changed anything. It never disables the stock launcher before glasshome has been installed and started.

<details>
<summary><strong>"could not ask the TV which launcher owns Home"</strong></summary>

The TV didn't answer. Check `TV_HOST`, that Network debugging is still on, and whether the TV is showing the **Allow debugging** prompt. Or pass `STOCK_LAUNCHER=<package>` yourself.

</details>

<details>
<summary><strong>"Home is Android's launcher chooser and … known stock launchers claim Home"</strong></summary>

More than one launcher answers Home and no default is set. Press Home on the remote, pick the stock launcher with **Always**, and run the script again. Or name the one to disable with `STOCK_LAUNCHER=<package>`, or `STOCK_LAUNCHER=none` to disable nothing. The message lists the candidates.

</details>

<details>
<summary><strong>"Home currently resolves to '…', which is not a stock launcher this script knows"</strong></summary>

Home belongs to a launcher the script won't disable on its own: another third-party launcher, Android's chooser, or Google TV's setup wizard (`com.google.android.tungsten.setupwraith`). Run again with `STOCK_LAUNCHER=<package>` once you're sure that package is the launcher, or with `STOCK_LAUNCHER=none`. The message lists the TV's Home candidates. For the setup wizard, read the next entry first.

</details>

<details>
<summary><strong>Google TV: the setup wizard (setupwraith) keeps taking Home</strong></summary>

On some Google TV sets, `com.google.android.tungsten.setupwraith` also claims Home and wins after the stock launcher is disabled; the script then rolls back. Before disabling setupwraith, check whether it owns the saved Wi-Fi network:

```sh
TV_HOST=<tv ip> tools/venv/bin/python tools/tv.py "dumpsys wifi | grep -o 'cname=[^ ]*'"
```

If it names setupwraith, leave it alone: disabling it drops the TV off Wi-Fi, and off ADB with it. On Ethernet, or when it doesn't own the network, it can be disabled and the script run again.

</details>

<details>
<summary><strong>"this TV runs SDK … and the launcher is built with minSdk 26" or INSTALL_FAILED_OLDER_SDK</strong></summary>

The TV runs an Android version older than 8.0, which glasshome doesn't support. Nothing was disabled.

</details>

<details>
<summary><strong>INSTALL_FAILED_UPDATE_INCOMPATIBLE: "the TV has a glasshome signed with a different key"</strong></summary>

Release APKs are signed with the glasshome release key and builds from source with your computer's debug key, and Android only updates an app with an APK signed by the same key. The stock launcher was left untouched. Install the same kind of build the TV already has, or [go back to the stock launcher](#going-back-to-the-stock-launcher), install again, and set your Home Settings again.

</details>

<details>
<summary><strong>"pm install failed; the stock launcher was left untouched"</strong></summary>

The line above the error is Android's reason. The most common one is a full `/data` partition (`INSUFFICIENT_STORAGE`): uninstall something or clear an app's cache, then run the script again.

</details>

<details>
<summary><strong>"the new launcher did not start"</strong></summary>

glasshome installed but its activity didn't come up, so the stock launcher was left enabled. Run the script again; if it keeps happening, [open an issue](https://github.com/ambercaravalho/glasshome/issues) with the script's output and the TV's model.

</details>

<details>
<summary><strong>"Home resolves to …, not to the new launcher"</strong></summary>

Something else took Home after the stock launcher was disabled, so the script enabled the stock launcher again and set it back as Home. If even that didn't finish, for example because the TV dropped off the network, the script writes the commands that finish it to `glasshome-handover-<tv ip>.txt` in your home folder. Run them from the repository root once the TV answers.

</details>
