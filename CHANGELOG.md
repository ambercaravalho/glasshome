# Changelog

Each `## v<version>` section becomes the notes of that GitHub Release; the release workflow fails if the tag has no section here.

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
