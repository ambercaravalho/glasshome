# AGENTS.md

Instructions for coding agents working in this repository: a personal fork of CleanYourTV whose launcher, in
`tvos/`, copies the Apple tvOS 27 home screen. People should start with [README.md](README.md).

## First: which job are you doing?

| You were asked to | Do this |
|---|---|
| Clean up a TV: debloat it, install the launcher, push its settings | Read [PROMPT.md](PROMPT.md) and follow it exactly, on the real TV. Use the tools in `tools/` and the launcher in `tvos/` rather than writing new ones; the launcher's settings for a TV go in a `config.json` pushed with `tools/theme.sh` ([README](README.md#settings-and-pictures)). Do not open issues or pull requests unless the person asks you to. |
| Change the launcher, a tool, a list or the docs | Read on from [Repo map](#repo-map). |

### Cleaning a TV: the rules that are not negotiable

[PROMPT.md](PROMPT.md) is the procedure. Its safety rules, in brief:

- **Disable, never uninstall.** `pm disable-user --user 0`, one package per shell call. No
  `pm uninstall`, no root, nothing flashed. Every step must be undone by `tools/restore.sh`.
- **Back up first.** Package list, disabled list, `getprop` and settings into `backup/` before the first
  change. `tools/disable.sh` also writes its own record in `~/.cleanyourtv/`; keep the list you applied.
- **Leave alone what the TV needs to work:** the TV app and input services behind HDMI and the tuner,
  the input/source menu, remote and Bluetooth pairing, the on-screen keyboard, Play Store and Play
  Services. When a package name says nothing, read `dumpsys package <name>`, then ask.
- **Never disable Android's core packages:** the permission controller, package installer, ext
  services/shared and module metadata (`com.android.*` and `com.google.android.*`; ext services/shared
  also as the bare `android.ext.services` and `android.ext.shared`),
  `com.google.android.overlay.modules*`, `com.android.providers.*` (calendar, contacts, user dictionary
  and blocked numbers aside), `com.android.systemui`, `com.android.shell`, `com.android.phone`,
  `com.android.settings`, `com.android.tv.settings`, `android`. Without them Android may not boot (#884);
  `tools/disable.sh`, `disable.ps1` and `check.py --fix` refuse such a list, with no override.
- **Never start a factory or test package** (`com.cvte.tv.hkcfac`, `mediatek.factorymenu.ui` and the like),
  not even to look. On some boards that flips a factory-mode flag the shell cannot undo.
- **Keep the Home guard.** The stock launcher is disabled only after the new launcher is installed and
  confirmed as Home (`dumpsys activity activities | grep mFocusedApp`). On Google TV, check
  `dumpsys wifi | grep -o 'cname=[^ ]*'` before disabling setupwraith: if it owns the saved Wi-Fi
  network, disabling it takes the TV off Wi-Fi and ADB. `tools/disable.sh` and
  `tvos/build-and-install.sh` already enforce this. Use `FORCE_HOME=1` or `FORCE_SETUPWRAITH=1` only in
  the situation the script's own message describes, and only with the person's agreement.
  - On a CVTE board (any `com.cvte.*` package), leave its stock launcher (`com.cvte.tv.launcher.*`) enabled
    unless the `examples/` folder for that exact board disables it. Make the new launcher Home with
    `cmd package set-home-activity`, reboot once, and confirm Home and ADB come back before anything else.
    Don't enable a remote-key helper in the same pass: a JVC set hung on its boot animation with ADB gone
    after both were done before one reboot (#741).
- **Ask before anything the family uses.** Streaming apps, the voice assistant, Chromecast, Miracast and
  the firmware updater go into one checklist question; disable only what the person does not tick.
- **Disable in small batches** and screenshot between them (`tools/tv.py --screenshot shots/01.png`).
  Live TV, HDMI and some streaming apps give empty screenshots; that is the TV, not damage.
- **An injected key is not proof** for a remote button that goes through an accessibility helper: ask the
  person to press the real button. `am force-stop com.gathin.tvhome` switches those helpers off.
- **Close ADB afterwards.** Wireless debugging and Network/ADB debugging off, and USB debugging unless
  the person asks to keep it; authorisations revoked. Wireless debugging has its own port
  (`adb mdns services` lists it as `_adb-tls-connect._tcp`): check it with
  `tools/adb-closed.py <tv ip> <port>` straight after switching it off, before the reboot, as it takes
  a new port each start. Then reboot: `tools/adb-closed.py <tv ip>` must report 5555 closed, with
  Wireless debugging still off. If 5555 still answers with USB debugging kept on, switch that off too.
  Only the tool's "closed" counts. Port 5555 is plaintext.
- **Stop and say so** when the TV refuses: `pm disable-user` refused for every package, a sideload that
  fails verification, or an SDK below the launcher's `minSdk` 26. Do not retry in a loop, and do not lower
  `minSdk` or hand over an APK built elsewhere.
- **Not an Android TV?** No ADB port at all, or the set identifies as Tizen, webOS, Roku OS, VIDAA or
  SmartCast: stop, nothing here applies. Send the person to https://cleanyour.tv/not-android, which turns
  off the tracking with the remote.

The person's backups (`backup/`), screenshots (`shots/`), notes (`work/`) and the ADB key
(`tools/adbkey/`) are listed in `.gitignore` and must never be committed. If the person wants to
share their TV's list afterwards, follow [`docs/workflows/tv-list.md`](docs/workflows/tv-list.md).

## Repo map

| Path | What it is |
|---|---|
| `tvos/` | The launcher, package `com.gathin.tvhome`: plain Java, AndroidX RecyclerView and DynamicAnimation, `minSdk` 26, no `INTERNET` permission, English only, the Inter font. `build-and-install.sh` builds it, installs it and makes it Home, with the Home guard and rollback. |
| `tvos/app/src/main/java/com/gathin/tvhome/` | `MainActivity` (the grid, scrolling, menus), `HomeMetrics` (the screenshot's geometry), `TopShelf`, `AppCardView`, `PlatterDecoration`, `GlassBackdrop` and `LiquidGlassDrawable` (the glass), `ControlCenter`, `GlassMenu`, `AerialActivity` (the screensaver), `Config` (the `config.json` keys), `Apps`, `Inputs`, `Order`, `ThemeProvider`. |
| `PROMPT.md` | The procedure for cleaning a TV. Its safety rules are the ones above. |
| `examples/` | One folder per tested TV model: `debloat.txt`, `tv.json`, sometimes a `README.md`. Indexed in `examples/README.md`, whose table `tools/gen_tables.py` generates. |
| `docs/` | `TROUBLESHOOTING.md`, `restore.md`, `firmware-updates.md`, `privacy.md`, `faq.md`, `docs/devices/` for models with notes but no tested list, and the workflows: [`tv-list.md`](docs/workflows/tv-list.md) (add or update a TV's list), [`docs-notes.md`](docs/workflows/docs-notes.md) (a troubleshooting entry or a `PROMPT.md` fix) and [`input-sources.md`](docs/workflows/input-sources.md) (HDMI/AV input switching). |
| `tools/` | The ADB client (`tv.py`) and the scripts, listed in the README's Tools table. Each script's usage is in its first lines; read the guide beside the larger ones (`tools/*.md`) before running them. |
| `tests/` | Python `unittest` suite: list format, README tables, the Home guard and the tools against fake TVs. The launcher's own unit tests are in `tvos/app/src/test/`. |

## Checks

| Check | Command |
|---|---|
| Python tests | `tools/venv/bin/python -m unittest discover -s tests -v` after `python3 -m venv tools/venv` and `tools/venv/bin/pip install -r tools/requirements.txt`. On `main`, CI sets `CLEANYOURTV_STRICT=1` and checks that the TV tables are what `tools/gen_tables.py` writes. |
| Launcher | JDK 17, Android SDK platform 34, build-tools 34.0.0. In `tvos/`: `./gradlew --no-daemon testReleaseUnitTest lintRelease assembleRelease`. Lint stays at zero errors. |
| On the TV | `TV_HOST=<tv ip> tvos/build-and-install.sh`, then `dumpsys activity activities \| grep mFocusedApp` must name the launcher's MainActivity (package `com.gathin.tvhome`). Check the D-pad from every edge, and that apps launch and inputs switch. |

## Hard rules

- **No prebuilt APKs or binaries** in the repo. The launcher is built from source.
- **No uninstalling.** No `pm uninstall` in a list or a script.
- **No network in the launcher:** no `INTERNET` permission, no analytics, no background services or polling.
- **Keep `minSdk` 26** and the launcher's permissions as they are.
- **No secrets or identifiers** in commits, lists or screenshots: no IP addresses, Wi-Fi names, account emails,
  serial numbers, Android IDs, MAC addresses or ADB keys. Use `<tv ip>` or `192.168.1.50` in docs.
- **Blur or crop** Wi-Fi names and people's names before a screenshot goes anywhere public. From `tools/tv.py
  --probe`, `getprop` and backups, quote only the model, Android version and firmware build.
