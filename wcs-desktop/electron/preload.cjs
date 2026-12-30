const { contextBridge, ipcRenderer } = require("electron");

/**
 * 把主进程解析出的后端地址注入渲染进程。
 * 渲染进程 src/api/http.ts 读取 window.WCS_BACKEND_URL 作为 API 基地址；
 * 运行期也可在 localStorage 写 "wcs-backend" 覆盖（优先级更高）。
 */
const arg = process.argv.find((a) => a.startsWith("--wcs-backend-url="));
const backendUrl = arg ? arg.slice("--wcs-backend-url=".length) : "";

contextBridge.exposeInMainWorld("WCS_BACKEND_URL", backendUrl);
contextBridge.exposeInMainWorld("WCS_DESKTOP", true);
contextBridge.exposeInMainWorld("wcsDesktop", {
  getAutoStart: () => ipcRenderer.invoke("wcs:autostart-get"),
  setAutoStart: (enabled) => ipcRenderer.invoke("wcs:autostart-set", enabled),
  getCloseAction: () => ipcRenderer.invoke("wcs:close-action-get"),
  setCloseAction: (action) => ipcRenderer.invoke("wcs:close-action-set", action),
  setBackendUrl: (url) => ipcRenderer.invoke("wcs:backend-url-set", url),
  getZoom: () => ipcRenderer.invoke("wcs:zoom-get"),
  setZoom: (factor) => ipcRenderer.invoke("wcs:zoom-set", factor),
  resetZoom: () => ipcRenderer.invoke("wcs:zoom-reset"),
  onZoomChanged: (callback) => {
    const listener = (_event, factor) => callback(factor);
    ipcRenderer.on("wcs:zoom-changed", listener);
    return () => ipcRenderer.removeListener("wcs:zoom-changed", listener);
  },
  onClosePrompt: (callback) => {
    const listener = () => callback();
    ipcRenderer.on("wcs:close-prompt", listener);
    return () => ipcRenderer.removeListener("wcs:close-prompt", listener);
  },
  resolveClosePrompt: (payload) => ipcRenderer.invoke("wcs:close-prompt-resolve", payload),
  reloadApp: () => ipcRenderer.invoke("wcs:app-reload"),
  quitApp: () => ipcRenderer.invoke("wcs:app-quit"),
  getCacheInfo: () => ipcRenderer.invoke("wcs:cache-info"),
  clearUpdateCache: () => ipcRenderer.invoke("wcs:cache-clear"),
  trayMenuAction: (action) => ipcRenderer.invoke("wcs:tray-menu-action", action),
});
contextBridge.exposeInMainWorld("wcsUpdater", {
  getVersion: () => ipcRenderer.invoke("wcs:update-get-version"),
  getCurrentReleaseNotes: () => ipcRenderer.invoke("wcs:update-get-release-notes"),
  check: () => ipcRenderer.invoke("wcs:update-check"),
  download: () => ipcRenderer.invoke("wcs:update-download"),
  install: () => ipcRenderer.invoke("wcs:update-install"),
  onEvent: (callback) => {
    const listener = (_event, payload) => callback(payload);
    ipcRenderer.on("wcs:update-event", listener);
    return () => ipcRenderer.removeListener("wcs:update-event", listener);
  },
});
