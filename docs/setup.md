# Setup

How to put glasshome on a TV, keep it up to date, and get out of trouble if the install doesn't go to plan.

- [Requirements](#requirements)
- [1. Turn on network debugging](#1-turn-on-network-debugging)
- [2. Set up the tools](#2-set-up-the-tools)
- [3. Install](#3-install)
- [Script variables](#script-variables)
- [Updating](#updating)
- [Switching to release builds](#switching-to-release-builds)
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
> Leave debugging on after the install: `tools/theme.sh` and future updates use it.

## 2. Set up the tools

```sh
git clone https://github.com/ambercaravalho/glasshome.git
cd glasshome
python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt
```

## 3. Install

Both routes go through [`tvos/build-and-install.sh`](../tvos/build-and-install.sh). It installs the APK, starts glasshome, and only once glasshome is confirmed as Home does it disable the stock launcher. If Home ends up anywhere else, it puts the stock launcher back.

**From a release (recommended).** Download `glasshome-<version>.apk` from [Releases](https://github.com/ambercaravalho/glasshome/releases/latest), check it against the SHA-256 in the release notes if you like, then run:

```sh
APK=~/Downloads/glasshome-1.1.0.apk TV_HOST=<tv ip> tvos/build-and-install.sh
```

**From source.** With JDK 17 and the Android SDK installed:

```sh
TV_HOST=<tv ip> tvos/build-and-install.sh
```

Press Home on the remote to see it. To make it yours, push a theme as the [user guide](user-guide.md#themes) explains.

> [!IMPORTANT]
> Release APKs are signed with the glasshome release key, and builds from source with your computer's debug key. Android only updates an app with an APK signed by the same key, so pick one route and stay on it, or see [Switching to release builds](#switching-to-release-builds).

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

Run the same command again with the new APK, or with a fresh checkout when you build from source. When glasshome is already Home, the script installs over it and disables nothing. Your theme stays.

## Switching to release builds

Use this once to go from a build from source, or the debug-signed v1.0.0 APK published before 6 December 2026, to the release APKs, or the other way round. It removes glasshome and installs it again, so your theme has to be pushed again afterwards.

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
5. Install the other build as in [Install](#3-install), for example with `APK=`.
6. Push your theme again with `tools/theme.sh` (keep it in `work/`, which git ignores).

## Coming from com.gathin.tvhome

That is this launcher's package from before the rename. If it is Home, the script installs glasshome beside it and disables nothing. Once glasshome is Home, uninstall `com.gathin.tvhome` from the TV's app settings and push your theme again, since it lived in the old package's folder.

## Going back to the stock launcher

Follow steps 1 to 4 of [Switching to release builds](#switching-to-release-builds) and stop there.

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

The TV has a release build and you're installing a build from source, or the other way round. The stock launcher was left untouched. Follow [Switching to release builds](#switching-to-release-builds).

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
