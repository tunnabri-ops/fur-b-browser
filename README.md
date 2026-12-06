# FUR-B Browser

**Fast. Private. Beautiful.**

FUR-B is a clean, smooth browser for Android and Windows with its own
identity — not a copy of any existing browser. A different design shows
on each launch: **Pulse**, **River Flow** and **Orbit**, one at a time.

![FUR-B Pulse](docs/preview7.png)

| River Flow | Orbit |
|---|---|
| ![River Flow](docs/preview8.png) | ![Orbit](docs/preview9.png) |

## Download

- Android: [`FUR-B.apk`](FUR-B.apk) in this repository
- Windows: portable build from the `windows/` folder, or the GitHub
  Actions workflow in `windows/.github/workflows/build-exe.yml`

## Features

- Tabs and private tabs, tab search, bookmarks, history, downloads
- Unique floating-card search suggestions: direct address, history,
  bookmarks and live web suggestions
- Search engines: **Brave (default)**, Google, DuckDuckGo, SearXNG
  (three public instances plus your own custom instance), Bing, Ecosia,
  Mojeek, Qwant, Startpage, Perplexity AI, YouTube, Yandex, Baidu, Yahoo
- AI Chat with DuckDuckGo AI models, inside the app, no account needed
- Extensions: built-in Dark Web, Reader Boost, Video Tools and Link
  Cleaner, plus **custom extensions** — add your own JavaScript/CSS,
  add from a URL, or pick from the Extension Gallery. Extensions run
  once per page with error isolation, so they do not lag the browser.
  Chrome `.crx` files cannot run inside Android WebView, so FUR-B
  extensions use JavaScript and CSS.
- Voice search, Data Saver, Night Shield, ad and tracker blocking
- Find in page, share, desktop site, Developer Tools with a JavaScript
  console and page source viewer
- Three rotating themes with clean English UI

No hosting or server is required. Everything runs on the device, using
free public search and AI services.

## Build the Android APK

Requirements: JDK 17 and Android SDK 34 (`aapt2`, `d8`, `zipalign`,
`apksigner`). No Gradle needed.

```bash
bash android/build-apk.sh
```

The script expects the toolchain at `~/workspace/.android-toolchain`
by default; adjust the paths at the top of the script for your machine.

## Build the Windows app

```bash
cd windows
npm install
npm start          # run locally
npm run dist       # build Setup + Portable exe
```

## Custom extensions

Open **Menu → Extensions**:

- **Add Custom Extension** — name, description, JavaScript and/or CSS
- **Add Extension from URL** — load JS/CSS code from a link you trust
- **Extension Gallery** — one-tap sample extensions

Extensions run on every page you open, so only add code you trust.

## License

MIT — see [LICENSE](LICENSE).
