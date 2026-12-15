# Architecture

How the launcher in [`tvos/`](../tvos) is put together: its classes, how Liquid Glass and the Top Shelf backdrops are drawn, where the screensaver's photos come from, and where settings are kept.

- [Overview](#overview)
- [Classes](#classes)
- [Liquid Glass](#liquid-glass)
- [Top Shelf backdrops](#top-shelf-backdrops)
- [Top Shelf connectors](#top-shelf-connectors)
  - [Stremio](#stremio)
  - [YouTube](#youtube)
  - [ListenBrainz](#listenbrainz)
  - [Live TV](#live-tv)
  - [Play Store](#play-store)
  - [Settings](#settings)
  - [Adding a connector](#adding-a-connector)
- [Screensaver photos](#screensaver-photos)
  - [Adding a photo source](#adding-a-photo-source)
- [Now Playing](#now-playing)
- [Settings on the TV](#settings-on-the-tv)
- [Software updates](#software-updates)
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
| Top Shelf content | `ShelfConnector`, `Connectors`, `ShelfOptions`, `ShelfContent`, `ShelfSection`, `ShelfItem`, `ShelfImage`, `ShelfImages`, `ShelfAccount`, `ShelfLoader`, `ShelfSchedule`, `ShelfRow`, `ShelfLayout`, `connectors/` | The connector contract and the built-in connectors; the owner's settings for a connector; what a connector returns, cleaned and capped; where its pictures come from, and the cache of downloaded ones; a connector's account and its sign-in by code; loading, caching and refreshing while Home is in front, and when each app is due; the row of cards above the platter, and its card sizes and scrolling. |
| Glass | `LiquidGlassDrawable`, `GlassRecipe`, `GlassBackdrop`, `GlassShape`, `SmoothCorner`, `LensProfile`, `LensMesh`, `PlatterDecoration`, `VibrantFill`, `HomeSnapshot` | The glass surface, its mix, what it sees, its outline, its edge lensing, the top-row platter, controls on glass, and pictures of Home for glass that sits on Home. |
| Overlays | `ControlCenter`, `GlassMenu`, `FocusTrap`, `GlassMorph`, `Motion` | Control Center and the context menus, the layer that keeps D-pad focus inside them, the morph that opens them out of their control, and the shared easing, springs and fades, and whether to animate at all. |
| Now Playing | `NowPlaying`, `NowPlayingListener`, `NowPlayingPanel` | What another app is playing, from the TV's media sessions while Home is in front; the empty notification listener Android requires before it shows them; the panel with the song, its progress and the transport controls. |
| Home Settings | `SettingsActivity`, `HomeSettings`, `Setup`, `SettingsPage`, `SettingsItem` | The full-screen settings and its stack of pages; which pages and rows there are and what each writes; the first-run setup's pages, and whether it has run; a page; a row. |
| Screensaver | `AerialActivity`, `PhotoSource`, `PhotoSources`, `PhotoCategory`, `Photo`, `PhotoCache`, `Http`, `screensaver/` | The slideshow with a slow pan and zoom, the caption and the time; the source contract, the list of sources and their keys; a category; one photo; the photo list and downloads on disk; the https client; the built-in sources. |
| Software updates | `Updates`, `UpdateCheck`, `Updater`, `ReleaseNotes`, `QrCode` | Reading GitHub's latest release, comparing versions and the daily schedule; the last answer in private storage; downloading, verifying and installing an update; the release's Markdown notes as headings, bullets and paragraphs for the Release Notes panel; the QR code of the project page in About. |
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

- **What it sees.** Glass over the Top Shelf samples `GlassBackdrop`'s copies of the current picture. The status pill and the overlays sit on Home itself, so `HomeSnapshot` takes a quarter-scale picture of Home whenever something settles or a new Top Shelf picture starts fading in, never per frame, and blurs it on a worker thread. It draws the Top Shelf's picture as it will be once its fade ends, so the snapshot taken as a new picture comes in already shows it.
- **Changing what it sees.** A new backdrop cross-fades in over the old one: the Top Shelf picture's copies over the picture's own fade (650 ms), and a snapshot of Home over what is left of that fade, or 250 ms when the picture isn't changing. So the platter and the status pill change with the picture rather than after it. The pill's flip between dark and light glass blends over the same time, and its glyphs switch halfway.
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
  pick -->|"a connector"| loader["ShelfLoader: the cached content, or a load after 260 ms"]
  schedule["ShelfSchedule: due on resume, on expiry, after using the app"] --> loader
  loader --> load["ShelfConnector.load, on its own thread"]
  load --> images["ShelfImages.fetch: its pictures, to the cache"]
  images --> content["ShelfContent.of: cleaned and capped"]
  content -->|"empty or failed"| picture
  content --> row["ShelfRow: cards above the platter"]
  row -->|"card focused"| shelfPicture["TopShelf.showItem: the card's backdrop, or its picture's colors, titled with the app"]
  row -->|"OK"| open["Apps.open: ACTION_VIEW in that app only"]
```

- **Loading.** `ShelfLoader` keeps the content of the top-row apps that have a connector fresh while Home is in front, so it is ready before you look and never changes while you do. `ShelfSchedule` says what is due: content never loaded first, then content marked stale because you just came back from its app, then content older than its connector's `maxAgeMs`. Home loads what is due when it opens or comes back, and wakes at the next expiry while it stays in front; it stops when Home pauses, so nothing loads behind another app, the screensaver or Home Settings. Connectors run one at a time on a thread of their own. A failure keeps the last good content and waits a minute before trying again.
- **No change under you.** A refresh only fills the cache. The row on screen keeps what it shows until focus next arrives on its app. Focus that settles for 260 ms on an app with nothing cached loads it at once; coming back from an app shows its backdrop until its fresh content lands, or the content it had if the load fails.
- **What a connector returns.** Sections of items: each item has a title, an optional subtitle, a shape (`WIDE` 16:9, `POSTER` 2:3 or `SQUARE`), a `ShelfImage`, an optional link, an optional `action` (an intent action, for an app such as Settings whose screens have no links), an optional `play` (a song or album for a music app to find and play), and an optional `backdrop`, a second `ShelfImage` for the full screen behind the card. `ShelfContent.of` treats it all as untrusted. It keeps at most 3 sections of 20 items, drops items without a title or picture, puts titles on one line of up to 60 characters, cuts a `play`'s fields to 100 and drops one without a title, and drops links to files, content providers, intents and scripts. The one content link it keeps is a TV channel, exactly `content://android.media.tv/channel/<number>`.
- **Pictures.** A `ShelfImage` only opens a stream; Home decodes it on its own threads, downsampled to the card or the screen and as `RGB_565`, like every other picture. A connector downloads its pictures inside `load` with `ShelfImages.fetch`, so new content is complete before it shows: four at a time for at most 15 seconds, into `getCacheDir()/shelf/`, named by a hash of the URL and reused while they last. At most 300 files and 120 MB stay, and the ones used longest ago go first.
- **The row.** `ShelfRow` shows each section's cards in one row, with the section's title over its first card. `ShelfLayout` sizes each card by its shape: a poster is the row's height, a square 0.85 of it and a wide card 0.6, so about four wide cards fit across. Their bottoms line up, each card set down from the row's top by `ShelfLayout.inset`, and a row without posters is lowered so its cards still end just above the platter. A section title rests above the highest card under its text, its own or a taller neighbour it runs over. A cell is sized again whenever RecyclerView attaches it, since one back from its view cache or a prefetch isn't bound again and may have been sized while the row was closed or opening. Corners are 12% of a card's shorter side. Cards are `AppCardView`s, so they focus as apps do, and the focused card is named under it. The row fades in with the backdrop, after the same 260 ms settle and over the same 650 ms, and fades out when focus moves to an app without content. Card pictures are decoded once, for the open row's focused size of their shape.
- **Room for the focused card.** The focused card still grows by 1.2x, and the cards on each side slide away from it by as much as it grows, on the same spring, so it never covers a neighbour; they slide back when focus moves on or leaves the row. The row's layout manager scrolls only as far as it must to keep the grown card inside the platter's edges, with 48 dp of the next (or previous) card showing when there is one, so the first card stays where it is.
- **The backdrop.** The focused card's `backdrop` fills the screen and becomes the glass's backdrop, softened so its detail doesn't compete with the cards: it is read at a third of the screen's size, box-blurred there (about 8 px at 1080p), and scaled back up, which also keeps it to about a ninth of the memory. The glass's copies are made from the softened picture, and the app's name stays at the top left, as it does over any app. A card without a backdrop, or whose backdrop can't be read, gets one painted by `AppBackdrop` from its own picture's colors, as an app does; the card's picture is too small to fill the screen.
- **Opening out.** While focus is in the row, it is open, as tvOS's Top Shelf is: over 420 ms the row grows from 150 to 200 dp, a poster's height, its other cards with it, and the room above them moves up to y 98, just under the app's name, in the space above the platter, which stays where it is. A section title rests 26 dp above its first card and rises by the focused card's growth (20 dp for an open poster) while that card is under its text, on the same spring as the card, so a focused card never covers its title; with focus on a later card the title settles back. 46 dp is kept above the cards for the rise. The cards are laid out at each size rather than scaled, so they stay sharp and focus moves as usual, and the focused card keeps its place across the screen, as nearly as the edge rule above allows. Focus leaving the row closes it again. With Animations off it jumps. Home's picture for the glass is taken again once it settles.
- **Focus.** Up from an app with content goes into the row and Down comes back to the app. Up from the row goes to the status pill, and Down from the pill goes back into the row. Back in the row returns to the app.
- **Opening.** OK on a card sends its `play` as `MEDIA_PLAY_FROM_SEARCH`, if it has one, then its `action`, then `ACTION_VIEW` with its link, to that app's package only, so a connector can never open another app. A TV channel link goes with the channel's MIME type, as Live TV apps expect. `ShelfContent.of` keeps only an action shaped like one (`android.settings.WIFI_SETTINGS`). If no activity in the package declares the link, it goes to the app's launch activity, which may still read it. Without a link, or if the app can't open it, the app opens as usual.

### Stremio

`connectors/StremioConnector` (id `stremio`) serves Stremio Origin (`app.stremioorigin.tv`) and the official Stremio app (`com.stremio.one`), and is the default for both.

- **Signed in.** It posts `datastoreGet` to `api.strem.io` for the account's library, then builds two sections. Continue Watching holds titles started and not finished, including ones watched without being added, newest first, up to 10. Library holds the titles kept in the library that aren't in Continue Watching, most recently changed first, up to 12.
- **Signed out**, or with an empty library, it shows Cinemeta's popular movies and series (`v3-cinemeta.strem.io`), 12 of each.
- **Pictures.** A Continue Watching card is wide, with the episode's still from `episodes.metahub.space`, else the title's background from `images.metahub.space`; a title with neither gets its poster on a tall card. Every other card is a poster. Every IMDb title's card has the title's 1920x1080 background (`background/medium`) as its backdrop, downloaded in `load` after the card pictures.
- **Opening.** In Stremio Origin, OK on a Continue Watching card resumes playback with `stremio://play/<type>/<id>/<video>`. The official app takes only `stremio:///detail/<type>/<id>/<video>`, which opens the episode. Every other card opens the title's page.
- **The account.** It is the connector's `ShelfAccount`. Home Settings asks `link.stremio.com` for a code, shows it with its QR code, and checks every 5 seconds whether it was approved. Then it reads the account key, checks it with `getUser`, and keeps the key and the account's email in the app's private `SharedPreferences`. If the API later refuses the key, the connector signs out and shows popular titles.
- **Profiles.** Only the account's main profile shows. Stremio Origin keeps its other profiles in the library as removed entries of type `other` with an encrypted name, which are skipped. Stremio's API has no way to choose a profile, so Stremio Plus profiles can't be read either.

The parsing is in static methods that `StremioConnectorTest` feeds saved answers.

### YouTube

`connectors/youtube/YouTubeConnector` (id `youtube`) serves TizenTube (`io.gh.reisxd.tizentube.cobalt`), YouTube for TV (`com.google.android.youtube.tv`), SmartTube and SmartTube Beta, and is the default for all four. It reads YouTube signed out, with no key and no account, through InnerTube, the JSON API youtube.com itself uses: `InnerTube` posts to `www.youtube.com/youtubei/v1/` as the `WEB` client, and `InnerTubeParser` walks the answers.

- **Settings.** `load` gets the owner's `youtube_channels`, `youtube_topics` and `youtube_trending` as `ShelfOptions`, which `ShelfLoader` reads from `config.json` for every load; a connector without settings keeps the two-argument `load`.
- **Sections**, at most three. With channels, the first is their newest uploads together, newest first: each channel's Videos tab is browsed, and a `@handle` is looked up once with `navigation/resolve_url` and its `UC…` id kept in private `SharedPreferences`. Then a section of search results for each topic, in order. With Show Trending on, the last is Trending Music Videos: YouTube Music's charts (`music.youtube.com`, the `WEB_REMIX` client) name the country's Trending playlist, which is browsed on www. With no channels or topics, Trending is the whole shelf: Trending Music Videos and Trending Trailers, a search for "official trailer" from this week by view count. Adding the first channel or topic turns `youtube_trending` off (`Config.withYouTubeList`), and removing the last one turns it back on.
- **What counts.** Videos only, from the old renderers (`videoRenderer` and its kin) and the new `lockupViewModel`s. Shorts, live streams, premieres and upcoming videos are skipped. A video's age comes from its "3 days ago" text.
- **Pictures.** Every card is wide, with the video's 1280x720 thumbnail from `i.ytimg.com` (the 320x180 one when there is none), and its `maxresdefault` still, when it has one, as the backdrop.
- **Opening.** OK sends `https://www.youtube.com/watch?v=<id>` to the app. TizenTube declares no link it opens, so `Apps.open` hands it to its launch activity when the package-only `ACTION_VIEW` finds nothing.
- **Failures.** A section that fails is left out. If every section fails, `load` throws, so Home keeps the content it had.

`YouTubeParserTest` feeds the parser trimmed real answers in `test/resources/youtube/`.

### ListenBrainz

`connectors/listenbrainz/ListenBrainzConnector` (id `listenbrainz`) serves the music apps (Spotify `com.spotify.tv.android`, YouTube Music `com.google.android.youtube.tvmusic`, Deezer `deezer.android.app`, TIDAL, Amazon Music, Apple Music, SoundCloud, Pandora, Qobuz and Aurral `com.aurral.tv`) and is the default for all of them. A launcher sees what another app is playing right now only through its media session (see [Now Playing](#now-playing)), not what was played before, and Spotify's Web API needs an OAuth redirect and a registered app, so it reads [ListenBrainz](https://listenbrainz.org)'s public API instead, which needs no key: `api.listenbrainz.org/1/`, through `Http.text`.

- **Settings.** `load` gets the owner's `listenbrainz_user` as `ShelfOptions.listenBrainzUser`. A ListenBrainz username is public, so it is kept in `config.json`, not with the secrets.
- **Sections.** With a username: `user/<name>/listens?count=30` first (an unknown name fails here with a 404, `load` throws, and nothing else is asked), then `user/<name>/playing-now` and `stats/user/<name>/releases?range=week`, each left out if it fails. They become Now Playing, Recently Played (the newest listen of each recording, by MusicBrainz id or by name, without the playing song) and Top Albums This Week; a 204 from the stats means none yet. Without one: `stats/sitewide/release-groups?range=week`, Top Albums This Week on ListenBrainz. Two editions of an album are one card.
- **Parsing.** `ListenBrainzParser` reads the JSON with `org.json`, treating JSON nulls as missing and keeping only well-formed MBIDs.
- **Pictures.** Every card is square. A cover comes from the Cover Art Archive: `coverartarchive.org/release/<mbid>/<caa_id>-500.jpg` for the card and `-1200.jpg` for the backdrop, or `…/front-500` when a release is known without a cover id. Both redirect to `archive.org` over https. A song without one, as the playing song usually is, takes the cover of a listen from the same album; failing that, `ShelfImage.drawn` paints a tile with a note (`connectors/Tiles`, shared with the Settings connector), in a color picked from a palette by the album's name, with no backdrop.
- **Opening.** A card has no link but a `play` (`ShelfItem.Play`: a track or an album, its artist and album). `Apps.open` sends `MEDIA_PLAY_FROM_SEARCH` with `SearchManager.QUERY`, `EXTRA_MEDIA_FOCUS` and the title, artist and album extras to the app's package only, the intent a voice assistant sends; an app without it opens as usual.
- **Loading.** `maxAgeMs` is 3 minutes, so Now Playing follows the music while Home is in front, at most three requests a load (ListenBrainz allows 30 every 10 seconds). Covers are cached like every Top Shelf picture.

`ListenBrainzParserTest` and `ListenBrainzConnectorTest` feed it trimmed real answers in `test/resources/listenbrainz/`, with the listener's name replaced.

### Live TV

`connectors/livetv/LiveTvConnector` (id `livetv`) serves the Live TV apps (`com.vt.tv.tvcenter`, `com.mediatek.wwtv.tvcenter`, `com.google.android.tv` and `com.android.tv`) and is the default for all of them. It shows what's on the TV's channels, from two guides matched by channel number.

```mermaid
flowchart LR
  load["load"] --> channels["TvGuide.channels: the TV provider's channels"]
  load --> zip{"live_tv_postal_code?"}
  zip -->|"yes"| grid["Gracenote.grid: two hours of the chosen lineup"]
  zip -->|"no, or it failed"| own["TvGuide.airings: the TV provider's programmes"]
  grid --> sections["sections: matched by ChannelNumbers"]
  own --> sections
  channels --> sections
  sections --> cards["On Now, Sports, Movies, Starting Soon"]
```

- **The TV's channels.** `TvGuide` reads `TvContract.Channels` with `READ_TV_LISTINGS`, a runtime permission the owner allows from Home Settings or the setup (Channel Access). Android returns only rows that are searchable, and refuses a query with a selection, so it names its columns, reads the table and filters in code: channels of the system's tuner inputs (`TvInputManager`, not passthrough inputs such as HDMI), not audio-only or preview channels, the browsable ones when any are, in channel order. Without the permission, or if the provider refuses, it has none. The manifest's `<queries>` names the provider, `android.media.tv`, so Android 11 and newer let glasshome see it.
- **Gracenote's guide.** With a ZIP or postal code, `Gracenote` asks `tvlistings.gracenote.com` for the grid, the free guide behind many listings sites, through `Http.page`: two hours from the start of the current half hour for the chosen headend and device (`live_tv_lineup`; the antenna's is `lineupId` with no device). Gracenote turns away glasshome's usual user agent, so these requests send a Mozilla-compatible one that still names glasshome and its repository, through `Http`'s header arguments. `GracenoteParser` reads the JSON with `org.json`: each channel's number and call sign (without its `DT` suffix), and each show's title, episode, times, picture (`zpmc.tmsimg.com/assets/<name>.jpg`, a 3:4 poster, asked for 360 wide) and its `filter-sports`, `filter-movie` and New, Live or Premiere flags. The endpoint is unofficial, so a change on Gracenote's side makes `load` fall back to the TV's guide.
- **The TV's guide.** Without a postal code, or when Gracenote fails, `TvGuide.airings` reads `TvContract.Programs` for the next hour with the `start_time` and `end_time` parameters, at most 2000 rows, keeping a poster only if it is https. It needs no network, but a Live TV app may write few programmes, or none, and fewer posters.
- **Matching.** `ChannelNumbers.key` writes "4-1", "4.1" and "004.1" alike. When any of the guide's channels is one the TV has, the guide is kept to the TV's channels, and each card links to its channel; otherwise every channel is shown, and OK opens the Live TV app as it is.
- **Sections.** On Now has the show airing on each channel, Sports and Movies what is on now in those genres, and Starting Soon the sports, movies and new episodes starting within the hour. Placeholders (Paid Programming, To Be Announced, Sign Off and the like) are left out, a show carried by two channels at once is on one card, and each row holds at most 20. `ShelfContent` keeps three sections, so Starting Soon is the one left out when the other three all have something.
- **Cards.** Posters, titled with the show and subtitled with the channel, its call sign and when the show ends or starts, in the TV's 12- or 24-hour clock. A show without a picture gets a tile from `connectors/Tiles` with the Live TV glyph, in a color picked by channel. Each card's id has the channel, the station and the start, so two stations sharing a number stay apart.
- **Opening.** A card's link is `content://android.media.tv/channel/<id>`, which `Apps.open` sends to the Live TV app with `TvContract.Channels.CONTENT_ITEM_TYPE`, and the app tunes to it.
- **Settings.** `live_tv_postal_code` (a five-digit ZIP, or a Canadian postal code without its space) and `live_tv_lineup` reach `load` as `ShelfOptions.liveTv`, a `Lineup`. Home Settings' TV Provider page asks Gracenote's `getPostalCodeProviders` for the lineups once while it is showing, the antenna first, then cable and satellite; changing the postal code drops the provider.
- **Loading.** `maxAgeMs` is 10 minutes, so On Now never falls far behind: one grid request (about 250 KB compressed for a large lineup) and the new posters a load, while Home is in front.

`GracenoteParserTest` and `LiveTvConnectorTest` feed it answers for ZIP code 10001 in `test/resources/livetv/`, trimmed to seven channels, and `ChannelNumbersTest` checks the matching.

### Play Store

`connectors/play/PlayStoreConnector` (id `play`) serves the Play Store (`com.android.vending`) and is its default. It reads Google Play's public store pages for TVs, signed out and without a key: `play.google.com/store/apps?device=tv` and `…/games?device=tv`, through `Http.page`, since a page is about 2 MB.

- **Parsing.** `PlayParser` takes the JSON in the page's `AF_initDataCallback` calls and walks it for rows: an array whose 22nd entry is `[apps, [title]]`. An app is read for its package, name, category, rating, icon, feature graphic (at 22) and screenshots. Play lists an image's size height first. The backdrop is the first screenshot between 16:10 and about 16:9 and at least 1280 wide, so phone and tablet screenshots are skipped.
- **Rows.** The first two app rows and the first game row, without the packages the TV's `LEANBACK_LAUNCHER` query already lists. A row left empty gives way to the next one, and an app shows only once.
- **Pictures.** A card is the feature graphic at `=w720-rw` (WebP from `play-lh.googleusercontent.com`), or the icon on a square card. The backdrop is the screenshot at `=w1280-rw`, which is plenty, since Home softens it at a third of the screen.
- **Opening.** OK sends `market://details?id=<package>` to the Play Store.
- **Loading.** `maxAgeMs` is 6 hours. If one page fails, the other still shows; if both fail, `load` throws and Home keeps what it had.

`PlayParserTest` feeds the parser trimmed real pages in `test/resources/play/`.

### Settings

`connectors/SettingsConnector` (id `settings`) serves TV Settings (`com.android.tv.settings`) and is its default. It has no network at all.

- **The catalog.** Three groups of everyday screens, each opened by a standard `android.settings.*` action, with fallbacks where TVs differ (`APPLICATION_SETTINGS` or `MANAGE_APPLICATIONS_SETTINGS`, say). Developer options, resets and system updates are never in it.
- **What shows.** `load` keeps the screens whose action resolves in the Settings package (`resolveActivity` with `setPackage`), so each TV shows what its Settings app has. The manifest's `<queries>` names `com.android.tv.settings`, so Android 11 and newer let Home see them.
- **Pictures.** Each card is drawn on the TV with `ShelfImage.drawn` and `connectors/Tiles`: a gradient in the screen's color with its Material glyph in white, encoded as PNG when Home decodes it. There is no backdrop, so Home paints one from the card's colors. The key carries a look version, so a change to the drawing replaces the cached pictures.
- **Opening.** A card has no link but an `action` (`ShelfItem.action`), which `Apps.open` sends to the Settings package only.

`SettingsConnectorTest` checks the catalog and the filtering.

### Adding a connector

1. Write a class (or a folder of classes) in `connectors/` that implements `ShelfConnector`. If the owner chooses what it shows, add the keys to `Config` and `ShelfOptions`, and override `load(ctx, pkg, options)`. Build its result with `ShelfContent.of`, and give each picture a `ShelfImage` with a stable `key()`; for pictures on the network, use `ShelfImages.fetch` inside `load`, and for pictures drawn on the TV, `ShelfImage.drawn`.
2. Add it to `Connectors.ALL`. It shows up on each app page in Home Settings for which `serves` is true.
3. Choose it for an app in Home Settings (the app's page, then **Top Shelf**), or in `config.json`: `"shelf_connectors": {"<package>": "<id>"}`.
4. If it needs an account, return a `ShelfAccount` from `account()`. Home Settings then gives the app's page an account row, and runs the sign-in by code.

A connector that needs the network does it only inside `load`, through `Http`, keeps any account token in the app's private storage through `ShelfAccount.store`, and never in `config.json`. See [Network access](#network-access).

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

## Now Playing

Android shows other apps' media sessions (`MediaSessionManager.getActiveSessions`) only to the system and to an app whose notification listener the owner has allowed. `NowPlayingListener` is that listener: declared in the manifest behind `BIND_NOTIFICATION_LISTENER_SERVICE`, with no code of its own, so it never reads, keeps or dismisses a notification. `build-and-install.sh` allows it with `cmd notification allow_listener`; otherwise Now Playing Access, under Home Screen in Home Settings and in the setup's Permissions step while it isn't allowed, opens the TV's notification access page (`ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS`, else `ACTION_NOTIFICATION_LISTENER_SETTINGS`), or shows the ADB command on a TV without one.

`MainActivity` calls `NowPlaying.start` in `onResume` and `stop` in `onPause`, so sessions are watched only while Home is in front. `start` registers for session changes and a `MediaController.Callback` on each session, and `NowPlaying.pick` chooses the first one playing (or buffering, seeking or skipping), else the first paused one, with a title and not glasshome's own. A `SecurityException` means access isn't allowed, and nothing shows. The cover is the session's album art, art or display icon, scaled on Home's worker thread, or one of its art URIs when it is a `content:` or `android.resource:` URI, decoded with `Bitmaps`; a web address is ignored, so Now Playing never goes online.

While there is a song, the status pill shows its Now Playing segment between Inputs and the time. Its waveform is the animated vector `ic_now_playing_playing` while the song plays, Home is in front and `Motion.on()`, and the still `ic_now_playing` otherwise. OK opens `NowPlayingPanel`, which drops under the pill like the Inputs menu, from the segment's left edge but never past the pill's right edge, without dimming Home: the song on a `VibrantFill` (OK sends the session's `getSessionActivity`, else launches the app), a bar that fills by `scaleX`, the time gone and left from `NowPlaying.position`, which moves on from the app's last report at its playback speed, refreshed once a second while playing, and previous, play/pause and next through the session's transport controls, dimmed when its actions leave them out. The panel follows the session's changes, and closes when the song goes.

## Settings on the TV

`Config` reads `config.json` from the app's private files folder and overlays it on its built-in defaults; a missing or badly typed key keeps its default, and a file over 64 KB is ignored. Before 1.3.0 the file lived in the external files folder, where `tools/theme.sh` pushed themes; the first time 1.3.0 starts, `Config` copies that file into private storage if there is none there yet, and deletes it and the old theme pictures.

Home Settings is the only thing that writes the file. `HomeSettings` builds each page afresh from the settings, and a row asks `SettingsActivity` for a change. The activity makes it on one writer thread: it reads `config.json`, sets the one key with `Config.with`, `Config.withList` or `Config.withLabel`, keeping every other key, and replaces the file atomically. When Home comes back, `MainActivity.applyConfig()` reads the file on that same thread, so it sees the last change, and puts every setting into effect without a restart. `HomeSettings`, `SettingsPage` and `SettingsItem` are plain Java, so the unit tests walk the whole page tree.

The first-run setup is more pages in the same activity, built by `Setup` from the same state and written through the same `Host`. `Setup.steps` lists the steps that apply to the TV: Top Shelf when a shown app has a connector, Live TV when a Live TV app is installed, and Permissions while Now Playing Access or Location is not allowed, or installs aren't and the TV has their switch. Every step ends in a Continue link to the next one, so Back walks back through them. A step's rows are `HomeSettings`' own (the connectors' account and option rows, the Live TV rows, the screensaver rows, the preset) or links to its pages, so sign-ins and the provider lookup run only on their usual pages. When a setup starts, `SettingsActivity` sets `live_tv_package` to the TV's Live TV app if the one set isn't installed. Location is asked for as Channel Access is, with Android's dialog while it will ask and glasshome's page in the TV's Settings after that; Android 12 and newer won't ask for fine location without coarse, which glasshome doesn't declare, so there the row opens that page straight away. `MainActivity` asks `Setup.due` off the main thread the first time it comes to the front, and opens the setup once the Top Shelf picture is ready, which the setup's blurred backdrop is made from, or after three seconds. Whether it has run is a flag in private `SharedPreferences`; a glasshome whose `lastUpdateTime` differs from its `firstInstallTime` was updated from a version before the setup, so the flag is set without showing it. Reset All Settings leaves the flag; Set Up Again on the first page of Home Settings opens the same pages, and finishing returns there.

`Performance` turns `performance`, `animations`, `glass_effects` and `screensaver_motion` into three switches that each activity sets when it reads the config. Automatic reads the TV's total memory, whether Android calls it low-RAM, and the app's memory class. `Motion.on()` is false when Animations is off, so every spring, morph and fade checks one place; `Motion.fade` sets the end value at once in that case. The picture caches in `TopShelf` and `ShelfRow` are sized in bytes as a share of the memory class, so a small TV keeps fewer pictures.

## Software updates

`MainActivity` asks `UpdateCheck` when the next check is due each time Home comes to the front, and sets a wake-up on its main `Handler` for that time; the wake-up is dropped when Home pauses, so no check runs behind an app, the screensaver or Home Settings. A check is one unauthenticated GET of `releases/latest`, at most once a day after an answer and an hour after a failure. `Updates.parse` takes only a full release (no draft or pre-release) tagged `v<major>.<minor>.<patch>`, and only the two files at `https://github.com/ambercaravalho/glasshome/releases/download/<tag>/`: `glasshome-<version>.apk` and its `.sha256`. Versions are compared as numbers with the installed `versionName`. Home says once per version that an update is there, and Control Center's Home Settings row gets a dot.

Nothing is downloaded until the owner chooses Download and Install on Software Update. `Updater` then downloads the `.sha256`, downloads the APK into `cache/update/` (at most 50 MB, written to a `.part` file and moved into place), and checks its SHA-256. It reads the APK with `PackageManager.getPackageArchiveInfo` and refuses it unless it is this package, has a higher `versionCode`, and is signed by exactly the certificates the installed glasshome is signed with, so a build from source, signed with its builder's debug key, is told to update with the script instead. The APK goes into a `PackageInstaller` session whose status comes back to `SettingsActivity` (`singleTop`), which shows Android's confirmation and any failure. Android needs the owner's leave for an app to install others: `build-and-install.sh` gives it with `appops`, and otherwise Software Update offers the TV's Install unknown apps page.

## Network access

The launcher has no analytics, and no jobs, alarms or sync. Its one service is `NowPlayingListener`, which does nothing itself (see [Now Playing](#now-playing)). Its permissions are `INTERNET` for the screensaver's photos, Top Shelf connectors and software updates, `ACCESS_NETWORK_STATE` and `ACCESS_WIFI_STATE` for Control Center's network tile, `ACCESS_FINE_LOCATION`, which Android 10 and newer require to read the Wi-Fi network's name, `REQUEST_INSTALL_PACKAGES`, so Software Update can hand a verified update to Android's installer, and `READ_TV_LISTINGS`, so the Live TV Top Shelf can read the TV's channels and guide. It only reads them, and asks for it only when the owner chooses Channel Access in Home Settings or the setup. The setup's Wi-Fi Name row asks for the location permission, and its Install Updates row opens Install unknown apps, each only while it isn't allowed.

The network comes in at four places only, all through `Http`:

- **Screensaver photo sources.** `AerialActivity` calls `PhotoSource.fetch` and `shown`, and downloads photos, only while the screensaver is on screen. It stops when the screensaver closes, and nothing is fetched while you use Home.
- **Top Shelf connectors.** A connector may fetch only from its `load`, with its pictures. Home calls `load` only while Home is in front: when it opens or comes back, when cached content passes the connector's `maxAgeMs`, and when focus settles on an app with nothing cached. Nothing loads while another app, the screensaver or Home Settings is in front, and an app with no connector chosen never causes a fetch.
- **Connector sign-in.** A connector's sign-in page in Home Settings asks for a code once, then checks every 5 seconds whether you approved it, for at most 10 minutes. The checks stop when you leave the page or the activity pauses. The Live TV app's TV Provider page likewise asks Gracenote once for the providers at the postal code while it is showing, and again only when you choose Try Again.
- **Software updates.** `UpdateCheck` asks `api.github.com` for this repository's latest release, at most once a day while Home is in front (unless Automatic Updates is off), or when you choose Check Now in About. `Updater` downloads that release's APK and its `.sha256` only when you choose Download and Install.

`Http` speaks only https, follows redirects only to https, sends a `User-Agent` naming glasshome and its repository, times out after 10 seconds connecting and 20 reading, caps a response at 2 MB (4 MB for an API's answer to a POST, such as InnerTube's, and for a store page such as Google Play's), an image at 30 MB and an update at 50 MB, accepts only `image/*` for pictures and an APK's types for an update, and logs nothing. It sends no identifier of the TV, and of its owner only a ListenBrainz username they typed, in the path of requests to `api.listenbrainz.org`, and a ZIP or postal code they typed, with the provider they chose, to `tvlistings.gracenote.com`. The only secrets it ever carries are an Unsplash Access Key, in a header to `api.unsplash.com`, and a Stremio account key, in the body of requests to `api.strem.io`.

## Installing as Home

[`tvos/build-and-install.sh`](../tvos/build-and-install.sh) does the handover in an order that can't leave the TV without a Home: it installs glasshome, starts it, then disables the stock launcher, sets glasshome as the Home activity, and checks where Home ended up. If Home isn't glasshome, it enables the stock launcher again and sets it back. [Setup](setup.md#troubleshooting) lists what each of its errors means.
