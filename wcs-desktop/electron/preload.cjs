const { contextBridge } = require("electron");

/**
 * 把主进程解析出的后端地址注入渲染进程。
 * 渲染进程 src/api/http.ts 读取 window.WCS_BACKEND_URL 作为 API 基地址；
 * 运行期也可在 localStorage 写 "wcs-backend" 覆盖（优先级更高）。
 */
const arg = process.argv.find((a) => a.startsWith("--wcs-backend-url="));
const backendUrl = arg ? arg.slice("--wcs-backend-url=".length) : "";

contextBridge.exposeInMainWorld("WCS_BACKEND_URL", backendUrl);
