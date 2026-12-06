# User guide

What each part of glasshome does, which remote buttons drive it, how to change its settings on the TV, and how to change its pictures with a theme.

- [The remote](#the-remote)
- [Home](#home)
- [Control Center](#control-center)
- [Home Settings](#home-settings)
- [Arranging apps](#arranging-apps)
- [Screensaver](#screensaver)
- [Themes](#themes)
  - [config.json keys](#configjson-keys)
  - [Pictures](#pictures)
- [Accessibility](#accessibility)
- [Known limitations](#known-limitations)

## The remote

| Button | On Home |
| --- | --- |
| **D-pad** | Moves focus. Up from the top row goes to the app's Top Shelf cards when it has some, else to the status pill; a press with nowhere to go does nothing. |
| **OK** | Opens the focused app, a Top Shelf card in its app, or the pill's menu. |
| **Hold OK** or **Menu** | Opens the app menu for the focused app. |
| **Back** | Closes an overlay, puts down an app you're moving, leaves Edit Home Screen, returns from the Top Shelf cards to the app, or returns to the top row. On the top row it starts the screensaver, unless `back_opens_screensaver` is false. |
| **Home** | Brings you back to glasshome from any app. |

## Home

- **Top Shelf.** The focused top-row app's key image fills the screen, with its name, or its title art, at the top left. An app without a key image shows a landscape photo, titled with its caption, that changes every `shelf_rotation_minutes`. Pictures cross-fade.
- **Top Shelf content.** An app with a connector chosen in `shelf_connectors` gets a row of cards above the top row instead, in sections such as Up Next, each titled over its first card. Up from the app goes into the row, and the focused card's picture fills the screen with its name under the card. OK opens it in that app, and Down or Back returns to the app. Content loads once you rest on the app, and is kept for a few minutes. If it can't load, the app shows its picture.
- **Glass platter.** The top row sits on one clear glass platter. A focused app springs up to 1.2x with a shadow. It doesn't tilt or sway, since a D-pad has no touch surface to drive that.
- **More rows.** Down scrolls the next row up to the top and blurs the picture behind it. Below the top row, the focused app's name shows under it, and the top of the screen fades back into the blur under the status pill.
- **Status pill.** Top right: the time and, unless `inputs_pill` is false, **Inputs**. Inputs lists the HDMI ports under the names given in the TV's settings, AV, and Live TV. The pill turns light or dark with what is under it.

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
| **Home Settings** | glasshome's own settings, including the apps hidden from Home; see [Home Settings](#home-settings). |
| **Edit Home Screen** | Select an app, then choose Move or Hide. Back leaves editing. |

> [!NOTE]
> The Wi-Fi network's name needs the location permission on Android 10 and newer, which the install script grants. glasshome uses it for nothing else.

## Home Settings

Open **Home Settings** in Control Center. It fills the screen like the Settings app on an Apple TV: the page's picture and a description of the focused row on the left, the rows on the right. OK opens a row, and Back returns to the page before, then to Home. A change is saved at once, and Home shows it when you go back.

| Page | Row | Key it changes |
| --- | --- | --- |
| **Home Screen** | Inputs Button | `inputs_pill` |
| | Dim Behind Apps | `grid_dim` |
| | Change Photo | `shelf_rotation_minutes` |
| **Screensaver** | Start After | `idle_screensaver_minutes` |
| | Back Starts Screensaver | `back_opens_screensaver` |
| | Start Screensaver Now | none |
| **Inputs** | Live TV App | `live_tv_package` |
| **Apps** | an app's Name | `labels` |
| | an app's Show on Home | the hidden list |
| | an app's Top Shelf | `shelf_connectors` |
| **Reset All Settings** | Reset | everything |

- **Choices.** A value set in a theme that isn't one of a row's choices is listed among them, checked.
- **Name.** Type a new name and choose Done. Leave the box empty, or choose Use, to go back to the app's own name.
- **Reset All Settings** asks first. It removes `config.json`, the app order and the apps hidden on the TV, so every setting goes back to its default. The pictures stay.

## Arranging apps

Hold OK, or press Menu, on an app:

- **Move:** the app jiggles; the arrows carry it, and OK or Back puts it down.
- **Hide from Home:** the app leaves Home. To show it again, open Home Settings, then **Apps**, then the app, and turn on **Show on Home**.
- **Rename:** opens the app's page in Home Settings, where you can change its name or show it again.
- **App Info:** the TV's page for the app.

An order you set on the TV overrides `apps_order` until the theme's list changes. Hiding and showing apps on the TV updates the hidden list.

## Screensaver

The landscape photos with a slow pan and zoom and a long cross-fade, with the place name and the time. It starts after `idle_screensaver_minutes` on Home, from Control Center, or with Back on the top row. Any button ends it.

## Themes

A theme is a folder with a `config.json` and, optionally, a `wallpapers/` folder. You need one for pictures; settings can be changed on the TV in [Home Settings](#home-settings) instead. Keep yours in `work/`, which git ignores, and push it from the repository root:

```sh
TV_HOST=<tv ip> tools/theme.sh work/mytheme     # push a theme folder and restart Home
TV_HOST=<tv ip> tools/theme.sh --reset          # back to the built-in defaults
```

`theme.sh` checks the folder before it sends anything and says what it refused. A theme lives in glasshome's own folder on the TV, so uninstalling glasshome removes it; push it again after a reinstall.

> [!IMPORTANT]
> Home Settings saves its changes in the `config.json` on the TV. Pushing a theme replaces that file, and `--reset` removes it, so settings changed on the TV since are lost. Copy them into the theme's `config.json` before you push it; a theme's `config.json` can be just `{}`.

### config.json keys

`config.json` must be a JSON object of 64 KB or less. Every key is optional, and every one but `apps_order` and `hidden_apps` has a row in [Home Settings](#home-settings):

| Key | Default | What it changes |
| --- | --- | --- |
| `apps_order` | this TV's apps | Packages in the order they come first; the rest follow alphabetically. Moving an app on the TV overrides it until the list changes. |
| `hidden_apps` | `com.vt.tv.ai_sense`, `com.vt.tv.singlelisten` | Packages left off Home. Hide and Show on the TV adjust it. |
| `labels` | none | Package to the name shown instead of the app's own. |
| `live_tv_package` | `com.vt.tv.tvcenter` | The TV's Live TV app, which HDMI and the tuner open through. |
| `shelf_rotation_minutes` | 15 | How often the fallback landscape changes; 0 keeps one. |
| `idle_screensaver_minutes` | 3 | Idle time on Home before the screensaver; 0 is off. |
| `back_opens_screensaver` | true | Back on the first row starts the screensaver. |
| `grid_dim` | 45 | Percent of black over the blurred picture behind the lower rows. |
| `inputs_pill` | true | Inputs in the status pill beside the time. Apple has none; Control Center has Inputs either way. |
| `shelf_connectors` | none | Package to the id of the connector that fills its Top Shelf, such as `"sample"`. An app not listed, or with an unknown id, shows its picture. |

For example:

```json
{
  "apps_order": ["com.netflix.ninja", "com.google.android.youtube.tv"],
  "labels": { "com.google.android.youtube.tv": "YouTube" },
  "idle_screensaver_minutes": 10
}
```

### Pictures

In `wallpapers/`:

| File | What it is |
| --- | --- |
| `shelf-<package>.jpg` | That app's Top Shelf key image: 1920x1080, with no text or logo, since the launcher draws the name. |
| `title-<package>.png` | Optional title art drawn instead of the app's name: a transparent wordmark, shown at up to 40% of the screen's width and 20% of its height. |
| Any other picture | A landscape for the fallback Top Shelf and the screensaver. |
| `captions.txt` | One line per landscape, `file<TAB>Place - credit`. |

File names use only letters, digits, `.`, `_` and `-`; `theme.sh` refuses anything else. A theme with no landscapes in `wallpapers/` can instead have one `wallpaper.jpg` beside its `config.json`.

## Accessibility

- With Android's **Animator duration scale** off (Developer options), Home doesn't animate: no springs, jiggle or morphs.
- With **High contrast text** on (Accessibility settings), the glass is frosted and more opaque.

## Known limitations

- **Top Shelf images come only from your theme.** glasshome has no network access yet, so it can't fetch artwork, and Android apps can't hand their content rows or recommendations to another launcher. An app without a `shelf-<package>.jpg` gets a landscape.
- **The only connector is the sample.** It shows how Top Shelf content works, using your landscape photos. Connectors for real app content (YouTube, Stremio, Spotify) are still to come.
- **Pictures come only from a theme.** Home Settings changes every setting on the TV, but key images, title art and landscapes are pushed with `theme.sh`.
- **No search or voice.** Use the TV's own assistant button or app.
- **English only.**
- **The defaults suit one TV.** `hidden_apps` and `live_tv_package` default to packages on the TV glasshome was made on; set them for yours.
