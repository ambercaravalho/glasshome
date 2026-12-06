# Changelog

Each `## v<version>` section becomes the notes of that GitHub Release; the release workflow fails if the tag has no section here.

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
- The APK is signed with the glasshome release key. It replaces the debug-signed APK this release first shipped with on 4 December 2026: a TV that has that one, or a build from source, needs the [switch to release builds](https://github.com/ambercaravalho/glasshome/blob/main/docs/setup.md#switching-to-release-builds) once.
- The app ID is now `io.github.ambercaravalho.glasshome`. A TV that has the launcher from before the rename (`com.gathin.tvhome`) gets this one beside it: once glasshome is Home, uninstall the old one from the TV's app settings and push your theme again.
