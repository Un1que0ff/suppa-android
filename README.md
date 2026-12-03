<p align="center"><img src="docs/logo.svg" width="128" height="128" alt="AndroidCraft logo"></p>

<h1 align="center">AndroidCraft</h1>

**A small, fast, private web browser for Android phones** - the phone version of [BrowserCraft](https://github.com/Un1que0ff/BrowserCraft), with a built-in ad blocker, tab groups, bookmarks and a fully customisable interface.

Written in Kotlin on top of **Android System WebView**, the Chromium engine Chrome uses, so pages render exactly like in Chrome. The interface is the same HTML/CSS/JS as BrowserCraft for Windows and Linux, made for fingers.

*Previously called **Suppa for Android**: renamed to AndroidCraft in version 0.2. Updating keeps everything - your settings, tabs, bookmarks and passwords stay (the app's package name, `com.suppa.browser`, did not change).*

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
- **The page gets the whole screen** - it reaches the bottom edge (behind the gesture line), and the **address bar slides away while you scroll down** and comes back when you scroll up (Settings -> Browsing).
- **Pull down to reload** - at the top of a page, pull down until the circle fills and let go. It stays out of the way of lists, maps and games that use the swipe themselves.
- **Swipe on the address bar** - sideways for the previous / next tab, down (toward the page) for the tabs screen.
- **Suggestions while you type** - open tabs (*Switch to tab*), bookmarks and history as you type, and the **link you copied** when the field is empty. Everything is looked up on the phone; nothing you type is sent anywhere.
- **Links from other apps open reliably** - also links sent with a type, and apps that open links in a "custom tab" (mail, chat and social apps) now send them to AndroidCraft. Back returns to the app the link came from.
- **Reader mode** (≡ -> Reader mode) - the article of a page as clean text in your theme, with a bigger / smaller text and serif / sans buttons ([Readability](https://github.com/mozilla/readability) by Mozilla, Apache-2.0).
- **Secure connections first** - http:// links try https:// first; a site without a secure version asks before it opens, and certificate problems show a warning instead of an empty page.
- **Clean links** - tracking parts of addresses (`utm_...`, `fbclid`, `gclid`...) are removed before a page opens and when you share or copy a link.
- **Cookie popups answered for you** - **only necessary cookies** ("Reject all") by default, or "Accept all" (Settings -> Privacy).
- **Strong passwords** - sign-up forms offer a generated password like `A%$3G&8^ga12Kq7x`; it is saved for the site when you sign up.
- **Site permissions remembered** - camera, microphone and location are asked once per site (Allow / Block / Only this time); Settings -> Browsing lists them. Pop-ups a site opens by itself are blocked, with a one-tap "Always allow on this site".
- **This page** (≡): **Site info** (secure or not, ads, pop-ups, permissions, delete the site's data), **Copy link**, **Add to home screen**, **Save page for offline** (one `.mhtml` file in Downloads), **Open in app**, **Keep this tab awake** (never unloaded).
- **Recently closed** tabs in ≡, **dark websites** (light pages drawn dark in the dark theme) and **zoom on every website** (Settings -> Browsing).
- **Picture in picture** - a full-screen video keeps playing in a small window when you leave the app. Incognito tabs cannot be screenshotted and show no picture in the recent apps (like Chrome).
- **Search selected text** - select text in any app (or a page) and choose *Search in AndroidCraft*.
- **The icon takes your accent colour** - the emblem on a dark-grey-to-black icon is drawn in the accent colour you choose (the nearest of the eight accent colours; it changes when you leave the app).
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

Get `AndroidCraft-<version>-android.apk` from the [Releases](../../releases) page and open it on the phone (Android asks once to allow installing apps from your browser or file manager).

## Build it yourself

Double-click **`build.bat`** (Windows). It installs what is missing into `%LOCALAPPDATA%\SuppaAndroidTools` (Java 17, the Android SDK, Gradle; no administrator rights), creates your own signing key once in `%LOCALAPPDATA%\SuppaBrowser-android` (keep it: Android only installs an update over AndroidCraft when it is signed with the same key) and builds `dist\AndroidCraft-<version>-android.apk`. The version is in `version.txt`.

## Code layout

| Path | What it is |
|---|---|
| `shared/` | The interface shared with BrowserCraft for Windows and Linux (`ui.html`, `ui.css`, `ui.js`, `menu.html`, `settings.html`, `history.html`, `downloads.html`, `newtab.html`, `cookies.js`, `youtube.js`) |
| `scripts/` | The phone parts: `mobile.css` / `mobile.js` (tabs button, find in page, loading line, suggestions, swipes), `tabs.html` (the tabs screen), `page.js` (runs on web pages: passwords, strong passwords, blob downloads, ad hiding), `reader.js` + `readability/` (Reader mode) |
| `app/src/main/java/com/suppa/browser/` | The host: `MainActivity` (window, back, files), `Tabs` (tabs, groups, session, thumbnails), `Bar`, `Popup` / `Menus` (menus and dialogs), `Switcher` (tabs screen), `Saved` (bookmarks), `AdBlock`, `Content` (page scripts), `Passwords`, `History`, `Downloads`, `Updater`, `Backup`, `Prefs` (settings.ini), `Bridge` (AndroidCraft's own pages and their messages), `Gestures` (pull to reload, the bar hiding while scrolling), `Links` (clean links, HTTPS first), `Extras` (Reader mode, This page tools, address suggestions), `Icons` (the icon in the accent colour), `CustomTabs` (links from apps) |
| `build.bat` | Installs the tools and builds the APK |

## License

[MIT](LICENSE)
