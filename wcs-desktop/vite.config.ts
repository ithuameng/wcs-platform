import { defineConfig } from "vite";
import vue from "@vitejs/plugin-vue";
import { fileURLToPath, URL } from "node:url";

export default defineConfig({
  // 相对路径 base：桌面端（Electron）以 file:// 加载 index.html 时资源必须走相对路径
  base: "./",
  plugins: [vue()],
  resolve: {
    alias: {
      "@": fileURLToPath(new URL("./src", import.meta.url)),
    },
  },
  server: {
    host: "0.0.0.0",
    port: 5177,
    // 启动 dev server 后自动打开默认浏览器（已启动中的服务不受影响，仅启动时触发）
    open: true,
    proxy: {
      "/api": {
        target: "http://localhost:8888",
        changeOrigin: true,
      },
      "/actuator": {
        target: "http://localhost:8888",
        changeOrigin: true,
      },
    },
  },
});
