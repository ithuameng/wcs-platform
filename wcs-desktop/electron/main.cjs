const { app, BrowserWindow, shell, Menu, ipcMain } = require("electron");
const { autoUpdater } = require("electron-updater");
const path = require("path");
const fs = require("fs");

/**
 * 后端地址解析优先级：
 * 1. 环境变量 WCS_BACKEND_URL
 * 2. exe 同目录 wcs-config.json 的 { "backendUrl": "..." }（免安装绿色版/装机现场直接改）
 * 3. %APPDATA%/wcs-desktop/wcs-config.json
 * 4. 默认 http://localhost:8888
 */
function readBackendUrl() {
  if (process.env.WCS_BACKEND_URL) return process.env.WCS_BACKEND_URL;
  const candidates = [];
  try {
    if (app.isPackaged) {
      candidates.push(path.join(path.dirname(app.getPath("exe")), "wcs-config.json"));
    }
    candidates.push(path.join(app.getPath("userData"), "wcs-config.json"));
  } catch {
    // app 未就绪时忽略文件查找
  }
  for (const p of candidates) {
    try {
      const data = JSON.parse(fs.readFileSync(p, "utf8"));
      if (data && typeof data.backendUrl === "string" && data.backendUrl) {
        return data.backendUrl;
      }
    } catch {
      // 文件不存在或格式非法，跳过
    }
  }
  return "http://localhost:8888";
}

const backendUrl = readBackendUrl();

// ==================== 桌面端自动更新（electron-updater） ====================

autoUpdater.autoDownload = false;
autoUpdater.autoInstallOnAppQuit = false;
autoUpdater.disableWebInstaller = true;

/**
 * 新版本安装目录直接覆盖当前运行目录：
 * - 安装版：exe 所在目录
 * - 绿色便携版（portable）：PORTABLE_EXECUTABLE_DIR 为 portable exe 所在目录
 *   （portable 运行时 app.getPath("exe") 指向临时解压目录，不能用）
 */
function currentInstallDirectory() {
  if (process.env.PORTABLE_EXECUTABLE_DIR) return process.env.PORTABLE_EXECUTABLE_DIR;
  try {
    return path.dirname(app.getPath("exe"));
  } catch {
    return "";
  }
}

if (app.isPackaged) {
  const installDir = currentInstallDirectory();
  if (installDir) {
    autoUpdater.installDirectory = installDir;
  }
}

function updateFeedUrl() {
  try {
    const u = new URL(backendUrl);
    return `${u.protocol}//${u.host}/desktop-updates`;
  } catch {
    return "http://localhost:8888/desktop-updates";
  }
}

function normalizeReleaseNotes(notes) {
  if (!notes) return "";
  const clean = (s) => String(s || "").replace(/<[^>]+>/g, "").trim();
  if (Array.isArray(notes)) {
    return notes
      .map((n) => [n && n.version ? `v${n.version}` : "", clean(n && n.note)].filter(Boolean).join("\n"))
      .filter(Boolean)
      .join("\n\n");
  }
  return clean(notes);
}

function sendUpdateEvent(type, payload = {}) {
  for (const win of BrowserWindow.getAllWindows()) {
    if (!win.isDestroyed()) {
      win.webContents.send("wcs:update-event", { type, ...payload });
    }
  }
}

autoUpdater.on("checking-for-update", () => sendUpdateEvent("checking"));
autoUpdater.on("update-available", (info) => {
  sendUpdateEvent("available", {
    version: info && info.version ? info.version : "",
    releaseNotes: normalizeReleaseNotes(info && info.releaseNotes),
    releaseDate: info && info.releaseDate ? info.releaseDate : "",
  });
});
autoUpdater.on("update-not-available", () => sendUpdateEvent("not-available"));
autoUpdater.on("download-progress", (p) => {
  sendUpdateEvent("progress", {
    percent: p && typeof p.percent === "number" ? p.percent : 0,
    transferred: p ? p.transferred : 0,
    total: p ? p.total : 0,
    bytesPerSecond: p ? p.bytesPerSecond : 0,
  });
});
autoUpdater.on("update-downloaded", (info) => {
  sendUpdateEvent("downloaded", { version: info && info.version ? info.version : "" });
});
autoUpdater.on("error", (err) => {
  sendUpdateEvent("error", { message: (err && err.message) || String(err) });
});

ipcMain.handle("wcs:update-get-version", () => app.getVersion());

ipcMain.handle("wcs:update-get-release-notes", () => {
  const candidates = [];
  if (app.isPackaged) {
    candidates.push(path.join(process.resourcesPath, "release-notes.md"));
  }
  candidates.push(path.join(__dirname, "..", "build", "release-notes.md"));
  for (const p of candidates) {
    try {
      const text = fs.readFileSync(p, "utf8").trim();
      if (text) return text;
    } catch {
      // 文件不存在，继续尝试下一个路径
    }
  }
  return "";
});

ipcMain.handle("wcs:update-check", async () => {
  if (!app.isPackaged) {
    return { ok: false, message: "开发模式不检查更新" };
  }
  try {
    autoUpdater.setFeedURL({ provider: "generic", url: updateFeedUrl() });
    const result = await autoUpdater.checkForUpdates();
    return { ok: true, version: result && result.updateInfo ? result.updateInfo.version : "" };
  } catch (e) {
    return { ok: false, message: (e && e.message) || "检查更新失败" };
  }
});

ipcMain.handle("wcs:update-download", async () => {
  if (!app.isPackaged) {
    return { ok: false, message: "开发模式不支持下载更新" };
  }
  try {
    await autoUpdater.downloadUpdate();
    return { ok: true };
  } catch (e) {
    return { ok: false, message: (e && e.message) || "下载更新失败" };
  }
});

ipcMain.handle("wcs:update-install", () => {
  // 静默安装：不弹安装向导，直接覆盖 currentInstallDirectory() 指向的原目录
  autoUpdater.quitAndInstall(true, true);
  return { ok: true };
});

function createWindow() {
  const win = new BrowserWindow({
    width: 1600,
    height: 900,
    minWidth: 1100,
    minHeight: 700,
    show: false,
    // file:// 源访问 http 后端存在跨域限制，内部运维工具直接关闭同源策略
    webSecurity: false,
    webPreferences: {
      preload: path.join(__dirname, "preload.cjs"),
      contextIsolation: true,
      nodeIntegration: false,
      // 把后端地址透传给 preload（preload 内通过 process.argv 读取）
      additionalArguments: [`--wcs-backend-url=${backendUrl}`],
    },
  });

  win.once("ready-to-show", () => win.show());

  // 外部链接（window.open/_blank）交给系统浏览器
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https?:/i.test(url)) {
      shell.openExternal(url);
      return { action: "deny" };
    }
    return { action: "allow" };
  });

  if (process.env.ELECTRON_DEV_SERVER_URL) {
    // 开发模式：加载 Vite dev server
    win.loadURL(process.env.ELECTRON_DEV_SERVER_URL);
    win.webContents.openDevTools();
  } else {
    win.loadFile(path.join(__dirname, "..", "dist", "index.html"));
  }
}

Menu.setApplicationMenu(null);

app.whenReady().then(() => {
  createWindow();
  app.on("activate", () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on("window-all-closed", () => {
  if (process.platform !== "darwin") app.quit();
});
