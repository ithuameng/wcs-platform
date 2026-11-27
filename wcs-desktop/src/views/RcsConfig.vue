<script setup lang="ts">
import { ref, computed, onMounted } from "vue";
import {
  Plus, Edit, Trash2, Server, Boxes, Route, RefreshCw, RotateCcw,
  CheckCircle2, XCircle, Wifi, WifiOff, Search, RotateCw, Bot, Copy, ChevronRight, Activity,
  LayoutGrid, AlertTriangle, HelpCircle,
} from "lucide-vue-next";
import Drawer from "@/components/Drawer.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import EmptyState from "@/components/EmptyState.vue";
import { toast } from "@/composables/useToast";
import {
  getRcsOverview, listRcsInstances, saveRcsInstance, deleteRcsInstance, testRcsInstance,
  listVehicleClasses, saveVehicleClass, deleteVehicleClass, reloadRcsConfig,
  listAgvFleet, getRuntimeAgvFleet, saveAgvFleet, deleteAgvFleet, setRcsGlobalEnabled,
} from "@/api/rcsConfig";
import type {
  RcsInstanceConfig, RcsVehicleClassConfig, RcsRoutingItem, RcsRuntimeInstance, RcsAdapterInfo,
  RcsAdapterCapability, AgvFleetItem,
} from "@/api/rcsConfig";

type TabKey = "instances" | "classes" | "fleet" | "routing" | "capability";

const tab = ref<TabKey>("instances");
const loading = ref(false);
const reloading = ref(false);

const instances = ref<RcsInstanceConfig[]>([]);
const classes = ref<RcsVehicleClassConfig[]>([]);
const routing = ref<RcsRoutingItem[]>([]);
const fleetItems = ref<AgvFleetItem[]>([]);
const runtimeFleet = ref<Record<string, string[]>>({});
const runtimeInstances = ref<RcsRuntimeInstance[]>([]);
const adapters = ref<RcsAdapterInfo[]>([]);
const globalEnabled = ref(false);
const search = ref("");
/** 能力矩阵图例浮层开关（仅「能力矩阵」tab 可用） */
const legendOpen = ref(false);
/** 各实例的入站回调地址（相对路径 + 按当前 host 拼好的完整 URL），由后端 /overview 返回 */
const callbackUrls = ref<Record<string, { path: string; url: string | null }>>({});
/** 各实例的取卸货权限申请地址（口径同回调地址，由后端 /overview 返回） */
const permissionUrls = ref<Record<string, { path: string; url: string | null }>>({});

/** 运行期实例 key 集合（标注"已生效/待生效"） */
const runtimeKeys = computed(() => new Set(runtimeInstances.value.map((r) => r.key)));

async function fetchAll() {
  loading.value = true;
  try {
    const [inst, cls, ov, fleet, rf] = await Promise.all([
      listRcsInstances(), listVehicleClasses(), getRcsOverview(), listAgvFleet(), getRuntimeAgvFleet(),
    ]);
    instances.value = inst || [];
    classes.value = cls || [];
    fleetItems.value = fleet || [];
    runtimeFleet.value = rf || {};
    globalEnabled.value = !!ov.globalEnabled;
    runtimeInstances.value = ov.instances || [];
    adapters.value = ov.adapters || [];
    routing.value = ov.routing || [];
    callbackUrls.value = ov.callbackUrls || {};
    permissionUrls.value = ov.permissionUrls || {};
  } catch (e: any) {
    toast("error", e?.message || "加载 RCS 配置失败");
  } finally {
    loading.value = false;
  }
}

/**
 * 配置实例 ≠ 解析实例 = 品类指向了不存在的 RCS 实例，被后端**静默回落 default**。
 *
 * <p>这种回落 `resolvedInstance` 依然非空（等于 default），只判空会显示"路由正常"而漏报，
 * 现场会误以为映射已生效——必须显式识别。</p>
 */
function isFallback(r: RcsRoutingItem) {
  const cfg = (r.configuredInstance || "").trim();
  return !!cfg && cfg !== (r.resolvedInstance || "").trim();
}

const stats = computed(() => {
  const instOn = instances.value.filter((i) => i.enabled !== false).length;
  const clsOn = classes.value.filter((c) => c.enabled !== false).length;
  const fleetOn = fleetItems.value.filter((i) => i.enabled !== false).length;
  const misrouted = routing.value.filter(
    (r) => r.enabled && (!r.resolvedInstance || r.resolvedEnabled === false || isFallback(r))
  ).length;
  return {
    inst: instances.value.length, instOn,
    cls: classes.value.length, clsOn,
    fleet: fleetItems.value.length, fleetOn,
    misrouted,
  };
});

const filteredInstances = computed(() => {
  const s = search.value.trim().toLowerCase();
  if (!s) return instances.value;
  return instances.value.filter(
    (i) => i.instanceKey.toLowerCase().includes(s) || (i.instanceName || "").toLowerCase().includes(s)
  );
});
const filteredClasses = computed(() => {
  const s = search.value.trim().toLowerCase();
  if (!s) return classes.value;
  return classes.value.filter(
    (c) => c.classCode.toLowerCase().includes(s) || (c.className || "").toLowerCase().includes(s)
  );
});
const filteredRouting = computed(() => {
  const s = search.value.trim().toLowerCase();
  if (!s) return routing.value;
  return routing.value.filter(
    (r) => r.classCode.toLowerCase().includes(s) || (r.className || "").toLowerCase().includes(s)
  );
});

const filteredFleet = computed(() => {
  const s = search.value.trim().toLowerCase();
  if (!s) return fleetItems.value;
  return fleetItems.value.filter(
    (i) => i.agvId.toLowerCase().includes(s)
      || i.vehicleClass.toLowerCase().includes(s)
      || (i.agvName || "").toLowerCase().includes(s)
  );
});

const hasData = computed(() => instances.value.length + classes.value.length + fleetItems.value.length > 0);
const hasFilter = computed(() => !!search.value.trim());

function switchTab(t: TabKey) {
  tab.value = t;
  search.value = "";
  legendOpen.value = false;
}

/** 新建实例的默认适配器：优先内置 legacy，其次当前环境首个已注册适配器 */
function defaultAdapter() {
  const builtin = adapters.value.find((a) => a.builtin);
  if (builtin) return builtin.adapter;
  return adapters.value[0]?.adapter || "legacy";
}

/** 当前运行环境是否注册了该适配器标识（未注册会在下发时回落 legacy） */
function adapterRegistered(key?: string | null) {
  // 后端未返回适配器清单（旧版本）：不做未注册告警，避免满屏误报
  if (!adapters.value.length) return true;
  const k = (key || "").trim().toLowerCase() || "legacy";
  return adapters.value.some((a) => a.adapter.toLowerCase() === k);
}

// ===== 适配器能力矩阵（适配器 × 多厂商扩展点）=====
/**
 * 表头分组：把后端目录按「同组连续」折叠成 colspan 段，列与分组全部由数据推导——
 * 后端新增厂商驱动多一行、新增扩展点多一列，前端无需改动。
 */
const capGroups = computed(() => {
  const groups: { group: string; items: RcsAdapterCapability[] }[] = [];
  for (const a of adapters.value) {
    if (!a.capabilities?.length) continue;
    for (const c of a.capabilities) {
      const last = groups[groups.length - 1];
      if (last && last.group === c.group) last.items.push(c);
      else groups.push({ group: c.group, items: [c] });
    }
    break;
  }
  return groups;
});
/** 展平后的扩展点列（顺序即后端目录顺序） */
const capCols = computed(() => capGroups.value.flatMap((g) => g.items));
/** 后端是否返回了能力矩阵（旧版本后端没有，此时不渲染表格） */
const hasCaps = computed(() => capCols.value.length > 0);

/** 某适配器「高风险且未覆写」的项数（0 = 无协议隐患） */
function riskCount(a: RcsAdapterInfo) {
  return (a.silentLegacyRisks || []).length;
}

/**
 * 矩阵行（预计算好的渲染数据）：模板只负责画，所有兜底判断都在这里做完。
 * 过滤沿用顶栏搜索框，命中适配器标识或驱动类名。
 */
const capRows = computed(() => {
  const s = search.value.trim().toLowerCase();
  return adapters.value
    .filter((a) => !s || a.adapter.toLowerCase().includes(s) || (a.driver || "").toLowerCase().includes(s))
    .map((a) => {
      const risk = riskCount(a);
      return {
        adapter: a.adapter,
        driver: a.driver || "—",
        builtin: !!a.builtin,
        enabled: a.enabled !== false,
        riskBad: !a.builtin && risk > 0,
        riskCls: !a.builtin && risk > 0 ? "warn" : "on",
        riskText: a.builtin ? "legacy 基准" : risk > 0 ? `${risk} 项未覆写` : "无隐患",
        riskTitle: a.builtin
          ? "内置 legacy 协议基准：未覆写的扩展点用的就是本协议语义，不算隐患"
          : risk > 0
            ? riskTitle(a)
            : "所有高风险扩展点均已由该适配器自行实现",
        cells: capCols.value.map((c) => {
          const cell = cellOf(a, c.key);
          if (!cell) {
            return { key: c.key, text: "—", cls: "cap-dim", title: "后端未返回该扩展点", overridden: false, bad: false, missing: true };
          }
          return {
            key: c.key,
            text: capText(a, cell),
            cls: capClass(a, cell),
            title: capTitle(cell),
            overridden: cell.overridden,
            bad: !a.builtin && isSilent(a, c.key),
            missing: false,
          };
        }),
      };
    });
});

/** 该适配器在某扩展点上的覆写情况（无矩阵数据返回 undefined） */
function cellOf(a: RcsAdapterInfo, key: string): RcsAdapterCapability | undefined {
  return (a.capabilities || []).find((c) => c.key === key);
}
/** 该扩展点是否属于「高风险且未覆写」——该格即隐患所在 */
function isSilent(a: RcsAdapterInfo, key: string) {
  return (a.silentLegacyRisks || []).includes(key);
}
/** 单元格样式：内置适配器用默认实现就是本协议语义，一律中性色 */
function capClass(a: RcsAdapterInfo, c: RcsAdapterCapability) {
  if (c.overridden) return "cap-ok";
  if (a.builtin) return "cap-dim";
  if (isSilent(a, c.key)) return "cap-bad";
  return c.risk === "MID" ? "cap-mid" : "cap-dim";
}
/** 单元格文案 */
function capText(a: RcsAdapterInfo, c: RcsAdapterCapability) {
  if (c.overridden) return "自实现";
  if (a.builtin) return "继承默认";
  if (isSilent(a, c.key)) return "未覆写";
  return c.risk === "MID" ? "空操作" : "继承默认";
}
/** 单元格悬停说明（覆写情况 + 继承默认的后果） */
function capTitle(c: RcsAdapterCapability) {
  const head = c.overridden
    ? `${c.label}（${c.key}）：本适配器自行实现`
    : `${c.label}（${c.key}）：使用接口默认实现（风险 ${c.risk}）`;
  return `${head}\n${c.hint}`;
}
/** 行首徽章悬停明细：逐条列出高风险未覆写项及其后果 */
function riskTitle(a: RcsAdapterInfo) {
  const parts = (a.silentLegacyRisks || []).map((k) => {
    const c = cellOf(a, k);
    return c ? `· ${c.label}（${k}）：${c.hint}` : `· ${k}`;
  });
  return `以下扩展点未覆写，将静默套用 legacy 内置语义：\n${parts.join("\n")}`;
}
/** 该列是否为分组首列（用于画分组分隔线） */
function isGroupStart(idx: number) {
  return idx === 0 || capCols.value[idx - 1].group !== capCols.value[idx].group;
}

// ===== 实例表单 =====
const instDrawerOpen = ref(false);
const instEdit = ref<RcsInstanceConfig>({} as RcsInstanceConfig);
const instIsNew = ref(false);
const instSaving = ref(false);
const instError = ref("");
const testing = ref(false);
/** 实例抽屉「扩展配置」折叠区展开状态 */
const extOpen = ref(false);

function newInstance() {
  instIsNew.value = true;
  instEdit.value = {
    instanceKey: "", instanceName: "", adapter: defaultAdapter(), ip: "", port: 18888,
    timeoutMs: 3000, addOrderUrl: "/api/robot/order", cancelOrderUrl: "/api/robot/order/cancel",
    callbackPath: "", permissionPath: "", callbackToken: "", resumeUrl: "", pauseUrl: "",
    extraHeaders: "", contentType: "", callbackIpWhitelist: "", callbackResponseBody: "",
    rcsAssign: true, enabled: true, sortNo: 0, remark: "",
  };
  extOpen.value = false;
  instError.value = "";
  instDrawerOpen.value = true;
}

function editInstance(i: RcsInstanceConfig) {
  instIsNew.value = false;
  instEdit.value = { ...i };
  extOpen.value = !!(i.extraHeaders || i.contentType || i.callbackIpWhitelist || i.callbackResponseBody);
  instError.value = "";
  instDrawerOpen.value = true;
}

async function saveInstance() {
  instError.value = "";
  const f = instEdit.value;
  if (!f.instanceKey?.trim()) { instError.value = "实例 key 不能为空"; return; }
  if (!f.ip?.trim()) { instError.value = "RCS 地址不能为空"; return; }
  if (f.port == null || f.port <= 0) { instError.value = "端口无效"; return; }
  instSaving.value = true;
  try {
    const res = await saveRcsInstance(f);
    if (res.success) {
      toast("success", res.message || "保存成功");
      instDrawerOpen.value = false;
      await fetchAll();
    } else { instError.value = res.message || "保存失败"; }
  } catch (e: any) { instError.value = e?.message || "请求失败"; }
  finally { instSaving.value = false; }
}

async function testConnection() {
  const f = instEdit.value;
  if (!f.ip?.trim() || !f.port) { toast("error", "请先填写地址与端口"); return; }
  testing.value = true;
  try {
    const res = await testRcsInstance(f);
    if (res.success) toast("success", res.message || "连接成功");
    else toast("error", res.message || "连接失败");
  } catch (e: any) { toast("error", e?.message || "测试失败"); }
  finally { testing.value = false; }
}

// ===== 列表内一键探活（TCP 端口可达性） =====
/** instanceKey → 探活结果；"probing" 表示进行中。地址已保存的实例无需打开抽屉即可自检 */
const probeState = ref<Record<string, "probing" | { ok: boolean; message: string }>>({});

async function probeInstance(i: RcsInstanceConfig) {
  const key = i.instanceKey;
  probeState.value = { ...probeState.value, [key]: "probing" };
  try {
    const res = await testRcsInstance({ instanceKey: key });
    probeState.value = { ...probeState.value, [key]: { ok: !!res.success, message: res.message || "" } };
    if (res.success) toast("success", res.message || "端口可达");
    else toast("error", res.message || "连接失败");
  } catch (e: any) {
    const message = e?.message || "测试失败";
    probeState.value = { ...probeState.value, [key]: { ok: false, message } };
    toast("error", message);
  }
}
function probingRow(key: string) {
  return probeState.value[key] === "probing";
}
/** 该行已有的探活结果（未测 / 进行中返回 null） */
function probeOf(key: string): { ok: boolean; message: string } | null {
  const s = probeState.value[key];
  return s && s !== "probing" ? s : null;
}

// ===== 品类表单 =====
const clsDrawerOpen = ref(false);
const clsEdit = ref<RcsVehicleClassConfig>({} as RcsVehicleClassConfig);
const clsIsNew = ref(false);
const clsSaving = ref(false);
const clsError = ref("");

/** 可选实例 key（含默认 default） */
const instanceKeyOptions = computed(() => {
  const keys = instances.value.map((i) => i.instanceKey);
  if (!keys.includes("default")) keys.unshift("default");
  return keys;
});

function newClass() {
  clsIsNew.value = true;
  clsEdit.value = {
    classCode: "", className: "", robotTag: "", rcsInstance: "default",
    areaLimit: "", enabled: true, sortNo: 0, remark: "",
  };
  clsError.value = "";
  clsDrawerOpen.value = true;
}

function editClass(c: RcsVehicleClassConfig) {
  clsIsNew.value = false;
  clsEdit.value = { ...c, rcsInstance: c.rcsInstance || "default" };
  clsError.value = "";
  clsDrawerOpen.value = true;
}

async function saveClass() {
  clsError.value = "";
  const f = clsEdit.value;
  if (!f.classCode?.trim()) { clsError.value = "品类编码不能为空"; return; }
  clsSaving.value = true;
  try {
    const res = await saveVehicleClass(f);
    if (res.success) {
      toast("success", res.message || "保存成功");
      clsDrawerOpen.value = false;
      await fetchAll();
    } else { clsError.value = res.message || "保存失败"; }
  } catch (e: any) { clsError.value = e?.message || "请求失败"; }
  finally { clsSaving.value = false; }
}

// ===== AGV 车队表单 =====
const fleetDrawerOpen = ref(false);
const fleetEdit = ref<AgvFleetItem>({} as AgvFleetItem);
const fleetIsNew = ref(false);
const fleetSaving = ref(false);
const fleetError = ref("");

/** 可选品类：常见默认 + 已配置品类 + 车辆品类表 */
const fleetClassOptions = computed(() => {
  const set = new Set<string>(["LATENT", "CARRY"]);
  classes.value.forEach((c) => { if (c.classCode) set.add(c.classCode.toUpperCase()); });
  fleetItems.value.forEach((i) => { if (i.vehicleClass) set.add(i.vehicleClass.toUpperCase()); });
  return [...set];
});

function newFleet() {
  fleetIsNew.value = true;
  fleetEdit.value = {
    agvId: "", vehicleClass: "LATENT", agvName: "", enabled: true, sortNo: 0, remark: "",
  };
  fleetError.value = "";
  fleetDrawerOpen.value = true;
}

function editFleet(i: AgvFleetItem) {
  fleetIsNew.value = false;
  fleetEdit.value = { ...i };
  fleetError.value = "";
  fleetDrawerOpen.value = true;
}

async function saveFleet() {
  fleetError.value = "";
  const f = fleetEdit.value;
  if (!f.agvId?.trim()) { fleetError.value = "AGV 编号不能为空"; return; }
  if (!f.vehicleClass?.trim()) { fleetError.value = "车辆品类不能为空"; return; }
  fleetSaving.value = true;
  try {
    const res = await saveAgvFleet(f);
    if (res.success) {
      toast("success", res.message || "保存成功");
      fleetDrawerOpen.value = false;
      await fetchAll();
    } else { fleetError.value = res.message || "保存失败"; }
  } catch (e: any) { fleetError.value = e?.message || "请求失败"; }
  finally { fleetSaving.value = false; }
}

// ===== 删除 =====
const delKind = ref<"instance" | "class" | "fleet">("instance");
const delKey = ref<string | number>("");
const delName = ref("");
const confirmOpen = ref(false);
const deleting = ref(false);

function confirmDeleteInstance(i: RcsInstanceConfig) {
  delKind.value = "instance";
  delKey.value = i.instanceKey;
  delName.value = i.instanceName || i.instanceKey;
  confirmOpen.value = true;
}
function confirmDeleteClass(c: RcsVehicleClassConfig) {
  delKind.value = "class";
  delKey.value = c.classCode;
  delName.value = c.className || c.classCode;
  confirmOpen.value = true;
}
function confirmDeleteFleet(i: AgvFleetItem) {
  delKind.value = "fleet";
  delKey.value = i.id as number;
  delName.value = i.agvId;
  confirmOpen.value = true;
}

async function handleDelete() {
  deleting.value = true;
  try {
    const res = delKind.value === "instance"
      ? await deleteRcsInstance(delKey.value as string)
      : delKind.value === "class"
        ? await deleteVehicleClass(delKey.value as string)
        : await deleteAgvFleet(delKey.value as number);
    if (res.success) {
      toast("success", res.message || "已删除");
      confirmOpen.value = false;
      await fetchAll();
    } else { toast("error", res.message || "删除失败"); }
  } catch (e: any) { toast("error", e?.message || "删除失败"); }
  finally { deleting.value = false; }
}

// ===== 全局总闸 =====
const switchingGlobal = ref(false);
const globalConfirmOpen = ref(false);

/** 打开确认框（样式与项目其他确认框一致） */
function switchGlobal() {
  globalConfirmOpen.value = true;
}

/** 确认后执行切换 */
async function doSwitchGlobal() {
  globalConfirmOpen.value = false;
  const next = !globalEnabled.value;
  switchingGlobal.value = true;
  try {
    const res = await setRcsGlobalEnabled(next);
    if (res.success) {
      globalEnabled.value = !!res.data;
      toast("success", res.message || "已切换");
    } else { toast("error", res.message || "切换失败"); }
  } catch (e: any) { toast("error", e?.message || "切换失败"); }
  finally { switchingGlobal.value = false; }
}

// ===== 重载 =====
async function handleReload() {
  reloading.value = true;
  try {
    const res = await reloadRcsConfig();
    if (res.success) {
      toast("success", res.message || "已重载到内存");
      await fetchAll();
    } else { toast("error", res.message || "重载失败"); }
  } catch (e: any) { toast("error", e?.message || "重载失败"); }
  finally { reloading.value = false; }
}

// ===== 展示辅助 =====
function addr(i: RcsInstanceConfig) {
  return i.ip ? `${i.ip}:${i.port ?? ""}` : "—";
}
/** 实例回调相对路径（后端已生效的，兜底按实例 key 推导） */
function callbackPathOf(key: string) {
  return callbackUrls.value[key]?.path || `/rcs/callback/${key}`;
}
/** 实例回调完整地址（后端按当前 host 拼好；缺失时退化为相对路径） */
function callbackUrlOf(key: string) {
  return callbackUrls.value[key]?.url || callbackPathOf(key);
}
/** 实例取卸货权限申请相对路径（后端已生效的，兜底按实例 key 推导） */
function permissionPathOf(key: string) {
  return permissionUrls.value[key]?.path || `/rcs/permission/${key}`;
}
/** 实例取卸货权限申请完整地址（后端按当前 host 拼好；缺失时退化为相对路径） */
function permissionUrlOf(key: string) {
  return permissionUrls.value[key]?.url || permissionPathOf(key);
}
/** 抽屉内按当前输入的实例 key 预览回调路径 */
const previewCallbackPath = computed(() => {
  const k = (instEdit.value.instanceKey || "").trim();
  return k ? `/rcs/callback/${k}` : "/rcs/callback/{实例Key}";
});
/** 抽屉内按当前输入的实例 key 预览权限申请路径 */
const previewPermissionPath = computed(() => {
  const k = (instEdit.value.instanceKey || "").trim();
  return k ? `/rcs/permission/${k}` : "/rcs/permission/{实例Key}";
});
async function copyCallback(key: string) {
  const url = callbackUrlOf(key);
  try {
    await navigator.clipboard.writeText(url);
    toast("success", `已复制：${url}`);
  } catch {
    toast("error", `复制失败，请手动复制：${url}`);
  }
}
async function copyPermission(key: string) {
  const url = permissionUrlOf(key);
  try {
    await navigator.clipboard.writeText(url);
    toast("success", `已复制：${url}`);
  } catch {
    toast("error", `复制失败，请手动复制：${url}`);
  }
}
function isRuntime(key: string) {
  return runtimeKeys.value.has(key);
}
function routerStatus(r: RcsRoutingItem): { cls: string; text: string } {
  if (!r.enabled) return { cls: "off", text: "品类停用" };
  if (!r.resolvedInstance) return { cls: "warn", text: "未解析" };
  // 映射到不存在的实例 → 后端静默回落 default：必须显式告警，否则看着像"路由正常"
  if (isFallback(r)) return { cls: "warn", text: "已回落 default" };
  if (!r.resolvedEnabled) return { cls: "warn", text: "实例停用" };
  return { cls: "on", text: "路由正常" };
}

onMounted(fetchAll);
</script>

<template>
  <div class="rc-page">
    <!-- ========== 顶部：统计 + 操作 ========== -->
    <div class="head card">
      <div class="stats">
        <button
          class="stat stat-btn"
          :class="globalEnabled ? 's-on' : 's-off'"
          :disabled="switchingGlobal"
          :title="globalEnabled ? '点击关闭：所有实例均不真发 HTTP（立即生效并持久化）' : '点击开启：允许真实下发 HTTP（立即生效并持久化）'"
          @click="switchGlobal"
        >
          <span class="num">{{ switchingGlobal ? "…" : (globalEnabled ? "ON" : "OFF") }}</span>
          <span class="lbl">RCS 全局开关</span>
        </button>
        <div class="stat">
          <span class="num">{{ stats.inst }}</span>
          <span class="lbl">RCS 实例</span>
        </div>
        <div class="stat s-on">
          <span class="num">{{ stats.instOn }}</span>
          <span class="lbl">实例已启用</span>
        </div>
        <div class="stat">
          <span class="num">{{ stats.cls }}</span>
          <span class="lbl">车辆品类</span>
        </div>
        <div class="stat">
          <span class="num">{{ stats.fleet }}</span>
          <span class="lbl">AGV 数量</span>
        </div>
        <div v-if="stats.misrouted" class="stat s-warn">
          <span class="num">{{ stats.misrouted }}</span>
          <span class="lbl">路由异常</span>
        </div>
      </div>

      <div class="filters">
        <div class="tabs">
          <button class="tab" :class="{ on: tab === 'instances' }" @click="switchTab('instances')">
            <Server :size="14" /> RCS 实例
          </button>
          <button class="tab" :class="{ on: tab === 'classes' }" @click="switchTab('classes')">
            <Boxes :size="14" /> 车辆品类
          </button>
          <button class="tab" :class="{ on: tab === 'fleet' }" @click="switchTab('fleet')">
            <Bot :size="14" /> AGV 车队
          </button>
          <button class="tab" :class="{ on: tab === 'routing' }" @click="switchTab('routing')">
            <Route :size="14" /> 路由解析
          </button>
          <button class="tab" :class="{ on: tab === 'capability' }" @click="switchTab('capability')">
            <LayoutGrid :size="14" /> 能力矩阵
          </button>
        </div>
        <div class="search">
          <Search :size="15" />
          <input
            v-model="search"
            class="input"
            :placeholder="tab === 'capability' ? '搜索 适配器 / 驱动类' : '搜索 key / 名称'"
          />
        </div>

        <button v-if="hasFilter" class="btn btn-ghost" @click="search = ''">
          <RotateCcw :size="14" /> 重置
        </button>
        <button class="btn btn-ghost refresh-btn" :disabled="loading" title="仅重新拉取列表（不重载内存）" @click="fetchAll">
          <RefreshCw :size="14" :class="{ spin: loading }" /> 刷新
        </button>
        <button class="btn btn-ghost refresh-btn reload-btn" :disabled="reloading" title="把数据库配置重载到内存，无需重启后端" @click="handleReload">
          <RotateCw :size="14" :class="{ spin: reloading }" /> 重载到内存
        </button>
        <button v-if="tab === 'instances'" class="btn btn-primary" @click="newInstance">
          <Plus :size="14" /> 新建实例
        </button>
        <button v-else-if="tab === 'classes'" class="btn btn-primary" @click="newClass">
          <Plus :size="14" /> 新建品类
        </button>
        <button v-else-if="tab === 'fleet'" class="btn btn-primary" @click="newFleet">
          <Plus :size="14" /> 新增 AGV
        </button>

        <!-- 能力矩阵图例：折叠为按钮，点击展开（同网格视图） -->
        <div v-if="tab === 'capability'" class="legend-wrap">
          <button
            class="legend-btn"
            :class="{ on: legendOpen }"
            @click="legendOpen = !legendOpen"
          >
            <HelpCircle :size="13" /> 图例
          </button>
          <template v-if="legendOpen">
            <div class="legend-mask" @click="legendOpen = false" />
            <div class="legend-pop">
              <div class="legend">
                <span class="lg"><i class="lg-dot ok" />自实现 — 该适配器自己实现了该扩展点</span>
                <span class="lg"><i class="lg-dot bad" />未覆写 — 高风险，会静默套用 legacy 内置语义</span>
                <span class="lg"><i class="lg-dot mid" />空操作 — 默认实现只返回成功、不做任何事</span>
                <span class="lg"><i class="lg-dot dim" />继承默认 — 用接口默认实现（单实例 / 无此语义时正常）</span>
                <span class="lg wide lg-note">
                  表中不含 dispatchTask / cancelTask / isEnabled —— 它们是接口必选方法，
                  由编译器强制实现；扩展点的「默认实现」即 legacy 内置协议语义。
                </span>
              </div>
            </div>
          </template>
        </div>
      </div>
    </div>

    <!-- ========== 表格 ========== -->
    <div class="tbl-wrap">
      <div v-if="loading && !hasData" class="center-msg">
        <div class="spinner" />
        <p>加载中...</p>
      </div>

      <!-- RCS 实例：空状态 -->
      <EmptyState v-else-if="tab === 'instances' && !instances.length" title="暂无 RCS 实例" />
      <EmptyState v-else-if="tab === 'instances' && !filteredInstances.length" title="未找到匹配的实例">
        <button class="btn btn-ghost" @click="search = ''">清除筛选</button>
      </EmptyState>

      <!-- RCS 实例 -->
      <table v-else-if="tab === 'instances'" class="data-tbl">
        <thead>
          <tr>
            <th class="col-key">实例 Key</th>
            <th class="col-name">名称</th>
            <th class="col-addr">地址</th>
            <th class="col-adapter">适配器</th>
            <th class="col-assign">选车模式</th>
            <th class="col-timeout">超时</th>
            <th class="col-callback">回调地址</th>
            <th class="col-permission">权限申请地址</th>
            <th class="col-on">启用</th>
            <th class="col-runtime">内存</th>
            <th class="col-act">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="i in filteredInstances" :key="i.instanceKey" :class="{ off: i.enabled === false }">
            <td class="col-key">
              <code class="kcode">{{ i.instanceKey }}</code>
              <span v-if="i.instanceKey === 'default'" class="default-tag">兜底</span>
            </td>
            <td class="col-name">{{ i.instanceName || "—" }}</td>
            <td class="col-addr">
              <span class="mono">{{ addr(i) }}</span>
              <span
                v-if="probeOf(i.instanceKey)"
                class="probe-badge"
                :class="probeOf(i.instanceKey)?.ok ? 'ok' : 'bad'"
                :title="probeOf(i.instanceKey)?.message"
              >
                <CheckCircle2 v-if="probeOf(i.instanceKey)?.ok" :size="12" />
                <XCircle v-else :size="12" />
              </span>
            </td>
            <td class="col-adapter">
              <span
                class="adapter-badge"
                :class="{ 'adapter-badge-warn': !adapterRegistered(i.adapter) }"
                :title="adapterRegistered(i.adapter) ? '' : '本环境未注册该适配器，下发时将回落 legacy 驱动'"
              >{{ i.adapter || "legacy" }}</span>
            </td>
            <td class="col-assign">
              <span class="mode-badge" :class="i.rcsAssign ? 'rcs' : 'wcs'">
                {{ i.rcsAssign ? "RCS 自主" : "WCS 指定" }}
              </span>
            </td>
            <td class="col-timeout"><span class="mono">{{ i.timeoutMs ?? "—" }} ms</span></td>
            <td class="col-callback">
              <div class="cb-cell">
                <code class="cb-path" :title="callbackUrlOf(i.instanceKey)">{{ callbackPathOf(i.instanceKey) }}</code>
                <button class="ico-btn copy" title="复制完整回调地址" @click="copyCallback(i.instanceKey)">
                  <Copy :size="13" />
                </button>
              </div>
            </td>
            <td class="col-permission">
              <div class="cb-cell">
                <code class="cb-path" :title="permissionUrlOf(i.instanceKey)">{{ permissionPathOf(i.instanceKey) }}</code>
                <button class="ico-btn copy" title="复制完整权限申请地址" @click="copyPermission(i.instanceKey)">
                  <Copy :size="13" />
                </button>
              </div>
            </td>
            <td class="col-on">
              <span class="on-badge" :class="i.enabled !== false ? 'on' : 'off'">
                {{ i.enabled !== false ? "启用" : "禁用" }}
              </span>
            </td>
            <td class="col-runtime">
              <span v-if="isRuntime(i.instanceKey)" class="rt-badge on"><Wifi :size="12" /> 已生效</span>
              <span v-else class="rt-badge off" title="需重载或重启后生效"><WifiOff :size="12" /> 待生效</span>
            </td>
            <td class="col-act">
              <div class="act-row">
                <button
                  class="ico-btn probe"
                  title="连接测试（TCP 探活已保存地址，不发业务请求）"
                  :disabled="probingRow(i.instanceKey)"
                  @click="probeInstance(i)"
                >
                  <Activity :size="14" :class="{ spin: probingRow(i.instanceKey) }" />
                </button>
                <button class="ico-btn edit" title="编辑" @click="editInstance(i)"><Edit :size="14" /></button>
                <button class="ico-btn del" title="删除" :disabled="i.instanceKey === 'default'" @click="confirmDeleteInstance(i)">
                  <Trash2 :size="14" />
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>

      <!-- 车辆品类：空状态 -->
      <EmptyState v-else-if="tab === 'classes' && !classes.length" title="暂无车辆品类" />
      <EmptyState v-else-if="tab === 'classes' && !filteredClasses.length" title="未找到匹配的品类">
        <button class="btn btn-ghost" @click="search = ''">清除筛选</button>
      </EmptyState>

      <!-- 车辆品类 -->
      <table v-else-if="tab === 'classes'" class="data-tbl">
        <thead>
          <tr>
            <th class="col-code">品类编码</th>
            <th class="col-name">品类名称</th>
            <th class="col-tag">机器人标签</th>
            <th class="col-instance">所属实例</th>
            <th class="col-area">区域限制</th>
            <th class="col-on">启用</th>
            <th class="col-act">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="c in filteredClasses" :key="c.classCode" :class="{ off: c.enabled === false }">
            <td class="col-code"><code class="kcode">{{ c.classCode }}</code></td>
            <td class="col-name">{{ c.className || "—" }}</td>
            <td class="col-tag"><span class="mono">{{ c.robotTag || "—" }}</span></td>
            <td class="col-instance"><span class="inst-link">{{ c.rcsInstance || "default" }}</span></td>
            <td class="col-area">{{ c.areaLimit || "—" }}</td>
            <td class="col-on">
              <span class="on-badge" :class="c.enabled !== false ? 'on' : 'off'">
                {{ c.enabled !== false ? "启用" : "禁用" }}
              </span>
            </td>
            <td class="col-act">
              <div class="act-row">
                <button class="ico-btn edit" title="编辑" @click="editClass(c)"><Edit :size="14" /></button>
                <button class="ico-btn del" title="删除" @click="confirmDeleteClass(c)"><Trash2 :size="14" /></button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>

      <!-- AGV 车队：空状态 -->
      <EmptyState v-else-if="tab === 'fleet' && !fleetItems.length" title="暂无 AGV 配置" />
      <EmptyState v-else-if="tab === 'fleet' && !filteredFleet.length" title="未找到匹配的 AGV">
        <button class="btn btn-ghost" @click="search = ''">清除筛选</button>
      </EmptyState>

      <!-- AGV 车队 -->
      <table v-else-if="tab === 'fleet'" class="data-tbl">
        <thead>
          <tr>
            <th class="col-code">AGV 编号</th>
            <th class="col-name">名称</th>
            <th class="col-code">车辆品类</th>
            <th class="col-on">启用</th>
            <th class="col-runtime">内存</th>
            <th class="col-act">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="i in filteredFleet" :key="i.id ?? i.agvId" :class="{ off: i.enabled === false }">
            <td class="col-code"><code class="kcode">{{ i.agvId }}</code></td>
            <td class="col-name">{{ i.agvName || "—" }}</td>
            <td class="col-code"><span class="inst-link">{{ i.vehicleClass }}</span></td>
            <td class="col-on">
              <span class="on-badge" :class="i.enabled !== false ? 'on' : 'off'">
                {{ i.enabled !== false ? "启用" : "禁用" }}
              </span>
            </td>
            <td class="col-runtime">
              <span v-if="runtimeFleet[i.vehicleClass]?.includes(i.agvId)" class="rt-badge on">
                <Wifi :size="12" /> 已生效
              </span>
              <span v-else class="rt-badge off" title="需重载或重启后生效">
                <WifiOff :size="12" /> 待生效
              </span>
            </td>
            <td class="col-act">
              <div class="act-row">
                <button class="ico-btn edit" title="编辑" @click="editFleet(i)"><Edit :size="14" /></button>
                <button class="ico-btn del" title="删除" @click="confirmDeleteFleet(i)"><Trash2 :size="14" /></button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>

      <!-- 路由解析：空状态 -->
      <EmptyState
        v-else-if="tab === 'routing' && !filteredRouting.length && !search"
        title="暂无车辆品类，无法解析路由"
      />
      <EmptyState v-else-if="tab === 'routing' && !filteredRouting.length" title="未找到匹配的路由">
        <button class="btn btn-ghost" @click="search = ''">清除筛选</button>
      </EmptyState>

      <!-- 路由解析 -->
      <table v-else-if="tab === 'routing'" class="data-tbl">
        <thead>
          <tr>
            <th class="col-code">品类编码</th>
            <th class="col-name">品类名称</th>
            <th class="col-tag">机器人标签</th>
            <th class="col-on">品类启用</th>
            <th class="col-instance">配置实例</th>
            <th class="col-instance">解析实例</th>
            <th class="col-assign">选车模式</th>
            <th class="col-status">状态</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="r in filteredRouting" :key="r.classCode">
            <td class="col-code"><code class="kcode">{{ r.classCode }}</code></td>
            <td class="col-name">{{ r.className || "—" }}</td>
            <td class="col-tag"><span class="mono">{{ r.robotTag || "—" }}</span></td>
            <td class="col-on">
              <span class="on-badge" :class="r.enabled ? 'on' : 'off'">{{ r.enabled ? "启用" : "禁用" }}</span>
            </td>
            <td class="col-instance"><span class="dim">{{ r.configuredInstance || "default" }}</span></td>
            <td class="col-instance"><span class="inst-link resolved">{{ r.resolvedInstance || "—" }}</span></td>
            <td class="col-assign">
              <span class="mode-badge" :class="r.resolvedAssign ? 'rcs' : 'wcs'">
                {{ r.resolvedAssign ? "RCS 自主" : "WCS 指定" }}
              </span>
            </td>
            <td class="col-status">
              <span class="rt-badge" :class="routerStatus(r).cls">
                <CheckCircle2 v-if="routerStatus(r).cls === 'on'" :size="12" />
                <XCircle v-else-if="routerStatus(r).cls === 'warn'" :size="12" />
                {{ routerStatus(r).text }}
              </span>
            </td>
          </tr>
        </tbody>
      </table>

      <!-- 能力矩阵：空状态 -->
      <EmptyState v-else-if="tab === 'capability' && !adapters.length" title="未检测到已注册的 AGV 驱动适配器" />
      <EmptyState v-else-if="tab === 'capability' && !capRows.length" title="未找到匹配的适配器">
        <button class="btn btn-ghost" @click="search = ''">清除筛选</button>
      </EmptyState>
      <div v-else-if="tab === 'capability' && !hasCaps" class="center-msg">
        <p>后端未返回适配器能力矩阵（旧版本接口）。</p>
        <p class="dim">请升级后端后重试。</p>
      </div>

      <!-- 能力矩阵：行=适配器，列=AgvDriver 的多厂商扩展点（分组表头） -->
      <table v-else-if="tab === 'capability'" class="data-tbl cap-tbl">
        <thead>
          <tr>
            <th rowspan="2" class="col-key">适配器</th>
            <th rowspan="2" class="col-name">驱动实现</th>
            <th rowspan="2" class="col-on">启用</th>
            <th rowspan="2" class="col-capwarn">协议隐患</th>
            <th v-for="g in capGroups" :key="g.group" :colspan="g.items.length" class="cap-ghead">
              {{ g.group }}
            </th>
          </tr>
          <tr>
            <th
              v-for="(c, ci) in capCols"
              :key="c.key"
              class="col-cap cap-ghead-cap"
              :class="{ 'cap-gsep': isGroupStart(ci), 'cap-high-col': c.risk === 'HIGH' }"
              :title="c.hint"
            >
              <code class="cap-key">{{ c.key }}</code>
              <span class="cap-lbl">{{ c.label }}</span>
            </th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in capRows" :key="row.adapter" :class="{ off: !row.enabled }">
            <td class="col-key">
              <code class="kcode">{{ row.adapter }}</code>
              <span v-if="row.builtin" class="default-tag">内置</span>
            </td>
            <td class="col-name"><span class="mono">{{ row.driver }}</span></td>
            <td class="col-on">
              <span class="on-badge" :class="row.enabled ? 'on' : 'off'">{{ row.enabled ? "启用" : "禁用" }}</span>
            </td>
            <td class="col-capwarn">
              <span class="rt-badge" :class="row.riskCls" :title="row.riskTitle">
                <AlertTriangle v-if="row.riskBad" :size="12" />
                <CheckCircle2 v-else :size="12" />
                {{ row.riskText }}
              </span>
            </td>
            <td
              v-for="(cell, ci) in row.cells"
              :key="cell.key"
              class="col-cap"
              :class="{ 'cap-gsep': isGroupStart(ci) }"
            >
              <span v-if="cell.missing" class="dim">—</span>
              <span v-else class="cap-badge" :class="cell.cls" :title="cell.title">
                <CheckCircle2 v-if="cell.overridden" :size="12" />
                <AlertTriangle v-else-if="cell.bad" :size="12" />
                {{ cell.text }}
              </span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- ========== 实例编辑抽屉 ========== -->
    <Drawer v-model:open="instDrawerOpen" width="520">
      <template #title>
        <div class="drawer-title-wrap">
          <Server :size="18" />
          <span>{{ instIsNew ? "新建 RCS 实例" : "编辑 RCS 实例" }}</span>
        </div>
      </template>
      <div class="form">
        <div class="form-row">
          <label class="fld flex-1">
            <span>实例 Key <em>*</em></span>
            <input v-model="instEdit.instanceKey" class="inp" placeholder="如 default / rcs-01" :disabled="!instIsNew" />
            <small class="fld-tip">路由用的唯一键，default 为兜底实例</small>
          </label>
          <label class="fld flex-1">
            <span>实例名称</span>
            <input v-model="instEdit.instanceName" class="inp" placeholder="如 一号 RCS" />
          </label>
        </div>

        <div class="form-row">
          <label class="fld flex-1">
            <span>适配器</span>
            <select v-model="instEdit.adapter" class="inp">
              <option v-for="a in adapters" :key="a.adapter" :value="a.adapter">
                {{ a.adapter }}{{ a.builtin ? "（内置 HTTP 老协议）" : "（" + a.driver + "）" }}{{ a.enabled ? "" : " · 未启用" }}
              </option>
              <option v-if="!adapters.length" value="legacy">legacy（内置 HTTP 老协议）</option>
              <option v-if="instEdit.adapter && !adapterRegistered(instEdit.adapter)" :value="instEdit.adapter">
                {{ instEdit.adapter }}（本环境未注册，将回落 legacy）
              </option>
            </select>
            <small class="fld-tip">协议由后端驱动实现，新增厂商驱动后自动出现在此列表</small>
          </label>
          <label class="fld flex-1">
            <span>超时（ms）</span>
            <input v-model.number="instEdit.timeoutMs" class="inp" type="number" placeholder="3000" />
          </label>
        </div>

        <div class="form-row">
          <label class="fld flex-1">
            <span>RCS 地址 <em>*</em></span>
            <input v-model="instEdit.ip" class="inp" placeholder="如 127.0.0.1" />
          </label>
          <label class="fld flex-1">
            <span>端口 <em>*</em></span>
            <input v-model.number="instEdit.port" class="inp" type="number" placeholder="18888" />
          </label>
        </div>

        <label class="fld">
          <span>下单接口 URL</span>
          <input v-model="instEdit.addOrderUrl" class="inp mono-inp" placeholder="/api/robot/order" />
        </label>
        <label class="fld">
          <span>取消接口 URL</span>
          <input v-model="instEdit.cancelOrderUrl" class="inp mono-inp" placeholder="/api/robot/order/cancel" />
        </label>
        <label class="fld">
          <span>回调路径</span>
          <input
            v-model="instEdit.callbackPath"
            class="inp mono-inp"
            :placeholder="previewCallbackPath"
          />
          <small class="fld-tip">
            留空即使用 <code>{{ previewCallbackPath }}</code>（按实例 key 定位厂商驱动）。
            注意<b>不带 <code>/api</code> 前缀</b>——/api 仅是前端与配置接口前缀，RCS 直连后端，照抄带 /api 的地址会 404。
          </small>
        </label>
        <label class="fld">
          <span>权限申请路径</span>
          <input
            v-model="instEdit.permissionPath"
            class="inp mono-inp"
            :placeholder="previewPermissionPath"
          />
          <small class="fld-tip">
            留空即使用 <code>{{ previewPermissionPath }}</code>（按实例 key 定位厂商驱动）。
            RCS 取/卸货前申请权限时上报的地址，同样<b>不带 <code>/api</code> 前缀</b>。
          </small>
        </label>
        <label class="fld">
          <span>回调校验令牌</span>
          <input v-model="instEdit.callbackToken" class="inp mono-inp" placeholder="留空=不校验来源" />
          <small class="fld-tip">
            非空时入站回调必须携带匹配值（Header <code>X-RCS-Token</code> 或 Query <code>token</code>），否则拒绝；生产环境建议配置
          </small>
        </label>
        <label class="fld">
          <span>恢复接收任务 URL</span>
          <input v-model="instEdit.resumeUrl" class="inp mono-inp" placeholder="/api/robot/receive/resume" />
          <small class="fld-tip">出站；WCS 下发前与任务收口时调用，解除该车「暂停接收」。留空表示无需接收控制</small>
        </label>
        <label class="fld">
          <span>暂停接收任务 URL</span>
          <input v-model="instEdit.pauseUrl" class="inp mono-inp" placeholder="/api/robot/receive/pause" />
          <small class="fld-tip">出站；下发成功后调用，阻止 RCS 对该车触发后台任务（充电/回库）。留空表示无需接收控制</small>
        </label>

        <div class="ext-block">
          <div class="ext-head" @click="extOpen = !extOpen">
            <ChevronRight :size="14" class="ext-arrow" :class="{ rot: extOpen }" />
            <span>扩展配置</span>
            <span class="ext-badge" v-if="instEdit.extraHeaders || instEdit.contentType || instEdit.callbackIpWhitelist || instEdit.callbackResponseBody">已配置</span>
            <span class="ext-sub">出站请求头 / Content-Type / 入站来源与应答</span>
          </div>
          <div v-show="extOpen" class="ext-body">
            <label class="fld">
              <span>出站自定义请求头</span>
              <textarea v-model="instEdit.extraHeaders" class="inp ta mono-inp" rows="3"
                placeholder="每行一条，例如：&#10;Authorization: Bearer xxxx&#10;X-Tenant-Id: zjg"></textarea>
              <small class="fld-tip">每行 <code>key: value</code>；空行与 <code>#</code> 注释忽略；同名默认头会被覆盖</small>
            </label>
            <label class="fld">
              <span>出站 Content-Type</span>
              <input v-model="instEdit.contentType" class="inp mono-inp" placeholder="留空=application/json;charset=UTF-8" />
              <small class="fld-tip">不含 charset 时自动补 UTF-8（如填 <code>text/plain</code>）</small>
            </label>
            <label class="fld">
              <span>入站来源 IP 白名单</span>
              <input v-model="instEdit.callbackIpWhitelist" class="inp mono-inp" placeholder="如 192.168.1.10,192.168.1.*" />
              <small class="fld-tip">逗号分隔；支持精确 IP 与 <code>前缀*</code> 通配；留空=不限制来源</small>
            </label>
            <label class="fld">
              <span>回调响应体定制</span>
              <input v-model="instEdit.callbackResponseBody" class="inp mono-inp" placeholder='留空={"code":0,"msg":"success"}' />
              <small class="fld-tip">厂商要求的固定应答格式；支持 <code>{code}</code> / <code>{msg}</code> 占位符</small>
            </label>
          </div>
        </div>

        <div class="form-row">
          <label class="fld fld-row flex-1">
            <span>RCS 自主选车</span>
            <label class="tgl">
              <input type="checkbox" v-model="instEdit.rcsAssign" />
              <span class="tgl-knob" />
            </label>
          </label>
          <label class="fld fld-row flex-1">
            <span>启用实例</span>
            <label class="tgl">
              <input type="checkbox" v-model="instEdit.enabled" />
              <span class="tgl-knob" />
            </label>
          </label>
        </div>

        <label class="fld">
          <span>备注</span>
          <textarea v-model="instEdit.remark" class="inp ta" rows="2" placeholder="可选"></textarea>
        </label>

        <div v-if="instError" class="form-err"><XCircle :size="14" /> {{ instError }}</div>
        <div class="form-acts">
          <button class="btn btn-ghost" @click="instDrawerOpen = false">取消</button>
          <button class="btn btn-ghost" :disabled="testing" @click="testConnection">
            <RotateCw v-if="testing" :size="14" class="spin" />
            <Wifi v-else :size="14" /> 测试连接
          </button>
          <button class="btn btn-primary" :disabled="instSaving" @click="saveInstance">
            <CheckCircle2 v-if="!instSaving" :size="15" />
            {{ instSaving ? "保存中..." : "保存" }}
          </button>
        </div>
      </div>
    </Drawer>

    <!-- ========== 品类编辑抽屉 ========== -->
    <Drawer v-model:open="clsDrawerOpen" width="480">
      <template #title>
        <div class="drawer-title-wrap">
          <Boxes :size="18" />
          <span>{{ clsIsNew ? "新建车辆品类" : "编辑车辆品类" }}</span>
        </div>
      </template>
      <div class="form">
        <div class="form-row">
          <label class="fld flex-1">
            <span>品类编码 <em>*</em></span>
            <input v-model="clsEdit.classCode" class="inp" placeholder="如 CARRY / LATENT" :disabled="!clsIsNew" />
          </label>
          <label class="fld flex-1">
            <span>品类名称</span>
            <input v-model="clsEdit.className" class="inp" placeholder="如 载货车型" />
          </label>
        </div>

        <div class="form-row">
          <label class="fld flex-1">
            <span>机器人标签 robotTag</span>
            <input v-model="clsEdit.robotTag" class="inp mono-inp" placeholder="如 1 / 2" />
            <small class="fld-tip">下发给 RCS 的类型标签</small>
          </label>
          <label class="fld flex-1">
            <span>所属 RCS 实例</span>
            <select v-model="clsEdit.rcsInstance" class="inp">
              <option v-for="k in instanceKeyOptions" :key="k" :value="k">{{ k }}</option>
            </select>
          </label>
        </div>

        <label class="fld">
          <span>区域限制</span>
          <input v-model="clsEdit.areaLimit" class="inp" placeholder="可选，如 A1,A2" />
        </label>

        <div class="form-row">
          <label class="fld fld-row flex-1">
            <span>启用</span>
            <label class="tgl">
              <input type="checkbox" v-model="clsEdit.enabled" />
              <span class="tgl-knob" />
            </label>
          </label>
          <label class="fld flex-1">
            <span>排序权重</span>
            <input v-model.number="clsEdit.sortNo" class="inp" type="number" placeholder="0" />
          </label>
        </div>

        <label class="fld">
          <span>备注</span>
          <textarea v-model="clsEdit.remark" class="inp ta" rows="2" placeholder="可选"></textarea>
        </label>

        <div v-if="clsError" class="form-err"><XCircle :size="14" /> {{ clsError }}</div>
        <div class="form-acts">
          <button class="btn btn-ghost" @click="clsDrawerOpen = false">取消</button>
          <button class="btn btn-primary" :disabled="clsSaving" @click="saveClass">
            <CheckCircle2 v-if="!clsSaving" :size="15" />
            {{ clsSaving ? "保存中..." : "保存" }}
          </button>
        </div>
      </div>
    </Drawer>

    <!-- AGV 车队编辑抽屉 -->
    <Drawer v-model:open="fleetDrawerOpen" width="460">
      <template #title>
        <div class="drawer-title-wrap">
          <Bot :size="18" />
          <span>{{ fleetIsNew ? "新增 AGV" : "编辑 AGV" }}</span>
        </div>
      </template>
      <div class="form">
        <label class="fld">
          <span>AGV 编号 <em>*</em></span>
          <input v-model="fleetEdit.agvId" class="inp mono-inp" placeholder="如 LATENT-01" />
        </label>
        <label class="fld">
          <span>车辆品类 <em>*</em></span>
          <input v-model="fleetEdit.vehicleClass" class="inp mono-inp" list="fleet-class-options" placeholder="如 LATENT / CTU，可输入新品类" />
          <datalist id="fleet-class-options">
            <option v-for="c in fleetClassOptions" :key="c" :value="c" />
          </datalist>
        </label>
        <label class="fld">
          <span>显示名称</span>
          <input v-model="fleetEdit.agvName" class="inp" placeholder="如 潜伏AGV-01" />
        </label>
        <div class="form-row">
          <label class="fld fld-row flex-1">
            <span>启用</span>
            <label class="tgl">
              <input type="checkbox" v-model="fleetEdit.enabled" />
              <span class="tgl-knob" />
            </label>
          </label>
          <label class="fld flex-1">
            <span>排序权重</span>
            <input v-model.number="fleetEdit.sortNo" class="inp" type="number" placeholder="0" />
          </label>
        </div>
        <label class="fld">
          <span>备注</span>
          <textarea v-model="fleetEdit.remark" class="inp ta" rows="2" placeholder="可选"></textarea>
        </label>
        <div v-if="fleetError" class="form-err"><XCircle :size="14" /> {{ fleetError }}</div>
        <div class="form-acts">
          <button class="btn btn-ghost" @click="fleetDrawerOpen = false">取消</button>
          <button class="btn btn-primary" :disabled="fleetSaving" @click="saveFleet">
            <CheckCircle2 v-if="!fleetSaving" :size="15" />
            {{ fleetSaving ? "保存中..." : "保存" }}
          </button>
        </div>
      </div>
    </Drawer>

    <!-- 删除确认 -->
    <ConfirmModal
      :open="confirmOpen"
      title="确认删除"
      :message="delKind === 'instance'
        ? `确定删除 RCS 实例「${delName}」吗？挂载该实例的品类将回落到 default。`
        : delKind === 'class'
          ? `确定删除车辆品类「${delName}」吗？此操作不可撤销。`
          : `确定删除 AGV「${delName}」吗？此操作不可撤销。`"
      danger
      :busy="deleting"
      @confirm="handleDelete"
      @cancel="confirmOpen = false"
    />

    <!-- RCS 全局开关确认 -->
    <ConfirmModal
      :open="globalConfirmOpen"
      :title="globalEnabled ? '关闭 RCS 全局下发' : '开启 RCS 全局下发'"
      :message="globalEnabled
        ? '确认关闭 RCS 全局下发？所有实例将不再真发 HTTP（演练/停机模式）。'
        : '确认开启 RCS 全局下发？所有启用实例将真实下发 HTTP 任务。'"
      :danger="globalEnabled"
      :confirm-text="globalEnabled ? '确认关闭' : '确认开启'"
      :busy="switchingGlobal"
      @confirm="doSwitchGlobal"
      @cancel="globalConfirmOpen = false"
    />
  </div>
</template>

<style scoped>
/* ==================== 页面容器 ==================== */
.rc-page {
  padding: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
  /* 页面自身不滚动：滚动只发生在下方表格区（.tbl-wrap），
     避免 height:100% 与外层 .content 高度差一点就常驻一条页面级滚动条 */
  overflow: hidden;
  gap: 14px;
}

/* ==================== 顶栏：统计 + 操作 ==================== */
.head {
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.stats {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}
.stat {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 96px;
  padding: 8px 14px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border);
  background: var(--surface-2);
}
.stat .num {
  font-size: 19px;
  font-weight: 600;
  font-family: var(--mono);
  font-variant-numeric: tabular-nums;
  color: var(--text);
  line-height: 1.15;
}
.stat .lbl {
  font-size: 12px;
  color: var(--text-2);
  white-space: nowrap;
}
.stat.s-on .num { color: var(--success); }
.stat.s-off .num { color: var(--text-muted); }
.stat.s-warn .num { color: var(--warning); }
/* 可点击的全局开关 */
.stat-btn {
  cursor: pointer;
  font: inherit;
  text-align: left;
  transition: border-color .15s, box-shadow .15s;
}
.stat-btn:hover:not(:disabled) { border-color: var(--primary); box-shadow: 0 0 0 3px rgba(37, 99, 235, .08); }
.stat-btn:disabled { opacity: .65; cursor: wait; }

.filters {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

/* 分段 tab */
.tabs {
  display: inline-flex;
  padding: 3px;
  gap: 2px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
}
.tab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 28px;
  padding: 0 12px;
  border: 1px solid transparent;
  border-radius: 6px;
  background: transparent;
  color: var(--text-2);
  font-size: 12.5px;
  font-weight: 500;
  font-family: inherit;
  cursor: pointer;
  transition: all .15s;
  white-space: nowrap;
}
.tab:hover:not(.on) { color: var(--text); }
.tab.on {
  border-color: var(--primary);
  background: var(--primary-soft);
  color: var(--primary);
}

.search {
  position: relative;
  display: flex;
  align-items: center;
}
.search svg {
  position: absolute;
  left: 10px;
  color: var(--text-muted);
  pointer-events: none;
}
.search .input {
  padding-left: 32px;
  width: 220px;
}

.reload-btn { color: var(--primary); }

/* ==================== 表格 ==================== */
.tbl-wrap {
  flex: 1;
  /* min-height:0 才能让 flex 子项真正收缩，表格无论多少行都只在框内滚动 */
  min-height: 0;
  overflow: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
}
.tbl-wrap:has(.center-msg),
.tbl-wrap:has(.empty-state) {
  display: flex;
  flex-direction: column;
}
.tbl-wrap > .empty-state { flex: 1; }
.data-tbl {
  width: 100%;
  min-width: 1160px;
  border-collapse: separate;
  border-spacing: 0;
  font-size: 13px;
}
.data-tbl thead { position: sticky; top: 0; z-index: 2; }
.data-tbl th {
  background: var(--surface-2);
  color: var(--text-muted);
  font-weight: 600;
  font-size: 11px;
  text-transform: uppercase;
  letter-spacing: .5px;
  text-align: center;
  padding: 12px 14px;
  border-bottom: 1px solid var(--border);
  white-space: nowrap;
}
.data-tbl td {
  padding: 13px 14px;
  border-bottom: 1px solid var(--border);
  color: var(--text);
  text-align: center;
  vertical-align: middle;
}
.data-tbl tbody tr:hover { background: var(--surface-2); }
.data-tbl tbody tr.off { opacity: .55; }
.data-tbl tbody tr.off:hover { opacity: .7; }

.col-key     { min-width: 130px; }
.col-code    { min-width: 120px; }
.col-name    { min-width: 120px; }
.col-addr    { min-width: 150px; }
.col-adapter { min-width: 90px; }
.col-assign  { min-width: 100px; }
.col-timeout { min-width: 90px; }
.col-callback{ min-width: 210px; }
.col-permission{ min-width: 210px; }
.col-on      { min-width: 76px; }
.col-runtime { min-width: 96px; }
.col-instance{ min-width: 110px; }
.col-area    { min-width: 100px; }
.col-status  { min-width: 110px; }
.col-act     { min-width: 92px; }

.kcode {
  display: inline-flex;
  align-items: center;
  font-family: var(--mono);
  font-size: 11.5px;
  line-height: 1.7;
  background: var(--primary-soft);
  padding: 1px 7px;
  border: 1px solid color-mix(in srgb, var(--primary) 30%, transparent);
  border-radius: var(--radius-sm);
  color: var(--primary-600);
  font-weight: 500;
}
.default-tag {
  margin-left: 6px;
  font-size: 10.5px;
  padding: 0 5px;
  line-height: 1.6;
  border-radius: var(--radius-sm);
  background: var(--surface-3);
  color: var(--text-muted);
}
.mono {
  font-family: var(--mono);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  color: var(--text-2);
}
.dim { color: var(--text-muted); }

.adapter-badge {
  display: inline-flex;
  padding: 1px 7px;
  border-radius: var(--radius-sm);
  background: var(--surface-3);
  color: var(--text-2);
  font-size: 11.5px;
  font-weight: 500;
}
/* 适配器未在本环境注册：下发会回落 legacy，给醒目提示 */
.adapter-badge-warn {
  background: color-mix(in srgb, var(--warning) 14%, transparent);
  color: var(--warning);
  border: 1px solid color-mix(in srgb, var(--warning) 34%, transparent);
}
.mode-badge {
  display: inline-flex;
  padding: 1px 7px;
  border-radius: var(--radius-sm);
  border: 1px solid transparent;
  font-size: 11.5px;
  font-weight: 500;
  white-space: nowrap;
}
.mode-badge.rcs {
  background: color-mix(in srgb, var(--success) 12%, transparent);
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
  color: var(--success);
}
.mode-badge.wcs {
  background: color-mix(in srgb, var(--warning) 12%, transparent);
  border-color: color-mix(in srgb, var(--warning) 30%, transparent);
  color: var(--warning);
}

.on-badge {
  display: inline-flex;
  padding: 1px 7px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  font-size: 11.5px;
  font-weight: 500;
  white-space: nowrap;
}
.on-badge.on {
  background: color-mix(in srgb, var(--success) 12%, transparent);
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
  color: var(--success);
}
.on-badge.off {
  background: color-mix(in srgb, var(--text-muted) 10%, transparent);
  border-color: color-mix(in srgb, var(--text-muted) 26%, transparent);
  color: var(--text-muted);
}

.rt-badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 1px 7px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  font-size: 11.5px;
  font-weight: 500;
  white-space: nowrap;
}
.rt-badge.on {
  background: var(--primary-soft);
  border-color: color-mix(in srgb, var(--primary) 30%, transparent);
  color: var(--primary);
}
.rt-badge.off {
  background: color-mix(in srgb, var(--text-muted) 10%, transparent);
  border-color: color-mix(in srgb, var(--text-muted) 26%, transparent);
  color: var(--text-muted);
}
.rt-badge.warn {
  background: color-mix(in srgb, var(--warning) 12%, transparent);
  border-color: color-mix(in srgb, var(--warning) 30%, transparent);
  color: var(--warning);
}

/* ==================== 适配器能力矩阵 ====================
   适配器 × AgvDriver 多厂商扩展点：高风险未覆写（会静默套用 legacy 语义）标红 */
/* 图例：折叠按钮 + 浮层（同网格视图 PositionGrid） */
.legend-wrap {
  position: relative;
  margin-left: auto;
}
.legend-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 26px;
  padding: 0 8px;
  border: 1px solid transparent;
  border-radius: 6px;
  background: transparent;
  color: var(--text-2);
  font-size: 12px;
  font-weight: 500;
  line-height: 1;
  letter-spacing: 0.01em;
  cursor: pointer;
  transition: background 0.12s, color 0.12s, border-color 0.12s;
}
.legend-btn svg { opacity: 0.75; }
.legend-btn:hover { background: var(--surface-2); color: var(--text); }
.legend-btn.on {
  background: var(--surface-2);
  border-color: var(--border);
  color: var(--text);
}
.legend-mask {
  position: fixed;
  inset: 0;
  z-index: 40;
}
.legend-pop {
  position: absolute;
  right: 0;
  top: calc(100% + 8px);
  z-index: 41;
  width: 420px;
  max-width: min(420px, calc(100vw - 48px));
  padding: 10px 12px;
  background: var(--surface);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius);
  box-shadow: var(--shadow);
}
.legend {
  display: grid;
  grid-template-columns: 1fr;
  gap: 8px 14px;
}
.lg {
  display: inline-flex;
  align-items: flex-start;
  gap: 8px;
  font-size: 11.5px;
  line-height: 1.5;
  color: var(--text-2);
}
.lg.wide { grid-column: 1 / -1; }
.lg-note {
  margin-top: 2px;
  padding-top: 8px;
  border-top: 1px solid var(--border);
  color: var(--text-muted);
}
.lg-dot {
  flex: none;
  width: 8px;
  height: 8px;
  margin-top: 5px;
  border-radius: 2px;
  background: var(--text-muted);
}
.lg-dot.ok  { background: var(--success); }
.lg-dot.bad { background: var(--danger); }
.lg-dot.mid { background: var(--warning); }
.lg-dot.dim { opacity: .5; }

/* 扩展点列比实例表密：列窄、不换行，靠横向滚动 */
.cap-tbl { min-width: 1560px; }
.cap-tbl th, .cap-tbl td { padding: 10px; }
.col-cap { min-width: 78px; }
.col-capwarn { min-width: 132px; }
/* 两级表头：分组行 + 扩展点行 */
.cap-ghead {
  background: var(--surface-3);
  color: var(--text-2);
}
.cap-ghead-cap {
  text-transform: none;
  letter-spacing: 0;
  white-space: normal;
}
.cap-key {
  display: block;
  font-family: var(--mono);
  font-size: 10px;
  font-weight: 500;
  color: var(--text-muted);
  text-transform: none;
  letter-spacing: 0;
  word-break: break-all;
}
.cap-lbl {
  display: block;
  margin-top: 2px;
  font-size: 11px;
  font-weight: 600;
  color: var(--text-2);
  text-transform: none;
  letter-spacing: 0;
}
/* HIGH 风险列名用警告色提示「这一列最容易踩坑」 */
.cap-high-col, .cap-high-col .cap-key { color: var(--warning); }
/* 分组分隔线 */
.cap-tbl .cap-gsep { border-left: 1px solid var(--border-strong); }
/* 单元格状态徽章 */
.cap-badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 1px 7px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  font-size: 11.5px;
  font-weight: 500;
  white-space: nowrap;
}
.cap-badge.cap-ok {
  background: color-mix(in srgb, var(--success) 12%, transparent);
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
  color: var(--success);
}
.cap-badge.cap-bad {
  background: var(--danger-soft);
  border-color: color-mix(in srgb, var(--danger) 34%, transparent);
  color: var(--danger);
  font-weight: 600;
}
.cap-badge.cap-mid {
  background: color-mix(in srgb, var(--warning) 12%, transparent);
  border-color: color-mix(in srgb, var(--warning) 30%, transparent);
  color: var(--warning);
}
.cap-badge.cap-dim {
  background: color-mix(in srgb, var(--text-muted) 8%, transparent);
  border-color: color-mix(in srgb, var(--text-muted) 22%, transparent);
  color: var(--text-muted);
}

/* 列表内一键探活结果角标（跟在地址后面） */
.probe-badge {
  display: inline-flex;
  align-items: center;
  margin-left: 6px;
  vertical-align: middle;
  color: var(--text-muted);
}
.probe-badge.ok { color: var(--primary); }
.probe-badge.bad { color: #ef4444; }
[data-theme="dark"] .probe-badge.bad { color: #f87171; }

.inst-link {
  font-family: var(--mono);
  font-size: 12px;
  color: var(--text-2);
}
.inst-link.resolved { color: var(--primary); font-weight: 600; }

/* 实例行：回调地址 + 一键复制 */
.cb-cell { display: inline-flex; align-items: center; gap: 6px; justify-content: center; }
.cb-path {
  font-family: var(--mono);
  font-size: 11px;
  color: var(--text-2);
  max-width: 190px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.ico-btn.copy { width: 26px; height: 26px; }
.ico-btn.copy:hover {
  color: var(--primary);
  border-color: var(--primary);
  background: var(--primary-soft);
}

.act-row { display: flex; gap: 6px; justify-content: center; }
.ico-btn {
  width: 30px;
  height: 30px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--surface);
  color: var(--text-2);
  cursor: pointer;
  transition: all .15s;
}
.ico-btn:disabled { opacity: .35; cursor: not-allowed; }
.ico-btn.edit:hover:not(:disabled) {
  color: var(--primary);
  border-color: var(--primary);
  background: var(--primary-soft);
}
.ico-btn.probe:hover:not(:disabled) {
  color: var(--primary);
  border-color: var(--primary);
  background: var(--primary-soft);
}
.ico-btn.del:hover:not(:disabled) {
  color: #ef4444;
  border-color: #ef4444;
  background: #fef2f2;
}
[data-theme="dark"] .ico-btn.del:hover:not(:disabled) {
  color: #f87171;
  border-color: #f87171;
  background: rgba(248, 113, 113, .12);
}

.center-msg {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 40px 20px;
  color: var(--text-muted);
}
.spinner {
  width: 28px;
  height: 28px;
  border: 3px solid var(--border);
  border-top-color: var(--primary);
  border-radius: 50%;
  animation: rc-spin .6s linear infinite;
}
.spin { animation: rc-spin .8s linear infinite; }
@keyframes rc-spin { to { transform: rotate(360deg); } }

/* ==================== 按钮 ====================
   悬浮效果对齐全局 style.css 的 .btn（即「方向管理」页“新建方向”按钮）：
   主按钮 hover 加深为 primary-600，幽灵按钮 hover 抬升到 surface-3 并增强描边 */
.btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  padding: 0 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  white-space: nowrap;
  transition: background 0.12s ease, border-color 0.12s ease, color 0.12s ease;
  font-family: inherit;
}
.btn:hover:not(:disabled) { border-color: var(--border-strong); color: var(--text); background: var(--surface-3); }
.btn:disabled { opacity: .5; cursor: not-allowed; }
.btn-primary {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
}
.btn-primary:hover:not(:disabled) {
  background: var(--primary-600);
  border-color: var(--primary-600);
  color: #fff;
}
.btn-ghost { border-color: transparent; color: var(--text-2); }
.btn-ghost:hover:not(:disabled) { background: var(--surface-3); }
/* 刷新按钮：与「方向管理 / 区域管理」页的 .refresh-btn 同款——细边框 + hover 主色软底 */
.refresh-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  padding: 0 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text-2);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: all .15s;
  font-family: inherit;
}
.refresh-btn:hover:not(:disabled) { color: var(--primary); border-color: var(--primary); background: var(--primary-soft); }
.refresh-btn:disabled { opacity: .5; cursor: not-allowed; }

/* ==================== 抽屉表单 ==================== */
.drawer-title-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--primary);
}
.form { display: flex; flex-direction: column; gap: 16px; }
.form-row { display: flex; gap: 14px; }
.form-row .flex-1 { flex: 1; min-width: 0; }
.fld { display: flex; flex-direction: column; gap: 5px; }
.fld > span { font-size: 13px; font-weight: 600; color: var(--text); }
.fld > span em { color: #ef4444; font-style: normal; margin-left: 2px; }
.fld-tip { font-size: 11px; color: var(--text-muted); }
/* 扩展配置折叠块 */
.ext-block { border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface-2); overflow: hidden; }
.ext-head { display: flex; align-items: center; gap: 6px; padding: 9px 12px; cursor: pointer; font-size: 13px; font-weight: 600; color: var(--text); user-select: none; }
.ext-head:hover { background: var(--surface); }
.ext-arrow { color: var(--text-muted); transition: transform .15s; flex-shrink: 0; }
.ext-arrow.rot { transform: rotate(90deg); }
.ext-badge { font-size: 11px; font-weight: 600; color: var(--primary); border: 1px solid var(--primary); border-radius: 999px; padding: 0 6px; line-height: 16px; }
.ext-sub { font-size: 11px; font-weight: 400; color: var(--text-muted); margin-left: auto; }
.ext-body { display: flex; flex-direction: column; gap: 14px; padding: 12px; border-top: 1px solid var(--border); background: var(--surface); }
.fld-row {
  flex-direction: row;
  align-items: center;
  justify-content: space-between;
  transform: translateY(12px);
}
.inp {
  height: 36px;
  padding: 0 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text);
  font-size: 13px;
  outline: none;
  transition: border-color .15s, box-shadow .15s;
  font-family: inherit;
  width: 100%;
  box-sizing: border-box;
}
.inp:focus { border-color: var(--primary); box-shadow: 0 0 0 3px rgba(37, 99, 235, .08); }
.inp:disabled { opacity: .65; cursor: not-allowed; background: var(--surface-2); }
.inp::placeholder { color: var(--text-muted); }
.mono-inp { font-family: var(--mono); font-size: 12.5px; }
.ta { height: auto; padding: 8px 12px; resize: vertical; }

.tgl { position: relative; display: inline-block; width: 44px; height: 24px; cursor: pointer; }
.tgl input { display: none; }
.tgl-knob {
  position: absolute; inset: 0;
  border-radius: 14px;
  background: #d1d5db;
  transition: background .2s;
}
.tgl-knob::after {
  content: "";
  position: absolute;
  top: 2px; left: 2px;
  width: 20px; height: 20px;
  border-radius: 50%;
  background: #fff;
  box-shadow: 0 1px 3px rgba(0, 0, 0, .15);
  transition: transform .2s;
}
.tgl input:checked + .tgl-knob { background: var(--primary); }
.tgl input:checked + .tgl-knob::after { transform: translateX(20px); }
[data-theme="dark"] .tgl-knob { background: #374151; }
[data-theme="dark"] .tgl-knob::after { background: #94a3b8; }

.form-err {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 14px;
  background: #fef2f2;
  color: #b91c1c;
  border: 1px solid #fecaca;
  border-radius: var(--radius-sm);
  font-size: 13px;
}
[data-theme="dark"] .form-err {
  background: rgba(248, 113, 113, .10);
  color: #f87171;
  border-color: rgba(248, 113, 113, .25);
}
.form-acts {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 4px;
}

/* ==================== 响应式 ==================== */
@media (max-width: 768px) {
  .form-row { flex-direction: column; }
  .search .input { width: 150px; }
  .filters { gap: 8px; }
}
</style>

