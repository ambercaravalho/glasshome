# User guide

What each part of glasshome does, which remote buttons drive it, how to change its settings on the TV, and where the screensaver's photos come from.

- [Setup](#setup)
- [The remote](#the-remote)
- [Home](#home)
- [Control Center](#control-center)
- [Now Playing](#now-playing)
- [Home Settings](#home-settings)
  - [config.json keys](#configjson-keys)
- [Arranging apps](#arranging-apps)
- [Stremio Top Shelf](#stremio-top-shelf)
- [YouTube Top Shelf](#youtube-top-shelf)
- [Music Top Shelf (ListenBrainz)](#music-top-shelf-listenbrainz)
- [Live TV Top Shelf](#live-tv-top-shelf)
- [Play Store Top Shelf](#play-store-top-shelf)
- [Settings Top Shelf](#settings-top-shelf)
- [About and updates](#about-and-updates)
- [Screensaver](#screensaver)
  - [Photo sources](#photo-sources)
  - [Unsplash Access Key](#unsplash-access-key)
- [Performance](#performance)
- [Accessibility](#accessibility)
- [Known limitations](#known-limitations)

## Setup

The first time glasshome starts on a TV, Home opens a short setup over it, in the same full-screen style as Home Settings. Each page ends in **Continue**, Back returns to the page before, and a page that doesn't apply to this TV is left out. Every row on it is a Home Settings row, so it saves at once.

| Page | What you choose |
| --- | --- |
| **Welcome** | **Set Up**, or **Not Now** to keep the defaults. |
| **Top Shelf** | A switch for each app on Home that has a [Top Shelf connector](#home), and, for the ones switched on, the Stremio Account, ListenBrainz Username, and YouTube Channels, Topics and Show Trending. Only when such an app is installed. |
| **Live TV** | The Live TV App (glasshome picks the TV's own when the one set isn't installed), its Top Shelf, and once that's on, Channel Access, ZIP or Postal Code and TV Provider. Only when the TV has a Live TV app. |
| **Permissions** | **Now Playing Access**, which lets the [Now Playing](#now-playing) button read what's playing (OK opens the TV's notification access page, where it has one); **Wi-Fi Name**, the location permission Control Center needs to show the network's name (on Android 12 and newer, OK opens glasshome's page in the TV's Settings to allow it), and **Install Updates**, the TV's Install unknown apps switch for Software Update. Only the ones not allowed yet; the install script usually allows all three. |
| **Screensaver** | Photo Source, Categories, an access key when the source needs one, and Start After. |
| **Performance** | The preset, with what Automatic picked for this TV. |
| **Software Update** | Automatic Updates. |
| **You're All Set** | **Done** goes to Home. |

Once it is done, or you choose Not Now, it doesn't open by itself again. A glasshome updated from an older version skips it. **Set Up Again** in Home Settings runs it once more and ends back in Home Settings.

## The remote

| Button | On Home |
| --- | --- |
| **D-pad** | Moves focus. Up from the top row goes to the app's Top Shelf cards when it has some, else to the status pill; a press with nowhere to go does nothing. |
| **OK** | Opens the focused app, a Top Shelf card in its app, or the pill's menu. |
| **Hold OK** or **Menu** | Opens the app menu for the focused app. |
| **Back** | Closes an overlay, puts down an app you're moving, leaves Edit Home Screen, returns from the Top Shelf cards to the app, or returns to the top row. On the top row it starts the screensaver, unless `back_opens_screensaver` is false. |
| **Home** | Brings you back to glasshome from any app. |

## Home

- **Top Shelf.** The focused top-row app fills the screen with a backdrop painted in the colors of its banner or icon, with its name at the top left: Spotify gets deep greens, Netflix deep reds. The backdrop is a dark gradient with soft glows of the app's main and second colors and a faint light from above. An app whose art has almost no color, such as white on black, gets a neutral slate blue. Backdrops cross-fade.
- **Top Shelf content.** An app with a connector chosen in `shelf_connectors` gets a row of cards above the top row instead, in sections such as Continue Watching, each titled over its first card. The row fades in with the backdrop once focus rests on the app. Up from the app goes into the row, which opens out: the cards grow to fill the space above the app row, which stays where it is. Posters stand the full height of the row and wide cards are shorter, so about four fit across; in a row with both, they line up along the bottom. The focused card grows and its neighbours slide aside to make room, and the row scrolls just enough to keep it, and a glimpse of the next card, on screen. The focused card's name shows under it, and a softened copy of its title's full-screen picture fills the screen, so its colors don't collide with the cards, with the app's name still at the top left; a title without one gets a backdrop in the colors of its poster. OK opens it in that app, and Down or Back returns to the app and closes the row. While Home is on screen it keeps the top row's content fresh, so the cards are ready when you arrive and never change while you look at them. If it can't load, the app shows its backdrop. See [Stremio Top Shelf](#stremio-top-shelf), [YouTube Top Shelf](#youtube-top-shelf), [Music Top Shelf](#music-top-shelf-listenbrainz), [Live TV Top Shelf](#live-tv-top-shelf), [Play Store Top Shelf](#play-store-top-shelf) and [Settings Top Shelf](#settings-top-shelf).
- **Glass platter.** The top row sits on one clear glass platter. A focused app springs up to 1.2x with a shadow. It doesn't tilt or sway, since a D-pad has no touch surface to drive that.
- **More rows.** Down scrolls the next row up to the top and blurs the picture behind it. Below the top row, the focused app's name shows under it, and the top of the screen fades back into the blur under the status pill.
- **Status pill.** Top right: the time; unless `inputs_pill` is false, **Inputs**; and, while another app plays something, a waveform for [Now Playing](#now-playing). Inputs lists the HDMI ports under the names given in the TV's settings, AV, and Live TV. The pill turns light or dark with what is under it.

Apps come in the order of `apps_order`, then alphabetically, and the ones in `hidden_apps` are left out. An app's card is 16:9, the shape of a TV banner, so the banner shows whole; an app without one shows its icon.

## Control Center

Select the time in the status pill to open Control Center, which grows out of it.

| Item | What it does |
| --- | --- |
| Time and date | Shown at the top. |
| Network | The Wi-Fi network's name or Ethernet; opens the network settings. |
| **Inputs** | The same list as in the status pill. |
| **Picture** | The TV's picture settings. |
| **Screensaver** | Starts the screensaver now. |
| **TV Settings** | The TV's own Android settings. |
| **Home Settings** | glasshome's own settings, including the apps hidden from Home; see [Home Settings](#home-settings). A red dot means a new glasshome is ready to install. |
| **Edit Home Screen** | Select an app, then choose Move or Hide. Back leaves editing. |

> [!NOTE]
> The Wi-Fi network's name needs the location permission on Android 10 and newer, which the install script grants, or the setup's Wi-Fi Name row asks for. glasshome uses it for nothing else.

## Now Playing

While an app plays music or a video, a waveform shows in the status pill beside the time, as on an Apple TV. It moves while the song plays and holds still while it's paused (or always, with Animations off). Select it to open Now Playing, which drops down under the pill like the Inputs menu:

| Item | What it does |
| --- | --- |
| The song | Its cover, title and artist. OK opens the app, on its own Now Playing screen when it has one. |
| Progress | How far through it is, with the time gone and the time left. |
| **Previous**, **Play/Pause**, **Next** | Control the app. A button the app doesn't offer is dimmed. |

Back closes it. When the music stops for good, the waveform goes, and Now Playing closes if it is open. A paused song stays until the app ends its session.

Android shows another app's playback only to an app with notification access, so Now Playing needs it. The install script turns it on. Otherwise, choose **Now Playing Access** under Home Screen in Home Settings, or in the setup, and allow glasshome on the TV's notification access page; a TV without that page shows the ADB command instead. glasshome reads only what's playing, only while Home is on screen, and never your notifications.

## Home Settings

Open **Home Settings** in Control Center. It fills the screen like the Settings app on an Apple TV: the page's picture and a description of the focused row on the left, the rows on the right. OK opens a row, and Back returns to the page before, then to Home. A change is saved at once, and Home shows it when you go back.

| Page | Row | Key it changes |
| --- | --- | --- |
| **Home Screen** | Inputs Button | `inputs_pill` |
| | Now Playing Access | none; Android's notification access |
| | Dim Behind Apps | `grid_dim` |
| **Screensaver** | Photo Source | `screensaver_source` |
| | Categories | `screensaver_categories` |
| | Unsplash Access Key (Unsplash only) | none; kept apart from `config.json` |
| | Start After | `idle_screensaver_minutes` |
| | Back Starts Screensaver | `back_opens_screensaver` |
| | Start Screensaver Now | none |
| **Performance** | Preset | `performance` |
| | Animations | `animations` |
| | Glass Effects | `glass_effects` |
| | Screensaver Motion | `screensaver_motion` |
| **Inputs** | Live TV App | `live_tv_package` |
| **Apps** | an app's Name | `labels` |
| | an app's Show on Home | the hidden list |
| | an app's Top Shelf | `shelf_connectors` |
| | an app's Stremio Account (Stremio's Top Shelf only) | none; kept apart from `config.json` |
| | an app's Channels, Topics and Show Trending (YouTube's Top Shelf only) | `youtube_channels`, `youtube_topics`, `youtube_trending` |
| | a music app's ListenBrainz Username (the ListenBrainz Top Shelf only) | `listenbrainz_user` |
| | the Live TV app's Channel Access (the Live TV Top Shelf only) | none; Android's permission |
| | the Live TV app's ZIP or Postal Code and TV Provider (the Live TV Top Shelf only) | `live_tv_postal_code`, `live_tv_lineup` |
| **About** | Version, glasshome on GitHub, Licences | none |
| | Software Update: Download and Install, Check Now | none |
| | Software Update: Automatic Updates | `check_updates` |
| **Set Up Again** | the [setup](#setup)'s pages | the keys of their rows |
| **Reset All Settings** | Reset | everything |

- **Choices.** A saved value that isn't one of a row's choices, such as one from an older version, is listed among them, checked.
- **Name.** Type a new name and choose Done. Leave the box empty, or choose Use, to go back to the app's own name.
- **Categories.** Each category of the chosen photo source is a switch. At least one stays on, so the last one can't be turned off.
- **Performance.** See [Performance](#performance).
- **Reset All Settings** asks first. It removes `config.json`, the app order, the apps hidden on the TV, the downloaded screensaver photos and Top Shelf pictures, any access key, any account a Top Shelf is signed in to, the YouTube channels it looked up, and what the last update check found, so every setting goes back to its default.

### config.json keys

Home Settings saves everything in a `config.json` in glasshome's private storage, where other apps can't read it. Uninstalling glasshome removes it. Version 1.3.0 copies an older `config.json` from the shared storage the first time it starts, then deletes the old theme files there. Every key is optional, and every one but `apps_order` and `hidden_apps` has a row in [Home Settings](#home-settings):

| Key | Default | What it changes |
| --- | --- | --- |
| `apps_order` | this TV's apps | Packages in the order they come first; the rest follow alphabetically. Moving an app on the TV sets it. |
| `hidden_apps` | `com.vt.tv.ai_sense`, `com.vt.tv.singlelisten` | Packages left off Home. Hide and Show on the TV adjust it. |
| `labels` | none | Package to the name shown instead of the app's own. |
| `live_tv_package` | `com.vt.tv.tvcenter` | The TV's Live TV app, which HDMI and the tuner open through. |
| `idle_screensaver_minutes` | 3 | Idle time on Home before the screensaver; 0 is off. |
| `back_opens_screensaver` | true | Back on the first row starts the screensaver. |
| `screensaver_source` | `wikimedia` | Where the screensaver's photos come from: `wikimedia`, `unsplash`, `nasa` or `artic`. |
| `screensaver_categories` | each source's defaults | The chosen categories as `source/category`, such as `"nasa/aurora"`. A source with none listed uses its defaults. |
| `grid_dim` | 45 | Percent of black over the blurred picture behind the lower rows. |
| `inputs_pill` | true | Inputs in the status pill beside the time. Apple has none; Control Center has Inputs either way. |
| `shelf_connectors` | both Stremio apps to `"stremio"`; TizenTube, YouTube, SmartTube and SmartTube Beta to `"youtube"`; Spotify, YouTube Music, Deezer, TIDAL, Amazon Music, Apple Music, SoundCloud, Pandora, Qobuz and Aurral to `"listenbrainz"`; the Live TV apps (`com.vt.tv.tvcenter`, `com.mediatek.wwtv.tvcenter`, `com.google.android.tv`, `com.android.tv`) to `"livetv"`; the Play Store (`com.android.vending`) to `"play"`; TV Settings (`com.android.tv.settings`) to `"settings"` | Package to the id of the connector that fills its Top Shelf, such as `"stremio"`. Listing the key replaces the default, so an app not listed, or with an unknown id, shows its backdrop. |
| `youtube_channels` | none | The YouTube Top Shelf's channels, as `@handle`s or `UC…` channel ids, up to 10. |
| `youtube_topics` | none | The YouTube Top Shelf's search topics, up to 5. |
| `youtube_trending` | true | Trending on the YouTube Top Shelf. Adding the first channel or topic in Home Settings turns it off, and removing the last one turns it back on. |
| `listenbrainz_user` | none | The ListenBrainz username whose listening every music app's Top Shelf shows, up to 64 characters. Without one, it shows the albums most played on ListenBrainz this week. |
| `live_tv_postal_code` | none | The US ZIP code or Canadian postal code the Live TV Top Shelf's listings are for, such as `"10001"` or `"M5V3L9"`. Without one, it uses the TV's own guide. |
| `live_tv_lineup` | the antenna | The TV provider whose channels the Live TV Top Shelf follows, as Gracenote names it: `{"headend": "NY31519", "device": "X", "name": "Charter Spectrum Southern Manhattan - Digital"}`. Absent means the antenna's channels. Changing the postal code removes it. |
| `performance` | `auto` | The performance preset: `auto`, `full`, `reduced` or `minimal`. Anything else is `auto`. |
| `animations` | the preset's | Springs, morphs and fades. Absent follows the preset; choosing a preset removes it. |
| `glass_effects` | the preset's | The glass's edge lens, sharp layer and adapting tint; false draws a plainer frosted blur. Absent follows the preset. |
| `screensaver_motion` | the preset's | The screensaver's pan and zoom; false keeps photos still and asks for 1920-pixel photos. Absent follows the preset. |
| `check_updates` | true | Home asks GitHub for a newer glasshome once a day. Installing always waits for you. |

## Arranging apps

Hold OK, or press Menu, on an app:

- **Move:** the app jiggles, and the arrows carry it up, down, left and right while the other apps slide aside. Left and right stay in its row; down into a shorter last row puts it at the end. OK or Back puts it down.
- **Hide from Home:** the app leaves Home. To show it again, open Home Settings, then **Apps**, then the app, and turn on **Show on Home**.
- **Rename:** opens the app's page in Home Settings, where you can change its name or show it again.
- **App Info:** the TV's page for the app.

## Stremio Top Shelf

The Top Shelf of Stremio Origin and of the official Stremio app shows what's on Stremio from the start. To show an app's backdrop instead, open its page in Home Settings, then **Top Shelf**, and choose **App Colors**.

- **Signed out**, it shows Popular Movies and Popular Series from Stremio's own catalog.
- **Signed in**, it shows **Continue Watching**, what you started and haven't finished with the newest first, and your **Library**. A Continue Watching card is wide, with the episode's picture and its season and episode, or the minutes left in a film.
- **OK** on a Continue Watching card resumes it where you stopped in Stremio Origin; the official app opens the episode, where you choose a stream. Any other card opens the title's page.

To sign in:

1. Open Home Settings, then **Apps**, then Stremio Origin (or Stremio), then **Stremio Account**, and choose **Sign In**.
2. Scan the QR code with your phone, or go to the link on the screen, then sign in to Stremio and approve the code shown.
3. The page closes once you approve. It checks every 5 seconds while it's open, for up to 10 minutes; choose **Get a New Code** if the code expires.

The account key stays in glasshome's private storage on the TV, never in `config.json`, and **Sign Out** or Reset All Settings deletes it. glasshome talks to Stremio only while Home is on screen, every few minutes and when you come back from Stremio, and while the sign-in page is open.

## YouTube Top Shelf

The Top Shelf of TizenTube, the YouTube app for TV, SmartTube and SmartTube Beta shows YouTube from the start, with no account. To set it up, open Home Settings, then **Apps**, then the app:

- **Channels:** the newest videos of the channels you list, together in one row with the newest first (a single channel's row is titled with its name). Choose **Add Channel** and type a channel's `@handle`, such as `@mkbhd`, or its link; select a channel to remove it. Up to 10.
- **Topics:** a row of search results for each topic you type, such as F1 highlights. Up to 5, though the Top Shelf has room for three rows, so later topics wait for room.
- **Show Trending:** YouTube Music's Trending music videos and this week's most watched trailers. It's on until you add your first channel or topic, and comes back on when you remove the last one. You can turn it on or off yourself whenever you like. With channels or topics, Trending Music Videos takes the last row.

Each card shows the video's picture, its title, and its channel and age; its full-screen picture fills the screen behind it. **OK** opens the video in the app.

glasshome reads YouTube the way youtube.com does, signed out and without a key, and only while Home is on screen: when you come back to Home, and every 30 minutes while it's showing. It looks a `@handle` up once and remembers its channel. There's no sign-in, so there are no recommendations, subscriptions, Watch Later or history.

## Music Top Shelf (ListenBrainz)

The Top Shelf of Spotify, YouTube Music, Deezer, TIDAL, Amazon Music, Apple Music, SoundCloud, Pandora, Qobuz and Aurral shows music from [ListenBrainz](https://listenbrainz.org), a free, open record of what people listen to in any app. glasshome can't read your listening from the apps themselves: Android doesn't let a home screen see what another app plays, and Spotify's own API needs a sign-in the TV can't complete. ListenBrainz needs neither.

- **Without a username** (to begin with), it shows **Top Albums This Week on ListenBrainz**, the albums its listeners played most this week.
- **With your username**, it shows **Now Playing** while something plays, **Recently Played** (each song once, with how long ago), and your **Top Albums This Week**. A row with nothing in it is left out.

To show your own listening:

1. Make a free account on [listenbrainz.org](https://listenbrainz.org). To have Spotify counted, connect it under **Settings**, then **Connect services**; ListenBrainz then imports what you play on Spotify, on any device. Other apps, Aurral included, send their listening through a scrobbler, such as the ListenBrainz app for Android, Pano Scrobbler, or the app's own support.
2. Open Home Settings, then **Apps**, then a music app, then **ListenBrainz Username**, and type your username. Every music app shares it; choose **Clear Username** to go back to the week's top albums.

Each card shows the album's cover from the [Cover Art Archive](https://coverartarchive.org), with the song or album and its artist; the cover fills the screen behind it. A song without a cover takes its album's cover from another listen when one has it, or gets a colored tile with a note. **OK** asks the app to find and play the song or album, as a voice search would, and opens the app if it doesn't take the request.

Your username is public on ListenBrainz, so it is kept in `config.json` like the other settings. glasshome reads ListenBrainz only while Home is on screen: when you come back to Home, and every 3 minutes while it's showing, so Now Playing keeps up. A username ListenBrainz doesn't know leaves the app with its backdrop.

## Live TV Top Shelf

The Top Shelf of the TV's Live TV app (the one HDMI and the tuner open through) shows what's on TV now, in up to three rows: **On Now** (the show on each channel), **Sports** and **Movies** airing now, and **Starting Soon** (sports, movies and new episodes in the next hour). Paid programming and empty slots are left out, and a show two channels carry at once gets one card. The Top Shelf has room for three rows, so when sports and movies are both on, Starting Soon waits for room.

Each card shows the show's poster, its title, and its channel with when it ends (or starts); a show without a poster gets a colored tile. **OK** tunes the Live TV app straight to that channel. A channel the TV doesn't have, such as one on a cable box, opens the Live TV app as it is.

To set it up, open Home Settings, then **Apps**, then the Live TV app:

1. **Channel Access**: choose it and allow glasshome to read TV listings. This lets glasshome read the TV's channel list, so OK can tune, and its built-in guide. glasshome only reads them; they never leave the TV. If Android won't ask again, the row opens glasshome's page in the TV's Settings, where you can allow it. From a computer, `TV_HOST=<tv ip> tools/venv/bin/python tools/tv.py "pm grant io.github.ambercaravalho.glasshome android.permission.READ_TV_LISTINGS"` does the same.
2. **ZIP or Postal Code**: type your US ZIP code or Canadian postal code. glasshome then gets the listings and posters from [Gracenote](https://tvlistings.gracenote.com)'s free TV guide, the one behind many TV listings sites. Choose **Clear Postal Code** to use only the TV's own guide.
3. **TV Provider**: choose whose channels to follow, **Antenna** (the default once a ZIP is set) or a cable or satellite provider in your area. glasshome asks Gracenote for the list once while this page is open.

Without a ZIP or postal code, or when Gracenote can't be reached, the Top Shelf uses the guide the TV keeps itself, which needs no internet. Some TVs keep little or none of that guide, and few posters, so it may show little or nothing; the app then shows its backdrop.

Your ZIP or postal code is sent to Gracenote, with the provider you chose, and to nobody else; it is kept in `config.json` like the other settings. glasshome reads the guide only while Home is on screen: when you come back to Home, and every 10 minutes while it's showing, so On Now keeps up.

## Play Store Top Shelf

The Play Store's Top Shelf shows what Google Play's TV store is featuring, with no account: its first two rows of apps (such as Stream the movies & TV shows you love and Entertainment Apps), then Featured Games. Apps already on the TV are left out, so it only suggests new ones; when that empties a row, the next row on Google Play takes its place.

Each card shows the app's feature graphic, its name, and its category and rating; the screen behind it shows one of its TV screenshots. **OK** opens the app's page in the Play Store, where you can install it.

glasshome reads Google Play's public store page for TVs, only while Home is on screen: when you come back to Home, and every 6 hours while it's showing.

## Settings Top Shelf

The Top Shelf of the TV's Settings app has a card for each everyday settings screen, in three rows: **Network & Accessories** (Network & Internet, Remotes & Accessories, Accounts), **Display & Sound** (Display, Sound, Screen Saver, Captions) and **System** (Apps, Storage, Date & Time, Language, Keyboard, Accessibility, Location, Privacy, About). **OK** opens that screen in Settings.

A card shows only when this TV's Settings app has that screen, so each TV shows what it supports. It needs no network: the cards are drawn on the TV. Developer options, resetting the TV and system updates are never on it.

## About and updates

Open Home Settings, then **About**. It shows glasshome's **Version**, **Software Update**, **glasshome on GitHub**, and **Licences** for glasshome and what it's made with. With **glasshome on GitHub** focused, the left of the screen shows a QR code of the project page to scan with your phone.

While Home is on screen, glasshome asks GitHub once a day whether there is a newer release, or an hour later if GitHub couldn't be reached. It never asks while you're in an app, the screensaver or Home Settings. When there is one, Home says so once, Control Center puts a red dot on Home Settings, and the About row reads **Update Available**. Turn **Automatic Updates** off to stop the daily check; **Check Now** still asks.

On **Software Update**, the description says whether glasshome is up to date and when it last checked, or what it's doing. After **Check Now** it says what GitHub answered: a newer release, or that you have the latest version. **Release Notes**, below Automatic Updates, opens the latest release's notes on a panel of frosted glass over the dimmed page; Up and Down scroll them, and OK or Back closes them. To update:

1. Choose **Download and Install**. glasshome downloads the release's APK from GitHub and checks it against the SHA-256 the release publishes. It also checks that the APK is glasshome, that it's newer, and that it's signed with the same key as the glasshome on the TV.
2. Android asks you to confirm the install. Home restarts with the new version, and your settings stay.

Installing needs Android's permission. The install script gives it; if it didn't, Software Update shows **Allow Installs**, which opens the TV's **Install unknown apps** page, where you turn on glasshome. A TV that hides that page can allow it from a computer with `TV_HOST=<tv ip> tools/venv/bin/python tools/tv.py "appops set io.github.ambercaravalho.glasshome REQUEST_INSTALL_PACKAGES allow"`.

glasshome only ever installs a release of [ambercaravalho/glasshome](https://github.com/ambercaravalho/glasshome) signed with the release key. A glasshome you built yourself is signed with your computer's key, so Software Update says so and you keep updating it with the [install script](setup.md#updating).

## Screensaver

High-resolution photos from the internet, each shown for 30 seconds with a slow pan and zoom (unless **Screensaver Motion** is off) and a long cross-fade. The photo's title and credit show for a few seconds after it appears, and the time stays in the corner. It starts after `idle_screensaver_minutes` on Home, from Control Center, or with Back on the top row. Any button ends it.

Choose where the photos come from under **Screensaver** in Home Settings: **Photo Source** picks the service, and **Categories** picks what to show from it. Every photo is at least 1920 pixels wide and landscape. A 4K TV asks for photos up to 3840 pixels wide.

glasshome connects to the photo source only while the screensaver is showing. When it starts, it shows the photos it already downloaded straight away. Once a day, or when you change the source or categories, it also asks the source for a new list. It downloads the next two photos while one is showing, and keeps up to 40 photos (at most 250 MB) in its cache, dropping the ones shown longest ago. The screensaver downloads nothing while you use the TV. If the TV is offline the first time, or the source refuses, the screensaver says so for a few seconds and closes.

### Photo sources

| Source | Photos | Categories (on by default in bold) | Account |
| --- | --- | --- | --- |
| [Wikimedia Commons](https://commons.wikimedia.org/wiki/Commons:Featured_pictures) (default) | Featured pictures, chosen by the Commons community, under free licences | **Landscapes**, **Mountains**, **Coasts**, Lakes and Rivers, Forests, **Cityscapes**, Architecture, Animals, Space, Aurora | None |
| [Unsplash](https://unsplash.com) | Photos from Unsplash's topics, under the Unsplash licence | **Nature**, **Wallpapers**, **Travel**, Architecture and Interiors, Street Photography, Animals | A free Access Key |
| [NASA Image Library](https://images.nasa.gov) | NASA's photos of Earth and space, mostly public domain | **Earth from Space**, **Earth's Horizon**, **Galaxies**, **Nebulae**, Planets, Aurora, James Webb Telescope, Launches | None |
| [Art Institute of Chicago](https://www.artic.edu/collection) | Public-domain paintings and works from the museum's collection, 3000 pixels wide | **Landscapes**, **Impressionism**, **Seascapes**, Cityscapes, Gardens and Flowers | None |

Each photo shows the credit its licence asks for: the author and licence on Wikimedia Commons, "Photo by … on Unsplash", the NASA photographer or center, and the artist and date for the Art Institute.

### Unsplash Access Key

Unsplash only answers apps with an Access Key, and glasshome doesn't ship one. To use Unsplash:

1. Sign in at [unsplash.com/developers](https://unsplash.com/developers), create a new app, and copy its **Access Key**. A new app in demo mode allows 50 requests an hour. glasshome asks for a new list (one request per category) about once a day, and tells Unsplash the first time each photo is shown, as Unsplash's guidelines require; if an hour's requests run out, the photos already listed still show.
2. On the TV, open Home Settings, then **Screensaver**, set **Photo Source** to Unsplash, and open **Unsplash Access Key**.
3. Type the key and choose Done.

The key stays in glasshome's private storage on the TV. Home Settings never shows it again, it isn't written to `config.json`, and **Remove Key** or Reset All Settings deletes it.

## Performance

Home Settings has a **Performance** page for TVs where Home feels slow. **Preset** sets three switches at once, and each switch can then be changed on its own; the preset then reads Custom.

| Preset | Animations | Glass Effects | Screensaver Motion |
| --- | --- | --- | --- |
| **Full** | On | On | On |
| **Reduced** | On | Off | Off |
| **Minimal** | Off | Off | Off |

**Automatic** (the default) picks one from the TV's memory: Minimal on a TV Android calls low-RAM or with about 1 GB, Reduced with about 1.5 GB, and Full on a TV with 2 GB or more. The row shows what it picked, such as "Automatic (Full)".

- **Animations** off: cards grow without a spring, menus and Control Center open at once, and screens change without a fade. Android's own animator setting turns them off too.
- **Glass Effects** off: glass is a frosted blur of what is behind it, without the bent edge, the sharp layer or the tint that adapts to the picture. The status pill is a plain dark tint, so Home no longer takes a picture of itself after every scroll.
- **Screensaver Motion** off: photos stay still and cross-fade, and a 4K TV downloads 1920-pixel photos instead of 3840.

## Accessibility

- With Android's **Animator duration scale** off (Developer options), Home doesn't animate: no springs, jiggle, morphs or fades. **Animations** in Home Settings does the same for Home alone.
- With **High contrast text** on (Accessibility settings), the glass is frosted and more opaque.

## Known limitations

- **Top Shelf pictures are app colors.** Android apps can't hand their content rows or recommendations to another launcher, so an app without a connector gets a backdrop in its colors rather than artwork from the app.
- **Only some apps have connectors.** Stremio, YouTube, the music apps (through ListenBrainz), Live TV, the Play Store and TV Settings; other apps get their backdrop.
- **The Live TV Top Shelf's guide is unofficial.** Gracenote's TV guide is free to read but has no published API, so a change on its side can leave the shelf on the TV's own guide, or on the backdrop, until glasshome is updated. It covers the US and Canada only. OK tunes only channels the TV has scanned and lists as searchable; others open the Live TV app as it is.
- **The music Top Shelf shows ListenBrainz, not the app.** It shows only what reaches ListenBrainz: Spotify's import can take a while to catch up, and Now Playing appears only for players and scrobblers that report it as it plays. Whether **OK** plays the song depends on the app taking a voice-search request; an app that doesn't opens as usual.
- **The YouTube and Play Store Top Shelves can break when those sites change.** They read YouTube's own unofficial web API and Google Play's store page, so a change on their side can leave the shelf empty until glasshome is updated; the app then shows its backdrop.
- **The Play Store Top Shelf shows Google Play's picks, not a chart.** Google Play offers no public list of trending TV apps without an API key, so it shows the rows Google Play's TV store features.
- **TizenTube opens a card's video only once it's running.** Opened from a Top Shelf card while it isn't running, TizenTube starts on its home screen instead (a TizenTube bug, [issue 390](https://github.com/reisxd/TizenTubeCobalt/issues/390)). With TizenTube already running in the background, cards open their video.
- **The Stremio Top Shelf shows the account's main profile.** Stremio Origin keeps its other profiles encrypted inside the account, and Stremio's service gives other apps no way to choose a Stremio Plus profile, so neither can be shown.
- **Now Playing needs notification access and the app's help.** Without notification access it doesn't show. It shows only apps that publish a media session, which most music and video apps do; one that doesn't never appears. A cover the app gives only as a web address isn't shown, since Now Playing doesn't go online; the music note shows instead.
- **The screensaver needs the internet the first time.** After that it shows the photos it already has when the TV is offline.
- **No photos of your own.** The screensaver shows only the four photo sources; there is no way to push your own pictures.
- **No search or voice.** Use the TV's own assistant button or app.
- **Updates need a release build.** A glasshome built from source can't take updates from GitHub, because Android only updates an app with an APK signed by the same key; update it with the install script.
- **English only.**
- **The defaults suit one TV.** `hidden_apps` and `live_tv_package` default to packages on the TV glasshome was made on; change them in Home Settings for yours.
