'use strict';

// FUR-B Browser for Windows — main process.
// Owns the window, ad/tracker blocking, downloads and external links.
// The browsing UI itself lives in the renderer (tabs are <webview>s).

const { app, BrowserWindow, ipcMain, session, shell } = require('electron');
const path = require('path');

const BLOCKED_HOSTS = [
  'doubleclick.net', 'googlesyndication.com', 'googleadservices.com',
  'adservice.google.com', 'amazon-adsystem.com', 'connect.facebook.net',
  'google-analytics.com', 'googletagmanager.com', 'hotjar.com',
  'scorecardresearch.com', 'quantserve.com', 'adnxs.com', 'criteo.com',
  'taboola.com', 'outbrain.com', 'popads.net', 'propellerads.com',
  'adsterra.com', 'exoclick.com', 'mgid.com', 'revcontent.com',
  'pubmatic.com', 'rubiconproject.com', 'openx.net', 'moatads.com',
];

let adBlockEnabled = true;
let blockedCount = 0;
let mainWindow = null;

function isBlockedHost(hostname) {
  if (!hostname) return false;
  const host = hostname.toLowerCase();
  return BLOCKED_HOSTS.some((b) => host === b || host.endsWith('.' + b));
}

function installAdBlock(sess) {
  sess.webRequest.onBeforeRequest((details, callback) => {
    if (adBlockEnabled) {
      try {
        const url = new URL(details.url);
        if ((url.protocol === 'http:' || url.protocol === 'https:')
            && isBlockedHost(url.hostname)) {
          blockedCount++;
          callback({ cancel: true });
          return;
        }
      } catch (_) { /* malformed URL: let it through */ }
    }
    callback({});
  });
}

function installDownloads(sess) {
  sess.on('will-download', (_event, item) => {
    const fileName = item.getFilename();
    item.on('done', (_e, state) => {
      if (mainWindow && !mainWindow.isDestroyed()) {
        mainWindow.webContents.send('download-done', { fileName, state });
      }
    });
    if (mainWindow && !mainWindow.isDestroyed()) {
      mainWindow.webContents.send('download-started', { fileName });
    }
  });
}

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1280,
    height: 820,
    minWidth: 900,
    minHeight: 600,
    backgroundColor: '#f7f8fa',
    title: 'FUR-B',
    icon: path.join(__dirname, 'icon.ico'),
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: false,
      webviewTag: true,
    },
  });
  mainWindow.loadFile(path.join(__dirname, 'index.html'));

  // Links that try to open a new window from the chrome UI go to tabs
  // in the renderer; anything else is handed to the system.
  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https?:\/\//i.test(url)) {
      mainWindow.webContents.send('open-url', url);
    } else {
      shell.openExternal(url).catch(() => {});
    }
    return { action: 'deny' };
  });
}

ipcMain.handle('set-adblock', (_event, enabled) => {
  adBlockEnabled = Boolean(enabled);
  return { enabled: adBlockEnabled, blockedCount };
});
ipcMain.handle('get-adblock', () => ({ enabled: adBlockEnabled, blockedCount }));
ipcMain.on('open-external', (_event, url) => {
  if (typeof url === 'string' && url) shell.openExternal(url).catch(() => {});
});

app.whenReady().then(() => {
  installAdBlock(session.defaultSession);
  installDownloads(session.defaultSession);
  // Private tabs use in-memory partitions; give each the same blocking.
  app.on('session-created', (sess) => {
    installAdBlock(sess);
    installDownloads(sess);
  });
  createWindow();
  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
