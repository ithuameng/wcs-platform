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

let seed = 20240917;
function rnd(): number {
  seed = (seed * 1103515245 + 12345) & 0x7fffffff;
  return seed / 0x7fffffff;
}

const C = {
  primary: [59, 130, 246],
  accent: [34, 211, 238],
  muted: [148, 163, 184],
  border: [227, 232, 240],
  text2: [71, 85, 105],
};
const AMBER = [217, 119, 6];
const GREEN = [5, 150, 105];
const PURPLE = [139, 92, 246];
const RED = [239, 68, 68];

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

/** 顶排编排链模块：WMS → 蓄单池 → 策略编排 → 资源锁 → 任务队列，右侧独立可靠回调 */
interface Module { p: Pt; label: string; sub: string; kind: string; hit: number; w: number }
let mods: Module[] = [];
let mWms: Module, mPool: Module, mStrat: Module, mLock: Module, mStep: Module, mCb: Module;

/** 现场执行带 */
let bandY = 0;
let ptCustom: Pt = { x: 0, y: 0 };
let ptPlc: Pt = { x: 0, y: 0 };
let ptDock: Pt = { x: 0, y: 0 };
let ptLaneEnd: Pt = { x: 0, y: 0 };
let agvHome: Pt = { x: 0, y: 0 };
let rack: { x: number; y: number; w: number; h: number; cells: Pt[] } = { x: 0, y: 0, w: 0, h: 0, cells: [] };
let poolStack: Pt = { x: 0, y: 0 };

// ==================== 步骤类型 ====================
type StepType = "agv" | "plc" | "custom";
const TYPE_NAME: Record<StepType, string> = { agv: "AGV", plc: "PLC", custom: "自定义" };
function typeColor(t: StepType): number[] {
  return t === "agv" ? C.primary : t === "plc" ? C.accent : PURPLE;
}

interface ExecStep {
  type: StepType;
  label: string;
  from: Pt;
  to: Pt;        // 移动终点（lift 时为库位）
  lift: boolean; // 是否含 laneEnd→库位 的提升段
  moveDur: number;
  workDur: number;
}
interface FlowTask {
  id: number;
  stage: number;
  t: number;
  cell: number;
  steps: ExecStep[];
  retry: boolean;
}

let task: FlowTask | null = null;
let taskSeq = 0;
let spawned = 0;
let doneCount = 0;
let gap = 0.5;
let cellFill = [0, 0, 0, 0];
let cellHit = [-1, -1, -1, -1];

interface TrailPt { x: number; y: number; a: number }
let trail: TrailPt[] = [];
interface Spark { x: number; y: number; vx: number; vy: number; age: number; life: number; c: number[] }
let sparks: Spark[] = [];
interface Ring { x: number; y: number; age: number; life: number; max: number; c: number[] }
let rings: Ring[] = [];
interface FloatText { x: number; y: number; age: number; life: number; text: string; c: number[] }
let floats: FloatText[] = [];
interface Dust { x: number; y: number; vy: number; ph: number; r: number }
let dust: Dust[] = [];
interface Mote { p: number; from: Pt; c: number[]; drift: number }
let motes: Mote[] = [];
let moteAcc = 0;

/** AGV 平滑跟随的目标位置与当前位置 */
let agvTarget: Pt = { x: 0, y: 0 };
let agvPos: Pt = { x: 0, y: 0 };

const PIPE_NAMES = ["WMS 下发任务", "蓄单池排队", "策略编排 · 生成步骤链", "资源锁定 · 库位/巷道", "步骤引擎 · 按序下发执行", "调度派发"];

function burst(x: number, y: number, base: number[], n = 14) {
  for (let i = 0; i < n; i++) {
    const ang = Math.random() * Math.PI * 2;
    const sp = 34 + Math.random() * 80;
    sparks.push({
      x, y,
      vx: Math.cos(ang) * sp,
      vy: Math.sin(ang) * sp * 0.7 - 24,
      age: 0,
      life: 0.55 + Math.random() * 0.45,
      c: i % 3 === 0 ? GREEN : i % 3 === 1 ? C.accent : base,
    });
  }
}

// ==================== 任务生成 ====================
function makeSteps(): ExecStep[] {
  const mv = (a: Pt, b: Pt) => clamp(Math.hypot(b.x - a.x, b.y - a.y) / 190, 0.6, 1.4);
  const mk = (type: StepType, label: string, from: Pt, to: Pt, lift: boolean, workDur = 0): ExecStep => ({
    type, label, from, to, lift,
    moveDur: lift ? mv(from, ptLaneEnd) + 0.5 : mv(from, to),
    workDur,
  });
  const r = rnd();
  if (r < 0.25) {
    // 纯 AGV：取箱 → 接驳 → 上架
    return [
      mk("agv", "取箱", ptDock, ptLaneEnd, false),
      mk("agv", "接驳", ptLaneEnd, ptDock, false),
      mk("agv", "上架", ptDock, rack.cells[0], true),
    ];
  }
  if (r < 0.5) {
    // AGV + PLC：取箱 → 称重检测 → 上架
    return [
      mk("agv", "取箱", ptDock, ptLaneEnd, false),
      mk("plc", "称重检测", ptLaneEnd, ptPlc, false, 0.95),
      mk("agv", "上架", ptPlc, rack.cells[0], true),
    ];
  }
  if (r < 0.75) {
    // AGV + 自定义：取箱 → 贴标 → 上架
    return [
      mk("agv", "取箱", ptDock, ptLaneEnd, false),
      mk("custom", "贴标", ptLaneEnd, ptCustom, false, 0.95),
      mk("agv", "上架", ptCustom, rack.cells[0], true),
    ];
  }
  // AGV + PLC + 自定义：取箱 → RFID 读取 → 质检 → 上架
  return [
    mk("agv", "取箱", ptDock, ptLaneEnd, false),
    mk("plc", "RFID 读取", ptLaneEnd, ptPlc, false, 0.9),
    mk("custom", "质检", ptPlc, ptCustom, false, 0.9),
    mk("agv", "上架", ptCustom, rack.cells[0], true),
  ];
}

function makeTask() {
  taskSeq++;
  spawned++;
  const idx = (taskSeq - 1) % 4;
  if (idx === 0 && taskSeq > 1) cellFill.fill(0);
  const steps = makeSteps();
  steps[steps.length - 1].to = rack.cells[idx];
  task = { id: taskSeq, stage: 0, t: 0, cell: idx, steps, retry: Math.random() < 0.35 };
  agvTarget = { ...ptDock };
}

// ==================== 阶段推进 ====================
function stageName(tk: FlowTask): string {
  const n = tk.steps.length;
  if (tk.stage < 6) return PIPE_NAMES[tk.stage];
  const e = tk.stage - 6;
  if (e < n) {
    const s = tk.steps[e];
    return `执行 ${e + 1}/${n} · ${s.label}（${TYPE_NAME[s.type]}）`;
  }
  const rest = tk.stage - 6 - n;
  if (rest === 0) return "回执上行 → 可靠回调";
  if (rest === 1 && tk.retry) return "回调重试补偿";
  if (rest <= (tk.retry ? 2 : 1)) return "状态回写 WMS";
  return "任务闭环";
}

function taskPos(tk: FlowTask): Pt {
  if (tk.stage < 6) {
    const k = clamp(tk.t / [1.0, 0.7, 1.0, 0.8, 0.8, 0.9][tk.stage], 0, 1);
    const ek = tk.stage === 0 ? easeOut(k) : easeInOut(k);
    switch (tk.stage) {
      case 0: return qbez(mWms.p, { x: (mWms.p.x + mPool.p.x) / 2, y: mWms.p.y + 40 }, mPool.p, ek);
      case 1: return mPool.p;
      case 2: return lerpPt(mPool.p, mStrat.p, ek);
      case 3: return lerpPt(mStrat.p, mLock.p, ek);
      case 4: return lerpPt(mLock.p, mStep.p, ek);
      default: return qbez(mStep.p, { x: mStep.p.x + 40, y: (mStep.p.y + ptDock.y) / 2 }, ptDock, ek);
    }
  }
  const n = tk.steps.length;
  const e = tk.stage - 6;
  if (e < n) {
    const s = tk.steps[e];
    if (tk.t < s.moveDur) {
      const k = easeInOut(tk.t / s.moveDur);
      if (s.lift) {
        // from → laneEnd → 库位提升
        if (k < 0.62) return lerpPt(s.from, ptLaneEnd, k / 0.62);
        return lerpPt(ptLaneEnd, s.to, (k - 0.62) / 0.38);
      }
      return lerpPt(s.from, s.to, k);
    }
    return s.to;
  }
  const rest = tk.stage - 6 - n;
  const hasRetry = tk.retry;
  if (rest === 0) {
    return qbez(rack.cells[tk.cell], { x: rack.cells[tk.cell].x + 52, y: (rack.cells[tk.cell].y + mCb.p.y) / 2 }, mCb.p, easeInOut(clamp(tk.t / 1.0, 0, 1)));
  }
  if (rest === 1 && hasRetry) return mCb.p;
  if (rest <= (hasRetry ? 2 : 1)) {
    return qbez(mCb.p, { x: area.x + area.w / 2, y: mWms.p.y - 56 }, mWms.p, easeInOut(clamp(tk.t / 1.1, 0, 1)));
  }
  return mWms.p;
}

function advance(tk: FlowTask) {
  tk.stage++;
  tk.t = 0;
  const now = elapsed / 1000;
  const n = tk.steps.length;
  const hit = (m: Module) => { m.hit = now; };
  if (tk.stage === 1) hit(mPool);
  if (tk.stage === 2) hit(mStrat);
  if (tk.stage === 3) hit(mLock);
  if (tk.stage === 4) hit(mStep);
  if (tk.stage >= 6 && tk.stage < 6 + n) {
    const s = tk.steps[tk.stage - 6];
    if (s.type === "plc") burst(ptPlc.x, ptPlc.y - 16, C.accent, 8);
    if (s.type === "custom") burst(ptCustom.x, ptCustom.y - 16, PURPLE, 8);
    rings.push({ x: s.to.x, y: s.to.y, age: 0, life: 0.6, max: 24, c: typeColor(s.type) });
  }
  if (tk.stage === 6 + n) {
    cellFill[tk.cell] = 1;
    cellHit[tk.cell] = now;
    const cp = rack.cells[tk.cell];
    burst(cp.x, cp.y, AMBER, 16);
    rings.push({ x: cp.x, y: cp.y, age: 0, life: 0.7, max: 30, c: GREEN });
  }
  if (tk.stage === 7 + n) {
    hit(mCb);
    // 回执送达：强反馈
    rings.push({ x: mCb.p.x, y: mCb.p.y, age: 0, life: 0.7, max: 30, c: C.accent });
    rings.push({ x: mCb.p.x, y: mCb.p.y, age: 0.15, life: 0.7, max: 22, c: GREEN });
    burst(mCb.p.x, mCb.p.y, C.accent, 12);
    floats.push({ x: mCb.p.x, y: mCb.p.y - 20, age: 0, life: 1.0, text: "ACK", c: GREEN });
  }
  if (tk.stage >= 8 + n + (tk.retry ? 1 : 0)) {
    hit(mWms);
    doneCount++;
    const wp = mWms.p;
    rings.push({ x: wp.x, y: wp.y, age: 0, life: 0.8, max: 38, c: GREEN });
    burst(wp.x, wp.y, GREEN, 18);
    floats.push({ x: wp.x, y: wp.y - 18, age: 0, life: 1.2, text: "+1", c: GREEN });
    task = null;
    gap = 0.5 + rnd() * 0.7;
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
  const n = tk.steps.length;
  // 阶段时长
  let dur = 0;
  if (tk.stage < 6) dur = [1.0, 0.7, 1.0, 0.8, 0.8, 0.9][tk.stage];
  else {
    const e = tk.stage - 6;
    if (e < n) dur = tk.steps[e].moveDur + tk.steps[e].workDur;
    else {
      const rest = e - n;
      dur = rest === 0 ? 1.0 : rest === 1 && tk.retry ? 0.8 : rest <= (tk.retry ? 2 : 1) ? 1.1 : 0.7;
    }
  }
  if (tk.t >= dur) advance(tk);

  // AGV 目标位置
  if (tk.stage < 5) {
    agvTarget = { ...agvHome };
  } else if (tk.stage === 5) {
    agvTarget = { ...ptDock };
  } else if (tk.stage < 6 + n) {
    const s = tk.steps[tk.stage - 6];
    if (tk.t < s.moveDur) {
      if (s.lift) {
        const k = easeInOut(tk.t / s.moveDur);
        agvTarget = k < 0.62 ? { ...ptLaneEnd } : { ...ptLaneEnd };
      } else {
        agvTarget = { ...taskPos(tk) };
      }
    } else {
      // 工位执行时 AGV 靠边停等
      agvTarget = { x: s.to.x - 20, y: s.to.y + 2 };
    }
  } else {
    agvTarget = { ...agvHome };
  }

  // 彗尾采样
  if (tk.stage <= 6 + n) {
    const p = taskPos(tk);
    trail.push({ x: p.x, y: p.y, a: 1 });
    if (trail.length > 26) trail.shift();
  }
  for (const tr of trail) tr.a -= dt * 1.6;
  while (trail.length && trail[0].a <= 0) trail.shift();
}

function updateAmbient(dt: number) {
  // AGV 平滑趋近目标
  const f = Math.min(1, dt * 5.5);
  agvPos = { x: lerp(agvPos.x, agvTarget.x, f), y: lerp(agvPos.y, agvTarget.y, f) };
  // 浮尘
  for (const d of dust) {
    d.y -= d.vy * dt;
    if (d.y < area.y - 4) {
      d.y = area.y + area.h + 4;
      d.x = area.x + Math.random() * area.w;
    }
  }
  // 设备数据上行 mote
  moteAcc += dt;
  if (moteAcc > 0.55 && !reduce) {
    moteAcc = 0;
    const src = Math.random() < 0.5 ? ptPlc : ptCustom;
    motes.push({ p: 0, from: { x: src.x + (Math.random() - 0.5) * 20, y: src.y - 16 }, c: src === ptPlc ? C.accent : PURPLE, drift: (Math.random() - 0.5) * 14 });
  }
  for (let i = motes.length - 1; i >= 0; i--) {
    motes[i].p += dt * 0.55;
    if (motes[i].p >= 1) motes.splice(i, 1);
  }
  // 粒子/光环/浮字
  for (let i = sparks.length - 1; i >= 0; i--) {
    const s = sparks[i];
    s.age += dt;
    if (s.age >= s.life) { sparks.splice(i, 1); continue; }
    s.x += s.vx * dt;
    s.y += s.vy * dt;
    s.vy += 58 * dt;
  }
  for (let i = rings.length - 1; i >= 0; i--) {
    rings[i].age += dt;
    if (rings[i].age >= rings[i].life) rings.splice(i, 1);
  }
  for (let i = floats.length - 1; i >= 0; i--) {
    floats[i].age += dt;
    if (floats[i].age >= floats[i].life) floats.splice(i, 1);
  }
}

// ==================== 布局 ====================
function buildScene() {
  seed = 20240917;
  const pad = 14;
  area = { x: pad, y: pad, w: Math.max(60, W - pad * 2), h: Math.max(60, H - pad * 2) };

  const py = area.y + area.h * 0.14;
  const fr = [0.07, 0.21, 0.37, 0.52, 0.66, 0.9];
  const defs = [
    { label: "WMS", sub: "业务系统", kind: "wms", w: 56 },
    { label: "蓄单池", sub: "任务缓存", kind: "pool", w: 74 },
    { label: "策略编排", sub: "步骤编排", kind: "strategy", w: 82 },
    { label: "资源锁", sub: "库位/巷道", kind: "lock", w: 74 },
    { label: "步骤引擎", sub: "按序执行", kind: "step", w: 82 },
    { label: "可靠回调", sub: "失败重试", kind: "cb", w: 82 },
  ];
  mods = defs.map((d, i) => ({
    p: { x: area.x + fr[i] * area.w, y: py },
    label: d.label, sub: d.sub, kind: d.kind, hit: -1, w: d.w,
  }));
  mWms = mods[0]; mPool = mods[1]; mStrat = mods[2];
  mLock = mods[3]; mStep = mods[4]; mCb = mods[5];

  bandY = area.y + area.h * 0.74;
  ptCustom = { x: area.x + area.w * 0.12, y: bandY };
  ptPlc = { x: area.x + area.w * 0.31, y: bandY };
  ptDock = { x: area.x + area.w * 0.53, y: bandY };
  const rackX = area.x + area.w * 0.9;
  ptLaneEnd = { x: rackX - 26, y: bandY };
  agvHome = { x: ptDock.x - 34, y: bandY };
  poolStack = { x: mPool.p.x, y: py + 46 };

  rack = { x: rackX - 9, y: area.y + area.h * 0.5, w: 18, h: area.h * 0.42, cells: [] };
  for (let i = 0; i < 4; i++) {
    rack.cells.push({ x: rackX, y: rack.y + rack.h * (0.12 + 0.25 * i) });
  }
  task = null;
  taskSeq = 0; spawned = 0; doneCount = 0; gap = 0.5;
  cellFill = [0, 0, 0, 0]; cellHit = [-1, -1, -1, -1];
  trail = []; sparks = []; rings = []; floats = []; motes = []; moteAcc = 0;
  agvTarget = { ...agvHome };
  agvPos = { ...agvHome };
  dust = [];
  for (let i = 0; i < 24; i++) {
    dust.push({
      x: area.x + rnd() * area.w,
      y: area.y + rnd() * area.h,
      vy: 3 + rnd() * 6,
      ph: rnd(),
      r: 0.8 + rnd() * 1.2,
    });
  }
}

function drawGear(g: CanvasRenderingContext2D, x: number, y: number, r: number, ang: number, c: number[], a: number) {
  g.save();
  g.translate(x, y);
  g.rotate(ang);
  g.strokeStyle = rgba(c, a);
  g.fillStyle = rgba(c, a);
  g.lineWidth = 1.1;
  for (let i = 0; i < 8; i++) {
    g.save();
    g.rotate((i / 8) * Math.PI * 2);
    g.fillRect(-0.9, -r - 2.2, 1.8, 2.6);
    g.restore();
  }
  g.beginPath();
  g.arc(0, 0, r, 0, Math.PI * 2);
  g.stroke();
  g.beginPath();
  g.arc(0, 0, r * 0.35, 0, Math.PI * 2);
  g.fill();
  g.restore();
}

/** 沿贝塞尔路径画一段逐渐点亮的传输光束（k∈[0,1] 为点亮进度） */
function drawBeam(g: CanvasRenderingContext2D, a: Pt, c: Pt, b: Pt, k: number, c2: number[]) {
  if (k <= 0) return;
  const kk = easeInOut(k);
  const N = 26;
  g.save();
  g.strokeStyle = rgba(c2, 0.6);
  g.lineWidth = 1.6;
  g.setLineDash([4, 5]);
  g.lineDashOffset = -((elapsed / 40) % 9);
  g.beginPath();
  let first = true;
  for (let i = 0; i <= N; i++) {
    const p = qbez(a, c, b, (i / N) * kk);
    if (first) { g.moveTo(p.x, p.y); first = false; }
    else g.lineTo(p.x, p.y);
  }
  g.stroke();
  g.setLineDash([]);
  // 头部亮点
  const h = qbez(a, c, b, kk);
  const grad = g.createRadialGradient(h.x, h.y, 0, h.x, h.y, 9);
  grad.addColorStop(0, rgba(c2, 0.75));
  grad.addColorStop(1, rgba(c2, 0));
  g.fillStyle = grad;
  g.beginPath();
  g.arc(h.x, h.y, 9, 0, Math.PI * 2);
  g.fill();
  g.restore();
}

// ==================== 静态层 ====================
const INTRO_DUR = 2.0;
let introDone = false;

function drawChipBox(g: CanvasRenderingContext2D, m: Module, p: number) {
  const dy = (1 - p) * -6;
  const x = m.p.x - m.w / 2;
  const y = m.p.y - 11 + dy;
  g.fillStyle = rgba(C.border, 0.22 * p);
  rr(g, x, y, m.w, 22, 6);
  g.fill();
  g.strokeStyle = rgba(C.primary, 0.5 * p);
  g.lineWidth = 1.1;
  rr(g, x, y, m.w, 22, 6);
  g.stroke();
  // 标签：芯片内居中（无图标）
  g.font = `600 10px ${FONT}`;
  g.textAlign = "center";
  g.textBaseline = "middle";
  g.fillStyle = rgba(C.text2, p);
  g.fillText(m.label, m.p.x, m.p.y + dy + 0.5);
  // 副标题
  g.font = `500 8px ${FONT}`;
  g.textAlign = "center";
  g.fillStyle = rgba(C.muted, 0.85 * p);
  g.fillText(m.sub, m.p.x, m.p.y + dy + 20);
}

function drawBase(g: CanvasRenderingContext2D, t: number) {
  g.clearRect(0, 0, W, H);
  g.textBaseline = "middle";

  // 0. 背景保持干净：不加光晕，只保留 CSS 网格

  // 1. 顶排模块链
  const pChips = easeOut(seg(t, 0.05, 0.5));
  if (pChips > 0) {
    // 连接线
    const lg = g.createLinearGradient(mods[0].p.x, 0, mods[4].p.x, 0);
    lg.addColorStop(0, rgba(C.primary, 0.5 * pChips));
    lg.addColorStop(1, rgba(C.accent, 0.5 * pChips));
    g.strokeStyle = lg;
    g.lineWidth = 1.3;
    g.setLineDash([1, 6]);
    g.lineCap = "round";
    g.beginPath();
    const y0 = mods[0].p.y;
    g.moveTo(mods[0].p.x + 28, y0);
    g.lineTo(mods[0].p.x + 28 + (mods[4].p.x - 28 - mods[0].p.x) * pChips, y0);
    g.stroke();
    g.setLineDash([]);
    for (const m of mods) drawChipBox(g, m, easeOut(seg(t, 0.1 + mods.indexOf(m) * 0.06, 0.3)));
  }

  // 2. 支线：队列↓派发到接驳台 / 货架↑回执到可靠回调 / 回调→WMS 顶部回写弧 / 蓄单池↓待命池
  const pBranch = easeOut(seg(t, 0.45, 0.45));
  if (pBranch > 0) {
    g.strokeStyle = rgba(C.border, 0.85 * pBranch);
    g.lineWidth = 1.1;
    g.setLineDash([3, 6]);
    g.beginPath();
    g.moveTo(mStep.p.x, mStep.p.y + 22);
    g.quadraticCurveTo(mStep.p.x + 40, (mStep.p.y + ptDock.y) / 2, ptDock.x, ptDock.y - 14);
    g.moveTo(rack.cells[0].x + 12, rack.cells[0].y);
    g.quadraticCurveTo(rack.cells[0].x + 52, (rack.cells[0].y + mCb.p.y) / 2, mCb.p.x, mCb.p.y + 14);
    g.moveTo(mCb.p.x - mCb.w / 2, mCb.p.y - 4);
    g.quadraticCurveTo(area.x + area.w / 2, mWms.p.y - 56, mWms.p.x + 28, mWms.p.y - 4);
    g.moveTo(mPool.p.x, mPool.p.y + 22);
    g.lineTo(mPool.p.x, poolStack.y - 14);
    g.stroke();
    g.setLineDash([]);
  }

  // 3. 待命池
  const pPool = easeOut(seg(t, 0.6, 0.35));
  if (pPool > 0) {
    for (let i = 0; i < 3; i++) {
      g.fillStyle = rgba(C.border, (0.5 - i * 0.1) * pPool);
      rr(g, poolStack.x - 20, poolStack.y - 5 - i * 5, 40, 9, 3);
      g.fill();
      g.strokeStyle = rgba(C.muted, 0.5 * pPool);
      g.lineWidth = 1;
      rr(g, poolStack.x - 20, poolStack.y - 5 - i * 5, 40, 9, 3);
      g.stroke();
    }
    g.font = `500 8px ${FONT}`;
    g.textAlign = "center";
    g.fillStyle = rgba(C.muted, pPool);
    g.fillText("待命池", poolStack.x, poolStack.y + 16);
  }

  // 4. 现场执行带
  const pMap = easeOut(seg(t, 0.7, 0.5));
  if (pMap > 0) {
    // 巷道双沿 + 中线
    g.strokeStyle = rgba(C.muted, 0.35 * pMap);
    g.lineWidth = 1;
    g.beginPath();
    g.moveTo(ptDock.x - 24, bandY - 9);
    g.lineTo(ptDock.x - 24 + (ptLaneEnd.x + 8 - ptDock.x + 24) * pMap, bandY - 9);
    g.moveTo(ptDock.x - 24, bandY + 9);
    g.lineTo(ptDock.x - 24 + (ptLaneEnd.x + 8 - ptDock.x + 24) * pMap, bandY + 9);
    g.stroke();
    g.strokeStyle = rgba(C.accent, 0.2 * pMap);
    g.lineWidth = 1.2;
    g.setLineDash([6, 6]);
    g.beginPath();
    g.moveTo(ptDock.x - 24, bandY);
    g.lineTo(ptDock.x - 24 + (ptLaneEnd.x + 8 - ptDock.x + 24) * pMap, bandY);
    g.stroke();
    g.setLineDash([]);

    // 接驳台
    const dp = easeOut(seg(t, 0.85, 0.35));
    if (dp > 0) {
      g.fillStyle = rgba(C.primary, 0.12 * dp);
      rr(g, ptDock.x - 16, bandY - 10, 32, 20, 4);
      g.fill();
      g.strokeStyle = rgba(C.primary, 0.6 * dp);
      g.lineWidth = 1.1;
      rr(g, ptDock.x - 16, bandY - 10, 32, 20, 4);
      g.stroke();
      for (let i = 0; i < 3; i++) {
        g.strokeStyle = rgba(C.muted, 0.5 * dp);
        g.beginPath();
        g.arc(ptDock.x - 8 + i * 8, bandY + 5, 1.6, 0, Math.PI * 2);
        g.stroke();
      }
      g.font = `500 8px ${FONT}`;
      g.textAlign = "center";
      g.fillStyle = rgba(C.muted, 0.9 * dp);
      g.fillText("接驳台", ptDock.x, bandY + 22);
    }

    // PLC 输送线工位
    const pp = easeOut(seg(t, 0.9, 0.35));
    if (pp > 0) {
      g.fillStyle = rgba(C.accent, 0.09 * pp);
      rr(g, ptPlc.x - 24, bandY - 13, 48, 26, 4);
      g.fill();
      g.strokeStyle = rgba(C.accent, 0.55 * pp);
      g.lineWidth = 1.1;
      rr(g, ptPlc.x - 24, bandY - 13, 48, 26, 4);
      g.stroke();
      // 扫描门柱
      g.fillStyle = rgba(C.accent, 0.5 * pp);
      g.fillRect(ptPlc.x + 22, bandY - 15, 2.5, 5);
      g.fillRect(ptPlc.x + 22, bandY + 10, 2.5, 5);
      g.font = `500 8px ${FONT}`;
      g.textAlign = "center";
      g.fillStyle = rgba(C.muted, 0.9 * pp);
      g.fillText("PLC 输送线", ptPlc.x, bandY + 24);
    }

    // 自定义扩展工位
    const pc = easeOut(seg(t, 0.95, 0.35));
    if (pc > 0) {
      g.fillStyle = rgba(PURPLE, 0.09 * pc);
      rr(g, ptCustom.x - 24, bandY - 13, 48, 26, 4);
      g.fill();
      g.strokeStyle = rgba(PURPLE, 0.55 * pc);
      g.lineWidth = 1.1;
      rr(g, ptCustom.x - 24, bandY - 13, 48, 26, 4);
      g.stroke();
      // 插头图标
      g.strokeStyle = rgba(PURPLE, 0.7 * pc);
      g.lineWidth = 1.2;
      g.beginPath();
      g.moveTo(ptCustom.x - 6, bandY + 6); g.lineTo(ptCustom.x - 6, bandY - 1);
      g.moveTo(ptCustom.x + 6, bandY + 6); g.lineTo(ptCustom.x + 6, bandY - 1);
      g.moveTo(ptCustom.x - 6, bandY - 1); g.lineTo(ptCustom.x + 6, bandY - 1);
      g.stroke();
      g.font = `500 8px ${FONT}`;
      g.textAlign = "center";
      g.fillStyle = rgba(C.muted, 0.9 * pc);
      g.fillText("自定义扩展", ptCustom.x, bandY + 24);
    }

    // 货架
    const rp = easeOut(seg(t, 1.0, 0.35));
    if (rp > 0) {
      g.fillStyle = rgba(C.muted, 0.08 * rp);
      rr(g, rack.x, rack.y, rack.w, rack.h, 3);
      g.fill();
      g.strokeStyle = rgba(C.muted, 0.6 * rp);
      g.lineWidth = 1.1;
      rr(g, rack.x, rack.y, rack.w, rack.h, 3);
      g.stroke();
      for (const cp of rack.cells) {
        g.strokeStyle = rgba(C.muted, 0.45 * rp);
        rr(g, cp.x - 7, cp.y - 9, 14, 18, 2);
        g.stroke();
        g.beginPath();
        g.moveTo(cp.x - 7, cp.y + 2);
        g.lineTo(cp.x + 7, cp.y + 2);
        g.stroke();
      }
      g.fillStyle = rgba(C.muted, 0.12 * rp);
      rr(g, rack.x - 8, rack.y - 16, rack.w + 16, 12, 3);
      g.fill();
      g.font = `500 8px ${FONT}`;
      g.textAlign = "center";
      g.fillStyle = rgba(C.muted, 0.9 * rp);
      g.fillText("货架 A", rack.x + rack.w / 2, rack.y - 10);
    }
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

// ==================== 动态元素 ====================
function drawToken(g: CanvasRenderingContext2D, p: Pt, ang: number, pulse: number) {
  const grad = g.createRadialGradient(p.x, p.y, 0, p.x, p.y, 13 + pulse * 2);
  grad.addColorStop(0, rgba(C.accent, 0.32));
  grad.addColorStop(1, rgba(C.accent, 0));
  g.fillStyle = grad;
  g.beginPath();
  g.arc(p.x, p.y, 13 + pulse * 2, 0, Math.PI * 2);
  g.fill();
  g.save();
  g.translate(p.x, p.y);
  g.rotate(ang);
  const bg = g.createLinearGradient(-5, -4, 5, 4);
  bg.addColorStop(0, rgba(C.primary, 1));
  bg.addColorStop(1, rgba(C.accent, 0.9));
  g.fillStyle = bg;
  rr(g, -5, -4, 10, 8, 2);
  g.fill();
  g.strokeStyle = rgba(C.text2, 0.4);
  g.lineWidth = 1;
  rr(g, -5, -4, 10, 8, 2);
  g.stroke();
  g.strokeStyle = rgba(C.accent, 0.7);
  g.beginPath();
  g.moveTo(-2.5, -1.5); g.lineTo(2.5, -1.5);
  g.stroke();
  g.restore();
}

function drawTrail(g: CanvasRenderingContext2D) {
  if (trail.length < 2) return;
  g.lineCap = "round";
  for (let i = 1; i < trail.length; i++) {
    const a0 = trail[i - 1];
    const a1 = trail[i];
    if (a1.a <= 0) continue;
    g.strokeStyle = rgba(i > trail.length * 0.7 ? C.accent : C.primary, a1.a * 0.28);
    g.lineWidth = 0.6 + (i / trail.length) * 2.4;
    g.beginPath();
    g.moveTo(a0.x, a0.y);
    g.lineTo(a1.x, a1.y);
    g.stroke();
  }
}

function drawStepChips(g: CanvasRenderingContext2D, p: Pt, ang: number, steps: ExecStep[], cur: number, k: number) {
  for (let j = 0; j < steps.length; j++) {
    const off = 14 + j * 20;
    const q = { x: p.x - Math.cos(ang) * off, y: p.y - Math.sin(ang) * off };
    const a = j <= cur ? clamp(k * 3 - j, 0, 1) * 0.9 : 0;
    if (a <= 0) continue;
    const c = typeColor(steps[j].type);
    const active = j === cur;
    g.globalAlpha = a;
    g.fillStyle = rgba(c, active ? 0.2 : 0.1);
    rr(g, q.x - 13, q.y - 7, 26, 14, 7);
    g.fill();
    g.strokeStyle = rgba(c, active ? 0.9 : 0.5);
    g.lineWidth = active ? 1.3 : 1;
    rr(g, q.x - 13, q.y - 7, 26, 14, 7);
    g.stroke();
    g.font = `500 8.5px ${FONT}`;
    g.textAlign = "center";
    g.textBaseline = "middle";
    g.fillStyle = rgba(C.text2, 0.92);
    g.fillText(steps[j].label, q.x, q.y + 0.5);
    g.globalAlpha = 1;
  }
}

function drawAgv(g: CanvasRenderingContext2D, p: Pt, carrying: boolean, moving: boolean) {
  g.fillStyle = rgba(C.text2, 0.12);
  g.beginPath();
  g.ellipse(p.x, p.y + 7, 9, 2.6, 0, 0, Math.PI * 2);
  g.fill();
  if (moving) {
    const cg = g.createLinearGradient(p.x + 9, p.y, p.x + 34, p.y);
    cg.addColorStop(0, rgba(C.accent, 0.18));
    cg.addColorStop(1, rgba(C.accent, 0));
    g.fillStyle = cg;
    g.beginPath();
    g.moveTo(p.x + 9, p.y - 3);
    g.lineTo(p.x + 34, p.y - 8);
    g.lineTo(p.x + 34, p.y + 8);
    g.lineTo(p.x + 9, p.y + 3);
    g.closePath();
    g.fill();
  }
  const bg = g.createLinearGradient(p.x, p.y - 8, p.x, p.y + 7);
  bg.addColorStop(0, rgba(C.primary, 1));
  bg.addColorStop(1, rgba(C.primary, 0.72));
  g.fillStyle = bg;
  rr(g, p.x - 9, p.y - 8, 18, 15, 3.5);
  g.fill();
  g.strokeStyle = rgba(C.text2, 0.3);
  g.lineWidth = 1;
  rr(g, p.x - 9, p.y - 8, 18, 15, 3.5);
  g.stroke();
  g.fillStyle = rgba(C.accent, 0.35);
  rr(g, p.x - 4, p.y - 6, 9, 5, 1.5);
  g.fill();
  g.fillStyle = rgba(C.text2, 0.55);
  g.beginPath();
  g.arc(p.x - 5, p.y + 7, 1.8, 0, Math.PI * 2);
  g.arc(p.x + 5, p.y + 7, 1.8, 0, Math.PI * 2);
  g.fill();
  const lid = 0.5 + 0.5 * Math.sin(elapsed / 180);
  g.fillStyle = rgba(C.accent, 0.4 + lid * 0.6);
  g.beginPath();
  g.arc(p.x - 5, p.y - 9.5, 1.5 + lid * 0.5, 0, Math.PI * 2);
  g.fill();
  if (carrying) {
    g.fillStyle = rgba(AMBER, 0.92);
    rr(g, p.x - 5.5, p.y - 15, 11, 8, 1.5);
    g.fill();
    g.strokeStyle = rgba(C.text2, 0.3);
    g.beginPath();
    g.moveTo(p.x - 5.5, p.y - 11.5);
    g.lineTo(p.x + 5.5, p.y - 11.5);
    g.stroke();
  }
  g.fillStyle = rgba(C.accent, 0.95);
  g.beginPath();
  g.arc(p.x + 9, p.y, 1.8, 0, Math.PI * 2);
  g.fill();
}

function drawChipCounter(g: CanvasRenderingContext2D, x: number, y: number, text: string, dot: number[]) {
  g.font = `500 10px ${FONT}`;
  const w = g.measureText(text).width + 20;
  g.fillStyle = rgba(C.border, 0.25);
  rr(g, x - w, y - 9, w, 18, 9);
  g.fill();
  g.strokeStyle = rgba(C.border, 0.6);
  g.lineWidth = 1;
  rr(g, x - w, y - 9, w, 18, 9);
  g.stroke();
  g.fillStyle = rgba(dot, 0.95);
  g.beginPath();
  g.arc(x - w + 10, y, 2.4, 0, Math.PI * 2);
  g.fill();
  g.textAlign = "left";
  g.fillStyle = rgba(C.text2, 0.95);
  g.fillText(text, x - w + 16, y + 0.5);
}

function drawFlow(g: CanvasRenderingContext2D, t: number) {
  const tk = task;

  // 0. 浮尘
  for (const d of dust) {
    const tw = 0.35 + 0.3 * Math.sin(t * 1.4 + d.ph * Math.PI * 2);
    g.fillStyle = rgba(C.accent, tw * 0.45);
    g.beginPath();
    g.arc(d.x, d.y, d.r, 0, Math.PI * 2);
    g.fill();
  }

  // 1. 设备数据上行 mote（PLC/自定义 → 策略编排）
  const target = mStrat.p;
  for (const m of motes) {
    const x = lerp(m.from.x, target.x, m.p) + Math.sin(m.p * Math.PI) * m.drift;
    const y = lerp(m.from.y, target.y + 22, easeOut(m.p));
    g.fillStyle = rgba(m.c, Math.sin(m.p * Math.PI) * 0.65);
    g.beginPath();
    g.arc(x, y, 1.6, 0, Math.PI * 2);
    g.fill();
  }

  // 2. 编排链能量扫掠
  {
    const a = mods[0].p.x + 28;
    const b = mods[4].p.x - 4;
    const span = b - a;
    const k = (t % 4.6) / 4.6;
    const cx = a + span * k;
    const half = 70;
    const lg = g.createLinearGradient(cx - half, 0, cx + half, 0);
    lg.addColorStop(0, rgba(C.accent, 0));
    lg.addColorStop(0.5, rgba(C.accent, 0.4));
    lg.addColorStop(1, rgba(C.accent, 0));
    g.strokeStyle = lg;
    g.lineWidth = 2;
    g.beginPath();
    g.moveTo(Math.max(a, cx - half), mods[0].p.y);
    g.lineTo(Math.min(b, cx + half), mods[0].p.y);
    g.stroke();
    if (k < 0.98) {
      g.fillStyle = rgba(C.accent, 0.75);
      g.beginPath();
      g.arc(cx, mods[0].p.y, 1.8, 0, Math.PI * 2);
      g.fill();
    }
  }

  // 3. 资源锁状态（有任务锁闭）
  const locked = !!tk && tk.stage >= 3 && tk.stage < 6 + tk.steps.length;
  {
    const m = mLock;
    if (locked) {
      const bl = 0.25 + 0.15 * Math.sin(t * 5);
      g.strokeStyle = rgba(GREEN, bl);
      g.lineWidth = 1;
      rr(g, m.p.x - m.w / 2 - 2, m.p.y - 13, m.w + 4, 26, 7);
      g.stroke();
    }
  }

  // 4. 步骤引擎：执行中亮起并显示步骤进度
  {
    const m = mStep;
    const n = tk ? tk.steps.length : 0;
    const e = tk ? tk.stage - 6 : -1;
    const running = !!tk && e >= 0 && e < n;
    if (running) {
      const bl = 0.2 + 0.12 * Math.sin(t * 5);
      g.strokeStyle = rgba(C.primary, bl);
      g.lineWidth = 1;
      rr(g, m.p.x - m.w / 2 - 2, m.p.y - 13, m.w + 4, 26, 7);
      g.stroke();
      g.font = `600 9px ${FONT}`;
      g.textAlign = "center";
      g.fillStyle = rgba(C.primary, 0.95);
      g.fillText(`▶ ${e + 1}/${n}`, m.p.x, m.p.y + 28);
    }
  }

  // 5. 模块点亮脉冲
  const now = t;
  for (const m of mods) {
    if (m.hit < 0) continue;
    const lit = (now - m.hit) / 1.5;
    if (lit < 1) {
      g.fillStyle = rgba(C.accent, (1 - lit) * 0.25);
      rr(g, m.p.x - m.w / 2 - 2, m.p.y - 13, m.w + 4, 26, 7);
      g.fill();
      const ph = (now - m.hit) / 0.8;
      if (ph < 1) {
        g.strokeStyle = rgba(C.accent, (1 - ph) * 0.6);
        g.lineWidth = 1.3;
        rr(g, m.p.x - m.w / 2 - 4 - ph * 6, m.p.y - 15 - ph * 4, m.w + 8 + ph * 12, 30 + ph * 8, 8);
        g.stroke();
      }
    } else {
      m.hit = -1;
    }
  }

  // 6. 回调重试抖动
  if (tk && stageName(tk) === "回调重试补偿") {
    const sh = Math.sin(t * 40) * 1.5;
    g.strokeStyle = rgba(RED, 0.5 + 0.3 * Math.sin(t * 18));
    g.lineWidth = 1.2;
    g.beginPath();
    g.arc(mCb.p.x + sh, mCb.p.y, 14, 0, Math.PI * 2);
    g.stroke();
    g.font = `600 9px ${FONT}`;
    g.textAlign = "center";
    g.fillStyle = rgba(RED, 0.9);
    g.fillText("重试", mCb.p.x, mCb.p.y + 28);
  }

  // 6.5 可靠回调高亮：芯片充能 + 天线波纹 + 上行/回写传输光束
  if (tk) {
    const nn = tk.steps.length;
    const rest = tk.stage - 6 - nn;
    const hasRetry = tk.retry;
    const doneStart = 8 + nn + (hasRetry ? 1 : 0);
    const inReceipt = tk.stage === 6 + nn;
    const inWrite = rest === (hasRetry ? 2 : 1);
    const cbActive = tk.stage >= 6 + nn && tk.stage < doneStart && (inReceipt ? tk.t > 0.72 : true);
    if (cbActive) {
      const cp = mCb.p;
      // 芯片充能描边
      const bl = 0.3 + 0.25 * Math.sin(t * 6);
      g.strokeStyle = rgba(C.accent, bl);
      g.lineWidth = 1.4;
      rr(g, cp.x - mCb.w / 2 - 2, cp.y - 13, mCb.w + 4, 26, 7);
      g.stroke();
      // 天线波纹（向上扇形广播）
      for (let i = 0; i < 3; i++) {
        const ph = (t * 1.2 + i * 0.33) % 1;
        g.strokeStyle = rgba(C.accent, (1 - ph) * 0.5);
        g.lineWidth = 1.2;
        g.beginPath();
        g.arc(cp.x, cp.y - 12, 6 + ph * 16, -Math.PI * 0.78, -Math.PI * 0.22);
        g.stroke();
      }
    }
    // 回执上行光束（货架 → 可靠回调）
    if (inReceipt) {
      const s0 = rack.cells[tk.cell];
      drawBeam(g, s0, { x: s0.x + 52, y: (s0.y + mCb.p.y) / 2 }, mCb.p, clamp(tk.t / 1.0, 0, 1), C.accent);
    }
    // 状态回写光束（可靠回调 → WMS）
    if (inWrite) {
      drawBeam(g, mCb.p, { x: area.x + area.w / 2, y: mWms.p.y - 56 }, mWms.p, clamp(tk.t / 1.1, 0, 1), GREEN);
    }
  }

  // 7. 待命池呼吸
  const br = 0.35 + 0.2 * Math.sin(t * 2.2);
  g.strokeStyle = rgba(C.accent, br);
  g.lineWidth = 1;
  rr(g, poolStack.x - 20, poolStack.y - 15, 40, 9, 3);
  g.stroke();

  // 8. PLC 工位动态：辊筒旋转 + 门扫激光
  const plcWorking = !!tk && (() => {
    const e = tk.stage - 6;
    if (e < 0 || e >= tk.steps.length) return false;
    const s = tk.steps[e];
    return s.type === "plc" && tk.t >= s.moveDur;
  })();
  {
    const spin = t * 3;
    for (let i = 0; i < 4; i++) {
      const rx = ptPlc.x - 15 + i * 10;
      g.strokeStyle = rgba(C.accent, plcWorking ? 0.75 : 0.4);
      g.lineWidth = 1.1;
      g.beginPath();
      g.arc(rx, bandY + 6, 2.4, 0, Math.PI * 2);
      g.stroke();
      g.beginPath();
      const aa = spin + i;
      g.moveTo(rx + Math.cos(aa) * 2.4, bandY + 6 + Math.sin(aa) * 2.4);
      g.lineTo(rx - Math.cos(aa) * 2.4, bandY + 6 - Math.sin(aa) * 2.4);
      g.stroke();
    }
    if (plcWorking) {
      const wa = 0.35 + 0.3 * Math.sin(t * 14);
      const lg2 = g.createLinearGradient(ptPlc.x + 23, bandY - 14, ptPlc.x + 23, bandY + 14);
      lg2.addColorStop(0, rgba(C.accent, 0));
      lg2.addColorStop(0.5, rgba(C.accent, wa));
      lg2.addColorStop(1, rgba(C.accent, 0));
      g.strokeStyle = lg2;
      g.lineWidth = 1.6;
      g.beginPath();
      g.moveTo(ptPlc.x + 23.5, bandY - 12);
      g.lineTo(ptPlc.x + 23.5, bandY + 12);
      g.stroke();
    }
  }

  // 9. 自定义工位动态：齿轮旋转 + 紫色脉冲
  const cusWorking = !!tk && (() => {
    const e = tk.stage - 6;
    if (e < 0 || e >= tk.steps.length) return false;
    const s = tk.steps[e];
    return s.type === "custom" && tk.t >= s.moveDur;
  })();
  {
    const ang = t * (cusWorking ? 4.2 : 0.5);
    drawGear(g, ptCustom.x, bandY - 5, 5, ang, PURPLE, cusWorking ? 0.95 : 0.5);
    if (cusWorking) {
      const pp2 = 0.5 + 0.5 * Math.sin(t * 8);
      g.strokeStyle = rgba(PURPLE, 0.3 + pp2 * 0.3);
      g.lineWidth = 1.2;
      g.beginPath();
      g.arc(ptCustom.x, bandY, 15 + pp2 * 4, 0, Math.PI * 2);
      g.stroke();
    }
  }

  // 10. 巷道流向箭头
  g.strokeStyle = rgba(C.accent, 0.3);
  g.lineWidth = 1.2;
  g.lineCap = "round";
  for (let i = 0; i < 5; i++) {
    const x = ptDock.x + 6 + ((i * 34 + t * 26) % Math.max(30, ptLaneEnd.x - ptDock.x - 6));
    if (x > ptLaneEnd.x - 4) continue;
    g.beginPath();
    g.moveTo(x - 4, bandY - 3.5);
    g.lineTo(x + 2, bandY);
    g.lineTo(x - 4, bandY + 3.5);
    g.stroke();
  }

  // 11. 库位
  for (let i = 0; i < rack.cells.length; i++) {
    const cp = rack.cells[i];
    if (cellFill[i] > 0) {
      const fg = g.createLinearGradient(cp.x, cp.y - 8, cp.x, cp.y + 8);
      fg.addColorStop(0, rgba(AMBER, 0.95));
      fg.addColorStop(1, rgba(AMBER, 0.6));
      g.fillStyle = fg;
      rr(g, cp.x - 6, cp.y - 8, 12, 16, 2);
      g.fill();
      g.strokeStyle = rgba(AMBER, 0.4 + 0.15 * Math.sin(t * 2 + i));
      g.lineWidth = 1;
      rr(g, cp.x - 6, cp.y - 8, 12, 16, 2);
      g.stroke();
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

  // 12. 目标库位提示
  if (tk && tk.stage >= 5 && tk.stage < 6 + tk.steps.length) {
    const cp = rack.cells[tk.cell];
    const bl = 0.4 + 0.35 * Math.sin(t * 6);
    g.strokeStyle = rgba(GREEN, bl);
    g.lineWidth = 1.3;
    g.setLineDash([3, 3]);
    rr(g, cp.x - 9, cp.y - 11, 18, 22, 3);
    g.stroke();
    g.setLineDash([]);
  }

  // 13. 彗尾
  drawTrail(g);

  // 14. 任务本体 + AGV
  if (tk) {
    const n = tk.steps.length;
    const e = tk.stage - 6;
    const p = taskPos(tk);
    const pulse = 0.5 + 0.5 * Math.sin(t * 5);
    const inExec = e >= 0 && e < n;
    const s = inExec ? tk.steps[e] : null;
    const moving = !!s && tk.t < s.moveDur;
    const working = !!s && tk.t >= s.moveDur && s.workDur > 0;

    // 步骤链胶囊（编排后出现，随任务直到执行结束）
    if (tk.stage >= 2 && tk.stage < 6 + n) {
      const ang = moving ? 0 : 0;
      drawStepChips(g, p, ang, tk.steps, inExec ? e : 0, tk.stage === 2 ? clamp(tk.t / 0.5, 0, 1) : 1);
    }

    // 执行进度环
    if (working) {
      const wp = (tk.t - s.moveDur) / s.workDur;
      const c = typeColor(s.type);
      g.strokeStyle = rgba(c, 0.85);
      g.lineWidth = 1.6;
      g.beginPath();
      g.arc(p.x, p.y, 12, -Math.PI / 2, -Math.PI / 2 + wp * Math.PI * 2);
      g.stroke();
    }

    // 任务令牌
    if (tk.stage >= STAGE_DONE_MIN(tk) - 1) {
      const fade = 1 - clamp(tk.t / 0.7, 0, 1);
      g.globalAlpha = fade;
      drawToken(g, p, 0, pulse);
      g.globalAlpha = 1;
    } else if (tk.stage === 1) {
      drawToken(g, p, 0, pulse);
    } else {
      drawToken(g, p, moving ? 0 : 0, pulse);
    }
  }

  // AGV（平滑跟随）
  if (!reduce) {
    const movingAgv = Math.hypot(agvTarget.x - agvPos.x, agvTarget.y - agvPos.y) > 3;
    const carrying = !!tk && tk.stage >= 5 && tk.stage < 6 + tk.steps.length;
    drawAgv(g, agvPos, carrying, movingAgv);
  }

  // 15. 冲击环 / 粒子 / 浮字
  for (const r of rings) {
    const ph = r.age / r.life;
    g.strokeStyle = rgba(r.c, (1 - ph) * 0.6);
    g.lineWidth = 1.6 * (1 - ph) + 0.4;
    g.beginPath();
    g.arc(r.x, r.y, 4 + ph * r.max, 0, Math.PI * 2);
    g.stroke();
  }
  for (const s of sparks) {
    const a = 1 - s.age / s.life;
    g.fillStyle = rgba(s.c, a * 0.85);
    g.beginPath();
    g.arc(s.x, s.y, 1.8, 0, Math.PI * 2);
    g.fill();
  }
  for (const f of floats) {
    const ph = f.age / f.life;
    g.font = `700 12px ${FONT}`;
    g.textAlign = "center";
    g.fillStyle = rgba(f.c, (1 - ph) * 0.95);
    g.fillText(f.text, f.x, f.y - ph * 18);
  }

  // 16. HUD
  g.textAlign = "left";
  g.textBaseline = "middle";
  g.font = `600 11px ${FONT}`;
  g.fillStyle = rgba(C.text2, 0.95);
  g.fillText("WCS 任务编排全景", area.x + 2, area.y + 10);
  g.textAlign = "left";
  if (tk) {
    const bd = 0.5 + 0.5 * Math.sin(t * 4);
    g.fillStyle = rgba(C.primary, 0.4 + bd * 0.6);
    g.beginPath();
    g.arc(area.x + 7, area.y + area.h - 10, 3, 0, Math.PI * 2);
    g.fill();
    g.fillStyle = rgba(C.primary, 0.95);
    g.font = `600 11px ${FONT}`;
    g.fillText(`T-${String(tk.id).padStart(3, "0")} · ${stageName(tk)}`, area.x + 16, area.y + area.h - 10);
  }
}

/** 完成淡出阶段起始：8+n+(retry?1:0) */
function STAGE_DONE_MIN(tk: FlowTask): number {
  return 8 + tk.steps.length + (tk.retry ? 1 : 0);
}

function drawFrame() {
  if (!ctx) return;
  const t = elapsed / 1000;

  if (!introDone) {
    drawBase(ctx, t);
    const a = seg(t, 1.0, 0.4);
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
  updateAmbient(dt);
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

    <!-- 第二排：2/3 高度，任务编排全景动画 -->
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
