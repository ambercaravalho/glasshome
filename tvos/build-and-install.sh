#!/usr/bin/env bash
# Build the tvOS-style launcher APK and install it on the TV as the default home screen.
set -euo pipefail
# APK=<path> installs that APK (a downloaded release) instead of building one. Made absolute before the cd
# below, in Windows form on Git Bash, as TOOLS is.
if [ -n "${APK:-}" ]; then
  [ -f "$APK" ] || { echo "ERROR: APK=$APK is not a file." >&2; exit 1; }
  APK="$(cd "$(dirname "$APK")" && (pwd -W 2>/dev/null || pwd))/$(basename "$APK")"
fi
cd "$(dirname "$0")"
: "${TV_HOST:?set TV_HOST to the TV IP address, e.g. TV_HOST=192.168.1.50 $0}"
TOOLS="$(cd ../tools && (pwd -W 2>/dev/null || pwd))"   # absolute (Windows form on Git Bash, for Windows Python), so the venv's Python doesn't warn about "../" in its prefix
PY=$TOOLS/venv/bin/python
[ -x "$PY" ] || PY=$TOOLS/venv/Scripts/python.exe
# No venv yet: say how to make one instead of failing on the Windows path (#1142).
[ -x "$PY" ] || { echo "run: python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt" >&2; exit 1; }
export MSYS_NO_PATHCONV=1
# Below minSdk, `pm install` refuses the APK with INSTALL_FAILED_OLDER_SDK - and only after gradle has
# spent a minute building and b64push has pushed the APK to the TV (#576). Ask the TV first. The
# number comes from the build file, so it follows the launcher instead of a hard-coded copy here.
MIN_SDK=$(sed -n 's/^[[:space:]]*minSdk[[:space:]][[:space:]]*\([0-9]\{1,3\}\)[[:space:]]*$/\1/p' app/build.gradle 2>/dev/null | head -n 1 || true)
TV_SDK=$("$PY" -I "$TOOLS/tv.py" 'getprop ro.build.version.sdk' 2>/dev/null | tr -dc '0-9' || true)
if [ -n "$MIN_SDK" ] && [ -n "$TV_SDK" ] && [ "$TV_SDK" -lt "$MIN_SDK" ]; then
  echo "ERROR: this TV runs SDK $TV_SDK and the launcher is built with minSdk $MIN_SDK (app/build.gradle)," >&2
  echo "so pm install would answer INSTALL_FAILED_OLDER_SDK. Nothing was built, pushed or disabled." >&2
  echo "This launcher needs Android 8.0 (SDK 26) or newer." >&2
  exit 1
fi
# SKIP_BUILD=1 installs the APK already built, and APK= implies it; neither runs Gradle.
if [ -n "${APK:-}" ]; then SKIP_BUILD=1; else APK=app/build/outputs/apk/release/app-release.apk; fi
if [ "${SKIP_BUILD:-}" != 1 ]; then
# macOS: java_home or Homebrew; Linux: the java on PATH.
# `/usr/libexec/java_home -v 17` means "17 or newer", so on a Mac whose only JDK is newer it prints
# that one and exits 0, and the Homebrew fallback below never runs. Gradle 8.9 then stops with
# "Unsupported class file major version" (68 for JDK 24) before it reads a line of this project.
# Homebrew's openjdk@17 is keg-only and is never registered where java_home would find it, so check
# the version it answers with and fall through when it is not a 17. `java -version` goes to a
# variable rather than through `grep -q`, whose early exit can SIGPIPE the JVM under `set -o pipefail`.
# A JRE (Temurin ships one) answers as a 17 but has no jlink, which the Android Gradle plugin needs,
# so skip it too and fall through to Homebrew (#1255).
if [ -z "${JAVA_HOME:-}" ]; then
  JH="$(/usr/libexec/java_home -v 17 2>/dev/null || true)"
  if [ -n "$JH" ]; then
    case "$("$JH/bin/java" -version 2>&1 || true)" in *'version "17.'*) ;; *) JH="" ;; esac
  fi
  if [ -n "$JH" ] && [ ! -x "$JH/bin/jlink" ]; then JH=""; fi
  if [ -z "$JH" ] && [ -d /opt/homebrew/opt/openjdk@17 ]; then JH=/opt/homebrew/opt/openjdk@17; fi
  if [ -z "$JH" ]; then JH="$(java -XshowSettings:properties -version 2>&1 | awk '/java.home/ {print $3}')"; fi
  JAVA_HOME="$JH"
fi
export JAVA_HOME
# Android Studio's default SDK location on macOS, then on Linux, then Homebrew's command-line tools.
# Homebrew lives in /opt/homebrew on Apple silicon and in /usr/local on Intel, and a Mac that moved from one to
# the other can still have its Homebrew in /usr/local. Without the second, such a Mac got the first written
# into local.properties, and Gradle stopped with "SDK location not found".
export ANDROID_HOME="${ANDROID_HOME:-$(for d in ~/Library/Android/sdk ~/Android/Sdk /opt/homebrew/share/android-commandlinetools /usr/local/share/android-commandlinetools; do [ -d "$d" ] && echo "$d" && break; done)}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"
export PATH="$JAVA_HOME/bin:$PATH"
# local.properties is a Java properties file, where a backslash is an escape. Git Bash on Windows hands us
# C:\Users\...\Sdk, which Gradle then reads as a broken path ("The filename, directory name, or volume label
# syntax is incorrect"), and the file is only written when missing. Forward slashes work everywhere.
[ -f local.properties ] || echo "sdk.dir=$(printf '%s' "$ANDROID_HOME" | tr '\\' '/')" > local.properties
./gradlew assembleRelease -q --console=plain
elif [ ! -f "$APK" ]; then
  echo "ERROR: SKIP_BUILD=1 but there is no $APK; build it first (run without SKIP_BUILD)." >&2
  exit 1
fi
# Which app owns Home differs by build (com.google.android.tvlauncher on Android TV,
# com.google.android.apps.tv.launcherx on newer Google TV), so ask the TV instead of guessing.
# Only a launcher we recognise is accepted: the answer can also be Android's chooser ("android"),
# the setup wizard, or another third-party launcher, none of which should be disabled by accident.
# Pass STOCK_LAUNCHER=<package> to name it yourself, or STOCK_LAUNCHER=none to disable nothing.
# ColorOS TV's com.heytap.tv.launcher stays out of the list below: recognising it would disable
# the stock home, and the default applicationId is refused as Home on that firmware.
KNOWN_STOCK_LAUNCHERS="com.google.android.tvlauncher com.google.android.apps.tv.launcherx com.google.android.leanbacklauncher com.mitv.tvhome com.droidlogic.mboxlauncher"
# A STOCK_LAUNCHER=none passed in keeps the stock launcher as Home on purpose (stock_home_redirect), so the Home
# check after the install accepts it (#4070). The none picked below when Home is already ours does not.
if [ "${STOCK_LAUNCHER:-}" = none ]; then KEEP_STOCK_HOME=1; else KEEP_STOCK_HOME=0; fi
if [ -z "${STOCK_LAUNCHER:-}" ]; then
  HOME_PKG=$("$PY" -I ../tools/tv.py 'cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME' \
    | tail -n 1 | tr -d '\r' | cut -d/ -f1) || {
    echo "ERROR: could not ask the TV which launcher owns Home. Check TV_HOST and the debugging prompt on the TV," >&2
    echo "or pass STOCK_LAUNCHER=<package> yourself." >&2; exit 1; }
  case " $KNOWN_STOCK_LAUNCHERS " in
    *" $HOME_PKG "*) STOCK_LAUNCHER=$HOME_PKG ;;
    *)
      if [ "$HOME_PKG" = io.github.ambercaravalho.glasshome ]; then
        STOCK_LAUNCHER=none; echo "Home already belongs to this launcher; nothing will be disabled."
      elif [ "$HOME_PKG" = com.gathin.tvhome ]; then
        # The launcher's package before it was renamed. It stays installed and enabled beside this one;
        # the reader removes it from the TV's app settings once this one is Home.
        STOCK_LAUNCHER=none
        echo "Home is the previous launcher (com.gathin.tvhome); nothing will be disabled. Once this one is Home,"
        echo "uninstall com.gathin.tvhome from the TV's app settings."
      elif [ "$HOME_PKG" = android ]; then
        # Android's chooser: two or more launchers tie and no default is set, which is where a TV lands
        # after a disabled stock launcher is enabled again. Take the one known stock launcher among
        # the HOME claimants, if there is exactly one.
        CLAIMANTS=$("$PY" -I ../tools/tv.py 'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME' \
          | tr -d '\r' | grep -o '[A-Za-z0-9_.]*/' | tr -d / | sort -u)
        FOUND=""; N=0
        for k in $KNOWN_STOCK_LAUNCHERS; do
          if printf '%s\n' "$CLAIMANTS" | grep -qx "$k"; then FOUND=$k; N=$((N + 1)); fi
        done
        if [ "$N" -eq 1 ]; then
          STOCK_LAUNCHER=$FOUND; echo "Home is Android's chooser; the stock launcher among the candidates is $STOCK_LAUNCHER."
        else
          echo "ERROR: Home is Android's launcher chooser and $N known stock launchers claim Home: pick a default on the TV first," >&2
          echo "or run again with STOCK_LAUNCHER=<package to disable> or STOCK_LAUNCHER=none." >&2
          echo "HOME candidates on this TV: $(printf '%s' "$CLAIMANTS" | tr '\n' ' ')" >&2; exit 1
        fi
      else
        # List the TV's actual HOME claimants so the message names the packages that could be passed as
        # STOCK_LAUNCHER=, instead of leaving the reader to find them by hand (#3471).
        CLAIMANTS=$("$PY" -I ../tools/tv.py 'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME' \
          | tr -d '\r' | grep -o '[A-Za-z0-9_.]*/' | tr -d / | sort -u 2>/dev/null) || CLAIMANTS=""
        echo "ERROR: Home currently resolves to '${HOME_PKG:-nothing}', which is not a stock launcher this script knows." >&2
        echo "  android                                  = Android's launcher chooser (two launchers tie); pick a default on the TV first" >&2
        echo "  com.google.android.tungsten.setupwraith  = Google TV's setup wizard, which can also claim Home" >&2
        echo "  anything else                            = another launcher is the default" >&2
        if [ -n "$CLAIMANTS" ]; then
          echo "HOME candidates on this TV: $(printf '%s' "$CLAIMANTS" | tr '\n' ' ')" >&2
        fi
        echo "Run again with STOCK_LAUNCHER=<package to disable> or STOCK_LAUNCHER=none." >&2; exit 1
      fi ;;
  esac
fi
echo "Stock launcher: $STOCK_LAUNCHER"
HOME_QUERY='cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME'
if [ "$STOCK_LAUNCHER" = none ]; then DISABLE_STOCK="echo stock launcher left alone"
else DISABLE_STOCK="pm disable-user --user 0 $STOCK_LAUNCHER"; fi
"$PY" -I ../tools/b64push.py "$APK" /data/local/tmp/tvhome.apk
# Install on its own: in the batch below a failed install (e.g. "not enough space" on a full /data)
# would not stop the stock launcher from being disabled.
OUT=$("$PY" -I ../tools/tv.py 'pm install -r /data/local/tmp/tvhome.apk; rm -f /data/local/tmp/tvhome.apk')
echo "$OUT"
case "$OUT" in
  *Success*) ;;
  *INSTALL_FAILED_OLDER_SDK*)
    # The pre-flight above missed it (a TV whose getprop did not answer, or an APK built elsewhere):
    # name the real cause instead of leaving the raw Failure line to be read as an ADB problem.
    echo "ERROR: pm install refused the APK as too new for this set (INSTALL_FAILED_OLDER_SDK): the TV runs an older SDK than the launcher's minSdk ${MIN_SDK:-in app/build.gradle}." >&2
    echo "The stock launcher was left untouched. Read both numbers." >&2
    exit 1 ;;
  *INSTALL_FAILED_UPDATE_INCOMPATIBLE*)
    # Release APKs carry the glasshome release key and local builds the build machine's debug key, and
    # Android only updates an app with an APK signed by the same key.
    echo "ERROR: the TV has a glasshome signed with a different key (INSTALL_FAILED_UPDATE_INCOMPATIBLE), so this APK cannot update it." >&2
    echo "The stock launcher was left untouched. Install the same kind of build the TV has (a release or a build from source), or see" >&2
    echo "\"Going back to the stock launcher\" in docs/setup.md before uninstalling it." >&2
    exit 1 ;;
  *) echo "ERROR: pm install failed; the stock launcher was left untouched." >&2; exit 1 ;;
esac
# Replacing the launcher while it is Home lets Android restart it mid-update, and on a TCL G03
# (Android 11) that instance came up with mOccludesParent=false: Home then left the previous app or
# HDMI picture on screen (#1101). `am start` below would only reuse it, so stop it first; the start
# then creates a fresh one. A force stop also takes the key helpers off the enabled list, so a helper
# that was on is written back (cleared first: Android binds again only when the list changes).
"$PY" -I ../tools/tv.py 's=$(settings get secure enabled_accessibility_services); a=$(settings get secure accessibility_enabled); am force-stop io.github.ambercaravalho.glasshome; case "$s" in *io.github.ambercaravalho.glasshome*) settings put secure enabled_accessibility_services ""; settings put secure enabled_accessibility_services "$s"; settings put secure accessibility_enabled "$a" ;; esac' >/dev/null
# Start the launcher on its own, before the stock Home is touched. In the batch below a start that
# fails only prints an "Error:" line, and the stock launcher would be disabled anyway, leaving the TV
# with no usable Home (#239). "Status: ok" from `am start -W` means the activity really came up;
# the HOME resolution further down only names a component, it does not prove the activity starts.
# With STOCK_LAUNCHER=none the stock launcher stays Home (stock_home_redirect): a MAIN+HOME start would
# make this launcher the home process until a restart, and Android then blocks the stock launcher's
# remote-button launches (BAL_BLOCK, #1274). The component alone still proves the activity comes up.
if [ "$STOCK_LAUNCHER" = none ]; then
  START_CMD='am start -W -n io.github.ambercaravalho.glasshome/.MainActivity'
else
  START_CMD='am start -W -a android.intent.action.MAIN -c android.intent.category.HOME -n io.github.ambercaravalho.glasshome/.MainActivity'
fi
START_OUT=$("$PY" -I ../tools/tv.py "$START_CMD")
echo "$START_OUT"
# Both halves matter: some builds answer "Status: ok" for a task that was merely brought to the
# front, and an activity that cannot start still prints "Error: Activity not started".
if ! printf '%s' "$START_OUT" | grep -qF 'Status: ok' || printf '%s' "$START_OUT" | grep -qi '^Error'; then
  echo "ERROR: the new launcher did not start (see above); $STOCK_LAUNCHER was left enabled." >&2
  exit 1
fi
printf '%s\n' \
  "pm grant io.github.ambercaravalho.glasshome android.permission.ACCESS_FINE_LOCATION 2>/dev/null; echo location-granted" \
  "appops set io.github.ambercaravalho.glasshome REQUEST_INSTALL_PACKAGES allow 2>/dev/null; echo updates-allowed" \
  "cmd notification allow_listener io.github.ambercaravalho.glasshome/io.github.ambercaravalho.glasshome.NowPlayingListener 2>/dev/null; echo now-playing-allowed" \
  "cmd package compile -m speed -f io.github.ambercaravalho.glasshome" \
  "$DISABLE_STOCK" \
  | "$PY" -I ../tools/tv.py --batch

# set-home-activity on its own, so its result is read: our launcher is a HOME candidate whenever it
# is installed, so the chooser check below cannot tell a successful switch from a failed one on its
# own (#4068). `cmd package set-home-activity` prints "Success" when the preference took; anything
# else (a SecurityException, "Failure", an empty answer from a dropped link) means it did not.
SET_HOME_OUT=$("$PY" -I ../tools/tv.py 'cmd package set-home-activity --user 0 io.github.ambercaravalho.glasshome/.MainActivity' 2>/dev/null || true)
case "$SET_HOME_OUT" in
  *Success*) SET_HOME_OK=yes ;;
  *) SET_HOME_OK=no ;;
esac

# Home's owner, or an empty string when the TV cannot be reached (pipefail would otherwise make a
# lost connection abort the script with no explanation).
query_home() {
  "$PY" -I ../tools/tv.py "$HOME_QUERY" 2>/dev/null | tail -n 1 | tr -d '\r' || true
}

# Put the stock launcher back and check that it took. A TV whose new Home does not start can only be
# rescued over ADB, so the commands go into a local file as well: when it is the connection that
# broke, the terminal that ran this script may never come back.
rollback_home() {
  if [ "$STOCK_LAUNCHER" = none ]; then
    echo "ERROR: Home is not the new launcher, and no stock launcher was disabled; nothing to roll back." >&2
    return 1
  fi
  "$PY" -I ../tools/tv.py "pm enable --user 0 $STOCK_LAUNCHER" >/dev/null 2>&1 || true
  # set-home-activity needs pkg/activity on Android 9, so resolve the component on the TV first.
  "$PY" -I ../tools/tv.py "cmd package set-home-activity --user 0 \$(cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME $STOCK_LAUNCHER | tail -n 1)" >/dev/null 2>&1 || true
  BACK=$(query_home)
  case "$BACK" in
    "$STOCK_LAUNCHER"/*) echo "$STOCK_LAUNCHER owns Home again." >&2; return 0 ;;
  esac
  REC="${HOME:-$PWD}/glasshome-handover-$(printf '%s' "$TV_HOST" | tr -c 'A-Za-z0-9._-' '_').txt"
  {
    echo "# glasshome: the launcher handover on $TV_HOST did not finish. From the repo root:"
    echo "TV_HOST=$TV_HOST tools/tv.py 'pm enable --user 0 $STOCK_LAUNCHER'"
    echo "TV_HOST=$TV_HOST tools/tv.py 'cmd package set-home-activity --user 0 \$(cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME $STOCK_LAUNCHER | tail -n 1)'"
    echo "# then check: TV_HOST=$TV_HOST tools/tv.py '$HOME_QUERY'"
  } > "$REC" 2>/dev/null || REC=""
  echo "ERROR: recovery is incomplete; Home still resolves to '${BACK:-nothing}'." >&2
  if [ -n "$REC" ]; then echo "The commands that finish it are in $REC; the TV still needs ADB for them." >&2
  else echo "Re-run once the TV answers: pm enable --user 0 $STOCK_LAUNCHER, then set its Home activity." >&2; fi
  return 1
}

# Order matters: the new launcher is started before the stock one is disabled, and the home
# preference is set after. Android drops the preference whenever the set of HOME apps changes, and
# on Google TV 14 the next candidate is the setup wizard's RecoveryActivity, which crash-loops
# system_server (seen on a Xiaomi TV A Pro 2026). So check where Home ended up, and put the
# stock launcher back if it is not ours.
HOME_NOW=$(query_home)
# A second launcher (e.g. Projectivy at HOME priority 0) can keep claiming Home, so with no user
# default resolve-activity answers with Android's chooser ("android") even though set-home-activity
# succeeded. That is a correct handover, not a failure, as long as our launcher is a HOME claimant;
# rolling back there undid a good state on a Haier MatrixTV EE (#4068). But our launcher is a HOME
# candidate whenever it is installed, so "ours is a claimant" alone would also accept a chooser left
# by a set-home-activity that did not take. Keep the handover only when set-home-activity answered
# Success (SET_HOME_OK above) and our launcher is among the claimants; otherwise fall through to the
# rollback below.
if [ "$HOME_NOW" = android ] && [ "$SET_HOME_OK" = yes ]; then
  CLAIMANTS=$("$PY" -I ../tools/tv.py 'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME' \
    | tr -d '\r' | grep -o '[A-Za-z0-9_.]*/' | tr -d / | sort -u)
  if printf '%s\n' "$CLAIMANTS" | grep -qx io.github.ambercaravalho.glasshome; then
    HOME_NOW=io.github.ambercaravalho.glasshome/chooser
    echo "Home is Android's chooser; set-home-activity reported Success and io.github.ambercaravalho.glasshome is a registered HOME candidate (a second launcher also claims Home), so the handover is kept."
  fi
fi
case "$HOME_NOW" in
  io.github.ambercaravalho.glasshome/*) echo "Home now resolves to $HOME_NOW" ;;
  *)
    if [ -n "$HOME_NOW" ] && [ "$KEEP_STOCK_HOME" = 1 ]; then
      echo "Home stays $HOME_NOW, as STOCK_LAUNCHER=none disabled nothing; open the launcher from the app list."
    else
      if [ -z "$HOME_NOW" ]; then
        echo "ERROR: the TV stopped answering while Home was being switched, so the outcome is unknown." >&2
      else
        echo "ERROR: Home resolves to $HOME_NOW, not to the new launcher." >&2
      fi
      rollback_home || true
      if [ -n "$HOME_NOW" ]; then
        echo "On Google TV this usually means com.google.android.tungsten.setupwraith also claims Home. Disable it only" >&2
        echo "once tools/tv.py \"dumpsys wifi | grep -o 'cname=[^ ]*'\" shows it does not own the saved Wi-Fi (if it" >&2
        echo "does, the TV drops off Wi-Fi and ADB), then run this script again." >&2
      fi
      exit 1
    fi ;;
esac

echo "Installed. Press Home on the remote to see it."
