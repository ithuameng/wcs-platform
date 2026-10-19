<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount } from "vue";

defineOptions({ inheritAttrs: false });

interface Pt { x: number; y: number }
interface Rect { x: number; y: number; w: number; h: number }

const FONT = 'system-ui, -apple-system, "Segoe UI", "Microsoft YaHei", sans-serif';

const wrapRef = ref<HTMLDivElement | null>(null);
const canvasRef = ref<HTMLCanvasElement | null>(null);

let ctx: CanvasRenderingContext2D | null = null;
let staticLayer: HTMLCanvasElement | null = null;
let ro: ResizeObserver | null = null;
let mo: MutationObserver | null = null;
let mq: MediaQueryList | null = null;
let onMqChange: (() => void) | null = null;
let rafId = 0;
let W = 0, H = 0, dpr = 1;
let elapsed = 0;
let lastTs = 0;
let reduce = false;
let paused = false;

/** 固定种子随机：保证每次刷新布局一致，避免闪烁感 */
let seed = 20240917;
function rnd(): number {
  seed = (seed * 1103515245 + 12345) & 0x7fffffff;
  return seed / 0x7fffffff;
}

/** 调色板从 CSS 变量读取，自动跟随浅色/深色主题 */
const C = {
  primary: [59, 130, 246],
  accent: [34, 211, 238],
  muted: [148, 163, 184],
  border: [227, 232, 240],
  text2: [71, 85, 105],
};

function parseColor(v: string, fb: number[]): number[] {
  const s = (v || "").trim();
  if (s.startsWith("#")) {
    const h = s.slice(1);
    const full = h.length === 3 ? h.split("").map(c => c + c).join("") : h.slice(0, 6);
    const n = parseInt(full, 16);
    if (!Number.isNaN(n)) return [(n >> 16) & 255, (n >> 8) & 255, n & 255];
    return fb;
  }
  const m = s.match(/rgba?\(([^)]+)\)/);
  if (m) {
    const p = m[1].split(",").map(x => parseFloat(x));
    if (p.length >= 3 && p.every(x => !Number.isNaN(x))) return [p[0] | 0, p[1] | 0, p[2] | 0];
  }
  return fb;
}

function readColors() {
  const cs = getComputedStyle(document.documentElement);
  C.primary = parseColor(cs.getPropertyValue("--primary"), C.primary);
  C.accent = parseColor(cs.getPropertyValue("--accent"), C.accent);
  C.muted = parseColor(cs.getPropertyValue("--text-muted"), C.muted);
  C.border = parseColor(cs.getPropertyValue("--border"), C.border);
  C.text2 = parseColor(cs.getPropertyValue("--text-2"), C.text2);
}

const rgba = (c: number[], a: number) => `rgba(${c[0]},${c[1]},${c[2]},${a})`;
const clamp = (v: number, lo: number, hi: number) => (v < lo ? lo : v > hi ? hi : v);

function rr(g: CanvasRenderingContext2D, x: number, y: number, w: number, h: number, r: number) {
  const rad = Math.min(r, w / 2, h / 2);
  g.beginPath();
  g.moveTo(x + rad, y);
  g.lineTo(x + w - rad, y);
  g.quadraticCurveTo(x + w, y, x + w, y + rad);
  g.lineTo(x + w, y + h - rad);
  g.quadraticCurveTo(x + w, y + h, x + w - rad, y + h);
  g.lineTo(x + rad, y + h);
  g.quadraticCurveTo(x, y + h, x, y + h - rad);
  g.lineTo(x, y + rad);
  g.quadraticCurveTo(x, y, x + rad, y);
  g.closePath();
}

// ==================== 第一排：欢迎词（HTML 层） ====================

// ==================== 场景数据（第二排，canvas 绘制） ====================
let warehouse: Rect = { x: 0, y: 0, w: 0, h: 0 };
let pipeArea: Rect = { x: 0, y: 0, w: 0, h: 0 };
let iotArea: Rect = { x: 0, y: 0, w: 0, h: 0 };
/** 三个分区的外框（内容区在其内部再内缩） */
let panels: { title: string; x: number; y: number; w: number; h: number }[] = [];
/** 物联覆盖圈半径：按区域短边取，避免区域变高后被拉成细长椭圆 */
let iotR = 0;

let racks: Rect[] = [];
let routes: Pt[][] = [];
let routeSegs: number[][] = [];
let routeSegLens: number[][] = [];
let routeLens: number[] = [];
let docks: Pt[] = [];
let pipeNodes: { label: string; x: number; y: number; w: number; h: number }[] = [];
let iotHub: Pt = { x: 0, y: 0 };
let iotNodes: { x: number; y: number; phase: number }[] = [];
let agvs: { r: number; d: number; dir: number; speed: number; dwell: number }[] = [];

/** AGV 通道（仓储区归一化坐标，走在货架之间的通道上） */
const ROUTE_DEF: [number, number][][] = [
  [[0.05, 0.08], [0.05, 0.92], [0.59, 0.92], [0.59, 0.36]],
  [[0.95, 0.92], [0.95, 0.08], [0.41, 0.08], [0.41, 0.64]],
  [[0.23, 0.64], [0.23, 0.36], [0.77, 0.36], [0.77, 0.64]],
];
const DOCK_DEF: [number, number][] = [
  [0.05, 0.08], [0.59, 0.92], [0.95, 0.92], [0.41, 0.64], [0.77, 0.36],
];
const PIPE_LABELS = ["任务接单", "蓄单编排", "策略匹配", "任务下发", "AGV 执行"];

function dist(a: Pt, b: Pt) {
  return Math.hypot(b.x - a.x, b.y - a.y);
}

function buildScene() {
  seed = 20240917;
  const pad = 14;
  const headH = 24; // 面板标题条高度
  const ipad = 10;  // 面板内边距

  // canvas 只负责第二排（2/3 高度），欢迎词在第一排的 HTML 层
  const wy = pad;
  const availH = Math.max(60, H - wy - pad);
  const inner = Math.max(60, W - pad * 2);
  const colGap = 16; // 左右两列间距
  const rowGap = 14; // 左列内部：AGV 图与编排链路的间距

  // 左列占一半：上为 AGV 路线图，下为任务编排链路；右列整列给设备物联
  let leftW = (inner - colGap) * 0.5;
  let rightW = inner - colGap - leftW;
  // 容器极窄时等分退化，避免两列最小宽度相加后溢出
  if (leftW < 80 || rightW < 80) {
    leftW = Math.max(20, (inner - colGap) / 2);
    rightW = leftW;
  }
  let bottomH = clamp(availH * 0.3, 92, 140);
  let wh = availH - rowGap - bottomH;
  if (wh < 120) {
    bottomH = clamp(availH - rowGap - 120, 80, bottomH);
    wh = Math.max(80, availH - rowGap - bottomH);
  }

  panels = [
    { title: "仓储平面 · AGV 执行路径", x: pad, y: wy, w: leftW, h: wh },
    { title: "任务编排链路", x: pad, y: wy + wh + rowGap, w: leftW, h: bottomH },
    { title: "设备物联", x: pad + leftW + colGap, y: wy, w: rightW, h: availH },
  ];
  // 内容区：面板内缩，标题条占顶部
  const inset = (i: number): Rect => {
    const p = panels[i];
    return {
      x: p.x + ipad,
      y: p.y + headH,
      w: Math.max(40, p.w - ipad * 2),
      h: Math.max(40, p.h - headH - ipad),
    };
  };
  warehouse = inset(0);
  pipeArea = inset(1);
  iotArea = inset(2);

  // ---- 货架 ----
  racks = [];
  const cols = 5, rows = 3;
  const padX = 0.05, padY = 0.08;
  const cw = (1 - padX * 2) / cols;
  const ch = (1 - padY * 2) / rows;
  for (let r = 0; r < rows; r++) {
    for (let c = 0; c < cols; c++) {
      racks.push({
        x: warehouse.x + (padX + c * cw + 0.012) * warehouse.w,
        y: warehouse.y + (padY + r * ch + 0.022) * warehouse.h,
        w: (cw - 0.024) * warehouse.w,
        h: (ch - 0.044) * warehouse.h,
      });
    }
  }

  // ---- AGV 路径 ----
  const mw = (nx: number, ny: number): Pt => ({
    x: warehouse.x + nx * warehouse.w,
    y: warehouse.y + ny * warehouse.h,
  });
  routes = [];
  routeSegs = [];
  routeSegLens = [];
  routeLens = [];
  for (const def of ROUTE_DEF) {
    const pts = def.map(p => mw(p[0], p[1]));
    routes.push(pts);
    const segs = [0];
    const lens: number[] = [];
    for (let i = 1; i < pts.length; i++) {
      const l = dist(pts[i - 1], pts[i]);
      lens.push(l);
      segs.push(segs[i - 1] + l);
    }
    routeSegLens.push(lens);
    routeSegs.push(segs);
    routeLens.push(segs[segs.length - 1]);
  }
  docks = DOCK_DEF.map(p => mw(p[0], p[1]));

  agvs = [];
  for (let i = 0; i < routes.length; i++) {
    agvs.push({
      r: i,
      d: routeLens[i] * (0.15 + rnd() * 0.7),
      dir: rnd() > 0.5 ? 1 : -1,
      speed: 26 + rnd() * 10,
      dwell: 0,
    });
  }

  // ---- 编排链路 ----
  pipeNodes = [];
  const measure = (label: string) => {
    if (!ctx) return 60;
    ctx.font = `500 11px ${FONT}`;
    return ctx.measureText(label).width;
  };
  let ws = PIPE_LABELS.map(l => Math.max(74, measure(l) + 26));
  const n = ws.length;
  const needGap = 22;
  let total = ws.reduce((a, b) => a + b, 0);
  const need = total + needGap * (n - 1);
  if (need > pipeArea.w) {
    const k = pipeArea.w / need;
    ws = ws.map(w => w * k);
    total = ws.reduce((a, b) => a + b, 0);
  }
  const gap = (pipeArea.w - total) / (n - 1);
  const bh = 28;
  const byy = pipeArea.y + (pipeArea.h - bh) / 2;
  let cx = pipeArea.x;
  for (let i = 0; i < n; i++) {
    pipeNodes.push({ label: PIPE_LABELS[i], x: cx, y: byy, w: ws[i], h: bh });
    cx += ws[i] + gap;
  }

  // ---- IoT ----
  // 右列是整列高度，覆盖圈按短边取值，避免区域变高后被拉成细长椭圆
  iotHub = { x: iotArea.x + iotArea.w / 2, y: iotArea.y + iotArea.h / 2 };
  iotR = Math.max(26, Math.min(iotArea.w, iotArea.h) * 0.3);
  iotNodes = [];
  for (let i = 0; i < 10; i++) {
    const ang = (i / 10) * Math.PI * 2 + 0.25;
    const k = 0.78 + rnd() * 0.3;
    iotNodes.push({
      x: iotHub.x + Math.cos(ang) * iotR * 1.12 * k,
      y: iotHub.y + Math.sin(ang) * iotR * 1.04 * k,
      phase: rnd(),
    });
  }
}

// ==================== 静态层（网格 / 货架 / 文字，只重建不重绘） ====================
/** 入场总时长（秒）：分阶段把场景逐层"画"出来 */
const INTRO_DUR = 1.6;
let introDone = false;

function seg(t: number, start: number, dur: number): number {
  return clamp((t - start) / dur, 0, 1);
}
const easeOut = (x: number) => 1 - Math.pow(1 - x, 3);

/** 按进度 p 描出路径的一部分，返回笔尖位置（用于绘制移动光点） */
function strokeRoutePartial(g: CanvasRenderingContext2D, ri: number, p: number): Pt | null {
  const pts = routes[ri];
  const segs = routeSegs[ri];
  const target = routeLens[ri] * p;
  g.beginPath();
  g.moveTo(pts[0].x, pts[0].y);
  for (let i = 1; i < pts.length; i++) {
    const s0 = segs[i - 1];
    const s1 = segs[i];
    if (target >= s1) {
      g.lineTo(pts[i].x, pts[i].y);
    } else if (target > s0) {
      const k = (target - s0) / (s1 - s0 || 1);
      g.lineTo(pts[i - 1].x + (pts[i].x - pts[i - 1].x) * k, pts[i - 1].y + (pts[i].y - pts[i - 1].y) * k);
      break;
    } else break;
  }
  g.stroke();
  return p > 0 && p < 1 ? pointAt(ri, target).p : null;
}

/**
 * 绘制场景底图。t 为入场进度（秒），传足够大的值即为完成态。
 * 入场期间每帧全量重绘；结束后固化到 staticLayer，恢复原有性能。
 */
function drawBase(g: CanvasRenderingContext2D, t: number) {
  g.clearRect(0, 0, W, H);

  // 1. 底噪网格：已移到 .home-viz 的 CSS 背景，两排共用一层，衔接处不断线

  // 2. 分区标题：面板底色和边框都不要，只留文字标签
  const pPanel = easeOut(seg(t, 0.06, 0.34));
  if (pPanel > 0) {
    g.font = `600 11px ${FONT}`;
    g.textAlign = "left";
    g.textBaseline = "middle";
    g.fillStyle = rgba(C.muted, 0.95 * pPanel);
    for (const p of panels) g.fillText(p.title, p.x, p.y + 8);
    g.textBaseline = "alphabetic";
  }

  // 3. 货架：逐块淡入 + 轻微上浮（左列起点，与右列同时开始）
  for (let i = 0; i < racks.length; i++) {
    const p = easeOut(seg(t, 0.2 + i * 0.026, 0.34));
    if (p <= 0) continue;
    const r = racks[i];
    const dy = (1 - p) * 6;
    g.fillStyle = rgba(C.border, 0.4 * p);
    rr(g, r.x, r.y + dy, r.w, r.h, 3);
    g.fill();
    g.strokeStyle = rgba(C.border, 0.95 * p);
    g.lineWidth = 1;
    rr(g, r.x, r.y + dy, r.w, r.h, 3);
    g.stroke();
  }

  // 4. 通道：沿路径"描"出来，笔尖带移动光点
  g.lineJoin = "round";
  for (let i = 0; i < routes.length; i++) {
    const p = easeOut(seg(t, 0.5 + i * 0.055, 0.5));
    if (p <= 0) continue;
    g.strokeStyle = rgba(C.border, p);
    g.lineWidth = 1.4;
    const tip = strokeRoutePartial(g, i, p);
    if (tip) {
      const gr = g.createRadialGradient(tip.x, tip.y, 0, tip.x, tip.y, 7);
      gr.addColorStop(0, rgba(C.accent, 0.7));
      gr.addColorStop(1, rgba(C.accent, 0));
      g.fillStyle = gr;
      g.beginPath(); g.arc(tip.x, tip.y, 7, 0, Math.PI * 2); g.fill();
      g.fillStyle = rgba(C.accent, 0.9);
      g.beginPath(); g.arc(tip.x, tip.y, 2, 0, Math.PI * 2); g.fill();
    }
  }

  // 5. 接驳位
  for (let i = 0; i < docks.length; i++) {
    const p = easeOut(seg(t, 0.74 + i * 0.028, 0.26));
    if (p <= 0) continue;
    const d = docks[i];
    g.fillStyle = rgba(C.muted, 0.6 * p);
    rr(g, d.x - 3, d.y - 3, 6, 6, 1.5);
    g.fill();
  }

  // 6. 编排节点（左列下半部分，与右列物联同时展开）
  g.font = `500 11px ${FONT}`;
  g.textAlign = "center";
  g.textBaseline = "middle";
  for (let i = 0; i < pipeNodes.length; i++) {
    const p = easeOut(seg(t, 0.24 + i * 0.05, 0.34));
    if (p <= 0) continue;
    const nd = pipeNodes[i];
    const dy = (1 - p) * 6;
    g.fillStyle = rgba(C.border, 0.35 * p);
    rr(g, nd.x, nd.y + dy, nd.w, nd.h, 6);
    g.fill();
    g.strokeStyle = rgba(C.border, p);
    g.lineWidth = 1;
    rr(g, nd.x, nd.y + dy, nd.w, nd.h, 6);
    g.stroke();
    g.fillStyle = rgba(C.text2, 0.95 * p);
    g.fillText(nd.label, nd.x + nd.w / 2, nd.y + dy + nd.h / 2 + 0.5);
  }

  // 7. 编排连线：从左往右画出
  if (pipeNodes.length > 1) {
    const p = easeOut(seg(t, 0.4, 0.38));
    if (p > 0) {
      const first = pipeNodes[0];
      const last = pipeNodes[pipeNodes.length - 1];
      const ly = first.y + first.h / 2;
      const x0 = first.x + first.w;
      g.strokeStyle = rgba(C.border, p);
      g.lineWidth = 1;
      g.beginPath();
      g.moveTo(x0, ly);
      g.lineTo(x0 + (last.x - x0) * p, ly);
      g.stroke();
    }
  }

  // 8. IoT 覆盖范围圈：由内向外展开（右列，与左列编排链路同时开始）
  const pRing = easeOut(seg(t, 0.24, 0.4));
  if (pRing > 0) {
    g.strokeStyle = rgba(C.border, 0.9 * pRing);
    g.lineWidth = 1;
    g.setLineDash([3, 5]);
    g.beginPath();
    g.ellipse(iotHub.x, iotHub.y, iotR * 1.5 * pRing, iotR * 1.4 * pRing, 0, 0, Math.PI * 2);
    g.stroke();
    g.setLineDash([]);
  }

  // 9. IoT 节点：从网关"弹出"到位
  for (let i = 0; i < iotNodes.length; i++) {
    const p = easeOut(seg(t, 0.3 + i * 0.026, 0.26));
    if (p <= 0) continue;
    const nd = iotNodes[i];
    g.fillStyle = rgba(C.accent, 0.5 * p);
    g.beginPath();
    g.arc(
      iotHub.x + (nd.x - iotHub.x) * p,
      iotHub.y + (nd.y - iotHub.y) * p,
      clamp(iotR * 0.075, 2, 3.6) * p,
      0,
      Math.PI * 2,
    );
    g.fill();
  }
}

function buildStatic() {
  if (!staticLayer) staticLayer = document.createElement("canvas");
  staticLayer.width = Math.max(1, Math.round(W * dpr));
  staticLayer.height = Math.max(1, Math.round(H * dpr));
  const g = staticLayer.getContext("2d");
  if (!g) return;
  g.setTransform(dpr, 0, 0, dpr, 0, 0);
  drawBase(g, 1e6);
}

// ==================== 动态层 ====================
function pointAt(ri: number, d: number): { p: Pt; ang: number } {
  const pts = routes[ri];
  const segs = routeSegs[ri];
  const lens = routeSegLens[ri];
  let i = 0;
  while (i < segs.length - 2 && segs[i + 1] < d) i++;
  const segLen = lens[i] || 0;
  const k = segLen > 0 ? clamp((d - segs[i]) / segLen, 0, 1) : 0;
  const a = pts[i], b = pts[i + 1];
  return {
    p: { x: a.x + (b.x - a.x) * k, y: a.y + (b.y - a.y) * k },
    ang: Math.atan2(b.y - a.y, b.x - a.x),
  };
}

function drawFlows(t: number) {
  if (!ctx) return;
  ctx.save();
  ctx.setLineDash([5, 27]);
  ctx.lineDashOffset = -((t * 24) % 32);
  ctx.strokeStyle = rgba(C.accent, 0.42);
  ctx.lineWidth = 1.6;
  ctx.lineJoin = "round";
  for (const pts of routes) {
    ctx.beginPath();
    ctx.moveTo(pts[0].x, pts[0].y);
    for (let i = 1; i < pts.length; i++) ctx.lineTo(pts[i].x, pts[i].y);
    ctx.stroke();
  }
  ctx.restore();
}

function drawDocks(t: number) {
  if (!ctx) return;
  const period = 3.4;
  for (let i = 0; i < docks.length; i++) {
    const d = docks[i];
    const ph = ((t + i * 0.55) % period) / period;
    ctx.strokeStyle = rgba(C.primary, (1 - ph) * 0.3);
    ctx.lineWidth = 1.2;
    ctx.beginPath();
    ctx.arc(d.x, d.y, 4 + ph * 11, 0, Math.PI * 2);
    ctx.stroke();
  }
}

function drawAgvs() {
  if (!ctx) return;
  for (const a of agvs) {
    const L = routeLens[a.r];
    const head = pointAt(a.r, a.d);
    const p = head.p;

    const grad = ctx.createRadialGradient(p.x, p.y, 0, p.x, p.y, 11);
    grad.addColorStop(0, rgba(C.primary, 0.2));
    grad.addColorStop(1, rgba(C.primary, 0));
    ctx.fillStyle = grad;
    ctx.beginPath();
    ctx.arc(p.x, p.y, 11, 0, Math.PI * 2);
    ctx.fill();

    const back = clamp(a.d - a.dir * 18, 0, L);
    const bp = pointAt(a.r, back).p;
    const lg = ctx.createLinearGradient(bp.x, bp.y, p.x, p.y);
    lg.addColorStop(0, rgba(C.primary, 0));
    lg.addColorStop(1, rgba(C.primary, 0.5));
    ctx.strokeStyle = lg;
    ctx.lineWidth = 2.4;
    ctx.lineCap = "round";
    ctx.beginPath();
    ctx.moveTo(bp.x, bp.y);
    ctx.lineTo(p.x, p.y);
    ctx.stroke();

    ctx.save();
    ctx.translate(p.x, p.y);
    ctx.rotate(a.dir > 0 ? head.ang : head.ang + Math.PI);
    ctx.fillStyle = rgba(C.primary, 0.92);
    rr(ctx, -5.5, -3.5, 11, 7, 2);
    ctx.fill();
    ctx.restore();
  }
}

function drawPipeline(t: number) {
  if (!ctx || pipeNodes.length === 0) return;
  const y = pipeNodes[0].y + pipeNodes[0].h / 2;
  for (let i = 0; i < pipeNodes.length - 1; i++) {
    const a = pipeNodes[i], b = pipeNodes[i + 1];
    const ph = (t * 0.35 + i * 0.18) % 1;
    const x = a.x + a.w + (b.x - a.x - a.w) * ph;
    ctx.fillStyle = rgba(C.primary, Math.sin(Math.PI * ph) * 0.75);
    ctx.beginPath();
    ctx.arc(x, y, 2.2, 0, Math.PI * 2);
    ctx.fill();
  }
  const idx = Math.floor(t / 2.6) % pipeNodes.length;
  const nd = pipeNodes[idx];
  ctx.fillStyle = rgba(C.primary, 0.1);
  rr(ctx, nd.x, nd.y, nd.w, nd.h, 6);
  ctx.fill();
  ctx.strokeStyle = rgba(C.primary, 0.45);
  ctx.lineWidth = 1;
  rr(ctx, nd.x, nd.y, nd.w, nd.h, 6);
  ctx.stroke();
}

function drawIot(t: number) {
  if (!ctx) return;
  // 网关脉冲与节点尺寸都跟着 iotR 缩放，区域变高变大时才不会显得空
  const hubR = clamp(iotR * 0.17, 4, 7);
  const ndR = clamp(iotR * 0.075, 2, 3.6);
  for (let k = 0; k < 2; k++) {
    const ph = ((t + k * 1.8) % 3.6) / 3.6;
    ctx.strokeStyle = rgba(C.accent, (1 - ph) * 0.3);
    ctx.lineWidth = 1.1;
    ctx.beginPath();
    ctx.arc(iotHub.x, iotHub.y, hubR * 1.2 + ph * iotR * 0.62, 0, Math.PI * 2);
    ctx.stroke();
  }
  ctx.fillStyle = rgba(C.accent, 0.85);
  ctx.beginPath();
  ctx.arc(iotHub.x, iotHub.y, hubR, 0, Math.PI * 2);
  ctx.fill();

  for (const nd of iotNodes) {
    const br = ndR + ndR * 0.3 * Math.sin((t / 2.4 + nd.phase) * Math.PI * 2);
    ctx.fillStyle = rgba(C.accent, 0.55);
    ctx.beginPath();
    ctx.arc(nd.x, nd.y, br, 0, Math.PI * 2);
    ctx.fill();

    const ph = (t / 4 + nd.phase) % 1;
    if (ph < 0.32) {
      const k = ph / 0.32;
      ctx.fillStyle = rgba(C.accent, Math.sin(Math.PI * k) * 0.55);
      ctx.beginPath();
      ctx.arc(nd.x + (iotHub.x - nd.x) * k, nd.y + (iotHub.y - nd.y) * k, ndR * 0.7, 0, Math.PI * 2);
      ctx.fill();
    }
  }
}

function drawFrame() {
  if (!ctx) return;
  const t = elapsed / 1000;

  // 入场阶段：全量重绘底图，动态元素在最后统一淡入
  if (!introDone) {
    drawBase(ctx, t);
    const a = seg(t, 0.85, 0.4);
    if (a > 0) {
      ctx.save();
      ctx.globalAlpha = a;
      drawFlows(t);
      drawDocks(t);
      drawAgvs();
      drawPipeline(t);
      drawIot(t);
      ctx.restore();
    }
    // 画完即固化底图，之后回到 drawImage 的高性能路径
    if (t >= INTRO_DUR) {
      introDone = true;
      buildStatic();
    }
    return;
  }

  ctx.clearRect(0, 0, W, H);
  if (staticLayer) ctx.drawImage(staticLayer, 0, 0, W, H);
  drawFlows(t);
  drawDocks(t);
  drawAgvs();
  drawPipeline(t);
  drawIot(t);
}

// ==================== 循环 ====================
function updateAgvs(dt: number) {
  for (const a of agvs) {
    if (a.dwell > 0) {
      a.dwell -= dt;
      continue;
    }
    const L = routeLens[a.r];
    a.d += a.dir * a.speed * dt;
    if (a.d >= L) {
      a.d = L;
      a.dir = -1;
      a.dwell = 1.2 + rnd() * 1.6;
    } else if (a.d <= 0) {
      a.d = 0;
      a.dir = 1;
      a.dwell = 1.2 + rnd() * 1.6;
    }
  }
}

function loop(ts: number) {
  rafId = requestAnimationFrame(loop);
  if (paused) {
    lastTs = ts;
    return;
  }
  if (!lastTs) lastTs = ts;
  const dt = Math.min(100, ts - lastTs) / 1000;
  lastTs = ts;
  elapsed += dt * 1000;
  // 入场期间 AGV 停在初始位，画完再开始跑
  if (introDone) updateAgvs(dt);
  drawFrame();
}

function startOrStop() {
  if (rafId) cancelAnimationFrame(rafId);
  rafId = 0;
  // 减弱动效：直接跳到完成态，不播放入场动画
  if (reduce) {
    if (!introDone) {
      introDone = true;
      buildStatic();
    }
    drawFrame();
    return;
  }
  // 页面隐藏：保持当前帧，暂停推进
  if (paused) {
    drawFrame();
    return;
  }
  lastTs = 0;
  rafId = requestAnimationFrame(loop);
}

function resize() {
  const el = wrapRef.value;
  const cv = canvasRef.value;
  if (!el || !cv) return;
  const w = el.clientWidth;
  const h = el.clientHeight;
  if (w <= 0 || h <= 0) return;
  W = w;
  H = h;
  dpr = Math.min(window.devicePixelRatio || 1, 2);
  cv.width = Math.round(w * dpr);
  cv.height = Math.round(h * dpr);
  cv.style.width = w + "px";
  cv.style.height = h + "px";
  ctx = cv.getContext("2d");
  if (!ctx) return;
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  buildScene();
  buildStatic();
  drawFrame();
}

function onVisibility() {
  paused = document.hidden;
  startOrStop();
}

onMounted(() => {
  readColors();
  mq = window.matchMedia("(prefers-reduced-motion: reduce)");
  reduce = mq.matches;
  onMqChange = () => {
    reduce = !!mq?.matches;
    startOrStop();
  };
  mq.addEventListener("change", onMqChange);

  // 主题切换时重取颜色
  mo = new MutationObserver(() => {
    readColors();
    buildStatic();
    drawFrame();
  });
  mo.observe(document.documentElement, { attributes: true, attributeFilter: ["data-theme", "class"] });

  ro = new ResizeObserver(() => resize());
  if (wrapRef.value) ro.observe(wrapRef.value);
  document.addEventListener("visibilitychange", onVisibility);
  resize();
  startOrStop();
});

onBeforeUnmount(() => {
  if (rafId) cancelAnimationFrame(rafId);
  rafId = 0;
  ro?.disconnect();
  mo?.disconnect();
  if (mq && onMqChange) mq.removeEventListener("change", onMqChange);
  document.removeEventListener("visibilitychange", onVisibility);
});
</script>

<template>
  <div class="home-viz">
    <!-- 第一排：1/3 高度，欢迎词居中 -->
    <header class="viz-greet">
      <div class="greet-left">
        <h1 class="greet-hi">
          欢迎使用
          <span class="hi-en">Z</span><span class="hi-accent">C</span><span class="hi-en">NEST</span>
          <span class="hi-cn">众仓</span>
          智能仓储控制系统
        </h1>
        <div class="greet-line"></div>
        <p class="greet-sub">
          Welcome to
          <span class="sub-en">Z</span><span class="sub-accent">C</span><span class="sub-en">NEST</span>
          <span class="sub-cn">众仓</span>
          Intelligent Warehouse Control System
        </p>
      </div>
    </header>

    <!-- 第二排：2/3 高度，左列仓储平面 + 编排链路，右列设备物联 -->
    <div ref="wrapRef" class="viz-canvas-wrap">
      <canvas ref="canvasRef" class="viz-canvas" />
    </div>
  </div>
</template>

<style scoped>
/* 两排共用一个卡片：边框 / 圆角 / 底色都提到这一层，两排内部不再各自起背景 */
.home-viz {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 14px;
  border: 1px solid var(--border);
  border-radius: 10px;
  overflow: hidden;
  background-color: var(--surface);
  /* 底噪网格：铺满整张卡片（含第一排），两排共用一层 */
  background-image:
    repeating-linear-gradient(to right, var(--grid-line, var(--border)) 0 1px, transparent 1px 28px),
    repeating-linear-gradient(to bottom, var(--grid-line, var(--border)) 0 1px, transparent 1px 28px);
}
/* 支持 color-mix 时用 50% 透明度的 border，与原先 canvas 里的 0.5 alpha 一致 */
@supports (color: color-mix(in srgb, red 50%, transparent)) {
  .home-viz {
    --grid-line: color-mix(in srgb, var(--border) 50%, transparent);
  }
}

/* ==================== 第一排（1/3） ==================== */
.viz-greet {
  flex: 0 0 33.333%;
  min-height: 104px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 0 24px;
  text-align: center;
}
.greet-left { min-width: 0; }
.greet-hi {
  margin: 0;
  /* 第一排有 1/3 高度，标题跟着视口高度放大，矮屏不至于挤、大屏不至于空 */
  font-size: clamp(24px, 3.2vh, 34px);
  font-weight: 700;
  letter-spacing: 3px;
  /* 补偿末字后的字距，保证整行真正居中 */
  text-indent: 3px;
  line-height: 1.3;
  color: var(--text);
}
.greet-line {
  width: 56px;
  height: 2px;
  border-radius: 2px;
  margin: 12px auto 10px;
  background: var(--border-strong);
}
/* 品牌字：ZCNEST 与 众仓，配色对齐左上角 logo（C / 众仓 橙色 #f97316） */
.greet-hi .hi-en {
  font-family: "Segoe UI Black", "Segoe UI", "Helvetica Neue", sans-serif;
  font-weight: 900;
  color: var(--text);
}
.greet-hi .hi-accent {
  font-family: "Segoe UI Black", "Segoe UI", "Helvetica Neue", sans-serif;
  font-weight: 900;
  color: #f97316;
}
.greet-hi .hi-cn {
  font-family: "PingFang SC", "Microsoft YaHei", "Noto Sans SC", "Source Han Sans SC", sans-serif;
  font-weight: 700;
  letter-spacing: 1px;
  color: #f97316;
}
.greet-sub {
  margin: 0;
  font-size: 12px;
  font-weight: 500;
  letter-spacing: 1.4px;
  text-indent: 1.4px;
  color: var(--text-muted);
}
/* 副标题内的品牌字，配色同样对齐左上角 logo（C / 众仓 橙色） */
.greet-sub .sub-en {
  font-family: "Segoe UI Black", "Segoe UI", "Helvetica Neue", sans-serif;
  font-weight: 700;
  color: var(--text-muted);
}
.greet-sub .sub-accent {
  font-family: "Segoe UI Black", "Segoe UI", "Helvetica Neue", sans-serif;
  font-weight: 700;
  color: var(--text-muted);
}
.greet-sub .sub-cn {
  font-family: "PingFang SC", "Microsoft YaHei", "Noto Sans SC", "Source Han Sans SC", sans-serif;
  font-weight: 700;
  letter-spacing: 1px;
  color: var(--text-muted);
}

/* 入场：淡入 + 轻微上浮 */
.viz-greet > * {
  animation: greet-in 380ms cubic-bezier(0.215, 0.61, 0.355, 1) both;
}
@keyframes greet-in {
  from { opacity: 0; transform: translateY(6px); }
  to { opacity: 1; transform: none; }
}
@media (prefers-reduced-motion: reduce) {
  .viz-greet > * { animation: none; }
}

/* ==================== 第二排（2/3） ==================== */
.viz-canvas-wrap {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}
.viz-canvas {
  display: block;
}
</style>
