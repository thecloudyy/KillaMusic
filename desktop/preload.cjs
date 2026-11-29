const { contextBridge, ipcRenderer } = require("electron");
contextBridge.exposeInMainWorld("killa", {
  load: () => ipcRenderer.invoke("load"),
  save: (state) => ipcRenderer.invoke("save", state),
  importAudio: () => ipcRenderer.invoke("import-audio"),
  radioSearch: (query) => ipcRenderer.invoke("radio-search", query),
  musicSearch: (query) => ipcRenderer.invoke("music-search", query),
  musicPlaylist: (query) => ipcRenderer.invoke("music-playlist", query),
  musicResolve: (query) => ipcRenderer.invoke("music-resolve", query),
  musicDownloads: () => ipcRenderer.invoke("music-downloads"),
  musicDownload: (query) => ipcRenderer.invoke("music-download", query),
  cancelDownload: (query) => ipcRenderer.invoke("music-download-cancel", query),
  deleteDownload: (query) => ipcRenderer.invoke("music-download-delete", query),
  lyrics: (query) => ipcRenderer.invoke("lyrics", query),
  importPlaylist: () => ipcRenderer.invoke("playlist-import-file"),
  integrationStatus: () => ipcRenderer.invoke("integration-status"),
  saveIntegration: (query) => ipcRenderer.invoke("integration-save", query),
  scrobble: (query) => ipcRenderer.invoke("scrobble", query),
  exportBackup: (state) => ipcRenderer.invoke("backup-export", state),
  importBackup: () => ipcRenderer.invoke("backup-import"),
  branding: (name) => ipcRenderer.invoke("branding", name),
  onMenu: (callback) =>
    ipcRenderer.on("menu-action", (_event, action) => callback(action)),
});
