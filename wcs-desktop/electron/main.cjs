const { app, BrowserWindow, shell, Menu, ipcMain, Tray, nativeImage, screen } = require("electron");
const { autoUpdater } = require("electron-updater");
const { spawn } = require("child_process");
const http = require("http");
const https = require("https");
const crypto = require("crypto");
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

// ==================== 关闭主窗口行为偏好 ====================
// ask = 每次关闭弹出询问；tray = 最小化到托盘；quit = 直接退出进程
// 保存在用户数据目录（%APPDATA%/wcs-desktop/wcs-config.json），与 exe 目录配置合并读写
const CLOSE_ACTIONS = ["ask", "tray", "quit"];

function userConfigPath() {
  return path.join(app.getPath("userData"), "wcs-config.json");
}

function readUserConfig() {
  try {
    const data = JSON.parse(fs.readFileSync(userConfigPath(), "utf8"));
    return data && typeof data === "object" ? data : {};
  } catch {
    return {};
  }
}

function writeUserConfig(patch) {
  const p = userConfigPath();
  const next = { ...readUserConfig(), ...patch };
  fs.mkdirSync(path.dirname(p), { recursive: true });
  fs.writeFileSync(p, JSON.stringify(next, null, 2), "utf8");
}

function getCloseAction() {
  const action = readUserConfig().closeAction;
  return CLOSE_ACTIONS.includes(action) ? action : "ask";
}

function setCloseAction(action) {
  if (!CLOSE_ACTIONS.includes(action)) throw new Error("无效的关闭行为");
  writeUserConfig({ closeAction: action });
}

// ==================== 界面缩放 ====================
const ZOOM_MIN = 0.7;
const ZOOM_MAX = 1.5;
const ZOOM_STEP = 0.1;

function clampZoom(factor) {
  const n = Number(factor);
  if (!Number.isFinite(n)) return 1;
  return Math.min(ZOOM_MAX, Math.max(ZOOM_MIN, Math.round(n * 100) / 100));
}

function savedZoomFactor() {
  const z = readUserConfig().zoomFactor;
  return clampZoom(z === undefined ? 1 : z);
}

function applyZoomFactor(factor) {
  const f = clampZoom(factor);
  try {
    if (mainWindow && !mainWindow.isDestroyed()) {
      mainWindow.webContents.setZoomFactor(f);
    }
  } catch {
    // 窗口已销毁忽略
  }
  try {
    writeUserConfig({ zoomFactor: f });
  } catch {
    // 写配置失败不影响本次缩放
  }
  for (const win of BrowserWindow.getAllWindows()) {
    if (!win.isDestroyed()) win.webContents.send("wcs:zoom-changed", f);
  }
  return f;
}

// ==================== 主进程错误日志 & 渲染进程崩溃兜底 ====================

function errorLogPath() {
  return path.join(app.getPath("userData"), "logs", "main-error.log");
}

function logMainError(scope, detail) {
  try {
    const p = errorLogPath();
    fs.mkdirSync(path.dirname(p), { recursive: true });
    const text =
      detail && detail.stack
        ? detail.stack
        : typeof detail === "string"
          ? detail
          : JSON.stringify(detail);
    fs.appendFileSync(p, `[${new Date().toISOString()}] [${scope}] ${text}\n`, "utf8");
  } catch {
    // 日志写入失败不影响主流程
  }
}

process.on("uncaughtException", (err) => {
  logMainError("uncaughtException", err);
});
process.on("unhandledRejection", (reason) => {
  logMainError("unhandledRejection", reason);
});

let crashFallbackActive = false;

function appEntryTarget() {
  if (process.env.ELECTRON_DEV_SERVER_URL) {
    return { type: "url", value: process.env.ELECTRON_DEV_SERVER_URL };
  }
  return { type: "file", value: path.join(__dirname, "..", "dist", "index.html") };
}

function loadAppEntry(win) {
  if (!win || win.isDestroyed()) return;
  crashFallbackActive = false;
  const entry = appEntryTarget();
  if (entry.type === "url") {
    void win.loadURL(entry.value);
  } else {
    void win.loadFile(entry.value);
  }
}

function showCrashFallback(win, reason, detail) {
  if (!win || win.isDestroyed()) return;
  if (crashFallbackActive) return;
  crashFallbackActive = true;
  logMainError("renderer-fallback", `${reason}: ${detail || ""}`);
  try {
    void win.loadFile(path.join(__dirname, "fallback.html"), {
      query: {
        reason: String(reason || "crash"),
        detail: String(detail || "").slice(0, 300),
      },
    });
  } catch (e) {
    crashFallbackActive = false;
    logMainError("showCrashFallback", e);
  }
}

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
  pendingUpdate = resolveUpdateFile(info);
  sendUpdateEvent("available", {
    version: info && info.version ? info.version : "",
    releaseNotes: normalizeReleaseNotes(info && info.releaseNotes),
    releaseDate: info && info.releaseDate ? info.releaseDate : "",
  });
});
autoUpdater.on("update-not-available", () => {
  pendingUpdate = null;
  sendUpdateEvent("not-available");
});
autoUpdater.on("error", (err) => {
  sendUpdateEvent("error", { message: (err && err.message) || String(err) });
});

// ==================== 自定义下载器（更细粒度的进度反馈） ====================
// electron-updater 内置下载每秒才上报一次进度，且差分下载失败会回退整包下载，
// 本机/局域网下载安装包往往不到 1 秒，导致界面只显示 0% 或一直无进度。
// 这里改为自己流式下载安装包，按 50ms 节流上报进度，并校验 sha512 后静默安装。

let pendingUpdate = null;
let downloadedInstaller = null;
let downloading = false;

/** 从 checkForUpdates 的结果中解析安装包地址与校验信息 */
function resolveUpdateFile(info) {
  const files = info && Array.isArray(info.files) ? info.files : [];
  const file = files.find((f) => /\.exe(\?|$)/i.test(String((f && f.url) || ""))) || files[0];
  if (!file || !file.url) return null;
  const base = updateFeedUrl().replace(/\/?$/, "/");
  let url;
  try {
    url = new URL(file.url, base).toString();
  } catch {
    return null;
  }
  return {
    version: info.version || "",
    url,
    sha512: file.sha512 || info.sha512 || "",
    size: Number(file.size) || 0,
  };
}

function openDownloadResponse(urlString, redirectsLeft = 5) {
  return new Promise((resolve, reject) => {
    let urlObj;
    try {
      urlObj = new URL(urlString);
    } catch (e) {
      reject(e);
      return;
    }
    const mod = urlObj.protocol === "https:" ? https : http;
    const req = mod.get(
      urlObj,
      { headers: { "User-Agent": `wcs-desktop/${app.getVersion()}` } },
      (res) => {
        if (
          res.statusCode >= 300 &&
          res.statusCode < 400 &&
          res.headers.location &&
          redirectsLeft > 0
        ) {
          res.resume();
          let nextUrl;
          try {
            nextUrl = new URL(res.headers.location, urlObj).toString();
          } catch (e) {
            reject(e);
            return;
          }
          resolve(openDownloadResponse(nextUrl, redirectsLeft - 1));
          return;
        }
        resolve(res);
      }
    );
    req.on("error", reject);
    req.setTimeout(30000, () => req.destroy(new Error("下载请求超时")));
  });
}

async function downloadUpdateFile(info, filePath, onProgress) {
  const res = await openDownloadResponse(info.url);
  if (res.statusCode !== 200) {
    res.resume();
    throw new Error(`下载更新失败: HTTP ${res.statusCode}`);
  }
  await fs.promises.mkdir(path.dirname(filePath), { recursive: true });
  const tmpPath = `${filePath}.tmp`;
  try {
    await fs.promises.unlink(tmpPath);
  } catch {
    // 临时文件不存在，忽略
  }

  const out = fs.createWriteStream(tmpPath);
  const hash = crypto.createHash("sha512");
  let total = Number(res.headers["content-length"]) || info.size || 0;
  let received = 0;
  let lastEmit = 0;
  const start = Date.now();

  try {
    await new Promise((resolve, reject) => {
      let failed = false;
      const fail = (err) => {
        if (failed) return;
        failed = true;
        try {
          out.destroy();
        } catch {
          // ignore
        }
        reject(err);
      };
      res.on("data", (chunk) => {
        received += chunk.length;
        hash.update(chunk);
        const now = Date.now();
        if (now - lastEmit >= 50) {
          lastEmit = now;
          const elapsed = Math.max(1, now - start) / 1000;
          onProgress({
            percent: total > 0 ? Math.min(99, (received / total) * 100) : 0,
            transferred: received,
            total,
            bytesPerSecond: Math.round(received / elapsed),
          });
        }
      });
      res.on("error", fail);
      out.on("error", fail);
      out.on("finish", resolve);
      res.pipe(out);
    });

    const digest = hash.digest("base64");
    if (info.sha512 && digest !== info.sha512) {
      throw new Error("更新包校验失败（sha512 不匹配）");
    }
    await fs.promises.rename(tmpPath, filePath);
  } catch (e) {
    try {
      await fs.promises.unlink(tmpPath);
    } catch {
      // ignore
    }
    throw e;
  }
  return received;
}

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
    if (result && result.isUpdateAvailable) {
      pendingUpdate = resolveUpdateFile(result.updateInfo);
    } else {
      pendingUpdate = null;
    }
    return { ok: true, version: result && result.updateInfo ? result.updateInfo.version : "" };
  } catch (e) {
    return { ok: false, message: (e && e.message) || "检查更新失败" };
  }
});

ipcMain.handle("wcs:update-download", async () => {
  if (!app.isPackaged) {
    return { ok: false, message: "开发模式不支持下载更新" };
  }
  if (downloading) {
    return { ok: false, message: "正在下载更新" };
  }
  const info = pendingUpdate;
  if (!info) {
    return { ok: false, message: "请先检查更新" };
  }
  downloading = true;
  try {
    const dir = path.join(app.getPath("userData"), "update-cache");
    const fileName = decodeURIComponent(path.basename(new URL(info.url).pathname)) || "update.exe";
    const filePath = path.join(dir, fileName);
    const received = await downloadUpdateFile(info, filePath, (p) => {
      sendUpdateEvent("progress", p);
    });
    downloadedInstaller = filePath;
    sendUpdateEvent("progress", {
      percent: 100,
      transferred: received,
      total: received,
      bytesPerSecond: 0,
    });
    sendUpdateEvent("downloaded", { version: info.version || "" });
    return { ok: true };
  } catch (e) {
    const message = (e && e.message) || "下载更新失败";
    sendUpdateEvent("error", { message });
    return { ok: false, message };
  } finally {
    downloading = false;
  }
});

ipcMain.handle("wcs:update-install", () => {
  if (!downloadedInstaller || !fs.existsSync(downloadedInstaller)) {
    const message = "未找到已下载的更新包，请重新下载";
    sendUpdateEvent("error", { message });
    return { ok: false, message };
  }
  // 静默安装：不弹安装向导，直接覆盖 currentInstallDirectory() 指向的原目录
  const args = ["--updated", "/S", "--force-run"];
  const installDir = currentInstallDirectory();
  if (installDir) {
    args.push(`/D=${installDir}`);
  }
  try {
    const child = spawn(downloadedInstaller, args, { detached: true, stdio: "ignore" });
    child.unref();
    setImmediate(() => app.quit());
    return { ok: true };
  } catch (e) {
    const message = (e && e.message) || "启动安装失败";
    sendUpdateEvent("error", { message });
    return { ok: false, message };
  }
});

// ==================== 下载缓存查看 / 清理 ====================

function updateCacheDir() {
  return path.join(app.getPath("userData"), "update-cache");
}

function dirStats(dir) {
  let size = 0;
  let count = 0;
  try {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const p = path.join(dir, entry.name);
      if (entry.isDirectory()) {
        const sub = dirStats(p);
        size += sub.size;
        count += sub.count;
      } else {
        try {
          size += fs.statSync(p).size;
          count++;
        } catch {
          // 文件可能已被删除，忽略
        }
      }
    }
  } catch {
    // 目录不存在，返回 0
  }
  return { size, count };
}

ipcMain.handle("wcs:cache-info", () => {
  const dir = updateCacheDir();
  const { size, count } = dirStats(dir);
  return { ok: true, dir, size, count };
});

ipcMain.handle("wcs:cache-clear", () => {
  if (downloading) {
    return { ok: false, message: "正在下载更新，暂不能清理缓存" };
  }
  if (downloadedInstaller && fs.existsSync(downloadedInstaller)) {
    return { ok: false, message: "已下载的更新包待安装，请完成安装后再清理缓存" };
  }
  const dir = updateCacheDir();
  try {
    const before = dirStats(dir).size;
    fs.rmSync(dir, { recursive: true, force: true });
    return { ok: true, freed: before };
  } catch (e) {
    return { ok: false, message: (e && e.message) || "清理下载缓存失败" };
  }
});

// ==================== 开机自启 ====================

function getAutoStart() {
  try {
    if (process.platform !== "win32" && process.platform !== "darwin") {
      return { ok: false, enabled: false, message: "当前系统不支持开机自启" };
    }
    const setting = app.getLoginItemSettings();
    return { ok: true, enabled: !!setting.openAtLogin };
  } catch (e) {
    return { ok: false, enabled: false, message: (e && e.message) || "读取开机自启状态失败" };
  }
}

function setAutoStart(enabled) {
  try {
    if (process.platform !== "win32" && process.platform !== "darwin") {
      return { ok: false, enabled: false, message: "当前系统不支持开机自启" };
    }
    const options = { openAtLogin: !!enabled };
    if (process.platform === "win32") {
      const portableExe = process.env.PORTABLE_EXECUTABLE_FILE;
      if (portableExe) {
        // 绿色便携版：注册便携版 exe 本身
        options.path = portableExe;
        options.args = [];
      } else if (!app.isPackaged) {
        // 开发态：注册 electron.exe + 项目路径
        options.path = process.execPath;
        options.args = [app.getAppPath()];
      }
    }
    app.setLoginItemSettings(options);
    return getAutoStart();
  } catch (e) {
    return { ok: false, enabled: false, message: (e && e.message) || "设置开机自启失败" };
  }
}

ipcMain.handle("wcs:autostart-get", () => getAutoStart());
ipcMain.handle("wcs:autostart-set", (_event, enabled) => setAutoStart(enabled));

// ==================== 关闭窗口行为偏好 IPC ====================

ipcMain.handle("wcs:close-action-get", () => {
  try {
    return { ok: true, action: getCloseAction() };
  } catch (e) {
    return { ok: false, action: "ask", message: (e && e.message) || "读取关闭行为失败" };
  }
});

ipcMain.handle("wcs:close-action-set", (_event, action) => {
  try {
    setCloseAction(action);
    return { ok: true, action: getCloseAction() };
  } catch (e) {
    return { ok: false, action: getCloseAction(), message: (e && e.message) || "设置关闭行为失败" };
  }
});

// 后端地址持久化到用户配置（下次启动主进程也能读到，用于更新源等）
ipcMain.handle("wcs:backend-url-set", (_event, url) => {
  try {
    const clean = typeof url === "string" ? url.trim().replace(/\/+$/, "") : "";
    const cfg = readUserConfig();
    if (clean) cfg.backendUrl = clean;
    else delete cfg.backendUrl;
    const p = userConfigPath();
    fs.mkdirSync(path.dirname(p), { recursive: true });
    fs.writeFileSync(p, JSON.stringify(cfg, null, 2), "utf8");
    return { ok: true, backendUrl: clean };
  } catch (e) {
    return { ok: false, message: (e && e.message) || "保存后端地址失败" };
  }
});

// ==================== 界面缩放 IPC ====================

ipcMain.handle("wcs:zoom-get", () => {
  let factor = 1;
  try {
    if (mainWindow && !mainWindow.isDestroyed()) factor = mainWindow.webContents.getZoomFactor();
    else factor = savedZoomFactor();
  } catch {
    factor = savedZoomFactor();
  }
  return { ok: true, factor: clampZoom(factor) };
});

ipcMain.handle("wcs:zoom-set", (_event, factor) => ({
  ok: true,
  factor: applyZoomFactor(factor),
}));

ipcMain.handle("wcs:zoom-reset", () => ({ ok: true, factor: applyZoomFactor(1) }));

// ==================== 崩溃兜底页操作 ====================

ipcMain.handle("wcs:app-reload", () => {
  if (!mainWindow || mainWindow.isDestroyed()) {
    createWindow();
    return { ok: true };
  }
  if (mainWindow.webContents.isDestroyed()) {
    mainWindow.destroy();
    mainWindow = null;
    createWindow();
    return { ok: true };
  }
  loadAppEntry(mainWindow);
  return { ok: true };
});

ipcMain.handle("wcs:app-quit", () => {
  isQuitting = true;
  setImmediate(() => app.quit());
  return { ok: true };
});

/** 渲染进程弹框选择结果：tray = 隐藏到托盘；quit = 退出进程；其他 = 取消保持窗口打开 */
function handleClosePromptResult(result) {
  closePromptOpen = false;
  if (closePromptTimer) {
    clearTimeout(closePromptTimer);
    closePromptTimer = null;
  }
  const action = result && result.action;
  if (action !== "tray" && action !== "quit") return;
  if (result.remember) {
    try {
      setCloseAction(action);
    } catch {
      // 写配置失败不影响本次关闭
    }
  }
  if (action === "quit") {
    isQuitting = true;
    app.quit();
  } else if (mainWindow && !mainWindow.isDestroyed()) {
    mainWindow.hide();
  }
}

ipcMain.handle("wcs:close-prompt-resolve", (_event, result) => {
  handleClosePromptResult(result);
  return { ok: true };
});

// ==================== 托盘常驻 ====================

let mainWindow = null;
let tray = null;
let isQuitting = false;
let closePromptOpen = false;
let closePromptTimer = null;

function showMainWindow() {
  if (!mainWindow || mainWindow.isDestroyed()) {
    createWindow();
    return;
  }
  if (mainWindow.isMinimized()) mainWindow.restore();
  mainWindow.show();
  mainWindow.focus();
}

function toggleMainWindow() {
  if (!mainWindow || mainWindow.isDestroyed()) {
    createWindow();
    return;
  }
  if (mainWindow.isVisible() && mainWindow.isFocused()) {
    mainWindow.hide();
  } else {
    showMainWindow();
  }
}

function trayIconPath() {
  const candidates = [];
  if (app.isPackaged) {
    candidates.push(path.join(process.resourcesPath, "icon.png"));
  }
  candidates.push(path.join(__dirname, "..", "build", "icon.png"));
  return candidates.find((p) => fs.existsSync(p)) || "";
}

function createTray() {
  if (tray) return;
  const iconPath = trayIconPath();
  if (!iconPath) return;
  let image = nativeImage.createFromPath(iconPath);
  if (image.isEmpty()) return;
  image = image.resize({ width: 16, height: 16 });
  try {
    tray = new Tray(image);
  } catch {
    tray = null;
    return;
  }
  tray.setToolTip("智能仓储控制系统");
  tray.on("click", () => toggleMainWindow());
  tray.on("double-click", () => showMainWindow());
  tray.on("right-click", () => showTrayMenu());
}

// ==================== 自定义托盘右键菜单（Linear 风格，替代系统原生菜单） ====================

let trayMenuWindow = null;
const TRAY_MENU_W = 196;
const TRAY_MENU_H = 100;

function closeTrayMenuWindow() {
  const w = trayMenuWindow;
  trayMenuWindow = null;
  if (w && !w.isDestroyed()) {
    try {
      w.destroy();
    } catch {
      // 已销毁忽略
    }
  }
}

function showTrayMenu() {
  if (trayMenuWindow && !trayMenuWindow.isDestroyed()) {
    closeTrayMenuWindow();
  }
  const win = new BrowserWindow({
    width: TRAY_MENU_W,
    height: TRAY_MENU_H,
    frame: false,
    transparent: true,
    backgroundColor: "#00000000",
    resizable: false,
    minimizable: false,
    maximizable: false,
    skipTaskbar: true,
    alwaysOnTop: true,
    show: false,
    hasShadow: false,
    webPreferences: {
      preload: path.join(__dirname, "preload.cjs"),
      contextIsolation: true,
      nodeIntegration: false,
    },
  });
  trayMenuWindow = win;
  win.on("blur", () => {
    if (trayMenuWindow === win) closeTrayMenuWindow();
  });
  win.on("closed", () => {
    if (trayMenuWindow === win) trayMenuWindow = null;
  });
  win.once("ready-to-show", () => {
    if (win.isDestroyed()) return;
    const cursor = screen.getCursorScreenPoint();
    const display = screen.getDisplayNearestPoint(cursor);
    const bounds = display.bounds;
    const pad = 8;
    const cardH = TRAY_MENU_H - pad * 2;

    // 以鼠标为基准：菜单显示在鼠标右上方，卡片左缘/下缘与鼠标保持 2px 间隙
    let x = cursor.x + 2 - pad;
    let y = cursor.y - 2 - cardH - pad;
    // 越界时向屏幕内收拢（按整屏 bounds，允许覆盖到任务栏上方，避免被工作区推远）
    x = Math.max(bounds.x + 4, Math.min(x, bounds.x + bounds.width - TRAY_MENU_W - 4));
    y = Math.max(bounds.y + 4, Math.min(y, bounds.y + bounds.height - TRAY_MENU_H - 4));
    win.setBounds({ x: Math.round(x), y: Math.round(y), width: TRAY_MENU_W, height: TRAY_MENU_H });
    win.show();
    win.focus();
  });
  void win.loadFile(path.join(__dirname, "tray-menu.html"));
}

ipcMain.handle("wcs:tray-menu-action", (_event, action) => {
  closeTrayMenuWindow();
  if (action === "show") {
    showMainWindow();
  } else if (action === "quit") {
    isQuitting = true;
    setImmediate(() => app.quit());
  }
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
  mainWindow = win;

  win.once("ready-to-show", () => win.show());

  // 恢复上次界面缩放，并支持 Ctrl + / - / 0 快捷键缩放（持久化到用户配置）
  win.webContents.on("did-finish-load", () => {
    try {
      win.webContents.setZoomFactor(savedZoomFactor());
    } catch {
      // 窗口已销毁忽略
    }
  });
  win.webContents.on("before-input-event", (event, input) => {
    if (input.type !== "keyDown") return;
    if (!(input.control || input.meta) || input.alt) return;
    const key = input.key;
    const current = win.webContents.getZoomFactor() || 1;
    let next = null;
    if (key === "=" || key === "+") next = current + ZOOM_STEP;
    else if (key === "-" || key === "_") next = current - ZOOM_STEP;
    else if (key === "0") next = 1;
    if (next === null) return;
    event.preventDefault();
    applyZoomFactor(next);
  });

  // 渲染进程崩溃 / 页面加载失败兜底：展示 Linear 风格友好提示页，可一键重载
  win.webContents.on("render-process-gone", (_event, details) => {
    const reason = (details && details.reason) || "unknown";
    const exitCode = details && details.exitCode !== undefined ? details.exitCode : "-";
    logMainError("render-process-gone", `reason=${reason} exitCode=${exitCode}`);
    if (isQuitting || reason === "clean-exit") return;
    showCrashFallback(win, "process-gone", reason);
  });
  win.webContents.on("did-fail-load", (_event, errorCode, errorDescription, validatedURL, isMainFrame) => {
    if (!isMainFrame) return;
    if (errorCode === -3) return; // ERR_ABORTED：导航被新导航取代，属正常
    logMainError("did-fail-load", `${errorCode} ${errorDescription} ${validatedURL || ""}`);
    showCrashFallback(win, "load-failed", `${errorDescription || errorCode}`);
  });
  win.on("unresponsive", () => {
    logMainError("unresponsive", "主窗口无响应");
  });

  // 点击关闭按钮：按偏好最小化到托盘 / 直接退出 / 通知渲染进程弹应用内确认框
  win.on("close", (e) => {
    if (isQuitting || !tray) return;
    const action = getCloseAction();
    if (action === "tray") {
      e.preventDefault();
      win.hide();
      return;
    }
    if (action === "quit") {
      isQuitting = true;
      app.quit();
      return;
    }
    e.preventDefault();
    // 崩溃兜底页激活时渲染进程不可用，直接按最小化到托盘处理，避免无响应
    if (crashFallbackActive) {
      win.hide();
      return;
    }
    if (closePromptOpen) return;
    if (win.isDestroyed() || win.webContents.isDestroyed()) return;
    closePromptOpen = true;
    win.webContents.send("wcs:close-prompt");
    // 兜底：渲染进程异常/尚未加载导致弹框未出现时，60s 后按最小化处理，避免窗口关不掉
    if (closePromptTimer) clearTimeout(closePromptTimer);
    closePromptTimer = setTimeout(() => {
      if (closePromptOpen) handleClosePromptResult({ action: "tray", remember: false });
    }, 60000);
  });

  // 外部链接（window.open/_blank）交给系统浏览器
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https?:/i.test(url)) {
      shell.openExternal(url);
      return { action: "deny" };
    }
    return { action: "allow" };
  });

  // 初始加载入口（开发模式 Vite dev server，打包后加载 dist/index.html）
  loadAppEntry(win);
  if (process.env.ELECTRON_DEV_SERVER_URL) {
    win.webContents.openDevTools();
  }
}

// 单实例锁：重复启动时不再打开新窗口，而是激活已有主窗口
const gotSingleInstanceLock = app.requestSingleInstanceLock();
if (!gotSingleInstanceLock) {
  app.quit();
} else {
  app.on("second-instance", () => {
    showMainWindow();
  });
}

Menu.setApplicationMenu(null);

app.on("before-quit", () => {
  isQuitting = true;
  closeTrayMenuWindow();
});

if (gotSingleInstanceLock) {
  app.whenReady().then(() => {
    createWindow();
    createTray();
    app.on("activate", () => {
      if (BrowserWindow.getAllWindows().length === 0) {
        createWindow();
      } else {
        showMainWindow();
      }
    });
  });
}

app.on("window-all-closed", () => {
  if (process.platform !== "darwin" && !tray) app.quit();
});
