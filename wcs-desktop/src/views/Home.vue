<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount } from "vue";

defineOptions({ inheritAttrs: false });

interface Pt { x: number; y: number }
interface Rect { x: number; y: number; w: number; h: number }

/** 一个被编排的任务：A → 0..k-1 个中转节点 → B */
interface OrchTask {
  pts: Pt[];      // 完整路径点
  names: string[]; // 与 pts 对应的名字（A / N1.. / B）
  cum: number[];  // 每段累计长度
  len: number;    // 总长
  d: number;      // 已走距离
  speed: number;  // px/s
  k: number;      // 编排步数（段数）
  wait: number;   // 到达 B 后停留秒数
  done: boolean;
}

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

let iotArea: Rect = { x: 0, y: 0, w: 0, h: 0 };
/** 三个分区的外框（内容区在其内部再内缩） */
let panels: { title: string; x: number; y: number; w: number; h: number }[] = [];
/** 物联覆盖圈半径：按区域短边取，避免区域变高后被拉成细长椭圆 */
let iotR = 0;

let iotHub: Pt = { x: 0, y: 0 };
let iotNodes: { x: number; y: number; phase: number }[] = [];

/** 编排场锚点：orchPts[0]=A 起点、orchPts[1]=B 终点，之后为候选中转节点 N1..N6 */
let orchPts: Pt[] = [];
/** 当前正在执行的任务（A → 若干中转 → B 的编排路径） */
let task: OrchTask | null = null;
let taskSeq = 0;
let nextTask = 0;
/** 各中转节点最近一次"货物到达"时刻（秒），-1 表示无脉冲 */
let nodeHit: number[] = [];

/** 候选中转节点归一化坐标：N1..N3 上排，N4..N6 下排 */
const NODE_DEF: [number, number][] = [
  [0.28, 0.28], [0.5, 0.24], [0.72, 0.28],
  [0.28, 0.76], [0.5, 0.8], [0.72, 0.76],
];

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

  // 左列占一半：任务编排动画整列；右列整列给设备物联
  let leftW = (inner - colGap) * 0.5;
  let rightW = inner - colGap - leftW;
  // 容器极窄时等分退化，避免两列最小宽度相加后溢出
  if (leftW < 80 || rightW < 80) {
    leftW = Math.max(20, (inner - colGap) / 2);
    rightW = leftW;
  }

  panels = [
    { title: "任务编排 · 分步执行", x: pad, y: wy, w: leftW, h: availH },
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
  iotArea = inset(1);

  // ---- 编排场：A/B 端点 + 候选中转节点 ----
  const mw = (nx: number, ny: number): Pt => ({
    x: warehouse.x + nx * warehouse.w,
    y: warehouse.y + ny * warehouse.h,
  });
  orchPts = [
    mw(0.055, 0.5),
    mw(0.945, 0.5),
    ...NODE_DEF.map(p => mw(p[0], p[1])),
  ];
  nodeHit = NODE_DEF.map(() => -1);
  task = null;
  taskSeq = 0;
  nextTask = 0.5;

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

  // 3. A/B 端点：外环 + 内芯 + 标签（Origin / Dest.）
  g.font = `600 11px ${FONT}`;
  g.textAlign = "center";
  g.textBaseline = "middle";
  for (let i = 0; i < 2; i++) {
    const p = easeOut(seg(t, 0.18 + i * 0.06, 0.3));
    if (p <= 0) continue;
    const a = orchPts[i];
    g.strokeStyle = rgba(C.primary, p);
    g.lineWidth = 1.3;
    g.beginPath();
    g.arc(a.x, a.y, 10 * p, 0, Math.PI * 2);
    g.stroke();
    g.fillStyle = rgba(C.primary, 0.85 * p);
    g.beginPath();
    g.arc(a.x, a.y, 3, 0, Math.PI * 2);
    g.fill();
    g.fillStyle = rgba(C.text2, p);
    g.fillText(i === 0 ? "A" : "B", a.x, a.y - 17);
    g.font = `500 9px ${FONT}`;
    g.fillStyle = rgba(C.muted, 0.95 * p);
    g.fillText(i === 0 ? "Origin" : "Dest.", a.x, a.y + 17);
    g.font = `600 11px ${FONT}`;
  }

  // 4. 候选中转节点 N1..N6：空环 + 编号
  g.font = `500 10px ${FONT}`;
  for (let i = 0; i < nodeHit.length; i++) {
    const p = easeOut(seg(t, 0.3 + i * 0.05, 0.3));
    if (p <= 0) continue;
    const a = orchPts[i + 2];
    const dy = (1 - p) * 6;
    g.strokeStyle = rgba(C.border, p);
    g.lineWidth = 1.2;
    g.beginPath();
    g.arc(a.x, a.y + dy, 8, 0, Math.PI * 2);
    g.stroke();
    g.fillStyle = rgba(C.text2, 0.85 * p);
    g.fillText(`N${i + 1}`, a.x, a.y + dy + 14);
  }

  // 5. A→B 直达虚线：理想路径的对照
  const pAB = easeOut(seg(t, 0.5, 0.4));
  if (pAB > 0) {
    const a0 = orchPts[0], a1 = orchPts[1];
    g.setLineDash([4, 6]);
    g.strokeStyle = rgba(C.muted, 0.55 * pAB);
    g.lineWidth = 1.2;
    g.beginPath();
    g.moveTo(a0.x, a0.y);
    g.lineTo(a0.x + (a1.x - a0.x) * pAB, a0.y + (a1.y - a0.y) * pAB);
    g.stroke();
    g.setLineDash([]);
  }

  // 6. IoT 覆盖范围圈：由内向外展开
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

  // 7. IoT 节点：从网关"弹出"到位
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
/** 取任务路径上距离 d 处的位置与朝向 */
function taskPointAt(tk: OrchTask, d: number): { p: Pt; ang: number } {
  let i = 0;
  while (i < tk.cum.length - 2 && tk.cum[i + 1] < d) i++;
  const s0 = tk.cum[i];
  const s1 = tk.cum[i + 1];
  const k = s1 > s0 ? clamp((d - s0) / (s1 - s0), 0, 1) : 0;
  const a = tk.pts[i], b = tk.pts[i + 1];
  return {
    p: { x: a.x + (b.x - a.x) * k, y: a.y + (b.y - a.y) * k },
    ang: Math.atan2(b.y - a.y, b.x - a.x),
  };
}

/** 任务编排动画：当前任务的路径高亮 + 货物 + 中转脉冲 + HUD 文案 */
function drawOrch(t: number) {
  if (!ctx) return;
  drawOrchAnchors(t);
  const tk = task;
  if (!tk) return;

  ctx.save();
  ctx.lineJoin = "round";
  ctx.lineCap = "round";

  // 1. 编排路径：淡色粗底 + 流动虚线
  ctx.strokeStyle = rgba(C.primary, 0.16);
  ctx.lineWidth = 3.4;
  ctx.beginPath();
  ctx.moveTo(tk.pts[0].x, tk.pts[0].y);
  for (let i = 1; i < tk.pts.length; i++) ctx.lineTo(tk.pts[i].x, tk.pts[i].y);
  ctx.stroke();

  ctx.setLineDash([5, 27]);
  ctx.lineDashOffset = -((t * 24) % 32);
  ctx.strokeStyle = rgba(C.accent, 0.5);
  ctx.lineWidth = 1.6;
  ctx.stroke();
  ctx.setLineDash([]);

  // 2. 已走过的部分：用高亮色描一遍，形成"进度感"
  if (tk.d > 0) {
    ctx.strokeStyle = rgba(C.primary, 0.5);
    ctx.lineWidth = 2;
    ctx.beginPath();
    ctx.moveTo(tk.pts[0].x, tk.pts[0].y);
    let i = 0;
    while (i < tk.cum.length - 1 && tk.cum[i + 1] <= tk.d) {
      ctx.lineTo(tk.pts[i + 1].x, tk.pts[i + 1].y);
      i++;
    }
    const segEnd = taskPointAt(tk, tk.d).p;
    ctx.lineTo(segEnd.x, segEnd.y);
    ctx.stroke();
  }

  // 3. 货物：光晕 + 尾迹 + 小货箱
  const head = taskPointAt(tk, tk.d);
  const p = head.p;
  const grad = ctx.createRadialGradient(p.x, p.y, 0, p.x, p.y, 12);
  grad.addColorStop(0, rgba(C.accent, 0.3));
  grad.addColorStop(1, rgba(C.accent, 0));
  ctx.fillStyle = grad;
  ctx.beginPath();
  ctx.arc(p.x, p.y, 12, 0, Math.PI * 2);
  ctx.fill();

  const back = clamp(tk.d - 20, 0, tk.len);
  const bp = taskPointAt(tk, back).p;
  const lg = ctx.createLinearGradient(bp.x, bp.y, p.x, p.y);
  lg.addColorStop(0, rgba(C.primary, 0));
  lg.addColorStop(1, rgba(C.primary, 0.55));
  ctx.strokeStyle = lg;
  ctx.lineWidth = 2.6;
  ctx.beginPath();
  ctx.moveTo(bp.x, bp.y);
  ctx.lineTo(p.x, p.y);
  ctx.stroke();

  ctx.save();
  ctx.translate(p.x, p.y);
  ctx.rotate(head.ang);
  ctx.fillStyle = rgba(C.primary, 0.95);
  rr(ctx, -5, -4, 10, 8, 2);
  ctx.fill();
  ctx.strokeStyle = rgba(C.text2, 0.4);
  ctx.lineWidth = 1;
  rr(ctx, -5, -4, 10, 8, 2);
  ctx.stroke();
  ctx.restore();

  // 4. 中转节点到达脉冲：扩散圈 + 短暂实心
  for (let i = 0; i < nodeHit.length; i++) {
    const h = nodeHit[i];
    if (h < 0) continue;
    const ph = clamp((t - h) / 0.8, 0, 1);
    if (ph >= 1) {
      nodeHit[i] = -1;
      continue;
    }
    const a = orchPts[i + 2];
    ctx.strokeStyle = rgba(C.accent, (1 - ph) * 0.6);
    ctx.lineWidth = 1.4;
    ctx.beginPath();
    ctx.arc(a.x, a.y, 6 + ph * 13, 0, Math.PI * 2);
    ctx.stroke();
    if (ph < 0.4) {
      ctx.fillStyle = rgba(C.accent, (1 - ph / 0.4) * 0.55);
      ctx.beginPath();
      ctx.arc(a.x, a.y, 8, 0, Math.PI * 2);
      ctx.fill();
    }
  }
  ctx.restore();

  // 5. HUD 文案：任务号 / 编排步数 / 当前步
  let si = 0;
  while (si < tk.cum.length - 2 && tk.cum[si + 1] <= tk.d) si++;
  ctx.font = `600 11px ${FONT}`;
  ctx.textAlign = "left";
  ctx.textBaseline = "middle";
  ctx.fillStyle = rgba(C.text2, 0.95);
  ctx.fillText(
    `T-${String(taskSeq).padStart(3, "0")} · ${tk.k} 步编排 · 第 ${si + 1}/${tk.k} 步`,
    warehouse.x + 4,
    warehouse.y + 12,
  );
  ctx.font = `500 10px ${FONT}`;
  ctx.fillStyle = rgba(C.muted, 0.9);
  ctx.fillText(`${tk.names[si]} → ${tk.names[si + 1]}`, warehouse.x + 4, warehouse.y + 26);
}

/** A/B 端点呼吸环 */
function drawOrchAnchors(t: number) {
  if (!ctx) return;
  const period = 3.4;
  for (let i = 0; i < 2; i++) {
    const a = orchPts[i];
    const ph = ((t + i * 1.7) % period) / period;
    ctx.strokeStyle = rgba(C.primary, (1 - ph) * 0.3);
    ctx.lineWidth = 1.2;
    ctx.beginPath();
    ctx.arc(a.x, a.y, 8 + ph * 12, 0, Math.PI * 2);
    ctx.stroke();
  }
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
      drawOrch(t);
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
  drawOrch(t);
  drawIot(t);
}

// ==================== 循环 ====================
/** 生成一个新任务：随机编排为 1 步直发 / 2 步中转 / 3 步蛇形接力 */
function makeTask() {
  taskSeq++;
  const r = rnd();
  const mids: number[] = [];
  if (r < 0.35) {
    // 1 步：A → B 直发
  } else if (r < 0.75) {
    // 2 步：A → 中列节点 → B
    mids.push(rnd() > 0.5 ? 1 : 4); // N2 / N5
  } else {
    // 3 步：A → 左列 → 右列 → B
    mids.push(rnd() > 0.5 ? 0 : 3); // 左列 N1 / N4
    mids.push(rnd() > 0.5 ? 2 : 5); // 右列 N3 / N6
  }
  const pts = [orchPts[0], ...mids.map(i => orchPts[i + 2]), orchPts[1]];
  const names = ["A", ...mids.map(i => `N${i + 1}`), "B"];
  const cum = [0];
  for (let i = 1; i < pts.length; i++) cum.push(cum[i - 1] + dist(pts[i - 1], pts[i]));
  const len = cum[cum.length - 1];
  task = {
    pts,
    names,
    cum,
    len,
    d: 0,
    speed: len / (3.2 + rnd() * 2.2),
    k: mids.length + 1,
    wait: 0,
    done: false,
  };
  nodeHit.fill(-1);
}

function updateTask(dt: number) {
  if (!task) {
    nextTask -= dt;
    if (nextTask <= 0) makeTask();
    return;
  }
  const tk = task;
  if (tk.done) {
    tk.wait -= dt;
    if (tk.wait <= 0) {
      task = null;
      nextTask = 0.5 + rnd() * 1.0;
    }
    return;
  }
  const prevD = tk.d;
  tk.d += tk.speed * dt;
  // 货物越过中转节点时记录到达时刻（画脉冲）
  for (let i = 0; i < tk.pts.length - 2; i++) {
    const b = tk.cum[i + 1];
    if (prevD < b && tk.d >= b) nodeHit[i] = elapsed / 1000;
  }
  if (tk.d >= tk.len) {
    tk.d = tk.len;
    tk.done = true;
    tk.wait = 0.9 + rnd() * 0.5;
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
  // 入场期间任务停在初始位，画完再开始跑
  if (introDone) updateTask(dt);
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
        <h1 class="greet-hi">欢迎使用智能仓储控制系统</h1>
        <div class="greet-line"></div>
        <p class="greet-sub">Welcome to Intelligent Warehouse Control System</p>
      </div>
    </header>

    <!-- 第二排：2/3 高度，左列任务编排动画，右列设备物联 -->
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
.greet-sub {
  margin: 0;
  font-size: 12px;
  font-weight: 500;
  letter-spacing: 1.4px;
  text-indent: 1.4px;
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
