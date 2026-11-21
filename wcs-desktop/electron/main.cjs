const { app, BrowserWindow, shell, Menu } = require("electron");
const path = require("path");
const fs = require("fs");

/**
 * 后端地址解析优先级：
 * 1. 环境变量 WCS_BACKEND_URL
 * 2. exe 同目录 wcs-config.json 的 { "backendUrl": "..." }（免安装绿色版/装机现场直接改）
 * 3. %APPDATA%/wcs-desktop/wcs-config.json
 * 4. 默认 http://localhost:12000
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
