# Development

Building, testing, and releasing glasshome. How the pieces fit is in [Architecture](architecture.md); agent and editor rules live in [`.cursor/rules/`](../.cursor/rules).

- [Prerequisites](#prerequisites)
- [Build and test](#build-and-test)
- [Running on a TV](#running-on-a-tv)
- [Releasing](#releasing)
  - [The release key](#the-release-key)
- [Conventions](#conventions)
- [Licensing](#licensing)

## Prerequisites

| Tool | Version | Notes |
| --- | --- | --- |
| JDK | 17 | [Temurin](https://adoptium.net) or Homebrew's `openjdk@17`. `build-and-install.sh` finds a JDK 17 on macOS by itself |
| [Android SDK](https://developer.android.com/studio#command-tools) | platform 34, build-tools 34.0.0 | `sdkmanager "platforms;android-34" "build-tools;34.0.0"` |
| [Python](https://www.python.org/downloads/) | 3 | For the tools in [`tools/`](../tools), in a venv: `python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt` |

## Build and test

In `tvos/`:

```sh
./gradlew --no-daemon testReleaseUnitTest lintRelease assembleRelease
```

That runs the JVM unit tests, lint (which must stay at zero errors), and the release build, which lands in `tvos/app/build/outputs/apk/release/app-release.apk`. Without the release key it is signed with your machine's debug key.

| Test | Covers |
| --- | --- |
| `ConfigTest` | Reading every `config.json` key, the defaults for an empty object or a file that isn't JSON, clamping numbers, the ListenBrainz username on one line and capped, the Live TV ZIP or postal code and provider (a new code drops the provider), and changing one key, list or label while keeping the rest |
| `HomeSettingsTest` | Home Settings: a row for every key, the current choice checked even when it was set by hand, what each row asks for, the photo source, categories and access key rows, the account and sign-in pages, a YouTube app's Channels, Topics and Show Trending rows, a music app's ListenBrainz Username and its Clear Username, the Live TV app's Channel Access (ask, allowed, or blocked), ZIP or Postal Code and TV Provider (looking, the providers found with the current one checked, Try Again), the Performance page and its presets, About and its GitHub row's QR code, Software Update (Download and Install only when there is something newer, Check Now saying when you're up to date, the Release Notes row), Now Playing Access (allowed, allowed from the TV's page, or ADB only), Set Up Again above Reset, and how times read |
| `SetupTest` | The first-run setup: every step on a TV that needs them all, the Top Shelf, Live TV and Permissions steps left out when they don't apply, Continue through the steps that apply to All Set, Not Now and Done ending it, finding the TV's Live TV app, a Top Shelf switch per app with the options of the ones on, the Live TV app's Top Shelf and listings, Wi-Fi Name and Install Updates only while not allowed, Now Playing Access alone bringing the Permissions step, the later steps' Home Settings rows, and every link opening a page |
| `PerformanceTest` | What Automatic picks from a TV's memory, what each preset turns off, switches that override the preset, and the cache budgets |
| `OrderTest` | The saved app order's file format, the reset when `apps_order` changes, the sort, and where Move carries an app: left and right within its row, up and down in its column, down into a shorter last row to its end, and nowhere past the edges |
| `PhotoSourcesTest` | The photo sources' ids and default categories, choosing and toggling categories, the size rule, and cleaning titles and credits |
| `screensaver/SourceParsersTest` | Each photo source's parser on a saved response: what it keeps, its URLs, titles and credits, and what it refuses |
| `PhotoCacheTest` | The screensaver's cache: when the list is stale, the index on disk, refreshing, eviction and file names |
| `AppColorsTest` | The colors found in app art, such as Spotify's green on black, and the neutral palette for art without color |
| `GlassRecipeTest` | The glass mix: shares that add up, the layer alphas that reproduce them, materialising and adapting |
| `SmoothCornerTest` | Continuous-corner geometry: where corners start and end, symmetry, smoothness, and when they fit |
| `LensTest` | The lens profile and the mesh built from it |
| `ShelfLayoutTest` | Top Shelf card geometry: each shape's size, about four wide cards across, the row lowered for its tallest card, cards in a mixed row ending along the bottom, a section title resting above the highest card under it, neighbours sliding as far as the focused card grows, corner radii, and scrolling only as far as the edges need |
| `ShelfContentTest` | What a connector returns: the caps, dropping items without a title or picture, one-line text, links only an app can open (a TV channel the one content link kept), actions shaped like an intent action, a song or album to play cut and cleaned, and the backdrop kept |
| `ConnectorsTest` | Picking each app's connector from `shelf_connectors`, the defaults for the Stremio apps, the YouTube apps, the music apps, the Live TV apps, the Play Store and TV Settings, falling back to the picture, and stable connector ids |
| `connectors/youtube/YouTubeParserTest` | The YouTube connector on saved InnerTube answers: a channel's Videos tab, search, a playlist, the music charts' Trending playlist and a resolved handle; Shorts, live and upcoming videos left out, ages, channels interleaved newest first, the handles and links accepted, the order and cap of sections, pictures and links, and a request body without a key |
| `connectors/listenbrainz/ListenBrainzParserTest` | The ListenBrainz parser on saved answers: listens with their covers (by id, or a release's front), the playing song or none, user and sitewide top albums, no stats yet, JSON nulls and bad ids, each song once without the playing one, a cover borrowed from the same album, and how long ago |
| `connectors/listenbrainz/ListenBrainzConnectorTest` | The ListenBrainz rows: Now Playing, Recently Played and Top Albums This Week for a username, the site's top albums without one, empty rows left out, two editions as one card, the cap, unique ids, what OK asks to play, the API addresses, the tile colors, and the apps it serves |
| `connectors/livetv/GracenoteParserTest` | Gracenote's answers for ZIP 10001: the providers with the antenna first, then cable and satellite, ones with an unusable headend, device or name left out; the grid's shows with their station, episode, picture and sports, movie and new flags; shows without a channel, title or time left out; picture names and call signs; the provider and grid addresses and the user agent; and ZIP and postal codes and lineups |
| `connectors/livetv/LiveTvConnectorTest` | The Live TV rows at a fixed time: On Now, Sports and Movies from the whole guide, a simulcast and paid programming left out, kept to the TV's channels with links that tune them, Starting Soon within the hour, one show a channel, the cap, the three-row limit, and the subtitles |
| `connectors/livetv/ChannelNumbersTest` | Channel numbers written one way ("4-1", "4.1" and "004.1"), what isn't one, and channel order |
| `connectors/play/PlayParserTest` | The Play Store connector on saved TV store pages: the rows and their titles, each app's fields, sizes read height first, a wide TV screenshot for the backdrop and never a phone or tablet one, two app rows and a game row without the installed apps, an emptied row giving way to the next, the cap, pictures, links and pages |
| `connectors/SettingsConnectorTest` | The Settings connector: only the screens the TV has, the first action that resolves, the group order, and a catalog with no developer, reset or update screens |
| `connectors/StremioConnectorTest` | The Stremio connector on a saved library and Cinemeta catalog: what counts as Continue Watching and in what order, the deduped Library, pictures and backdrops, subtitles, both link styles, and sealed profile entries that never become cards |
| `ShelfScheduleTest` | When each Top Shelf is loaded again: what is due and in what order, the next wake-up, and the one-minute wait after a failure |
| `UpdatesTest` | Software updates on a saved `releases/latest` answer: the release and its two files, files anywhere else refused, drafts and pre-releases skipped, versions compared as numbers, the `.sha256` file, and the daily schedule |
| `ReleaseNotesTest` | The release notes on the saved `releases/latest` answer: headings, bullets and paragraphs up to the install section, bold, code and link text, wrapped lines, comments, and the cap |
| `QrCodeTest` | The QR code encoder against a reference encoder's matrices, at versions with one block and with several, the finder and timing patterns, the format bits, and the quiet zone |
| `NowPlayingTest` | Now Playing: the playing session picked over a paused one, none without a title or from glasshome, the position moving on only while playing and stopping at the end, progress, times such as `0:32` and `-4:48`, controls from the app's actions, Android 8.0's list of allowed listeners, and covers only from the TV |
| `BitmapsTest` | The downsampling step for pictures: a power of two that still covers where the picture is shown |

For the scripts:

```sh
bash -n tvos/build-and-install.sh
tools/venv/bin/python -I tools/tv.py --help
```

## Running on a TV

```sh
TV_HOST=<tv ip> tvos/build-and-install.sh
TV_HOST=<tv ip> tools/venv/bin/python tools/tv.py "dumpsys activity activities | grep mFocusedApp"
```

The second command must name `io.github.ambercaravalho.glasshome/.MainActivity`. [Setup](setup.md) covers the script's variables and errors. An injected key (`input keyevent`) doesn't prove a remote button works: press it on the real remote.

> [!WARNING]
> Never disable the TV's input, tuner, keyboard, remote-pairing, Play Store or core Android packages, and don't disable a launcher by hand: let the script's Home guard do it. On Google TV, check who owns the saved Wi-Fi network before touching setupwraith ([why](setup.md#troubleshooting)).

## Releasing

1. In [`tvos/app/build.gradle`](../tvos/app/build.gradle), bump `versionName` and increase `versionCode` by one. Never change `applicationId`; installed TVs key on it.
2. Add a `## v<versionName>` section to the top of [`CHANGELOG.md`](../CHANGELOG.md). Open it with a one-line summary, then `### Added`, `### Changed` and `### Fixed` as needed; it becomes the release notes. Don't rewrite past sections.
3. Commit, tag `v<versionName>`, and push the tag:
   ```sh
   git tag v1.1.0 && git push origin v1.1.0
   ```

[`release.yml`](../.github/workflows/release.yml) then runs the same checks as CI through the [shared build action](../.github/actions/build/action.yml), which fails if the tag doesn't match `versionName`. It signs the APK with the release key and fails if the APK came out debug-signed. It publishes a [GitHub Release](https://github.com/ambercaravalho/glasshome/releases) titled `glasshome <version>` with `glasshome-<version>.apk` and its `.sha256`. The notes are the changelog section, an Install block, the SHA-256, and a **Full Changelog** link to the previous release. A tag with a suffix, such as `v1.1.0-rc1`, becomes a pre-release.
### The release key

The release key is a keystore kept outside the repository and stored in the repository's GitHub Actions secrets. `.gitignore` refuses `*.jks` and `*.keystore`. Make it once, and back it up somewhere safe: without it, no later release can update the TVs that installed an earlier one.

```sh
keytool -genkeypair -v -keystore ~/glasshome-release.jks -alias glasshome \
  -keyalg RSA -keysize 4096 -validity 10000
```

Then add the four secrets (each `gh secret set` without `--body` prompts for the value):

```sh
base64 -i ~/glasshome-release.jks | gh secret set GLASSHOME_KEYSTORE_BASE64 -R ambercaravalho/glasshome
gh secret set GLASSHOME_KEYSTORE_PASSWORD -R ambercaravalho/glasshome
gh secret set GLASSHOME_KEY_ALIAS -R ambercaravalho/glasshome --body glasshome
gh secret set GLASSHOME_KEY_PASSWORD -R ambercaravalho/glasshome
```

On Linux, use `base64 -w0 ~/glasshome-release.jks` instead of `base64 -i`. `keytool` makes a PKCS12 keystore, whose key password is the keystore password, so both password secrets get the same value.

| Secret | What it is |
| --- | --- |
| `GLASSHOME_KEYSTORE_BASE64` | The keystore, base64-encoded |
| `GLASSHOME_KEYSTORE_PASSWORD` | The keystore's password |
| `GLASSHOME_KEY_ALIAS` | The key's alias (`glasshome` above) |
| `GLASSHOME_KEY_PASSWORD` | The key's password |

[`build.gradle`](../tvos/app/build.gradle) signs with the release key whenever `GLASSHOME_KEYSTORE` (the keystore's path) is set, along with `GLASSHOME_KEYSTORE_PASSWORD`, `GLASSHOME_KEY_ALIAS` and `GLASSHOME_KEY_PASSWORD`, and with the debug key otherwise. The release workflow sets them from the secrets.

## Conventions

Definition of done, also run by [CI](../.github/workflows/ci.yml):

- [ ] `./gradlew --no-daemon testReleaseUnitTest lintRelease assembleRelease` in `tvos/`, with lint at zero errors
- [ ] `bash -n` on the shell scripts you changed
- [ ] Docs updated: a new `config.json` key goes into `Config`, `ConfigTest`, and the [keys table](user-guide.md#configjson-keys)

The launcher keeps `minSdk` 26, plain Java and no new libraries. Only Top Shelf connectors (from their `load` alone, only while Home is in front), a connector's sign-in (only while its page shows) and screensaver photo sources (only while the screensaver shows) may use the network; see [Network access](architecture.md#network-access). Its permissions stay as they are, no API keys or secrets go into the repository, and no APKs or other binaries go into the repository. Commits carry no IP addresses, Wi-Fi names, serial numbers or other identifiers; use `<tv ip>` or `192.168.1.50`. The full rules are in [`.cursor/rules/`](../.cursor/rules). Dependabot proposes Gradle and GitHub Actions updates weekly. The actions stay pinned to commit SHAs.

## Licensing

glasshome's code is MIT ([`LICENSE`](../LICENSE)). The Inter typeface in `tvos/app/src/main/res/font/` is under the SIL Open Font License ([`tvos/FONT-LICENSE-INTER-OFL.txt`](../tvos/FONT-LICENSE-INTER-OFL.txt)).
