<p align="center"><img src="docs/logo.svg" width="128" height="128" alt="Suppa logo"></p>

<h1 align="center">Suppa for Android</h1>

**A small, fast, private web browser for Android phones** - the phone version of [Suppa Browser](https://github.com/Un1que0ff/suppa-browser), with a built-in ad blocker, tab groups, bookmarks and a fully customisable interface.

Written in Kotlin on top of **Android System WebView**, the Chromium engine Chrome uses, so pages render exactly like in Chrome. The interface is the same HTML/CSS/JS as Suppa for Windows and Linux, made for fingers.

---

## Screenshots

| | | |
|---|---|---|
| ![A page in the dark theme](docs/screenshots/page-dark.png) | ![The tabs screen](docs/screenshots/tabs.png) | ![Bookmarks](docs/screenshots/bookmarks.png) |
| **Dark theme** - address bar, download button, tabs button with the number of tabs, ≡ | **The tabs screen** - every tab as a tile with a picture of its page, a tab group "Reading" | **≡ -> Bookmarks** - their own popup with site icons and folders |
| ![The menu](docs/screenshots/menu.png) | ![Settings](docs/screenshots/settings.png) | ![Start page, light theme, address bar at the bottom](docs/screenshots/start-light.png) |
| **The ≡ menu** - in the browser's theme | **Settings** - the same pages as on Windows | **Light theme, green accent, address bar at the bottom** - the start page with your most-used sites |

---

## Highlights

- **Tabs in their own screen.** The tabs button next to the address bar (it shows how many tabs are open) opens every tab as a **tile with a picture of its page**, like Chrome. Tap = switch, **×** or **swipe sideways** = close, **long press** = menu (save, share, duplicate, close others, groups), **long press and move** = sort, **drag onto another tile and hold** = tab group. Normal and incognito tabs are two pages of that screen. Long press the tabs button for a new tab, a new incognito tab or to close the tab.
- **Bookmarks in ≡ -> Bookmarks**: their own popup with folders and site icons. Long press an item to open it in a new or incognito tab, rename or delete it; drag to sort. ☆ in the address bar saves the page. (Settings -> Layout can also show them as a bar.)
- **Ad and tracker blocker built in** - EasyList, EasyPrivacy, uBlock filters and quick fixes, the cookie-banner list and your own rules; ads that still get through on YouTube are skipped. (uBlock scriptlets and procedural rules are not supported.)
- **Cookie popups handled for you** - "Accept all" is clicked automatically (can be turned off).
- **Saved passwords** - offered after you sign in and filled in next time; encrypted with a key that never leaves the phone. Showing, copying and exporting them asks for your fingerprint, face or screen lock. Import and export `.csv`.
- **Tab groups**, **incognito tabs** (their own cookie store, deleted when the last one closes), **sleeping tabs** (background tabs are unloaded after a while), **crash recovery** (open tabs and groups come back).
- **Address bar at the top or the bottom** (Settings -> Layout). Back is the phone's back gesture; Forward and Reload are in ≡ (wider screens show the buttons).
- **Your look** - darker / dark / light / lighter theme, a tint over the whole interface, any accent colour (or the phone's own), every interface colour, round or squircle corners, five icon styles, interface scale.
- Long press a link or image: open in new / background / incognito tab, copy, share, download.
- History (with the most-used sites on the start page), downloads with a download button that fills as files download, find in page, share, desktop site, text size, print, full screen.
- Backup and restore, bookmark import from an exported `.html` file, default browser, updates from GitHub with **What's new**.
- **Private** - no account, no telemetry, no analytics.
- **Hackable** - files in `Android/data/com.suppa.browser/files/scripts` replace the built-in ones (Settings -> Update and files -> Copy files); the ≡ button becomes **Update ≡** when they change.

Not available: Chrome extensions (Android's WebView has no extension support).

## Install

**Requirements:** Android 10 or newer with an up-to-date Android System WebView.

Get `Suppa-<version>-android.apk` from the [Releases](../../releases) page and open it on the phone (Android asks once to allow installing apps from your browser or file manager).

## Build it yourself

Double-click **`build.bat`** (Windows). It installs what is missing into `%LOCALAPPDATA%\SuppaAndroidTools` (Java 17, the Android SDK, Gradle; no administrator rights), creates your own signing key once in `%LOCALAPPDATA%\SuppaBrowser-android` (keep it: Android only installs an update over Suppa when it is signed with the same key) and builds `dist\Suppa-<version>-android.apk`. The version is in `version.txt`.

## Code layout

| Path | What it is |
|---|---|
| `shared/` | The interface shared with Suppa for Windows and Linux (`ui.html`, `ui.css`, `ui.js`, `menu.html`, `settings.html`, `history.html`, `downloads.html`, `newtab.html`, `cookies.js`, `youtube.js`) |
| `scripts/` | The phone parts: `mobile.css` / `mobile.js` (tabs button, find in page, loading line), `tabs.html` (the tabs screen), `page.js` (runs on web pages: passwords, blob downloads, ad hiding) |
| `app/src/main/java/com/suppa/browser/` | The host: `MainActivity` (window, back, files), `Tabs` (tabs, groups, session, thumbnails), `Bar`, `Popup` / `Menus` (menus and dialogs), `Switcher` (tabs screen), `Saved` (bookmarks), `AdBlock`, `Content` (page scripts), `Passwords`, `History`, `Downloads`, `Updater`, `Backup`, `Prefs` (settings.ini), `Bridge` (Suppa's own pages and their messages) |
| `build.bat` | Installs the tools and builds the APK |

## License

[MIT](LICENSE)
