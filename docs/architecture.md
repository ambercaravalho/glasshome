# Architecture

How the launcher in [`tvos/`](../tvos) is put together: its classes, how Liquid Glass and the Top Shelf backdrops are drawn, where the screensaver's photos come from, and where settings are kept.

- [Overview](#overview)
- [Classes](#classes)
- [Liquid Glass](#liquid-glass)
- [Top Shelf backdrops](#top-shelf-backdrops)
- [Top Shelf connectors](#top-shelf-connectors)
  - [Adding a connector](#adding-a-connector)
- [Screensaver photos](#screensaver-photos)
  - [Adding a photo source](#adding-a-photo-source)
- [Settings on the TV](#settings-on-the-tv)
- [Network access](#network-access)
- [Installing as Home](#installing-as-home)

## Overview

glasshome is one Android app, `io.github.ambercaravalho.glasshome`, written in plain Java with `minSdk` 26. Its only libraries are AndroidX RecyclerView and DynamicAnimation, and its UI is set in Inter. `MainActivity` answers the `HOME` intent and draws everything on Home; `SettingsActivity` is Home Settings, and `AerialActivity` is the screensaver. The design target is the Apple tvOS 27 home screen: `HomeMetrics` holds that screenshot's geometry, measured on a 960x540 dp screen, and scales it to the TV.

## Classes

All in [`tvos/app/src/main/java/io/github/ambercaravalho/glasshome/`](../tvos/app/src/main/java/io/github/ambercaravalho/glasshome).

| Area | Classes | What they do |
| --- | --- | --- |
| Home | `MainActivity`, `HomeMetrics`, `TopShelf`, `AppColors`, `AppBackdrop`, `AppCardView`, `CardCell`, `ScrollEdge`, `Bitmaps` | The grid, scrolling and menus; the geometry; the full-screen picture and its title; the colors of an app's art and the backdrop painted from them; one app card, or one Top Shelf card; a card with its name under it, shared by the grid and the Top Shelf row; the fade under the status pill over lower rows; decoding pictures downsampled to the screen. |
| Style | `HomeStyle`, `HomeText`, `GlassRow` | The shared colors; the type scale, each role with its size, weight, color and shadow, scaled by `HomeMetrics`; the one row used by menus, Control Center and Home Settings, compact or regular. |
| Top Shelf content | `ShelfConnector`, `Connectors`, `ShelfContent`, `ShelfSection`, `ShelfItem`, `ShelfImage`, `ShelfLoader`, `ShelfRow`, `connectors/` | The connector contract and the built-in connectors; what a connector returns, cleaned and capped; where its pictures come from; loading and caching on focus; the row of cards above the platter. |
| Glass | `LiquidGlassDrawable`, `GlassRecipe`, `GlassBackdrop`, `GlassShape`, `SmoothCorner`, `LensProfile`, `LensMesh`, `PlatterDecoration`, `VibrantFill`, `HomeSnapshot` | The glass surface, its mix, what it sees, its outline, its edge lensing, the top-row platter, controls on glass, and pictures of Home for glass that sits on Home. |
| Overlays | `ControlCenter`, `GlassMenu`, `FocusTrap`, `GlassMorph`, `Motion` | Control Center and the context menus, the layer that keeps D-pad focus inside them, the morph that opens them out of their control, and the shared easing, springs and fades, and whether to animate at all. |
| Home Settings | `SettingsActivity`, `HomeSettings`, `SettingsPage`, `SettingsItem` | The full-screen settings and its stack of pages; which pages and rows there are and what each writes; a page; a row. |
| Screensaver | `AerialActivity`, `PhotoSource`, `PhotoSources`, `PhotoCategory`, `Photo`, `PhotoCache`, `Http`, `screensaver/` | The slideshow with a slow pan and zoom, the caption and the time; the source contract, the list of sources and their keys; a category; one photo; the photo list and downloads on disk; the https client; the built-in sources. |
| Settings | `Config`, `Performance` | The `config.json` keys and defaults, kept in app-private storage; the performance preset, what Automatic picks from the TV's memory, and the switches every effect checks. |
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

The painter keeps its outline, rim paths, rim gradients and shadow mask for the last size it drew, so a frame that only moves the glass allocates nothing. With **Glass Effects** off (`Performance.glass`), it draws only the blurred copy and a fixed tint: no sharp layer, no lens mesh and no luminance sampling. Home then stops taking a snapshot for the status pill after each scroll, so the pill is a flat tint; Control Center and the menus still take one snapshot as they open.

## Top Shelf backdrops

An app without connector content fills the Top Shelf with a backdrop in its own colors, the way tvOS falls back to an app's brand color.

```mermaid
flowchart LR
  art["The app's banner, or its icon"] --> sample["TopShelf: drawn at 48x27 on the decoder thread"]
  sample --> colors["AppColors.from: main and second color, dark or light art"]
  colors --> backdrop["AppBackdrop.render: half-screen bitmap"]
  backdrop --> glass["GlassBackdrop.make: the glass's copies"]
  glass --> present["TopShelf.present: cross-fade"]
```

- **Finding the colors.** `AppColors.from` sorts the opaque pixels into 24 hue bins, counting only the vivid ones (saturation and brightness above a floor) and weighting each by how vivid it is, so a logo's brand color outweighs a large grey or white field. The main color is the strongest window of three neighbouring bins, averaged. The second is the strongest bin at least 45° away with a fair share of the weight, or else the main hue turned 32°. Art with almost no vivid pixels gets a neutral slate palette. It also notes whether the art is mostly dark.
- **Painting.** `AppBackdrop.render` draws a dark diagonal gradient in the main color, a large glow of it from the top right, a glow of the second color from the bottom left, a faint highlight and a light sweep from above, and darkens the bottom so the platter stands out. It renders at half the screen's size in `ARGB_8888` with dithering, so the gradients don't band.
- **Caching.** Colors are kept per drawable, and finished backdrops in a small LRU cache keyed by the palette, so going back to an app shows its backdrop at once. `AppColors` is plain arithmetic on an `int[]`, so `AppColorsTest` checks it without a TV.

## Top Shelf connectors

On tvOS an app fills its own Top Shelf with what's in it: Up Next, recent playlists, a channel's new videos. Android apps can't do that for a third-party launcher, so glasshome fetches that content itself through connectors. A connector is a `ShelfConnector`: an id stored in `config.json`, a name for Home Settings, `serves(pkg)` for the apps it has content for, and `load(ctx, pkg)`, which returns a `ShelfContent`. `config.json`'s `shelf_connectors` names one connector per app, and an app with none shows its backdrop. Connectors are interchangeable: swap an app's connector in Home Settings, and Home's code doesn't change.

```mermaid
flowchart LR
  focus["Top-row app focused"] --> pick["Connectors.forPackage: shelf_connectors"]
  pick -->|"none"| picture["TopShelf: the app's backdrop"]
  pick -->|"a connector"| loader["ShelfLoader: after 260 ms, on its own thread, cached for maxAgeMs"]
  loader --> load["ShelfConnector.load"]
  load --> content["ShelfContent.of: cleaned and capped"]
  content -->|"empty or failed"| picture
  content --> row["ShelfRow: cards above the platter"]
  row -->|"card focused"| shelfPicture["TopShelf.showItem: the card's picture, untitled"]
  row -->|"OK"| open["Apps.open: ACTION_VIEW in that app only"]
```

- **Loading.** `ShelfLoader` loads only when focus has rested on an app in the top row for 260 ms, the same wait as the Top Shelf picture, so running along the row loads nothing. It runs connectors on a thread of their own, keeps each result for the connector's `maxAgeMs`, and keeps a failure for a minute. A newer focus drops an older result. Nothing loads on a timer.
- **What a connector returns.** Sections of items: each item has a title, an optional subtitle, a shape (`WIDE` 16:9, `POSTER` 2:3 or `SQUARE`), a `ShelfImage` and an optional link. `ShelfContent.of` treats it all as untrusted. It keeps at most 3 sections of 20 items, drops items without a title or picture, puts titles on one line of up to 60 characters, and drops links to files, content providers, intents and scripts.
- **Pictures.** A `ShelfImage` only opens a stream; Home decodes it on its own threads, downsampled to the card or the screen and as `RGB_565`, like every other picture.
- **The row.** `ShelfRow` shows each section's cards in one row, with the section's title over its first card, all the same height and as wide as their shape. Cards are `AppCardView`s, so they focus as apps do, and the focused card is named under it. Its picture fills the screen and becomes the glass's backdrop, and the app's title is hidden, as tvOS does under a sectioned Top Shelf.
- **Focus.** Up from an app with content goes into the row and Down comes back to the app. Up from the row goes to the status pill, and Down from the pill goes back into the row. Back in the row returns to the app.
- **Opening.** OK on a card sends `ACTION_VIEW` with its link to that app's package only, so a connector can never open another app. Without a link, or if the app can't open it, the app opens as usual.

`connectors/SampleConnector` (id `sample`) serves every app with an Up Next row and a Featured row made from the photos the screensaver has downloaded, most recently shown first. It needs no account or network, and is empty until the screensaver has run.

### Adding a connector

1. Write a class in `connectors/` that implements `ShelfConnector`. Build its result with `ShelfContent.of`, and give each picture a `ShelfImage` with a stable `key()`.
2. Add it to `Connectors.ALL`. It shows up on each app page in Home Settings for which `serves` is true.
3. Choose it for an app in Home Settings (the app's page, then **Top Shelf**), or in `config.json`: `"shelf_connectors": {"<package>": "<id>"}`.

A connector that needs the network does it only inside `load`, through `Http`, keeps any account token in the app's private storage, and never in `config.json`. See [Network access](#network-access).

## Screensaver photos

`AerialActivity` shows photos from one `PhotoSource`, chosen in `screensaver_source`, in the categories chosen in `screensaver_categories`. Everything it does on the network happens while it is on screen, on one thread of its own.

```mermaid
flowchart LR
  start["Screensaver starts"] --> cache["PhotoCache: index.json and photos in the cache folder"]
  cache -->|"downloaded photos, shuffled"| show["Slideshow: decode, cross-fade, pan and zoom"]
  cache -->|"list older than a day, or settings changed"| fetch["PhotoSource.fetch: one request per category"]
  fetch --> refresh["PhotoCache.refresh: the new list"]
  refresh --> download["Http.download: two photos ahead"]
  download --> show
  show -->|"first time shown"| shown["PhotoSource.shown: Unsplash's download ping"]
```

- **Sources.** A `PhotoSource` has an id, a label, its `PhotoCategory`s (each with the query it sends and whether it is on by default), and `fetch`, which returns `Photo`s: an https URL, the pixel size, a plain-text title and the credit the licence asks for. Every source keeps only photos at least 1920 pixels wide and landscape (`Photo.fits`), asks for a width that suits the screen (1920 to 3840), and parses its response in a static method that `SourceParsersTest` feeds a saved one.

| Source | Endpoint | Notes |
| --- | --- | --- |
| `WikimediaSource` | The [MediaWiki API](https://www.mediawiki.org/wiki/API:Search) on Commons: a random search in `deepcat:"Featured_pictures_of_…"` for files over 2400 pixels wide, with `imageinfo` thumbnails and `extmetadata` | Title from `ObjectName`, credit from `Artist` and `LicenseShortName`, both stripped of HTML. |
| `UnsplashSource` | The [Unsplash API](https://unsplash.com/documentation): `/topics/<slug>/photos?orientation=landscape` | Needs the owner's Access Key, sent as `Client-ID`. Requests the photo's `download_location` the first time it is shown, as the API guidelines require. |
| `NasaSource` | The [NASA Image and Video Library API](https://images.nasa.gov/docs/images.nasa.gov_api_docs.pdf): `/search?media_type=image` on a random page of the first three | Uses the original JPEG when it is no larger than 30 MB, else the large rendition. |
| `ArticSource` | The [Art Institute of Chicago API](https://api.artic.edu/docs/): public-domain artworks only, with images from its IIIF server at 3000 pixels wide | Keeps only works whose image is at least 3000 pixels wide. Sends `AIC-User-Agent`, as the API asks. |

- **The cache.** `PhotoCache` keeps `index.json` and the photos in `getCacheDir()/screensaver/`, named by a hash of their URL, so Android may clear them when it runs short of space. The list holds up to 120 photos and is refreshed after 24 hours or when the source or categories change; the photos already downloaded are kept when only the day has passed. At most 40 photos and 250 MB stay on disk, and the ones shown longest ago go first. A photo downloads to a `.part` file that is moved into place once complete, and the index is replaced atomically.
- **The slideshow.** On start, the downloaded photos play at once in a shuffled order while the list refreshes. `AerialActivity` keeps two downloads in flight ahead of the photo on screen, decodes one photo at a time downsampled to the screen, and drops a photo that fails to download or decode. If nothing can be shown, it says why (no key, offline, no photos in those categories) for five seconds and closes.
- **Keys.** A source that needs a key says so in `needsKey`. `PhotoSources` keeps keys in the app's private `SharedPreferences`, one per source; Home Settings writes them and never reads them back to the screen. They are never in `config.json`, logs or the repository.

### Adding a photo source

1. Write a class in `screensaver/` that implements `PhotoSource`, with a static `parse` for its response, and fetch only through the `Http` it is given.
2. Add it to `PhotoSources.ALL`. It shows up under **Photo Source** in Home Settings, and its categories under **Categories**.
3. Add a saved response to `SourceParsersTest`, and the source to the tables in `docs/user-guide.md` and here.

## Settings on the TV

`Config` reads `config.json` from the app's private files folder and overlays it on its built-in defaults; a missing or badly typed key keeps its default, and a file over 64 KB is ignored. Before 1.3.0 the file lived in the external files folder, where `tools/theme.sh` pushed themes; the first time 1.3.0 starts, `Config` copies that file into private storage if there is none there yet, and deletes it and the old theme pictures.

Home Settings is the only thing that writes the file. `HomeSettings` builds each page afresh from the settings, and a row asks `SettingsActivity` for a change. The activity makes it on one writer thread: it reads `config.json`, sets the one key with `Config.with`, `Config.withList` or `Config.withLabel`, keeping every other key, and replaces the file atomically. When Home comes back, `MainActivity.applyConfig()` reads the file on that same thread, so it sees the last change, and puts every setting into effect without a restart. `HomeSettings`, `SettingsPage` and `SettingsItem` are plain Java, so the unit tests walk the whole page tree.

`Performance` turns `performance`, `animations`, `glass_effects` and `screensaver_motion` into three switches that each activity sets when it reads the config. Automatic reads the TV's total memory, whether Android calls it low-RAM, and the app's memory class. `Motion.on()` is false when Animations is off, so every spring, morph and fade checks one place; `Motion.fade` sets the end value at once in that case. The picture caches in `TopShelf` and `ShelfRow` are sized in bytes as a share of the memory class, so a small TV keeps fewer pictures.

## Network access

The launcher has no analytics, and no services, alarms or polling. Its permissions are `INTERNET` for the screensaver's photos and Top Shelf connectors, `ACCESS_NETWORK_STATE` and `ACCESS_WIFI_STATE` for Control Center's network tile, and `ACCESS_FINE_LOCATION`, which Android 10 and newer require to read the Wi-Fi network's name.

The network comes in at two places only, both through `Http`:

- **Screensaver photo sources.** `AerialActivity` calls `PhotoSource.fetch` and `shown`, and downloads photos, only while the screensaver is on screen. It stops when the screensaver closes, and nothing is fetched while you use Home.
- **Top Shelf connectors.** A connector may fetch only from its `load`, which runs when focus settles on its app and is cached, so nothing fetches in the background. An app with no connector chosen never causes a fetch.

`Http` speaks only https, follows redirects only to https, sends a `User-Agent` naming glasshome and its repository, times out after 10 seconds connecting and 20 reading, caps a response at 2 MB and an image at 30 MB, accepts only `image/*` for downloads, and logs nothing. It sends no identifier of the TV or its owner; the only secret it ever carries is an Unsplash Access Key, in a header to `api.unsplash.com`.

## Installing as Home

[`tvos/build-and-install.sh`](../tvos/build-and-install.sh) does the handover in an order that can't leave the TV without a Home: it installs glasshome, starts it, then disables the stock launcher, sets glasshome as the Home activity, and checks where Home ended up. If Home isn't glasshome, it enables the stock launcher again and sets it back. [Setup](setup.md#troubleshooting) lists what each of its errors means.
