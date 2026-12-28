import { ref } from "vue";
import { toast } from "@/composables/useToast";

export type UpdateStatus = "idle" | "checking" | "available" | "downloading" | "downloaded" | "error";

interface UpdateEvent {
  type: string;
  version?: string;
  releaseNotes?: string;
  releaseDate?: string;
  percent?: number;
  transferred?: number;
  total?: number;
  bytesPerSecond?: number;
  message?: string;
}

interface UpdaterApi {
  getVersion: () => Promise<string>;
  check: () => Promise<{ ok: boolean; version?: string; message?: string }>;
  download: () => Promise<{ ok: boolean; message?: string }>;
  install: () => Promise<{ ok: boolean; message?: string }>;
  getCurrentReleaseNotes: () => Promise<string>;
  onEvent: (cb: (evt: UpdateEvent) => void) => () => void;
}

const status = ref<UpdateStatus>("idle");
const currentVersion = ref("");
const latestVersion = ref("");
const releaseNotes = ref("");
const progress = ref(0);
const progressKnown = ref(false);
const errorMessage = ref("");
const bannerVisible = ref(false);
const whatsNewOpen = ref(false);
const whatsNewVersion = ref("");
const whatsNewNotes = ref("");

const SEEN_VERSION_KEY = "wcs-seen-version";
let initPromise: Promise<void> | null = null;
let silentCheck = false;
let checkedThisSession = false;
let whatsNewCheckedThisSession = false;
let lastErrorToastAt = 0;

function api(): UpdaterApi | null {
  if (typeof window === "undefined") return null;
  return (window as any).wcsUpdater || null;
}

export function isDesktopClient(): boolean {
  return typeof window !== "undefined" && !!(window as any).WCS_DESKTOP;
}

function notifyError(message: string) {
  const now = Date.now();
  if (now - lastErrorToastAt < 1000) return;
  lastErrorToastAt = now;
  toast("error", message);
}

function handleEvent(evt: UpdateEvent) {
  switch (evt.type) {
    case "checking":
      status.value = "checking";
      break;
    case "available":
      silentCheck = false;
      status.value = "available";
      latestVersion.value = evt.version || "";
      releaseNotes.value = evt.releaseNotes || "";
      progress.value = 0;
      progressKnown.value = false;
      errorMessage.value = "";
      bannerVisible.value = true;
      toast("success", `发现新版本${evt.version ? ` v${evt.version}` : ""}`);
      break;
    case "not-available": {
      const silent = silentCheck;
      silentCheck = false;
      status.value = "idle";
      if (!silent) {
        toast("success", `当前已是最新版本${currentVersion.value ? ` v${currentVersion.value}` : ""}`);
      }
      break;
    }
    case "progress":
      status.value = "downloading";
      progressKnown.value = true;
      progress.value = Math.max(0, Math.min(100, Math.round(evt.percent || 0)));
      break;
    case "downloaded":
      silentCheck = false;
      status.value = "downloaded";
      progress.value = 100;
      progressKnown.value = true;
      errorMessage.value = "";
      bannerVisible.value = true;
      toast("success", "更新包下载完成，点击“重启并更新”完成升级");
      break;
    case "error": {
      const silent = silentCheck;
      silentCheck = false;
      status.value = "error";
      errorMessage.value = evt.message || "更新失败";
      if (!silent) notifyError(errorMessage.value);
      break;
    }
  }
}

function init(): Promise<void> {
  const updater = api();
  if (!updater) return Promise.resolve();
  if (initPromise) return initPromise;
  initPromise = (async () => {
    updater.onEvent(handleEvent);
    try {
      currentVersion.value = await updater.getVersion();
    } catch {
      currentVersion.value = "";
    }
  })();
  return initPromise;
}

async function checkForUpdates(silent = false) {
  const updater = api();
  if (!updater) return;

  if (status.value === "available" || status.value === "downloaded" || status.value === "downloading") {
    if (!silent) bannerVisible.value = true;
    return;
  }
  if (status.value === "checking") return;

  await init();
  silentCheck = silent;
  status.value = "checking";
  errorMessage.value = "";
  const res = await updater.check();
  if (!res || !res.ok) {
    const msg = (res && res.message) || "检查更新失败";
    silentCheck = false;
    const current = status.value as UpdateStatus;
    if (current !== "error") {
      status.value = "error";
      errorMessage.value = msg;
    }
    if (!silent) notifyError(msg);
  }
}

/** 登录后自动检查一次（每个会话最多一次，静默失败） */
async function autoCheckOnce() {
  if (!api() || checkedThisSession) return;
  checkedThisSession = true;
  await checkForUpdates(true);
}

/** 用户菜单“检查更新”：有更新/下载中/已下载则直接显示角落悬浮条，否则立即检查 */
async function manualCheck() {
  if (!api()) return;
  if (status.value === "available" || status.value === "downloaded" || status.value === "downloading") {
    bannerVisible.value = true;
    return;
  }
  if (status.value === "checking") return;
  await checkForUpdates(false);
}

function dismissBanner() {
  bannerVisible.value = false;
}

async function downloadUpdate() {
  const updater = api();
  if (!updater || status.value === "downloading") return;
  status.value = "downloading";
  progress.value = 0;
  progressKnown.value = false;
  errorMessage.value = "";
  bannerVisible.value = true;
  const res = await updater.download();
  if (!res || !res.ok) {
    const msg = (res && res.message) || "下载更新失败";
    const current = status.value as UpdateStatus;
    if (current !== "error") {
      status.value = "error";
      errorMessage.value = msg;
    }
    bannerVisible.value = true;
    notifyError(msg);
  }
}

async function installUpdate() {
  const updater = api();
  if (!updater || status.value !== "downloaded") return;
  try {
    await updater.install();
  } catch (e: any) {
    notifyError(e?.message || "启动安装失败");
  }
}

async function retryUpdate() {
  if (status.value !== "error") return;
  errorMessage.value = "";
  if (latestVersion.value) {
    status.value = "available";
    bannerVisible.value = true;
    await downloadUpdate();
    return;
  }
  status.value = "idle";
  await checkForUpdates(false);
}

/** 新版本升级后首次登录：对比已见版本，弹更新说明（首次安装只记录不弹） */
async function maybeShowWhatsNew() {
  const updater = api();
  if (!updater || whatsNewCheckedThisSession) return;
  whatsNewCheckedThisSession = true;
  await init();

  const ver = currentVersion.value;
  if (!ver) return;

  let seen = "";
  try {
    seen = localStorage.getItem(SEEN_VERSION_KEY) || "";
  } catch {
    seen = "";
  }
  if (!seen) {
    try {
      localStorage.setItem(SEEN_VERSION_KEY, ver);
    } catch {
      // ignore
    }
    return;
  }
  if (seen === ver) return;

  let notes = "";
  try {
    notes = await updater.getCurrentReleaseNotes();
  } catch {
    notes = "";
  }
  if (!notes) {
    try {
      localStorage.setItem(SEEN_VERSION_KEY, ver);
    } catch {
      // ignore
    }
    return;
  }

  whatsNewVersion.value = ver;
  whatsNewNotes.value = notes;
  whatsNewOpen.value = true;
}

function markWhatsNewSeen() {
  whatsNewOpen.value = false;
  const ver = currentVersion.value || whatsNewVersion.value;
  if (ver) {
    try {
      localStorage.setItem(SEEN_VERSION_KEY, ver);
    } catch {
      // ignore
    }
  }
}

export function useDesktopUpdater() {
  return {
    status,
    currentVersion,
    latestVersion,
    releaseNotes,
    progress,
    progressKnown,
    errorMessage,
    bannerVisible,
    whatsNewOpen,
    whatsNewVersion,
    whatsNewNotes,
    init,
    autoCheckOnce,
    manualCheck,
    dismissBanner,
    downloadUpdate,
    installUpdate,
    retryUpdate,
    maybeShowWhatsNew,
    markWhatsNewSeen,
  };
}
