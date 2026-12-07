# FUR-B Browser

Fast. Private. Beautiful.

FUR-B is a clean, smooth web browser with its own identity: deep-green
chrome, green-to-cyan accent, rounded pill address bar and a bottom
toolbar built for one-thumb use on mobile. Everything runs on-device —
no account, no server, no hosting.

## Android (APK first) — v2.6.0

**Browsing**

- Tabs, private tabs (never saved to history), tab groups, tab search,
  swipe the address bar or bottom toolbar to switch tabs, pull-to-refresh
- Split screen: a second resizable pane with its own navigation
- Speed-dial home with shortcuts, live cricket card and your own wallpaper
- Bookmarks, history, Collections (named page lists), downloads,
  find in page, share/copy link, desktop site, fullscreen video, file uploads
- Tabs restore on reopen (private tabs do not)

**Search**

- Unique floating-card suggestions: history, bookmarks, direct address
  and web suggestions as you type
- Brave is the default engine, plus Google, DuckDuckGo, SearXNG
  (three public instances or your own custom instance URL), Bing, Ecosia,
  Mojeek, Qwant, Startpage, Perplexity AI, YouTube, Yandex, Baidu, Yahoo
- Voice search in Bangla or English

**Themes**

- Three original themes — Pulse, River Flow and Orbit — rotating
  automatically, a different design each launch (can be turned off)

**Extensions**

- Built in: Dark Web, Reader Boost, Video Tools, Link Cleaner
- Upload extension files like Chrome/Brave: install `.crx`, `.zip`
  (with `manifest.json`), `.user.js`, `.js` or `.css` files from your
  device, no developer mode needed — large extensions up to 50 MB install, with code stored in app files so they do not lag the browser. Each content script runs only on its own matching pages
  (including `exclude_matches` and `document_start`), popup and
  options pages open full-screen in the app, a
  `chrome.storage`/`runtime`/`tabs` compatibility layer is provided,
  and install shows name, version and permissions first. Tap an extension to enter it — its popup/settings page opens full-screen, a newly installed extension opens right away for setup, and the puzzle button in the bottom toolbar opens extensions like the Chrome/Brave toolbar; popup pages load all their own package files (JS chunks, CSS, fonts, images, wasm) exactly as packaged, with an on-page error message instead of a blank page if something fails
- Add your own custom JS/CSS extensions, install from a URL, or pick
  from the one-tap gallery; enable, disable and delete any of them
- Extensions run once per page, asynchronously, so they do not lag
  or break page loads
- Honest limit: the background/service-worker parts of Chrome
  extensions cannot run inside Android WebView — their content
  scripts (page JS/CSS) do run

**Reading and tools**

- Reader mode (adjustable text size, light/dark, share)
- Dark web toggle, translate page (15 languages, incl. Bangla)
- Save pages offline and read them without internet
- Screenshot to Pictures/FUR-B with share sheet
- Video picture-in-picture
- AI Chat panel (DuckDuckGo AI models, loads duck.ai in-app)
- Developer Tools: page source, page info, JS console, clear cache
- Data Saver and Night Shield

**Privacy and security**

- Built-in ad and tracker blocking with a blocked counter
- Privacy dashboard: totals, clear history/cookies/cache, third-party
  cookie block, HTTPS-only, clear on exit
- Settings: search engine, theme, text size 85–150%, homepage shortcuts,
  gestures, restore tabs and more
- Password Vault: AES-256-GCM encrypted with the Android Keystore,
  on-device only (no sync), password generator, fill and save logins

**Live extras**

- Live Cricket card from a real public scores feed (Bangladesh pinned
  first); if the feed is unreachable it says so — never fake scores
- Price Watch: watch a product page and get alerted on a price drop.
  Checks run when the app opens (there is no server), stated in the UI

Build (no Gradle, uses the shared Android toolchain):

```bash
bash android/build-apk.sh
# Output: FUR-B.apk (debug-signed, installable)
```

## Windows

Same design and features in a Windows desktop build (Electron):
tabs, private tabs, speed-dial home, bookmarks, history, downloads,
find in page, desktop site, ad/tracker blocking, keyboard shortcuts
(Ctrl+T/W/L/R/D/F/H, Ctrl+Tab).

Portable exe v1.0.0 built and verified as a Windows PE executable.
The NSIS Setup installer needs a Windows build machine (or the included
GitHub Actions workflow on windows-latest); it cannot be finished on
Linux without Wine. Source is in `windows/`, workflow in
`windows/.github/workflows/build-exe.yml`.
