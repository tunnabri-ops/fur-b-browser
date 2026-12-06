'use strict';

// FUR-B Browser for Windows — renderer.
// Tabs are <webview> elements; the home page is native UI in the stage.
// Bookmarks, history and open tabs live in localStorage on this device.

const HOME_URL = 'fur-b://home';
const SEARCH_URL = 'https://www.google.com/search?q=';
const DESKTOP_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 '
  + '(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 FUR-B/1.0';

const $ = (id) => document.getElementById(id);
const els = {};
['tabStrip', 'newTabBtn', 'backBtn', 'forwardBtn', 'reloadBtn', 'homeBtn',
 'addressBar', 'lockIcon', 'starBtn', 'menuBtn', 'progress', 'progressBar',
 'stage', 'overlay', 'toast', 'sideTabs', 'sideBookmarks', 'sideHistory',
 'sideDownloads', 'sideMenu'].forEach((id) => { els[id] = $(id); });

let tabs = [];
let currentIndex = 0;
let nextTabId = 1;
let desktopMode = localStorage.getItem('furb-desktop') === '1';
let adBlockEnabled = localStorage.getItem('furb-adblock') !== '0';
let downloads = [];
let toastTimer = null;

function toast(message) {
  els.toast.textContent = message;
  els.toast.classList.remove('hidden');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => els.toast.classList.add('hidden'), 3200);
}

function normalize(input) {
  const s = String(input || '').trim();
  if (!s) return HOME_URL;
  if (s === HOME_URL) return s;
  if (/^https?:\/\//i.test(s)) return s;
  const looksLikeHost = !s.includes(' ') && s.includes('.')
    && !s.startsWith('.') && !s.endsWith('.');
  if (looksLikeHost) return 'https://' + s;
  return SEARCH_URL + encodeURIComponent(s);
}

function currentTab() {
  return tabs[Math.max(0, Math.min(currentIndex, tabs.length - 1))] || null;
}

// ---------- Storage: bookmarks, history, open tabs ----------

function loadList(key) {
  try {
    const parsed = JSON.parse(localStorage.getItem(key) || '[]');
    return Array.isArray(parsed) ? parsed : [];
  } catch (_) { return []; }
}
function saveList(key, list) {
  try { localStorage.setItem(key, JSON.stringify(list.slice(0, 200))); } catch (_) {}
}
function isBookmarked(url) {
  return loadList('furb-bookmarks').some((item) => item.url === url);
}
function addHistory(title, url) {
  if (!/^https?:\/\//i.test(url)) return;
  const list = loadList('furb-history').filter((item) => item.url !== url);
  list.unshift({ title: title || url, url });
  saveList('furb-history', list);
}
function saveOpenTabs() {
  const urls = tabs.filter((t) => !t.isPrivate).map((t) => (t.isHome ? HOME_URL : t.url));
  try {
    localStorage.setItem('furb-open-tabs', JSON.stringify(urls));
    localStorage.setItem('furb-current-tab', String(currentIndex));
  } catch (_) {}
}

// ---------- Tabs ----------

function createTab(url, isPrivate) {
  const tab = {
    id: nextTabId++,
    url: url || HOME_URL,
    title: 'Home',
    isPrivate: Boolean(isPrivate),
    isHome: !url || url === HOME_URL,
    webview: document.createElement('webview'),
    home: null,
    tabEl: null,
  };
  tab.webview.setAttribute('allowpopups', '');
  tab.webview.setAttribute('partition', tab.isPrivate
    ? 'private-' + tab.id
    : 'persist:furb');
  tab.webview.style.display = 'none';
  els.stage.appendChild(tab.webview);
  tab.home = buildHome(tab);
  els.stage.appendChild(tab.home);
  wireWebview(tab);
  tabs.push(tab);
  renderTabStrip();
  if (!tab.isHome) {
    tab.webview.setAttribute('src', tab.url);
  }
  updateTabVisibility(tab);
  return tab;
}

function showTab(index) {
  if (!tabs.length) return;
  currentIndex = Math.max(0, Math.min(index, tabs.length - 1));
  tabs.forEach((tab, i) => {
    const active = i === currentIndex;
    tab.webview.style.display = active && !tab.isHome ? 'flex' : 'none';
    tab.home.style.display = active && tab.isHome ? 'block' : 'none';
  });
  document.body.classList.toggle('private', Boolean(currentTab() && currentTab().isPrivate));
  renderTabStrip();
  updateChrome();
  saveOpenTabs();
}

function closeTab(index) {
  if (index < 0 || index >= tabs.length) return;
  const [tab] = tabs.splice(index, 1);
  try { tab.webview.stop(); } catch (_) {}
  tab.webview.remove();
  tab.home.remove();
  if (!tabs.length) {
    createTab(HOME_URL, false);
    currentIndex = 0;
  } else if (currentIndex >= tabs.length) {
    currentIndex = tabs.length - 1;
  } else if (index < currentIndex) {
    currentIndex--;
  }
  showTab(currentIndex);
}

function renderTabStrip() {
  els.tabStrip.innerHTML = '';
  tabs.forEach((tab, index) => {
    const el = document.createElement('div');
    el.className = 'tab' + (index === currentIndex ? ' active' : '');
    el.setAttribute('role', 'tab');
    el.title = tab.isHome ? 'Home' : tab.url;

    const title = document.createElement('span');
    title.className = 'tab-title';
    title.textContent = (tab.isPrivate ? 'Private · ' : '') + (tab.title || 'Home');
    el.appendChild(title);

    const close = document.createElement('button');
    close.className = 'tab-close';
    close.type = 'button';
    close.textContent = '×';
    close.title = 'Close tab';
    close.addEventListener('click', (event) => {
      event.stopPropagation();
      closeTab(index);
    });
    el.appendChild(close);

    el.addEventListener('click', () => showTab(index));
    el.addEventListener('auxclick', (event) => {
      if (event.button === 1) closeTab(index);
    });
    tab.tabEl = el;
    els.tabStrip.appendChild(el);
  });
}

function updateTabVisibility(tab) {
  const active = tab === currentTab();
  tab.webview.style.display = active && !tab.isHome ? 'flex' : 'none';
  tab.home.style.display = active && tab.isHome ? 'block' : 'none';
}

function loadInCurrentTab(url) {
  const tab = currentTab();
  if (!tab) return;
  hideOverlay();
  if (url === HOME_URL) {
    tab.isHome = true;
    tab.url = HOME_URL;
    tab.title = 'Home';
    updateTabVisibility(tab);
    renderTabStrip();
    updateChrome();
    saveOpenTabs();
    return;
  }
  tab.isHome = false;
  tab.url = url;
  updateTabVisibility(tab);
  try {
    if (tab.webview.getWebContentsId && tab.webview.src) {
      tab.webview.loadURL(url);
    } else {
      tab.webview.setAttribute('src', url);
    }
  } catch (_) {
    tab.webview.setAttribute('src', url);
  }
  updateChrome();
}

function updateChrome() {
  const tab = currentTab();
  if (!tab) return;
  let canBack = false;
  let canForward = false;
  try {
    canBack = !tab.isHome && tab.webview.canGoBack();
    canForward = !tab.isHome && tab.webview.canGoForward();
  } catch (_) {}
  els.backBtn.disabled = !canBack && tab.isHome;
  els.forwardBtn.disabled = !canForward;
  els.lockIcon.textContent = tab.isHome ? '⌂' : (tab.url.startsWith('https://') ? '🔒' : '⚠');
  els.starBtn.textContent = isBookmarked(tab.url) ? '★' : '☆';
  els.starBtn.classList.toggle('starred', isBookmarked(tab.url));
  if (document.activeElement !== els.addressBar) {
    els.addressBar.value = tab.isHome ? '' : tab.url;
  }
}

function wireWebview(tab) {
  const wv = tab.webview;
  wv.addEventListener('dom-ready', () => {
    if (desktopMode) {
      try { wv.setUserAgent(DESKTOP_UA); } catch (_) {}
    }
  });
  wv.addEventListener('did-start-loading', () => {
    if (tab === currentTab()) {
      els.progress.classList.remove('hidden');
      els.progressBar.style.width = '35%';
      els.reloadBtn.textContent = '×';
    }
  });
  wv.addEventListener('did-stop-loading', () => {
    if (tab === currentTab()) {
      els.progressBar.style.width = '100%';
      setTimeout(() => {
        els.progress.classList.add('hidden');
        els.progressBar.style.width = '0';
      }, 220);
      els.reloadBtn.textContent = '⟳';
      updateChrome();
    }
  });
  const onNavigate = (event) => {
    if (!event.url || event.url === 'about:blank') return;
    tab.url = event.url;
    tab.isHome = false;
    updateTabVisibility(tab);
    if (tab === currentTab()) updateChrome();
    saveOpenTabs();
  };
  wv.addEventListener('did-navigate', onNavigate);
  wv.addEventListener('did-navigate-in-page', onNavigate);
  wv.addEventListener('page-title-updated', (event) => {
    if (event.title) tab.title = event.title;
    renderTabStrip();
    if (!tab.isPrivate && /^https?:\/\//i.test(tab.url)) {
      addHistory(tab.title, tab.url);
    }
  });
  wv.addEventListener('did-finish-load', () => {
    try {
      const title = wv.getTitle();
      if (title) tab.title = title;
      const url = wv.getURL();
      if (url && url !== 'about:blank') tab.url = url;
    } catch (_) {}
    renderTabStrip();
    if (tab === currentTab()) updateChrome();
  });
  wv.addEventListener('new-window', (event) => {
    event.preventDefault();
    if (event.url && /^https?:\/\//i.test(event.url)) {
      createTab(event.url, tab.isPrivate);
      showTab(tabs.length - 1);
    }
  });
  wv.addEventListener('did-fail-load', (event) => {
    if (event.errorCode === -3) return; // aborted, e.g. user pressed stop
    if (tab === currentTab() && event.validatedURL) {
      toast('Could not load this page. Check your connection and try again.');
    }
  });
}

// ---------- Home (speed dial) ----------

function buildHome(tab) {
  const home = document.createElement('div');
  home.className = 'home' + (tab.isPrivate ? ' private' : '');
  home.style.display = 'none';

  const logo = document.createElement('img');
  logo.className = 'home-logo';
  logo.src = 'logo-mark.png';
  logo.alt = 'FUR-B';
  home.appendChild(logo);

  const heading = document.createElement('h1');
  heading.innerHTML = '<b>FUR</b>-B';
  home.appendChild(heading);

  const tagline = document.createElement('p');
  tagline.className = 'tagline';
  tagline.textContent = tab.isPrivate
    ? 'Private browsing. History is not saved.'
    : 'Fast. Private. Beautiful.';
  home.appendChild(tagline);

  const searchWrap = document.createElement('form');
  searchWrap.className = 'home-search';
  const searchInput = document.createElement('input');
  searchInput.type = 'text';
  searchInput.placeholder = 'Search the web';
  searchInput.setAttribute('aria-label', 'Search the web');
  const searchBtn = document.createElement('button');
  searchBtn.type = 'submit';
  searchBtn.textContent = 'Search';
  searchWrap.appendChild(searchInput);
  searchWrap.appendChild(searchBtn);
  searchWrap.addEventListener('submit', (event) => {
    event.preventDefault();
    const value = searchInput.value.trim();
    if (!value) return;
    currentIndex = tabs.indexOf(tab);
    loadInCurrentTab(normalize(value));
    searchInput.value = '';
  });
  home.appendChild(searchWrap);

  const shortcuts = [
    ['▶', 'YouTube', 'https://www.youtube.com'],
    ['f', 'Facebook', 'https://www.facebook.com'],
    ['◉', 'GitHub', 'https://github.com'],
    ['G', 'Google', 'https://www.google.com'],
    ['W', 'Wikipedia', 'https://en.wikipedia.org'],
    ['📺', 'Live TV', 'https://sifur-mail.com'],
    ['📰', 'News', 'https://news.google.com'],
    ['◎', 'Maps', 'https://maps.google.com'],
  ];
  const grid = document.createElement('div');
  grid.className = 'shortcuts';
  shortcuts.forEach(([icon, name, url]) => {
    const tile = document.createElement('button');
    tile.className = 'shortcut';
    tile.type = 'button';
    const iconEl = document.createElement('span');
    iconEl.className = 'icon';
    iconEl.textContent = icon;
    tile.appendChild(iconEl);
    tile.appendChild(document.createTextNode(name));
    tile.addEventListener('click', () => {
      currentIndex = tabs.indexOf(tab);
      loadInCurrentTab(url);
    });
    grid.appendChild(tile);
  });
  home.appendChild(grid);

  const note = document.createElement('p');
  note.className = 'home-note';
  note.textContent = adBlockEnabled
    ? 'Ad and tracker blocking is on.'
    : 'Ad blocking is off. Turn it on in the menu.';
  home.appendChild(note);
  return home;
}

// ---------- Overlay: menu, bookmarks, history, downloads, find ----------

function hideOverlay() {
  els.overlay.classList.add('hidden');
  els.overlay.innerHTML = '';
}

function openSheet(title) {
  els.overlay.innerHTML = '';
  els.overlay.classList.remove('hidden');
  const sheet = document.createElement('div');
  sheet.className = 'sheet';
  const heading = document.createElement('h2');
  heading.textContent = title;
  sheet.appendChild(heading);
  sheet.addEventListener('click', (event) => event.stopPropagation());
  els.overlay.appendChild(sheet);
  return sheet;
}
els.overlay.addEventListener('click', hideOverlay);

function sheetRow(sheet, label, detail, onClick) {
  const row = document.createElement('button');
  row.className = 'sheet-row';
  row.type = 'button';
  row.textContent = label;
  if (detail) {
    const small = document.createElement('small');
    small.textContent = detail;
    row.appendChild(small);
  }
  row.addEventListener('click', () => {
    hideOverlay();
    onClick();
  });
  sheet.appendChild(row);
  return row;
}

function showMenu() {
  const tab = currentTab();
  const sheet = openSheet('FUR-B');
  sheetRow(sheet, 'New Tab', 'Ctrl+T', () => {
    createTab(HOME_URL, false);
    showTab(tabs.length - 1);
  });
  sheetRow(sheet, 'New Private Tab', 'Ctrl+Shift+N · History is not saved', () => {
    createTab(HOME_URL, true);
    showTab(tabs.length - 1);
  });
  sheetRow(sheet, tab && isBookmarked(tab.url) ? 'Remove Bookmark' : 'Add Bookmark',
    'Ctrl+D', toggleBookmark);
  sheetRow(sheet, 'Bookmarks', null, () => showSavedList(true));
  sheetRow(sheet, 'History', 'Ctrl+H', () => showSavedList(false));
  sheetRow(sheet, 'Downloads', null, showDownloads);
  sheetRow(sheet, 'Find in Page', 'Ctrl+F', showFind);
  sheetRow(sheet, 'Copy Page Link', null, copyPageLink);
  sheetRow(sheet, 'Desktop Site: ' + (desktopMode ? 'On' : 'Off'), null, () => {
    desktopMode = !desktopMode;
    localStorage.setItem('furb-desktop', desktopMode ? '1' : '0');
    tabs.forEach((t) => {
      try {
        t.webview.setUserAgent(desktopMode ? DESKTOP_UA : '');
      } catch (_) {}
    });
    const cur = currentTab();
    if (cur && !cur.isHome) cur.webview.reload();
    toast('Desktop site ' + (desktopMode ? 'on' : 'off'));
  });
  sheetRow(sheet, 'Ad Blocking: ' + (adBlockEnabled ? 'On' : 'Off'), null, async () => {
    adBlockEnabled = !adBlockEnabled;
    localStorage.setItem('furb-adblock', adBlockEnabled ? '1' : '0');
    if (window.furbAPI) {
      const result = await window.furbAPI.setAdBlock(adBlockEnabled);
      toast('Ad blocking ' + (adBlockEnabled ? 'on' : 'off')
        + (result && result.blockedCount
          ? ' · ' + result.blockedCount + ' blocked this session' : ''));
    } else {
      toast('Ad blocking ' + (adBlockEnabled ? 'on' : 'off'));
    }
  });
  sheetRow(sheet, 'Clear History', null, () => {
    localStorage.removeItem('furb-history');
    toast('History cleared');
  });
  sheetRow(sheet, 'About FUR-B', 'Version 1.0.0 · Fast. Private. Beautiful.', () => {
    const about = openSheet('About FUR-B');
    const text = document.createElement('p');
    text.className = 'sheet-empty';
    text.textContent = 'Version 1.0.0. A clean, fast browser with tabs, '
      + 'private browsing, bookmarks, history, downloads and built-in ad blocking.';
    about.appendChild(text);
  });
}

function showSavedList(bookmarks) {
  const items = loadList(bookmarks ? 'furb-bookmarks' : 'furb-history');
  const sheet = openSheet(bookmarks ? 'Bookmarks' : 'History');
  if (!items.length) {
    const empty = document.createElement('p');
    empty.className = 'sheet-empty';
    empty.textContent = bookmarks
      ? 'No bookmarks yet. Press Ctrl+D or tap the star to save a page.'
      : 'No history yet.';
    sheet.appendChild(empty);
    return;
  }
  items.forEach((item) => {
    const row = sheetRow(sheet, item.title || item.url, item.url, () => {
      loadInCurrentTab(item.url);
    });
    row.addEventListener('contextmenu', (event) => {
      event.preventDefault();
      const key = bookmarks ? 'furb-bookmarks' : 'furb-history';
      saveList(key, loadList(key).filter((entry) => entry.url !== item.url));
      toast('Removed');
      showSavedList(bookmarks);
    });
  });
  const hint = document.createElement('p');
  hint.className = 'sheet-hint';
  hint.textContent = 'Right-click an item to remove it.';
  sheet.appendChild(hint);
}

function showDownloads() {
  const sheet = openSheet('Downloads');
  if (!downloads.length) {
    const empty = document.createElement('p');
    empty.className = 'sheet-empty';
    empty.textContent = 'No downloads yet in this session. '
      + 'Downloaded files are saved to your Downloads folder.';
    sheet.appendChild(empty);
    return;
  }
  downloads.forEach((item) => {
    sheetRow(sheet, item.fileName, item.state || 'Downloading…', () => {});
  });
}

function showFind() {
  const tab = currentTab();
  if (!tab || tab.isHome) {
    toast('Open a page first');
    return;
  }
  const sheet = openSheet('Find in Page');
  const input = document.createElement('input');
  input.type = 'text';
  input.placeholder = 'Find in page';
  input.style.cssText = 'width:100%;padding:12px 14px;border:1px solid #eaecf0;'
    + 'border-radius:12px;font-size:14px;font-family:inherit;outline:none;margin-bottom:10px';
  sheet.appendChild(input);
  sheetRow(sheet, 'Find Next', null, () => {
    const query = input.value.trim();
    if (query) {
      try { tab.webview.findInPage(query); } catch (_) {}
    }
    // Keep the sheet open for repeated finds.
    showFindKeep(input.value);
  });
  sheetRow(sheet, 'Close', null, () => {
    try { tab.webview.stopFindInPage('clearSelection'); } catch (_) {}
  });
  setTimeout(() => input.focus(), 30);
}
function showFindKeep(value) {
  showFind();
  const input = els.overlay.querySelector('input');
  if (input) {
    input.value = value;
    input.focus();
    input.select();
  }
}

function copyPageLink() {
  const tab = currentTab();
  if (!tab || tab.isHome) {
    toast('Open a page first');
    return;
  }
  const done = () => toast('Page link copied');
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(tab.url).then(done).catch(() => toast(tab.url));
  } else {
    toast(tab.url);
  }
}

function toggleBookmark() {
  const tab = currentTab();
  if (!tab || tab.isHome || !/^https?:\/\//i.test(tab.url)) {
    toast('Open a page first');
    return;
  }
  if (isBookmarked(tab.url)) {
    saveList('furb-bookmarks',
      loadList('furb-bookmarks').filter((item) => item.url !== tab.url));
    toast('Bookmark removed');
  } else {
    const list = loadList('furb-bookmarks');
    list.unshift({ title: tab.title || tab.url, url: tab.url });
    saveList('furb-bookmarks', list);
    toast('Bookmark saved');
  }
  updateChrome();
}

// ---------- Chrome controls ----------

els.newTabBtn.addEventListener('click', () => {
  createTab(HOME_URL, false);
  showTab(tabs.length - 1);
  els.addressBar.focus();
});
els.backBtn.addEventListener('click', () => {
  const tab = currentTab();
  if (tab && !tab.isHome && tab.webview.canGoBack()) tab.webview.goBack();
  else if (tab && !tab.isHome) loadInCurrentTab(HOME_URL);
});
els.forwardBtn.addEventListener('click', () => {
  const tab = currentTab();
  if (tab && tab.webview.canGoForward()) tab.webview.goForward();
});
els.reloadBtn.addEventListener('click', () => {
  const tab = currentTab();
  if (!tab || tab.isHome) return;
  if (els.reloadBtn.textContent === '×') tab.webview.stop();
  else tab.webview.reload();
});
els.homeBtn.addEventListener('click', () => loadInCurrentTab(HOME_URL));
els.starBtn.addEventListener('click', toggleBookmark);
els.menuBtn.addEventListener('click', showMenu);
els.sideMenu.addEventListener('click', showMenu);
els.sideTabs.addEventListener('click', () => {
  createTab(HOME_URL, false);
  showTab(tabs.length - 1);
});
els.sideBookmarks.addEventListener('click', () => showSavedList(true));
els.sideHistory.addEventListener('click', () => showSavedList(false));
els.sideDownloads.addEventListener('click', showDownloads);

els.addressBar.addEventListener('keydown', (event) => {
  if (event.key === 'Enter') {
    const value = els.addressBar.value.trim();
    if (value) loadInCurrentTab(normalize(value));
    els.addressBar.blur();
  } else if (event.key === 'Escape') {
    updateChrome();
    els.addressBar.blur();
  }
});
els.addressBar.addEventListener('focus', () => els.addressBar.select());

document.addEventListener('keydown', (event) => {
  const ctrl = event.ctrlKey || event.metaKey;
  const key = event.key.toLowerCase();
  if (ctrl && key === 't' && !event.shiftKey) {
    event.preventDefault();
    createTab(HOME_URL, false);
    showTab(tabs.length - 1);
    els.addressBar.focus();
  } else if (ctrl && key === 'n' && event.shiftKey) {
    event.preventDefault();
    createTab(HOME_URL, true);
    showTab(tabs.length - 1);
  } else if (ctrl && key === 'w') {
    event.preventDefault();
    closeTab(currentIndex);
  } else if (ctrl && key === 'l') {
    event.preventDefault();
    els.addressBar.focus();
    els.addressBar.select();
  } else if (ctrl && key === 'r') {
    event.preventDefault();
    const tab = currentTab();
    if (tab && !tab.isHome) tab.webview.reload();
  } else if (ctrl && key === 'd') {
    event.preventDefault();
    toggleBookmark();
  } else if (ctrl && key === 'f') {
    event.preventDefault();
    showFind();
  } else if (ctrl && key === 'h') {
    event.preventDefault();
    showSavedList(false);
  } else if (ctrl && key === 'tab') {
    event.preventDefault();
    if (tabs.length > 1) {
      showTab((currentIndex + (event.shiftKey ? tabs.length - 1 : 1)) % tabs.length);
    }
  } else if (event.altKey && event.key === 'ArrowLeft') {
    els.backBtn.click();
  } else if (event.altKey && event.key === 'ArrowRight') {
    els.forwardBtn.click();
  } else if (event.key === 'Escape') {
    hideOverlay();
  }
});

if (window.furbAPI) {
  window.furbAPI.setAdBlock(adBlockEnabled).catch(() => {});
  window.furbAPI.onOpenUrl((url) => {
    createTab(url, false);
    showTab(tabs.length - 1);
  });
  window.furbAPI.onDownloadStarted(({ fileName }) => {
    downloads.unshift({ fileName, state: 'Downloading…' });
    toast('Download started: ' + fileName);
  });
  window.furbAPI.onDownloadDone(({ fileName, state }) => {
    const item = downloads.find((entry) => entry.fileName === fileName);
    if (item) item.state = state === 'completed' ? 'Completed' : state;
    toast(state === 'completed'
      ? 'Download complete: ' + fileName
      : 'Download ' + state + ': ' + fileName);
  });
}

// ---------- Start: restore tabs or open home ----------

(function start() {
  let restored = [];
  try {
    restored = JSON.parse(localStorage.getItem('furb-open-tabs') || '[]');
  } catch (_) { restored = []; }
  if (Array.isArray(restored) && restored.length) {
    restored.slice(0, 20).forEach((url) => createTab(url || HOME_URL, false));
    const savedIndex = parseInt(localStorage.getItem('furb-current-tab') || '0', 10);
    showTab(Number.isFinite(savedIndex) ? savedIndex : 0);
  } else {
    createTab(HOME_URL, false);
    showTab(0);
  }
})();
