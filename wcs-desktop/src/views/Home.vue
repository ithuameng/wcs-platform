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
const lerp = (a: number, b: number, k: number) => a + (b - a) * k;
const lerpPt = (a: Pt, b: Pt, k: number): Pt => ({ x: lerp(a.x, b.x, k), y: lerp(a.y, b.y, k) });
/** 二次贝塞尔 */
function qbez(a: Pt, c: Pt, b: Pt, k: number): Pt {
  const u = 1 - k;
  return {
    x: u * u * a.x + 2 * u * k * c.x + k * k * b.x,
    y: u * u * a.y + 2 * u * k * c.y + k * k * b.y,
  };
}
function seg(t: number, start: number, dur: number): number {
  return clamp((t - start) / dur, 0, 1);
}
const easeOut = (x: number) => 1 - Math.pow(1 - x, 3);
const easeInOut = (x: number) => (x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2);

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

// ==================== 场景几何 ====================
let area: Rect = { x: 0, y: 0, w: 0, h: 0 };

/** 流程节点：WMS 下发 → 任务入池 → 策略编排 → 调度派发 → 回调完成 */
let nodes: { p: Pt; label: string; hit: number }[] = [];
let spawn: Pt = { x: 0, y: 0 };
let dock: Pt = { x: 0, y: 0 };
let agvHome: Pt = { x: 0, y: 0 };
let laneEnd: Pt = { x: 0, y: 0 };
let pool: Pt = { x: 0, y: 0 };
let rack: { x: number; y: number; w: number; h: number; cells: Pt[] } = {
  x: 0, y: 0, w: 0, h: 0, cells: [],
};

// ==================== 任务状态机 ====================
/** 一次任务经过的全部阶段 */
const STAGES: { name: string; dur: number }[] = [
  { name: "WMS 下发任务", dur: 0.9 },   // 0 左边缘 → N1
  { name: "进入蓄单池", dur: 1.0 },     // 1 N1 → N2
  { name: "策略解析", dur: 1.0 },       // 2 N2 → N3
  { name: "生成步骤链", dur: 1.1 },     // 3 N3 → N4
  { name: "调度派发 AGV", dur: 1.0 },   // 4 N4 → 接驳台
  { name: "AGV 搬运中", dur: 1.7 },     // 5 接驳台 → 货架
  { name: "上架入库", dur: 0.8 },       // 6 托盘升起入槽
  { name: "状态回调 WMS", dur: 1.0 },   // 7 货架 → N5
  { name: "任务闭环", dur: 0.7 },       // 8 完成淡出
];
const STEPS = ["取箱", "接驳", "上架"];
const AMBER = [217, 119, 6];
const GREEN = [5, 150, 105];

interface FlowTask { id: number; stage: number; t: number; cell: number }
let task: FlowTask | null = null;
let taskSeq = 0;
let spawned = 0;
let doneCount = 0;
let gap = 0.4;
let cellFill = [0, 0, 0, 0];
let cellHit = [-1, -1, -1, -1];
let trail: { x: number; y: number; a: number }[] = [];
let sparks: { x: number; y: number; vx: number; vy: number; age: number; life: number; c: number[] }[] = [];

function burst(x: number, y: number, base: number[]) {
  for (let i = 0; i < 14; i++) {
    const ang = Math.random() * Math.PI * 2;
    const sp = 34 + Math.random() * 70;
    sparks.push({
      x, y,
      vx: Math.cos(ang) * sp,
      vy: Math.sin(ang) * sp * 0.7 - 22,
      age: 0,
      life: 0.55 + Math.random() * 0.4,
      c: i % 3 === 0 ? GREEN : i % 3 === 1 ? C.accent : base,
    });
  }
}

function makeTask() {
  taskSeq++;
  spawned++;
  const idx = (taskSeq - 1) % 4;
  if (idx === 0 && taskSeq > 1) cellFill.fill(0);
  task = { id: taskSeq, stage: 0, t: 0, cell: idx };
}

/** 任务在当前阶段的位置 */
function taskPos(tk: FlowTask): Pt {
  const dur = STAGES[tk.stage].dur;
  const k = clamp(tk.t / dur, 0, 1);
  switch (tk.stage) {
    case 0: return lerpPt(spawn, nodes[0].p, easeOut(k));
    case 1: return lerpPt(nodes[0].p, nodes[1].p, easeInOut(k));
    case 2: return lerpPt(nodes[1].p, nodes[2].p, easeInOut(k));
    case 3: return lerpPt(nodes[2].p, nodes[3].p, easeInOut(k));
    case 4: return qbez(nodes[3].p, { x: (nodes[3].p.x + dock.x) / 2 + 30, y: (nodes[3].p.y + dock.y) / 2 }, dock, easeInOut(k));
    case 5: return lerpPt(dock, laneEnd, easeInOut(k));
    case 6: return lerpPt(laneEnd, rack.cells[tk.cell], easeInOut(k));
    case 7: return qbez(rack.cells[tk.cell], { x: (rack.cells[tk.cell].x + nodes[4].p.x) / 2 + 24, y: (rack.cells[tk.cell].y + nodes[4].p.y) / 2 }, nodes[4].p, easeInOut(k));
    default: return nodes[4].p;
  }
}

function advance(tk: FlowTask) {
  tk.stage++;
  tk.t = 0;
  const now = elapsed / 1000;
  // 到达节点脉冲：进入 stage s 表示刚越过节点 s-1（1..4）；回调完成命中 N5
  if (tk.stage >= 1 && tk.stage <= 4) nodes[tk.stage - 1].hit = now;
  if (tk.stage === 8) nodes[4].hit = now;
  if (tk.stage === 5) burst(dock.x, dock.y, C.primary);
  if (tk.stage === 7) {
    cellFill[tk.cell] = 1;
    cellHit[tk.cell] = now;
    const cp = rack.cells[tk.cell];
    burst(cp.x, cp.y, AMBER);
  }
  if (tk.stage >= STAGES.length) {
    doneCount++;
    task = null;
    gap = 0.45 + rnd() * 0.6;
  }
}

function updateTask(dt: number) {
  if (!task) {
    gap -= dt;
    if (gap <= 0) makeTask();
    return;
  }
  const tk = task;
  tk.t += dt;
  if (tk.t >= STAGES[tk.stage].dur) advance(tk);
  // 尾迹采样
  if (tk.stage <= 6) {
    const p = taskPos(tk);
    trail.push({ x: p.x, y: p.y, a: 1 });
    if (trail.length > 18) trail.shift();
  }
  for (const tr of trail) tr.a -= dt * 1.7;
  while (trail.length && trail[0].a <= 0) trail.shift();
  for (let i = sparks.length - 1; i >= 0; i--) {
    const s = sparks[i];
    s.age += dt;
    if (s.age >= s.life) { sparks.splice(i, 1); continue; }
    s.x += s.vx * dt;
    s.y += s.vy * dt;
    s.vy += 55 * dt;
  }
}

// ==================== 布局 ====================
function buildScene() {
  seed = 20240917;
  const pad = 14;
  area = { x: pad, y: pad, w: Math.max(60, W - pad * 2), h: Math.max(60, H - pad * 2) };

  const ny = area.y + area.h * 0.18;
  const fr = [0.07, 0.26, 0.45, 0.64, 0.93];
  nodes = ["WMS 下发", "任务入池", "策略编排", "调度派发", "回调完成"].map((label, i) => ({
    p: { x: area.x + fr[i] * area.w, y: ny },
    label,
    hit: -1,
  }));
  spawn = { x: area.x - 8, y: ny };

  const laneY = area.y + area.h * 0.68;
  dock = { x: nodes[3].p.x, y: laneY };
  const rackX = area.x + area.w * 0.87;
  laneEnd = { x: rackX - 24, y: laneY };
  agvHome = { x: dock.x - 26, y: laneY };
  pool = { x: nodes[1].p.x, y: laneY };

  rack = {
    x: rackX - 9,
    y: area.y + area.h * 0.4,
    w: 18,
    h: area.h * 0.5,
    cells: [],
  };
  for (let i = 0; i < 4; i++) {
    rack.cells.push({ x: rackX, y: rack.y + rack.h * (0.12 + 0.25 * i) });
  }
  task = null;
  taskSeq = 0;
  spawned = 0;
  doneCount = 0;
  gap = 0.4;
  cellFill = [0, 0, 0, 0];
  cellHit = [-1, -1, -1, -1];
  trail = [];
  sparks = [];
}

// ==================== 静态层 ====================
const INTRO_DUR = 1.7;
let introDone = false;

function drawBase(g: CanvasRenderingContext2D, t: number) {
  g.clearRect(0, 0, W, H);
  g.textBaseline = "middle";

  // 1. 流程主管线（N1 → N5）
  const pLine = easeOut(seg(t, 0.05, 0.45));
  if (pLine > 0) {
    g.strokeStyle = rgba(C.border, 0.9 * pLine);
    g.lineWidth = 1.2;
    g.setLineDash([5, 6]);
    g.beginPath();
    g.moveTo(nodes[0].p.x, nodes[0].p.y);
    g.lineTo(nodes[0].p.x + (nodes[4].p.x - nodes[0].p.x) * pLine, nodes[0].p.y);
    g.stroke();
    g.setLineDash([]);
  }

  // 2. 支线：调度派发 ↓ 接驳台 / 货架 ↑ 回调完成 / 入池 ↓ 待命池
  const pBranch = easeOut(seg(t, 0.4, 0.45));
  if (pBranch > 0) {
    g.strokeStyle = rgba(C.border, 0.8 * pBranch);
    g.lineWidth = 1.1;
    g.setLineDash([3, 6]);
    g.beginPath();
    g.moveTo(dock.x, nodes[3].p.y + 12);
    g.lineTo(dock.x, dock.y - 12);
    g.moveTo(rack.cells[3].x + 12, rack.cells[3].y);
    g.quadraticCurveTo((rack.cells[3].x + nodes[4].p.x) / 2 + 24, (rack.cells[3].y + nodes[4].p.y) / 2, nodes[4].p.x, nodes[4].p.y - 12);
    g.moveTo(pool.x, nodes[1].p.y + 12);
    g.lineTo(pool.x, pool.y - 16);
    g.stroke();
    g.setLineDash([]);
  }

  // 3. 流程节点：圆环 + 内芯 + 标签
  g.font = `600 11px ${FONT}`;
  g.textAlign = "center";
  for (let i = 0; i < nodes.length; i++) {
    const p = easeOut(seg(t, 0.15 + i * 0.07, 0.3));
    if (p <= 0) continue;
    const n = nodes[i];
    const dy = (1 - p) * -6;
    g.strokeStyle = rgba(C.primary, 0.75 * p);
    g.lineWidth = 1.3;
    g.beginPath();
    g.arc(n.p.x, n.p.y + dy, 9 * p, 0, Math.PI * 2);
    g.stroke();
    g.fillStyle = rgba(C.primary, 0.5 * p);
    g.beginPath();
    g.arc(n.p.x, n.p.y + dy, 3 * p, 0, Math.PI * 2);
    g.fill();
    g.fillStyle = rgba(C.text2, p);
    g.fillText(n.label, n.p.x, n.p.y + dy + 24);
  }

  // 4. 待命池：叠放的待编排任务卡
  const pPool = easeOut(seg(t, 0.55, 0.35));
  if (pPool > 0) {
    for (let i = 0; i < 3; i++) {
      g.fillStyle = rgba(C.border, (0.5 - i * 0.1) * pPool);
      rr(g, pool.x - 22, pool.y - 6 - i * 5, 44, 10, 3);
      g.fill();
      g.strokeStyle = rgba(C.muted, 0.5 * pPool);
      g.lineWidth = 1;
      rr(g, pool.x - 22, pool.y - 6 - i * 5, 44, 10, 3);
      g.stroke();
    }
    g.font = `500 9px ${FONT}`;
    g.fillStyle = rgba(C.muted, pPool);
    g.fillText("待命池", pool.x, pool.y + 22);
  }

  // 5. 巷道 + 接驳台 + 货架
  const pMap = easeOut(seg(t, 0.7, 0.45));
  if (pMap > 0) {
    // 巷道
    g.strokeStyle = rgba(C.muted, 0.55 * pMap);
    g.lineWidth = 1.4;
    g.setLineDash([7, 5]);
    g.beginPath();
    g.moveTo(dock.x - 20, laneEnd.y);
    g.lineTo(dock.x - 20 + (laneEnd.x - dock.x + 20) * pMap, laneEnd.y);
    g.stroke();
    g.setLineDash([]);
    // 接驳台
    g.fillStyle = rgba(C.primary, 0.14 * pMap);
    rr(g, dock.x - 16, dock.y - 10, 32, 20, 4);
    g.fill();
    g.strokeStyle = rgba(C.primary, 0.55 * pMap);
    g.lineWidth = 1.1;
    rr(g, dock.x - 16, dock.y - 10, 32, 20, 4);
    g.stroke();
    // 货架外框与库位
    g.strokeStyle = rgba(C.muted, 0.6 * pMap);
    g.lineWidth = 1.1;
    rr(g, rack.x, rack.y, rack.w, rack.h, 3);
    g.stroke();
    for (let i = 0; i < rack.cells.length; i++) {
      const cp = rack.cells[i];
      g.strokeStyle = rgba(C.muted, 0.45 * pMap);
      rr(g, cp.x - 7, cp.y - 9, 14, 18, 2);
      g.stroke();
    }
    // 标签
    g.font = `500 9px ${FONT}`;
    g.textAlign = "left";
    g.fillStyle = rgba(C.muted, pMap);
    g.fillText("接驳台", dock.x + 22, dock.y);
    g.textAlign = "right";
    g.fillText("货架 A 区", rack.x - 8, rack.y - 10);
    g.textAlign = "center";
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
function drawToken(g: CanvasRenderingContext2D, p: Pt, ang: number) {
  const grad = g.createRadialGradient(p.x, p.y, 0, p.x, p.y, 12);
  grad.addColorStop(0, rgba(C.accent, 0.3));
  grad.addColorStop(1, rgba(C.accent, 0));
  g.fillStyle = grad;
  g.beginPath();
  g.arc(p.x, p.y, 12, 0, Math.PI * 2);
  g.fill();
  g.save();
  g.translate(p.x, p.y);
  g.rotate(ang);
  g.fillStyle = rgba(C.primary, 0.95);
  rr(g, -5, -4, 10, 8, 2);
  g.fill();
  g.strokeStyle = rgba(C.text2, 0.4);
  g.lineWidth = 1;
  rr(g, -5, -4, 10, 8, 2);
  g.stroke();
  g.restore();
}

function drawChips(g: CanvasRenderingContext2D, p: Pt, ang: number, k: number) {
  // 步骤链：三枚胶囊沿运动方向后排开
  for (let j = 0; j < STEPS.length; j++) {
    const off = 13 + j * 17;
    const q = { x: p.x - Math.cos(ang) * off, y: p.y - Math.sin(ang) * off - (j === 1 ? 0 : 0) };
    const a = clamp(k * 3 - j, 0, 1);
    if (a <= 0) continue;
    g.globalAlpha = a;
    g.fillStyle = rgba(C.accent, 0.14);
    rr(g, q.x - 12, q.y - 7, 24, 14, 7);
    g.fill();
    g.strokeStyle = rgba(C.accent, 0.65);
    g.lineWidth = 1;
    rr(g, q.x - 12, q.y - 7, 24, 14, 7);
    g.stroke();
    g.font = `500 9px ${FONT}`;
    g.textAlign = "center";
    g.textBaseline = "middle";
    g.fillStyle = rgba(C.text2, 0.9);
    g.fillText(STEPS[j], q.x, q.y + 0.5);
    g.globalAlpha = 1;
  }
}

function drawAgv(g: CanvasRenderingContext2D, p: Pt, carrying: boolean) {
  // 底部光晕
  const grad = g.createRadialGradient(p.x, p.y + 3, 0, p.x, p.y + 3, 14);
  grad.addColorStop(0, rgba(C.primary, 0.22));
  grad.addColorStop(1, rgba(C.primary, 0));
  g.fillStyle = grad;
  g.beginPath();
  g.arc(p.x, p.y + 3, 14, 0, Math.PI * 2);
  g.fill();
  // 车体
  g.fillStyle = rgba(C.primary, 0.92);
  rr(g, p.x - 8, p.y - 7, 16, 14, 3);
  g.fill();
  g.strokeStyle = rgba(C.text2, 0.35);
  g.lineWidth = 1;
  rr(g, p.x - 8, p.y - 7, 16, 14, 3);
  g.stroke();
  // 顶载托盘
  if (carrying) {
    g.fillStyle = rgba(AMBER, 0.9);
    rr(g, p.x - 5, p.y - 13, 10, 7, 1.5);
    g.fill();
  }
  // 前向指示灯
  g.fillStyle = rgba(C.accent, 0.95);
  g.beginPath();
  g.arc(p.x + 8, p.y, 1.8, 0, Math.PI * 2);
  g.fill();
}

function drawFlow(g: CanvasRenderingContext2D, t: number) {
  // 1. 主管线流动虚线
  g.strokeStyle = rgba(C.accent, 0.28);
  g.lineWidth = 1.4;
  g.setLineDash([4, 26]);
  g.lineDashOffset = -((t * 22) % 30);
  g.beginPath();
  g.moveTo(nodes[0].p.x, nodes[0].p.y);
  g.lineTo(nodes[4].p.x, nodes[0].p.y);
  g.stroke();
  g.setLineDash([]);

  // 2. 巷道流向箭头
  g.strokeStyle = rgba(C.accent, 0.3);
  g.lineWidth = 1.2;
  for (let i = 0; i < 5; i++) {
    const x = dock.x + 10 + ((i * 34 + t * 26) % Math.max(30, laneEnd.x - dock.x - 10));
    if (x > laneEnd.x - 4) continue;
    g.beginPath();
    g.moveTo(x - 4, laneEnd.y - 3.5);
    g.lineTo(x + 2, laneEnd.y);
    g.lineTo(x - 4, laneEnd.y + 3.5);
    g.stroke();
  }

  // 3. 待命池呼吸
  const br = 0.35 + 0.2 * Math.sin(t * 2.2);
  g.strokeStyle = rgba(C.accent, br);
  g.lineWidth = 1;
  rr(g, pool.x - 22, pool.y - 16, 44, 10, 3);
  g.stroke();

  // 4. 节点脉冲
  const now = t;
  for (const n of nodes) {
    if (n.hit < 0) continue;
    const ph = (now - n.hit) / 0.8;
    if (ph >= 1) { n.hit = -1; continue; }
    g.strokeStyle = rgba(C.accent, (1 - ph) * 0.6);
    g.lineWidth = 1.4;
    g.beginPath();
    g.arc(n.p.x, n.p.y, 7 + ph * 14, 0, Math.PI * 2);
    g.stroke();
    if (ph < 0.4) {
      g.fillStyle = rgba(C.accent, (1 - ph / 0.4) * 0.5);
      g.beginPath();
      g.arc(n.p.x, n.p.y, 9, 0, Math.PI * 2);
      g.fill();
    }
  }

  // 5. 库位填充 + 落槽涟漪
  for (let i = 0; i < rack.cells.length; i++) {
    const cp = rack.cells[i];
    if (cellFill[i] > 0) {
      g.fillStyle = rgba(AMBER, 0.85);
      rr(g, cp.x - 6, cp.y - 8, 12, 16, 2);
      g.fill();
    }
    if (cellHit[i] >= 0) {
      const ph = (now - cellHit[i]) / 0.9;
      if (ph >= 1) { cellHit[i] = -1; continue; }
      g.strokeStyle = rgba(GREEN, (1 - ph) * 0.7);
      g.lineWidth = 1.4;
      g.beginPath();
      g.arc(cp.x, cp.y, 6 + ph * 16, 0, Math.PI * 2);
      g.stroke();
    }
  }

  // 6. 尾迹
  for (const tr of trail) {
    if (tr.a <= 0) continue;
    g.fillStyle = rgba(C.primary, tr.a * 0.22);
    g.beginPath();
    g.arc(tr.x, tr.y, 2.4, 0, Math.PI * 2);
    g.fill();
  }

  // 7. 空闲 AGV 待命呼吸
  if (!task || task.stage < 4) {
    const breathe = Math.sin(t * 2.6) * 1.2;
    drawAgv(g, { x: agvHome.x, y: agvHome.y + breathe * 0.3 }, false);
  }

  // 8. 当前任务
  const tk = task;
  if (tk) {
    const p = taskPos(tk);
    if (tk.stage === 5) {
      drawAgv(g, p, true);
    } else if (tk.stage === 6) {
      // AGV 停在巷道尽头，托盘升起入槽
      drawAgv(g, laneEnd, false);
      const liftK = easeInOut(clamp(tk.t / STAGES[6].dur, 0, 1));
      g.fillStyle = rgba(AMBER, 0.9);
      rr(g, lerp(laneEnd.x - 5, p.x - 6, liftK), lerp(laneEnd.y - 6, p.y - 8, liftK), 10, 7, 1.5);
      g.fill();
      g.strokeStyle = rgba(C.accent, 0.3 * (1 - liftK) + 0.1);
      g.lineWidth = 1;
      g.beginPath();
      g.moveTo(laneEnd.x, laneEnd.y - 4);
      g.lineTo(p.x, p.y - 4);
      g.stroke();
    } else if (tk.stage >= STAGES.length - 1) {
      // 完成淡出
      const fade = 1 - clamp(tk.t / STAGES[8].dur, 0, 1);
      g.globalAlpha = fade;
      drawToken(g, p, 0);
      g.globalAlpha = 1;
    } else {
      const ang =
        tk.stage === 0
          ? Math.atan2(nodes[0].p.y - spawn.y, nodes[0].p.x - spawn.x)
          : tk.stage === 4
            ? Math.atan2(dock.y - nodes[3].p.y, dock.x - nodes[3].p.x)
            : tk.stage === 7
              ? Math.atan2(nodes[4].p.y - rack.cells[tk.cell].y, nodes[4].p.x - rack.cells[tk.cell].x)
              : 0;
      drawToken(g, p, ang);
      if (tk.stage >= 3) drawChips(g, p, ang, clamp(tk.t / 0.5, 0, 1));
    }
  }

  // 9. 粒子
  for (const s of sparks) {
    const a = 1 - s.age / s.life;
    g.fillStyle = rgba(s.c, a * 0.85);
    g.beginPath();
    g.arc(s.x, s.y, 1.8, 0, Math.PI * 2);
    g.fill();
  }

  // 10. HUD：标题 + 统计 + 当前阶段
  g.textAlign = "left";
  g.textBaseline = "middle";
  g.font = `600 11px ${FONT}`;
  g.fillStyle = rgba(C.text2, 0.95);
  g.fillText("任务编排全流程", area.x + 2, area.y + 10);
  g.font = `500 10px ${FONT}`;
  g.fillStyle = rgba(C.muted, 0.95);
  g.textAlign = "right";
  g.fillText(`下发 ${spawned} · 完成 ${doneCount}`, area.x + area.w - 2, area.y + 10);
  g.textAlign = "left";
  if (tk) {
    g.fillStyle = rgba(C.primary, 0.95);
    g.fillText(
      `T-${String(tk.id).padStart(3, "0")} · ${STAGES[Math.min(tk.stage, STAGES.length - 1)].name}`,
      area.x + 2,
      area.y + area.h - 10,
    );
    g.textAlign = "right";
    g.fillStyle = rgba(C.muted, 0.9);
    g.fillText(`库位 A-${String(tk.cell + 1).padStart(2, "0")} · AGV-01`, area.x + area.w - 2, area.y + area.h - 10);
    g.textAlign = "left";
  }
}

function drawFrame() {
  if (!ctx) return;
  const t = elapsed / 1000;

  if (!introDone) {
    drawBase(ctx, t);
    const a = seg(t, 0.9, 0.4);
    if (a > 0) {
      ctx.save();
      ctx.globalAlpha = a;
      drawFlow(ctx, t);
      ctx.restore();
    }
    if (t >= INTRO_DUR) {
      introDone = true;
      buildStatic();
    }
    return;
  }

  ctx.clearRect(0, 0, W, H);
  if (staticLayer) ctx.drawImage(staticLayer, 0, 0, W, H);
  drawFlow(ctx, t);
}

// ==================== 循环 ====================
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
  if (introDone) updateTask(dt);
  drawFrame();
}

function startOrStop() {
  if (rafId) cancelAnimationFrame(rafId);
  rafId = 0;
  if (reduce) {
    if (!introDone) {
      introDone = true;
      buildStatic();
    }
    drawFrame();
    return;
  }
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

    <!-- 第二排：2/3 高度，任务编排全流程动画 -->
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
