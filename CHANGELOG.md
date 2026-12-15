# Changelog

Each `## v<version>` section becomes the notes of that GitHub Release; the release workflow fails if the tag has no section here.

## v1.10.2

Moving apps works like a tvOS home screen.

### Fixed

- **The dock keeps its place after a move.** Moving an app between rows, such as out of the top row, could leave the platter, the Top Shelf and the lower rows out of place until Home restarted. Home now reads where the grid really is, and holds it still while the app moves.

### Changed

- **Move goes in every direction.** The arrows carry the app up, down, left and right while the other apps slide aside. Left and right stay in its row, up and down keep its column, and down into a shorter last row puts it at the end. OK or Back puts it down. See [Arranging apps](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#arranging-apps).

## v1.10.1

Now Playing moves with the music, and opens under the pill.

### Changed

- **The waveform moves while something plays.** Now Playing's waveform in the status pill rises and falls while the song plays, and holds still while it's paused, or always with Animations off.
- **Now Playing drops under the pill**, like the Inputs menu, instead of covering it, and Home stays undimmed behind it. See [Now Playing](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#now-playing).

## v1.10.0

Now Playing in the status pill, as on Apple TV.

### Added

- **Now Playing.** While an app plays music or a video, a waveform shows in the status pill beside the time. Select it and Now Playing grows out of it, in glass: the cover, title and artist (OK opens the app), how far through it is with the time gone and left, and previous, play/pause and next. A button the app doesn't offer is dimmed. It goes away, and closes, when the app stops for good. See [Now Playing](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#now-playing).
- **Now Playing Access.** Android shows what another app plays only to an app with notification access. The install script turns it on; otherwise the Now Playing Access row, under Home Screen in Home Settings and in the setup while it's off, opens the TV's notification access page, or shows the ADB command on a TV without one.

### Changed

- **One service.** glasshome now declares a notification listener, which does nothing itself. It only lets Home read what's playing, only while Home is on screen; it never reads your notifications and never goes online, and a cover an app gives only as a web address isn't fetched. No new permissions.

## v1.9.1

A music Top Shelf for Aurral.

### Added

- **Aurral shows the music Top Shelf.** The Aurral app (`com.aurral.tv`) now fills its Top Shelf from ListenBrainz by default, like Spotify and the other music apps: Now Playing, Recently Played and your top albums with a ListenBrainz username, or ListenBrainz's top albums of the week without one. OK on a card opens Aurral. If you have already changed a Top Shelf choice in Home Settings, choose ListenBrainz on Aurral's page once. See [Music Top Shelf](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#music-top-shelf-listenbrainz).

## v1.9.0

A first-run setup, so a new TV is ready in a minute.

### Added

- **Setup on first start.** On a new install, Home opens a short setup in the style of Home Settings: a switch for the Top Shelf of each of your apps that has one, with its account or options (Stremio Account, ListenBrainz Username, YouTube Channels and Topics); Live TV, with the TV's own Live TV app picked for you, its Top Shelf, Channel Access, and your ZIP or postal code; any permission glasshome still needs; the screensaver; the performance preset; and automatic update checks. A page that doesn't apply to your TV is left out, and **Not Now** keeps the defaults. See [Setup](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#setup).
- **Set Up Again.** A row in Home Settings runs the setup once more.

### Changed

- **Permissions can be allowed on the TV.** The setup asks for the location permission behind Control Center's Wi-Fi name (on Android 12 and newer, through glasshome's page in the TV's Settings), and opens Install unknown apps for Software Update, when the install script hasn't allowed them. No new permissions.
- **Updating from an older glasshome skips the setup**, since your settings are already there.

## v1.8.1

Top Shelf rows that mix card shapes, and long rows, look right.

### Fixed

- **Wide cards in a mixed row now sit along the bottom.** In a Top Shelf row with posters and wide cards, the wide cards hung from the posters' top edge, leaving a gap above the app row. Every card now ends at the same line, and a section title rests just above its own card.
- **Every card grows with the row when it opens, however long the row.** In a long Top Shelf row, a few cards kept their closed size after the row opened, until they scrolled away and back. They now take the open size as soon as they come on screen.

## v1.8.0

A Live TV Top Shelf: what's on your channels now, and OK tunes to one.

### Added

- **Live TV Top Shelf.** The TV's Live TV app now fills its Top Shelf with **On Now** (the show on each channel), **Sports** and **Movies** airing now, and **Starting Soon** (sports, movies and new episodes in the next hour), with each show's poster and when it ends or starts. OK tunes straight to that channel. Paid programming is left out, and a show on two channels at once gets one card. See [Live TV Top Shelf](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#live-tv-top-shelf).
- **Set it up in Home Settings.** On the Live TV app's page: **Channel Access** lets glasshome read the TV's channels and its own guide (read-only, and nothing leaves the TV); **ZIP or Postal Code** gets listings and posters from Gracenote's free TV guide for your US ZIP code or Canadian postal code; and **TV Provider** picks your antenna's channels or a cable or satellite provider's. Without a ZIP code, it uses the guide the TV keeps itself.

### Changed

- **A new permission.** glasshome asks to read TV listings (`READ_TV_LISTINGS`), only when you choose Channel Access, so it can read the channel list that tuning needs. Your ZIP or postal code is sent to Gracenote, and to nobody else. Gracenote's guide is unofficial, so if it changes, the Top Shelf falls back to the TV's own guide until glasshome is updated.

## v1.7.1

Top Shelf cards that fit the space.

### Fixed

- **Focused cards no longer overlap their neighbours.** A focused Top Shelf card still grows, and the cards beside it now slide aside to make room, sliding back when focus moves on.
- **The row no longer pushes the first card off the edge.** It scrolls only as far as it needs to keep the focused card on screen, with a glimpse of the next one, so the first card stays where it is.

### Changed

- **Cards are sized by their shape.** Posters stand the full height of the row, squares a little less, and wide cards are shorter, so about four fit across instead of two and a half. Cards in a mixed row line up at the top, a row of wide cards sits just above the app row, and corners and the focused card's name follow each card's size. See [Top Shelf content](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#home).

## v1.7.0

A music Top Shelf for Spotify, YouTube Music, Deezer and other music apps, from ListenBrainz.

### Added

- **Music Top Shelf.** Spotify, YouTube Music, Deezer, TIDAL, Amazon Music, Apple Music, SoundCloud, Pandora and Qobuz now fill their Top Shelf from [ListenBrainz](https://listenbrainz.org), with album covers from the Cover Art Archive. To begin with it shows the albums most played on ListenBrainz this week. Type your ListenBrainz username on a music app's page in Home Settings (**ListenBrainz Username**) to see **Now Playing**, **Recently Played** and your **Top Albums This Week** instead; connect Spotify on listenbrainz.org to have it counted. OK on a card asks the app to play that song or album. See [Music Top Shelf](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#music-top-shelf-listenbrainz).

## v1.6.0

Top Shelves for the Play Store and TV Settings.

### Added

- **Play Store Top Shelf.** The Play Store's Top Shelf shows what Google Play's TV store features: its first two rows of apps, then Featured Games, without the apps already on your TV. Each card shows the app's feature graphic, with one of its TV screenshots behind it, and OK opens its page in the Play Store. See [Play Store Top Shelf](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#play-store-top-shelf).
- **Settings Top Shelf.** TV Settings' Top Shelf has a card for each everyday screen, such as Network & Internet, Display, Sound, Storage and About, in three rows. OK opens that screen. It shows only the screens your TV's Settings app has, and needs no network. See [Settings Top Shelf](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#settings-top-shelf).

### Changed

- **Licences lists Material Icons**, whose glyphs the Settings cards use. See [About and updates](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#about-and-updates).

## v1.5.0

A YouTube Top Shelf: your channels, your topics and what's trending, with no account.

### Added

- **YouTube Top Shelf.** TizenTube, YouTube for TV, SmartTube and SmartTube Beta now fill their Top Shelf with YouTube videos. On the app's page in Home Settings, add **Channels** by their `@handle` to see their newest videos together, newest first, and **Topics** to get a row of search results for each. **Show Trending** shows YouTube Music's Trending music videos and this week's most watched trailers. It turns off when you add your first channel or topic and back on when you remove the last one, and you can switch it yourself at any time. OK on a card opens the video in the app. See [YouTube Top Shelf](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#youtube-top-shelf).

### Changed

- **Top Shelf cards reach apps that don't declare their links.** When an app has no screen registered for a card's link, the link now goes to the app's own start screen, which can still open it, instead of being dropped. TizenTube opens the video this way once it's running; started cold, it opens its home screen ([TizenTube issue 390](https://github.com/reisxd/TizenTubeCobalt/issues/390)).

## v1.4.5

A softer picture behind Top Shelf cards.

### Changed

- **The picture behind Top Shelf cards is softened.** A title's full-screen picture now shows lightly blurred, so its colors and detail no longer collide with the cards in front of it. It also takes far less memory. See [Top Shelf content](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#home).

## v1.4.4

Glass that changes with the background, and section titles that make room only when they need to.

### Fixed

- **The status pill changes with the background.** Its glass used to catch up well after the Top Shelf picture had changed; now it fades to the new picture at the same time, as the app row does, and its switch between dark and light glass blends instead of jumping.
- **Section titles sit close to their cards.** A title such as Popular Movies rests just above its first card, rises out of the way while that card is focused and grown, and settles back when focus moves on to the next card. See [Top Shelf content](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#home).

## v1.4.3

A Top Shelf that opens out in place, and release notes that are easier to read.

### Fixed

- **Release Notes are easier to read.** The panel is frosted glass over a darker scrim, so the page behind no longer shows through the text. See [About and updates](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#about-and-updates).
- **Opening the Top Shelf no longer pushes the app row down.** Its cards grow from 150 to 200 dp in the space above the app row, which stays where it is. See [Top Shelf content](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#home).
- **A focused card no longer covers its section title.** The titles sit far enough above the cards to clear a focused card, so Popular Movies stays readable with its first title focused.
- **The app's name stays at the top left.** Over Top Shelf content it shows as it does over any other app.

## v1.4.2

A Top Shelf that opens out like tvOS's, sharp backgrounds behind its cards, and release notes you can read.

### Changed

- **The Top Shelf opens out.** Up from an app into its Top Shelf, the cards grow to fill most of the screen and the app row slides down until only its top peeks at the bottom, as on tvOS. Down or Back closes it again. See [Top Shelf content](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#home).
- **Stremio's Top Shelf is on for the official Stremio app too.** `shelf_connectors` now defaults to both `app.stremioorigin.tv` and `com.stremio.one`; a `config.json` that already lists the key keeps its own choices. See [Stremio Top Shelf](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#stremio-top-shelf).
- **Release Notes open in a panel.** Software Update has a **Release Notes** row that shows the latest release's notes formatted, with headings, bullets and bold text. Up and Down scroll them, and OK or Back closes them.
- **The GitHub QR code shows on focus.** In About, focusing **glasshome on GitHub** shows the project page's QR code on the left; there is nothing to open.

### Fixed

- **Soft backgrounds behind Top Shelf cards.** A focused card now fills the screen with the title's full-size background. A title without one gets a backdrop in its poster's colors, like an app's, instead of the poster stretched to the screen.
- **The Top Shelf row appeared at once.** It now fades in with the background, and fades out when you move to an app without one.
- **Check Now showed nothing.** After a check, Software Update says whether a newer glasshome is available or you have the latest version.

## v1.4.1

glasshome keeps itself up to date: an About page in Home Settings, with Software Update.

### Added

- **About in Home Settings.** The version, **Software Update**, **glasshome on GitHub** with a QR code of the project page to scan with your phone, and **Licences**. See [About and updates](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#about-and-updates).
- **A daily update check.** While Home is on screen, glasshome asks GitHub once a day for a newer release. When there is one, Home says so once, Control Center puts a red dot on Home Settings, and the About row reads Update Available. It never checks while you're in an app, the screensaver or Home Settings.
- **Install updates on the TV.** **Download and Install** on Software Update downloads the release, checks its SHA-256 and that it's glasshome signed with the release key, and asks Android to install it. **Check Now** asks GitHub at once, and the latest release's notes are listed under it.
- **The `check_updates` key.** Turn **Automatic Updates** off on Software Update to stop the daily check; Check Now still works. See the [keys table](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#configjson-keys).

### Changed

- **The install script allows glasshome to install its own updates,** with `appops`. On a TV installed before 1.4.1, Software Update offers **Allow Installs**, which opens the TV's Install unknown apps page; or run the script once more.

## v1.4.0

Stremio on the Top Shelf: Continue Watching and your Library, kept fresh while Home is on screen.

### Added

- **A Stremio Top Shelf.** Stremio Origin's Top Shelf shows Continue Watching and your Library, or Popular Movies and Popular Series when you aren't signed in. OK on a Continue Watching card resumes it where you stopped; any other card opens the title. The official Stremio app can use it too. See [Stremio Top Shelf](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#stremio-top-shelf).
- **Sign in with a code.** Home Settings, then the app's **Stremio Account**, shows a code and a QR code to approve on your phone. The account key stays in glasshome's private storage, and **Sign Out** or Reset All Settings deletes it.
- **Top Shelf content refreshes while Home is on screen,** when you come back to Home, when it gets a few minutes old, and right after you leave its app, so it's ready before you look.

### Changed

- **The Top Shelf never changes while you look at it.** New content waits until focus next arrives on the app, and its pictures are downloaded before it shows.
- **Stremio Origin uses the Stremio connector by default.** `shelf_connectors` now defaults to `{"app.stremioorigin.tv": "stremio"}`; choosing App Colors for it in Home Settings sticks. See the [keys table](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#configjson-keys).

### Removed

- **The sample connector.** An app that still names `"sample"` in `shelf_connectors` shows its backdrop.

## v1.3.2

A Performance page for older TVs, and lighter animation and glass everywhere.

### Added

- **Performance in Home Settings.** Choose a **Preset**: Automatic (the default, picked from the TV's memory), Full, Reduced or Minimal. Then turn **Animations**, **Glass Effects** and **Screensaver Motion** on or off one at a time; the preset then reads Custom. See [Performance](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#performance).
- New `config.json` keys `performance`, `animations`, `glass_effects` and `screensaver_motion`. See the [keys table](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#configjson-keys).

### Changed

- **Every animation follows Animations.** Springs, morphs, card names, the Top Shelf cross-fade, the screensaver's cross-fade and captions all stop when Animations is off, as they do with Android's animator setting off.
- **Plainer glass when Glass Effects is off.** Glass becomes a frosted blur without the bent edge, the sharp layer or the adapting tint, and Home stops taking a picture of itself after every scroll for the status pill.
- **Still photos when Screensaver Motion is off.** The screensaver drops its pan and zoom, and a 4K TV downloads 1920-pixel photos instead of 3840.
- **Smaller caches on small TVs.** The Top Shelf's picture caches are sized from the memory Android gives the app, rather than a fixed number of pictures.
- **Smoother scrolling.** The glass keeps its outline, rim and shadow between frames instead of rebuilding them, the grid updates only the apps that changed, and Home draws less of the screen twice.

## v1.3.1

Home, its menus, Control Center, Home Settings and the screensaver now share one set of sizes, fonts and colors.

### Changed

- **The context menu matches Control Center.** Its rows use the same text, icons, corners and focus as Control Center's.
- **One clock everywhere.** The screensaver's clock now uses the same font and size as Control Center's, and the status pill shows the time as `9:41`, without AM or PM, like the other two.
- **Sizes scale on every TV.** The status pill, the hint under the grid, the menus and the screensaver's caption and clock now scale with the screen like the rest of Home, so they keep their proportions on TVs that aren't the reference size.
- **Animations off means no fades.** With animations turned off, opening Home Settings or the screensaver no longer fades.

### Fixed

- A Top Shelf picture that finished loading after you left Home is now dropped instead of being drawn.

## v1.3.0

A screensaver with high-resolution photos from the internet in the categories you choose, a Top Shelf in each app's own colors, and no more themes.

### Added

- **Screensaver photos from the internet.** Choose a **Photo Source** in Home Settings, under **Screensaver**: [Wikimedia Commons featured pictures](https://commons.wikimedia.org/wiki/Commons:Featured_pictures) (the default), [Unsplash](https://unsplash.com), the [NASA Image Library](https://images.nasa.gov) or the [Art Institute of Chicago](https://www.artic.edu/collection). Every photo is at least 1920 pixels wide and landscape, and a 4K TV gets photos up to 3840 pixels wide.
- **Categories** for each source, such as Mountains, Coasts and Aurora on Wikimedia Commons, Galaxies and Earth from Space from NASA, or Impressionism at the Art Institute. Turn them on and off in Home Settings; at least one stays on.
- **Titles and credits.** Each photo shows its title and the credit its licence asks for.
- **Unsplash Access Key**, typed in Home Settings on the TV. Unsplash needs a free key from [unsplash.com/developers](https://unsplash.com/developers); glasshome keeps it in its private storage and never shows it again.
- New `config.json` keys `screensaver_source` and `screensaver_categories`. See the [keys table](https://github.com/ambercaravalho/glasshome/blob/main/docs/user-guide.md#configjson-keys).

### Changed

- **The Top Shelf is painted in the app's colors.** An app without connector content gets a backdrop made from the colors of its banner or icon, like deep greens for Spotify or reds for Netflix: a dark gradient with soft glows and a light from above. Art with almost no color gets a neutral slate blue.
- **glasshome now has the internet permission.** It goes online only while the screensaver is showing, over https, to fetch the photo list and download photos. There is still no analytics and nothing runs in the background. Downloaded photos are kept in its cache (40 photos, 250 MB at most), so the screensaver starts at once and works offline after the first time.
- **Settings are private.** `config.json` moved into glasshome's private storage, where other apps can't read it. The first start of 1.3.0 moves your existing settings there and deletes the old theme files.
- **The sample connector** uses the screensaver's downloaded photos.
- **Reset All Settings** also removes the downloaded photos and any access key.

### Removed

- **Themes.** `tools/theme.sh`, `tools/theme_restart.py`, the theme provider, `wallpapers/`, `captions.txt`, Top Shelf key images and title art are gone. Change settings in Home Settings instead.
- **Change Photo** in Home Settings and the `shelf_rotation_minutes` key, since the Top Shelf no longer shows landscapes.

## v1.2.0

Top Shelf connectors, and fixes from using glasshome on a TV.

### Added

- **Top Shelf content from connectors.** A connector fills an app's Top Shelf with a row of cards above the top row, in sections with their titles, as an app's own Top Shelf does on an Apple TV. The focused card's picture fills the screen, and OK opens it in that app. Choose a connector on the app's page in Home Settings (**Top Shelf**), or with the new `shelf_connectors` key; an app without one shows its picture as before. Content loads only when you rest on the app, and is kept for a while.
- **Sample connector**, which fills any app's Top Shelf with an Up Next row and a Featured row made from your theme's landscape photos. It shows how the Top Shelf works before the YouTube, Stremio and Spotify connectors arrive.

### Changed

- **App cards are 16:9**, the shape of an Android TV banner, so a banner shows whole instead of being cropped at the sides.
- **Focus is calmer:** a focused app still springs up to 1.2x with a shadow, but no longer sways, tilts at an edge, or shows a rim and a glare. The banner is no longer drawn larger than its card.
- **Settings is now TV Settings** in Control Center, so it's clear that it opens the TV's own Android settings.

### Fixed

- Control Center now covers the status pill it opens from, instead of the Inputs and time buttons showing through it.
- The Inputs menu opened from Control Center now shows above Control Center, not behind it.

### Removed

- **Hidden Apps** in Control Center. Hidden apps are shown again from Home Settings: open **Apps**, then the app, and turn on **Show on Home**.

## v1.1.0

Home Settings: change glasshome's settings on the TV instead of editing `config.json`.

### Added

- **Home Settings**, full screen like Settings on an Apple TV and opened from Control Center. Its pages cover the Inputs button, the dimming behind the apps, how often the Top Shelf photo changes, when the screensaver starts and whether Back starts it, the Live TV app, and each app's name and whether it shows on Home. A change is in effect as soon as you go back to Home.
- **Rename** in the app menu, which opens the app's page in Home Settings.
- **Reset All Settings**, which puts every setting, name, hidden app and the app order back to the defaults. The pictures stay.

### Notes

- Home Settings saves its changes in the `config.json` on the TV, so pushing a theme with `tools/theme.sh` replaces them. Pictures still come only from a theme.

## v1.0.0

The first release of glasshome, an Android TV and Google TV home screen in the style of Apple's tvOS 27.

### Added

- **Top Shelf:** the focused top-row app's key image fills the screen, with its name or title art at the top left. An app without one shows a rotating landscape photo with its caption.
- **Liquid Glass:** the top row sits on a clear glass platter with Apple's continuous corners, a lit rim and lensing at the edge. A focused app springs up with a shadow, sways gently, and catches a glare that follows the D-pad.
- **Control Center:** time and date, the network, Inputs, Picture, the screensaver, Settings, Edit Home Screen and Hidden Apps. It grows out of the status pill.
- **App menu:** hold OK, or press Menu, on an app to move it, hide it from Home, or open App Info.
- **Inputs** for the HDMI ports under the names given in the TV's settings, AV and Live TV, in the status pill and in Control Center.
- **Screensaver:** the landscape photos with a slow pan and zoom, the place name and the time.
- **Themes:** settings and pictures come from a `config.json` and a `wallpapers/` folder, pushed with `tools/theme.sh`.

### Notes

- Needs Android 8.0 (SDK 26) or newer. The app has no network permission. It asks for location only so that Control Center can show the Wi-Fi network's name.
- The app ID is now `io.github.ambercaravalho.glasshome`. A TV that has the launcher from before the rename (`com.gathin.tvhome`) gets this one beside it: once glasshome is Home, uninstall the old one from the TV's app settings and push your theme again.
