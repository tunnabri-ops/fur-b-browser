'use strict';

const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('furbAPI', {
  setAdBlock: (enabled) => ipcRenderer.invoke('set-adblock', enabled),
  getAdBlock: () => ipcRenderer.invoke('get-adblock'),
  openExternal: (url) => ipcRenderer.send('open-external', url),
  onOpenUrl: (callback) => ipcRenderer.on('open-url', (_e, url) => callback(url)),
  onDownloadStarted: (callback) => ipcRenderer.on('download-started', (_e, info) => callback(info)),
  onDownloadDone: (callback) => ipcRenderer.on('download-done', (_e, info) => callback(info)),
  appVersion: () => '1.0.0',
});
