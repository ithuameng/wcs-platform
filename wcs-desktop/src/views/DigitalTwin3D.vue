<template>
  <div class="twin-page">
    <div class="twin-header">
      <div class="title-block">
        <h2>3D 数字孪生仓库</h2>
        <p>实时库位状态三维可视化 · 巷道 / 排 / 列 / 层</p>
      </div>
      <div class="stat-chips">
        <div class="chip"><i class="dot st-free" /><span>空闲</span><b class="mono">{{ stats.FREE }}</b></div>
        <div class="chip"><i class="dot st-rack" /><span>空架</span><b class="mono">{{ stats.HAS_RACK }}</b></div>
        <div class="chip"><i class="dot st-goods" /><span>有货</span><b class="mono">{{ stats.HAS_RACK_GOODS }}</b></div>
        <div class="chip"><i class="dot st-locked" /><span>锁定</span><b class="mono">{{ stats.LOCKED }}</b></div>
        <div class="chip total"><span>库位</span><b class="mono">{{ positions.length }}</b></div>
      </div>
    </div>

    <div class="twin-toolbar">
      <div class="flt-group">
        <button class="tool-btn" @click="resetView"><Maximize :size="14" />重置视角</button>
        <button class="tool-btn" :class="{ active: explodeFactor > 0.5 }" @click="toggleExplode"><Layers :size="14" />爆炸视图</button>
        <button class="tool-btn" :class="{ active: autoOrbit }" @click="autoOrbit = !autoOrbit"><Orbit :size="14" />环绕</button>
        <button class="tool-btn" @click="loadData" :disabled="loading"><RotateCw :size="14" :class="{ spin: loading }" />刷新</button>
        <button class="tool-btn" :class="{ active: autoRefresh }" @click="autoRefresh = !autoRefresh">
          <Play v-if="!autoRefresh" :size="14" /><Pause v-else :size="14" />自动刷新
        </button>
      </div>
      <div class="flt-group filter-group">
        <button
          v-for="f in filters"
          :key="f.key"
          class="tool-btn filter-btn"
          :class="{ active: filter === f.key }"
          @click="setFilter(f.key)"
        ><i class="dot" :class="'st-' + f.key.toLowerCase()" />{{ f.label }}</button>
        <button class="tool-btn" :class="{ active: filter === 'ALL' }" @click="setFilter('ALL')">全部</button>
      </div>
    </div>

    <div class="twin-body">
      <div ref="canvasWrap" class="canvas-wrap">
        <div class="hint">左键旋转 · 右键平移 · 滚轮缩放 · 点击查看详情</div>
        <div
          v-show="tooltip.show"
          class="tooltip"
          :style="{ left: tooltip.x + 'px', top: tooltip.y + 'px' }"
        >{{ tooltip.text }}</div>
        <div v-if="!sceneReady" class="twin-overlay">
          <Loader2 v-if="loading" :size="26" class="spin" />
          <span>{{ loading ? "正在加载库位数据..." : errorText }}</span>
        </div>
      </div>

      <aside class="info-panel" :class="{ empty: !selected }">
        <template v-if="selected">
          <div class="panel-head">
            <div class="slot-code-row">
              <div class="slot-code" :title="selected.code">{{ selected.code }}</div>
              <button class="icon-btn" title="复制库位码" @click="copyCode(selected.code)"><Copy :size="14" /></button>
              <button class="icon-btn" title="聚焦该库位" @click="focusOn(selected, cachedMaxCol)"><Crosshair :size="14" /></button>
            </div>
            <span class="state-badge" :class="`st-${selected.state.toLowerCase()}`">{{ selected.statusText }}</span>
          </div>
          <div class="field-row"><span>库区</span><b>{{ selected.zoneDesc || selected.zone || "-" }}</b></div>
          <div class="field-row"><span>巷道</span><b class="mono">{{ selected.aisle || "-" }}</b></div>
          <div class="field-row"><span>排 / 列 / 层</span><b class="mono">{{ selected.row ?? "-" }} / {{ selected.col ?? "-" }} / {{ selected.level ?? "-" }}</b></div>
          <div class="field-row"><span>托盘</span><b class="mono">{{ selected.trayCode || "-" }}</b></div>
          <div v-if="selected.locked" class="field-row"><span>锁定任务</span><b class="danger mono">{{ selected.lockTask || "-" }}</b></div>
        </template>
        <template v-else>
          <div class="panel-placeholder">
            <MousePointerClick :size="26" />
            <span>点击任意库位<br />查看实时详情</span>
          </div>
        </template>
      </aside>
    </div>
    <Transition name="fade">
      <div v-if="copyTip" class="copy-toast">已复制库位码</div>
    </Transition>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from "vue";
import * as THREE from "three";
import { OrbitControls } from "three/examples/jsm/controls/OrbitControls.js";
import { RoomEnvironment } from "three/examples/jsm/environments/RoomEnvironment.js";
import { Loader2, Maximize, RotateCw, Pause, Play, MousePointerClick, Orbit, Copy, Crosshair, Layers } from "lucide-vue-next";
import { getPositions } from "@/api/ops";
import type { Position } from "@/types";

const COLOR_FREE = 0x64748b;
const COLOR_PALLET = 0xc2cbd6;
const COLOR_BOX = 0xd2a86e;
const COLOR_BOX_LID = 0xc2935f;
const COLOR_LOCKED = 0xef4444;
const COLOR_STEEL = 0x5b6b82;     // 货架钢（立柱/横梁统一冷灰）
const ZONE_COLOR: Record<string, number> = {
  INBOUND_BUFFER: 0x22d3ee,
  OUTBOUND_BUFFER: 0xf97316,
  OUTBOUND_RACK_BUFFER: 0xfacc15,
  DOCK: 0x818cf8,
};
const SELECT_COLOR = 0xffffff;
const HOVER_COLOR = 0x38bdf8;

const SLOT_W = 1.5;
const SLOT_D = 0.8;
const SLOT_H = 0.95;
const COL_GAP = 0.1;
const LAYER_GAP = 0.08;
const AISLE_W = 2.6;
const AISLE_PITCH = 5.0;
const POST_W = 0.14;
const PALLET_W = SLOT_W * 0.86;
const PALLET_D = SLOT_D * 0.86;
const DECK_H = 0.07;               // 托盘面板
const LEG_H = 0.12;                // 托盘脚高度
const PALLET_H = LEG_H + DECK_H;
const BOX_W = SLOT_W * 0.72;
const BOX_H = SLOT_H * 0.62;
const BOX_D = SLOT_D * 0.72;
const POP_DURATION = 1200;

// ===== 程序化贴图 =====
function makePalletTexture(): THREE.CanvasTexture {
  const c = document.createElement("canvas");
  c.width = 256; c.height = 256;
  const ctx = c.getContext("2d")!;
  // 木纹底
  ctx.fillStyle = "#caa472";
  ctx.fillRect(0, 0, 256, 256);
  for (let i = 0; i < 60; i++) {
    const y = Math.random() * 256;
    ctx.strokeStyle = `rgba(${120 + Math.random() * 40},${90 + Math.random() * 30},${50 + Math.random() * 20},0.35)`;
    ctx.lineWidth = 0.5 + Math.random();
    ctx.beginPath();
    ctx.moveTo(0, y);
    ctx.bezierCurveTo(64, y + (Math.random() - 0.5) * 8, 192, y + (Math.random() - 0.5) * 8, 256, y);
    ctx.stroke();
  }
  const tex = new THREE.CanvasTexture(c);
  tex.colorSpace = THREE.SRGBColorSpace;
  return tex;
}

function makeBoxTexture(seed: number): THREE.CanvasTexture {
  const c = document.createElement("canvas");
  c.width = 256; c.height = 256;
  const ctx = c.getContext("2d")!;
  const base = ["#d2a86e", "#c9a06a", "#dcb987", "#c79c6f"][seed % 4];
  ctx.fillStyle = base;
  ctx.fillRect(0, 0, 256, 256);
  // 瓦楞横纹
  ctx.strokeStyle = "rgba(120,90,55,0.25)";
  ctx.lineWidth = 1;
  for (let y = 0; y < 256; y += 6) {
    ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(256, y); ctx.stroke();
  }
  // 封箱胶带（横向）
  ctx.fillStyle = "rgba(210,200,170,0.8)";
  ctx.fillRect(0, 116, 256, 24);
  // 物流标签
  ctx.fillStyle = "#f5f5f0";
  ctx.fillRect(150, 30, 96, 60);
  ctx.fillStyle = "#222";
  ctx.fillRect(156, 36, 84, 4);
  ctx.fillRect(156, 46, 60, 4);
  // 模拟条码
  let bx = 156;
  for (let i = 0; i < 28; i++) {
    const w = 1 + Math.floor(Math.random() * 3);
    if (i % 2 === 0) { ctx.fillStyle = "#111"; ctx.fillRect(bx, 56, w, 26); }
    bx += w + 1;
  }
  ctx.fillStyle = "#222";
  ctx.font = "9px monospace";
  ctx.fillText("WCS-" + (10000 + seed * 137 % 89999), 156, 88);
  const tex = new THREE.CanvasTexture(c);
  tex.colorSpace = THREE.SRGBColorSpace;
  return tex;
}

const canvasWrap = ref<HTMLElement | null>(null);
const positions = ref<Position[]>([]);
const loading = ref(true);
const errorText = ref("");
const sceneReady = ref(false);
const autoRefresh = ref(true);
const autoOrbit = ref(false);
const selected = ref<Position | null>(null);
const tooltip = ref({ show: false, x: 0, y: 0, text: "" });
const filter = ref<"ALL" | "FREE" | "HAS_RACK" | "HAS_RACK_GOODS" | "LOCKED">("ALL");
const filters = [
  { key: "FREE" as const, label: "空闲" },
  { key: "HAS_RACK" as const, label: "空架" },
  { key: "HAS_RACK_GOODS" as const, label: "有货" },
  { key: "LOCKED" as const, label: "锁定" },
];

const stats = computed(() => {
  const s = { FREE: 0, HAS_RACK: 0, HAS_RACK_GOODS: 0, LOCKED: 0 };
  for (const p of positions.value) s[p.state] = (s[p.state] ?? 0) + 1;
  return s;
});

// 相机飞向目标
let camFly: { fromPos: THREE.Vector3; toPos: THREE.Vector3; fromTgt: THREE.Vector3; toTgt: THREE.Vector3; start: number; dur: number } | null = null;
let cachedMaxCol = 1;

// ===== three.js 场景 =====
let renderer: THREE.WebGLRenderer | null = null;
let scene: THREE.Scene | null = null;
let camera: THREE.PerspectiveCamera | null = null;
let controls: OrbitControls | null = null;
let sceneRoot: THREE.Group | null = null;
let raycaster = new THREE.Raycaster();
let pointer = new THREE.Vector2();
let autoTimer: ReturnType<typeof setInterval> | null = null;
let firstLoadDone = false;

interface CellItem {
  p: Position;
  index: number;
  sx?: number;
  sz?: number;
}
interface MeshRec extends CellItem {
  inst: number;
}
interface MeshSet {
  mesh: THREE.InstancedMesh;
  recs: MeshRec[];
  posFn: (it: CellItem) => THREE.Vector3;
}
interface PickTarget {
  mesh: THREE.InstancedMesh;
  inst: number;
  p: Position;
  base: number;
}

let pickMeshes: THREE.InstancedMesh[] = [];
let pickTargets: PickTarget[] = [];
let lockedGlowMat: THREE.MeshBasicMaterial | null = null;
let targetMap = new Map<string, number>();
let popMeshes: MeshSet[] = [];
let hoverCode: string | null = null;
let selCode: string | null = null;
let displayLen = 0;
let popAnimating = false;
let popStart = 0;

function easeOutCubic(k: number): number {
  return 1 - Math.pow(1 - k, 3);
}
function easeInOutCubic(k: number): number {
  return k < 0.5 ? 4 * k * k * k : 1 - Math.pow(-2 * k + 2, 3) / 2;
}

function makeFloorTexture(): THREE.CanvasTexture {
  const c = document.createElement("canvas");
  c.width = 1024;
  c.height = 512;
  const ctx = c.getContext("2d");
  if (ctx) {
    ctx.fillStyle = "#2a3242";
    ctx.fillRect(0, 0, 1024, 512);
    for (let i = 0; i < 8000; i++) {
      const v = 26 + Math.random() * 30;
      ctx.fillStyle = `rgba(${v},${v},${v + 10},0.45)`;
      ctx.fillRect(Math.random() * 1024, Math.random() * 512, 2, 2);
    }
    // 环氧地坪分区缝
    ctx.strokeStyle = "rgba(10,14,26,0.55)";
    ctx.lineWidth = 2;
    for (let x = 0; x <= 1024; x += 128) {
      ctx.beginPath();
      ctx.moveTo(x, 0);
      ctx.lineTo(x, 512);
      ctx.stroke();
    }
    for (let y = 0; y <= 512; y += 128) {
      ctx.beginPath();
      ctx.moveTo(0, y);
      ctx.lineTo(1024, y);
      ctx.stroke();
    }
  }
  const tex = new THREE.CanvasTexture(c);
  tex.colorSpace = THREE.SRGBColorSpace;
  tex.wrapS = THREE.RepeatWrapping;
  tex.wrapT = THREE.RepeatWrapping;
  tex.repeat.set(8, 6);
  return tex;
}

function initScene() {
  const wrap = canvasWrap.value;
  if (!wrap) return;
  const w = wrap.clientWidth || 800;
  const h = wrap.clientHeight || 500;

  renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true });
  renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
  renderer.setSize(w, h);
  renderer.setClearColor(0x000000, 0);
  renderer.toneMapping = THREE.ACESFilmicToneMapping;
  renderer.toneMappingExposure = 1.2;
  wrap.appendChild(renderer.domElement);

  scene = new THREE.Scene();
  scene.background = null;
  scene.fog = new THREE.Fog(0x0a1128, 90, 260);

  const pmrem = new THREE.PMREMGenerator(renderer);
  scene.environment = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;

  scene.add(new THREE.HemisphereLight(0xcfe4ff, 0x223040, 0.6));
  const dir = new THREE.DirectionalLight(0xdbeafe, 2.0);
  dir.position.set(70, 130, 50);
  scene.add(dir);
  scene.add(new THREE.AmbientLight(0xffffff, 0.35));

  const floor = new THREE.Mesh(
    new THREE.PlaneGeometry(260, 180),
    new THREE.MeshStandardMaterial({
      map: makeFloorTexture(),
      color: 0xffffff,
      metalness: 0.35,
      roughness: 0.65,
      envMapIntensity: 0.4,
    })
  );
  floor.rotation.x = -Math.PI / 2;
  floor.position.y = -0.03;
  scene.add(floor);

  sceneRoot = new THREE.Group();
  scene.add(sceneRoot);

  camera = new THREE.PerspectiveCamera(50, w / h, 0.1, 800);
  camera.position.copy(DEFAULT_CAM);

  controls = new OrbitControls(camera, renderer.domElement);
  controls.target.copy(DEFAULT_TGT);
  controls.enableDamping = true;
  controls.dampingFactor = 0.08;
  controls.minDistance = 5;
  controls.maxDistance = 240;
  controls.maxPolarAngle = Math.PI / 2.02;
  controls.autoRotateSpeed = 0.7;
  controls.update();

  renderer.domElement.addEventListener("pointermove", onPointerMove);
  renderer.domElement.addEventListener("pointerleave", onPointerLeave);
  renderer.domElement.addEventListener("click", onPointerClick);

  renderer.setAnimationLoop(() => {
    if (controls) {
      controls.autoRotate = autoOrbit.value;
      updateCamFly();
      controls.update();
    }
    updatePop();
    updateGlow();
    updateExplode();
    if (renderer && scene && camera) renderer.render(scene, camera);
  });

  sceneReady.value = true;
}

function cellPos(p: Position, maxCol: number): THREE.Vector3 {
  const col = p.col ?? 1;
  const x = (col - 1 - (maxCol - 1) / 2) * (SLOT_W + COL_GAP);
  const aisleNum = parseInt(String(p.aisle ?? "").replace(/\D/g, ""), 10);
  const aisleIdx = Math.max(0, (isNaN(aisleNum) ? 1 : aisleNum) - 1);
  const z = aisleIdx * AISLE_PITCH + (p.row === 2 ? SLOT_D + AISLE_W + SLOT_D / 2 : SLOT_D / 2);
  const lv = p.level ?? 1;
  const y = (lv - 1) * (SLOT_H + LAYER_GAP) + SLOT_H / 2;
  return new THREE.Vector3(x, y, z);
}

function cellBottomY(p: Position): number {
  return ((p.level ?? 1) - 1) * (SLOT_H + LAYER_GAP);
}

function zonePlateColor(p: Position): number | null {
  const key = (p.zoneDesc || p.zone || "").toUpperCase();
  return ZONE_COLOR[key] ?? null;
}

function clearRoot() {
  if (!sceneRoot) return;
  clearLayerGroups();
  for (const c of [...sceneRoot.children]) {
    const anyC = c as any;
    anyC.geometry?.dispose?.();
    anyC.material?.dispose?.();
    sceneRoot.remove(c);
  }
  pickMeshes = [];
  pickTargets = [];
  targetMap.clear();
  popMeshes = [];
  hoverCode = null;
  selCode = null;
  popAnimating = false;
}

function addMeshSet(
  group: THREE.Group,
  geo: THREE.BufferGeometry,
  mat: THREE.Material,
  items: CellItem[],
  posFn: (it: CellItem) => THREE.Vector3,
  baseColor: (it: CellItem) => number,
  opts: { pop?: boolean; pick?: boolean } = {}
): MeshSet {
  const mesh = new THREE.InstancedMesh(geo, mat, items.length);
  mesh.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
  const m = new THREE.Matrix4();
  const q = new THREE.Quaternion();
  const sc = new THREE.Vector3(1, 1, 1);
  const recs: MeshRec[] = [];
  items.forEach((it, i) => {
    m.compose(posFn(it), q, sc);
    mesh.setMatrixAt(i, m);
    mesh.setColorAt(i, new THREE.Color(baseColor(it)));
    recs.push({ ...it, inst: i });
  });
  mesh.instanceMatrix.needsUpdate = true;
  if (mesh.instanceColor) mesh.instanceColor.needsUpdate = true;
  group.add(mesh);

  const set: MeshSet = { mesh, recs, posFn };
  if (opts.pop) popMeshes.push(set);
  if (opts.pick !== false) {
    pickMeshes.push(mesh);
    for (const r of recs) {
      pickTargets.push({ mesh, inst: r.inst, p: r.p, base: baseColor(r) });
      targetMap.set(`${mesh.id}-${r.inst}`, pickTargets.length - 1);
    }
  }
  return set;
}

function buildMeshes(list: Position[], maxCol: number) {
  const items: CellItem[] = list.map((p, index) => ({ p, index }));
  const isStorage = (p: Position) => (p.zone || "").toUpperCase() === "STORAGE";
  const lvl = (it: CellItem) => it.p.level ?? 1;

  const hasRack = items.filter(({ p }) => p.state === "HAS_RACK");
  const goodsNonStorage = items.filter(({ p }) => p.state === "HAS_RACK_GOODS" && !isStorage(p));
  const goodsStorage = items.filter(({ p }) => p.state === "HAS_RACK_GOODS" && isStorage(p));
  const frees = items.filter(({ p }) => p.state === "FREE");
  const locks = items.filter(({ p }) => p.state === "LOCKED");

  const wireMat = new THREE.MeshBasicMaterial({
    wireframe: true,
    transparent: true,
    opacity: 0.55,
    color: 0xffffff,
    depthWrite: false,
  });

  // 按层分组：每个 addMeshSet 放入对应层的 Group，爆炸时整层一起移动
  const byLevel = <T extends { p: Position }>(arr: T[]): Map<number, T[]> => {
    const m = new Map<number, T[]>();
    for (const it of arr) {
      const lv = it.p.level ?? 1;
      if (!m.has(lv)) m.set(lv, []);
      m.get(lv)!.push(it);
    }
    return m;
  };

  // 空架（HAS_RACK，任意区域）：潜伏AGV顶升托盘（蓝色塑料川字托盘——整板 + 3条粗壮纵向贯通脚）
  const pallets = [...hasRack, ...goodsNonStorage];
  if (pallets.length) {
    const palletMat = new THREE.MeshStandardMaterial({
      color: 0x2f6fb0, metalness: 0.12, roughness: 0.5, envMapIntensity: 0.6,
    });
    const deckGeo = new THREE.BoxGeometry(PALLET_W, DECK_H, PALLET_D);
    const FOOT_W = 0.28;
    const footGeo = new THREE.BoxGeometry(FOOT_W, LEG_H, PALLET_D * 0.92);
    for (const [lv, subset] of byLevel(pallets)) {
      addMeshSet(getLayerGroup(lv), deckGeo, palletMat, subset, (it) => {
        const c = cellPos(it.p, maxCol);
        c.y = cellBottomY(it.p) + LEG_H + DECK_H / 2;
        return c;
      }, () => COLOR_PALLET, { pop: true });

      const footItems: CellItem[] = [];
      for (const it of subset) {
        for (const sx of [-1, 0, 1]) footItems.push({ p: it.p, index: it.index, sx });
      }
      if (footItems.length)
        addMeshSet(getLayerGroup(lv), footGeo, palletMat, footItems, (it) => {
          const c = cellPos(it.p, maxCol);
          c.x += ((PALLET_W - FOOT_W) / 2) * (it.sx ?? 0);
          c.y = cellBottomY(it.p) + LEG_H / 2;
          return c;
        }, () => COLOR_PALLET, { pop: true, pick: false });
    }
  }

  // 纸箱：瓦楞纸箱（带物流标签/封箱胶带贴图）
  const boxItems = [...goodsNonStorage, ...goodsStorage];
  if (boxItems.length) {
    const onPallet = (it: CellItem) => it.p.state === "HAS_RACK_GOODS" && !isStorage(it.p);
    for (let seed = 0; seed < 6; seed++) {
      const subset = boxItems.filter((_, i) => i % 6 === seed);
      if (!subset.length) continue;
      const boxMat = new THREE.MeshStandardMaterial({
        map: makeBoxTexture(seed), color: 0xffffff, metalness: 0, roughness: 0.9, envMapIntensity: 0.2,
      });
      const boxGeo = new THREE.BoxGeometry(BOX_W, BOX_H, BOX_D);
      for (const [lv, part] of byLevel(subset)) {
        addMeshSet(getLayerGroup(lv), boxGeo, boxMat, part, (it) => {
          const c = cellPos(it.p, maxCol);
          c.y = cellBottomY(it.p) + (onPallet(it) ? PALLET_H : 0) + BOX_H / 2;
          return c;
        }, () => COLOR_BOX, { pop: true });
      }
    }
  }

  // 空闲：半透明玻璃占位（空货位质感）
  if (frees.length) {
    const glassMat = new THREE.MeshStandardMaterial({
      color: COLOR_FREE,
      metalness: 0.1,
      roughness: 0.15,
      transparent: true,
      opacity: 0.22,
      envMapIntensity: 1.0,
      depthWrite: false,
    });
    const fGeo = new THREE.BoxGeometry(SLOT_W * 0.97, SLOT_H * 0.97, SLOT_D * 0.97);
    const edgeMat = new THREE.MeshBasicMaterial({
      color: COLOR_FREE, wireframe: true, transparent: true, opacity: 0.4, depthWrite: false,
    });
    for (const [lv, part] of byLevel(frees)) {
      addMeshSet(getLayerGroup(lv), fGeo, glassMat, part, (it) => cellPos(it.p, maxCol), () => COLOR_FREE, {});
      addMeshSet(getLayerGroup(lv), fGeo, edgeMat, part, (it) => cellPos(it.p, maxCol), () => COLOR_FREE, { pick: false });
    }
  }

  // 锁定：红色线框 + 红色发光
  if (locks.length) {
    const lGeo = new THREE.BoxGeometry(SLOT_W, SLOT_H, SLOT_D);
    const lgGeo = new THREE.BoxGeometry(SLOT_W * 0.7, SLOT_H * 0.72, SLOT_D * 0.7);
    const lgMat = new THREE.MeshBasicMaterial({
      color: 0xffffff,
      transparent: true,
      opacity: 0.55,
      blending: THREE.AdditiveBlending,
      depthWrite: false,
      toneMapped: false,
    });
    lockedGlowMat = lgMat;
    for (const [lv, part] of byLevel(locks)) {
      addMeshSet(getLayerGroup(lv), lGeo, wireMat, part, (it) => cellPos(it.p, maxCol), () => COLOR_LOCKED, {});
      addMeshSet(getLayerGroup(lv), lgGeo, lgMat, part, (it) => cellPos(it.p, maxCol), () => COLOR_LOCKED, { pop: true, pick: false });
    }
  }
}

function buildZonePlates(list: Position[], maxCol: number) {
  const plates = list.filter((p) => zonePlateColor(p) !== null);
  if (!plates.length) return;
  const pGeo = new THREE.BoxGeometry(SLOT_W * 0.92, 0.08, SLOT_D * 0.92);
  const pMat = new THREE.MeshStandardMaterial({
    color: 0xffffff,
    metalness: 0.4,
    roughness: 0.35,
    emissive: 0xffffff,
    emissiveIntensity: 0.55,
    envMapIntensity: 0.6,
  });
  // 按层分组，随爆炸一起移动
  const byLv = new Map<number, Position[]>();
  for (const p of plates) {
    const lv = p.level ?? 1;
    if (!byLv.has(lv)) byLv.set(lv, []);
    byLv.get(lv)!.push(p);
  }
  const m = new THREE.Matrix4();
  const q = new THREE.Quaternion();
  const sc = new THREE.Vector3(1, 1, 1);
  for (const [lv, part] of byLv) {
    const plateMesh = new THREE.InstancedMesh(pGeo, pMat, part.length);
    part.forEach((p, j) => {
      const pos = cellPos(p, maxCol);
      pos.y = (p.level ?? 1) * (SLOT_H + LAYER_GAP) - LAYER_GAP + 0.05;
      m.compose(pos, q, sc);
      plateMesh.setMatrixAt(j, m);
      plateMesh.setColorAt(j, new THREE.Color(zonePlateColor(p)!));
    });
    plateMesh.instanceMatrix.needsUpdate = true;
    if (plateMesh.instanceColor) plateMesh.instanceColor.needsUpdate = true;
    getLayerGroup(lv).add(plateMesh);
  }
}

function aisleNumOf(aisle?: string): number {
  return parseInt(String(aisle ?? "").replace(/\D/g, ""), 10);
}

function xForColIndex(idx: number, maxCol: number): number {
  return (idx - 1 - (maxCol - 1) / 2) * (SLOT_W + COL_GAP);
}

/** 按筛选后的库位列表生成货架结构：只画有库位的列与层 */
function buildRackStructure(list: Position[], maxCol: number) {
  const grid = new Map<number, Map<number, Map<number, Set<number>>>>();
  for (const p of list) {
    const a = aisleNumOf(p.aisle);
    if (a <= 0) continue;
    const r = p.row ?? 1;
    const c = p.col ?? 1;
    const lv = p.level ?? 1;
    if (!grid.has(a)) grid.set(a, new Map());
    const rows = grid.get(a)!;
    if (!rows.has(r)) rows.set(r, new Map());
    const cols = rows.get(r)!;
    if (!cols.has(c)) cols.set(c, new Set());
    cols.get(c)!.add(lv);
  }

  const unit = SLOT_H + LAYER_GAP;
  const steel = new THREE.MeshStandardMaterial({
    color: COLOR_STEEL,
    metalness: 0.55,
    roughness: 0.42,
    envMapIntensity: 0.8,
  });
  const beamMat = new THREE.MeshStandardMaterial({
    color: COLOR_STEEL,
    metalness: 0.55,
    roughness: 0.42,
    envMapIntensity: 0.8,
  });
  const deckMat = new THREE.MeshStandardMaterial({
    color: 0x8a939f,
    metalness: 0.4,
    roughness: 0.6,
    envMapIntensity: 0.6,
  });
  // C型立柱（带倒角，比方柱更真实）
  const postGeo = new THREE.BoxGeometry(POST_W, 1, POST_W);
  // 横梁（仓储橙，略高截面）
  const beamGeo = new THREE.BoxGeometry(SLOT_W + 0.06, 0.11, 0.09);
  // 层板（钢制栅板，略薄）
  const deckGeo = new THREE.BoxGeometry(SLOT_W + 0.02, 0.025, SLOT_D + 0.02);

  // 立柱改为按层分段（每段属于其层Group，爆炸时随层分离）
  const postSegs: { x: number; z: number; lv: number }[] = [];
  const beams: { x: number; z: number; y: number; lv: number }[] = [];
  const decks: { x: number; z: number; y: number; lv: number }[] = [];

  for (const [a, rows] of grid) {
    const zc = (a - 1) * AISLE_PITCH;
    const zlines: Record<number, number[]> = {
      1: [zc, zc + SLOT_D],
      2: [zc + SLOT_D + AISLE_W, zc + 2 * SLOT_D + AISLE_W],
    };
    for (const [rStr, colsMap] of rows) {
      const r = Number(rStr);
      const cols = Array.from(colsMap.keys()).sort((x, y) => x - y);
      const zs = zlines[r] ?? zlines[1];

      for (let i = 0; i <= cols.length; i++) {
        const left = i === 0 ? null : cols[i - 1];
        const right = i === cols.length ? null : cols[i];
        let bIdx: number;
        let lvSet: Set<number>;
        if (left === null) {
          bIdx = right! - 0.5;
          lvSet = colsMap.get(right!)!;
        } else if (right === null) {
          bIdx = left + 0.5;
          lvSet = colsMap.get(left)!;
        } else {
          bIdx = (left + right) / 2;
          lvSet = new Set([...colsMap.get(left)!, ...colsMap.get(right)!]);
        }
        const x = xForColIndex(bIdx, maxCol);
        for (const lv of Array.from(lvSet).sort((a, b) => a - b)) {
          for (const z of zs) postSegs.push({ x, z, lv });
        }
      }

      for (const [c, lvSet] of colsMap) {
        const x = xForColIndex(c, maxCol);
        for (const lv of Array.from(lvSet).sort((a, b) => a - b)) {
          const y = (lv - 1) * unit + 0.04;
          for (const z of zs) {
            beams.push({ x, z, y, lv });
            decks.push({ x, z, y: y - 0.05, lv });
          }
        }
      }
    }
  }

  // 立柱：每段高度=unit，放入对应层Group
  if (postSegs.length) {
    const byLv = new Map<number, typeof postSegs>();
    for (const s of postSegs) {
      if (!byLv.has(s.lv)) byLv.set(s.lv, []);
      byLv.get(s.lv)!.push(s);
    }
    for (const [lv, segs] of byLv) {
      const postMesh = new THREE.InstancedMesh(postGeo, steel, segs.length);
      const m = new THREE.Matrix4();
      const q = new THREE.Quaternion();
      const sc = new THREE.Vector3(1, unit, 1);
      segs.forEach((it, i) => {
        m.compose(new THREE.Vector3(it.x, (lv - 1) * unit + unit / 2 - 0.06, it.z), q, sc);
        postMesh.setMatrixAt(i, m);
      });
      postMesh.instanceMatrix.needsUpdate = true;
      getLayerGroup(lv).add(postMesh);
    }
  }

  // 横梁 + 层板：放入对应层Group
  const emitByLv = (
    arr: { x: number; z: number; y: number; lv: number }[],
    geo: THREE.BufferGeometry,
    mat: THREE.Material
  ) => {
    if (!arr.length) return;
    const byLv = new Map<number, typeof arr>();
    for (const s of arr) {
      if (!byLv.has(s.lv)) byLv.set(s.lv, []);
      byLv.get(s.lv)!.push(s);
    }
    for (const [lv, part] of byLv) {
      const mesh = new THREE.InstancedMesh(geo, mat, part.length);
      const m = new THREE.Matrix4();
      const q = new THREE.Quaternion();
      const sc = new THREE.Vector3(1, 1, 1);
      part.forEach((it, i) => {
        m.compose(new THREE.Vector3(it.x, it.y, it.z), q, sc);
        mesh.setMatrixAt(i, m);
      });
      mesh.instanceMatrix.needsUpdate = true;
      getLayerGroup(lv).add(mesh);
    }
  };
  emitByLv(beams, beamGeo, beamMat);
  emitByLv(decks, deckGeo, deckMat);
}

/** 巷道编号地贴：地面黄色通道上的巷道标识 */
function buildAisleLabels(list: Position[], maxCol: number) {
  const seen = new Map<number, string>();
  for (const p of list) {
    const a = aisleNumOf(p.aisle);
    if (a <= 0) continue;
    if (!seen.has(a)) seen.set(a, String(p.aisle ?? `A${a}`));
  }
  if (!seen.size) return;

  const zcOf = (a: number) => (a - 1) * AISLE_PITCH;
  for (const [a, label] of seen) {
    const z = zcOf(a) + SLOT_D + AISLE_W / 2;
    const x = xForColIndex(maxCol, maxCol) + (SLOT_W + COL_GAP) * 0.5;
    const tex = makeLabelTexture("巷道 " + label);
    const mat = new THREE.MeshBasicMaterial({ map: tex, transparent: true, depthWrite: false });
    const geo = new THREE.PlaneGeometry(2.4, 0.7);
    const mesh = new THREE.Mesh(geo, mat);
    mesh.rotation.x = -Math.PI / 2;
    mesh.position.set(x, 0.02, z);
    sceneRoot!.add(mesh);
  }
}

function makeLabelTexture(text: string): THREE.CanvasTexture {
  const c = document.createElement("canvas");
  c.width = 256; c.height = 72;
  const ctx = c.getContext("2d")!;
  ctx.clearRect(0, 0, 256, 72);
  ctx.fillStyle = "rgba(20,28,46,0.85)";
  ctx.fillRect(0, 0, 256, 72);
  ctx.strokeStyle = "rgba(230,190,40,0.9)";
  ctx.lineWidth = 4;
  ctx.strokeRect(3, 3, 250, 66);
  ctx.fillStyle = "#ffd84d";
  ctx.font = "bold 34px sans-serif";
  ctx.textAlign = "center";
  ctx.textBaseline = "middle";
  ctx.fillText(text, 128, 38);
  const tex = new THREE.CanvasTexture(c);
  tex.colorSpace = THREE.SRGBColorSpace;
  return tex;
}

function rebuild(animate: boolean) {
  if (!sceneRoot) return;
  clearRoot();
  lockedGlowMat = null;
  const list = positions.value;
  let maxCol = 1;
  for (const p of positions.value) maxCol = Math.max(maxCol, p.col ?? 1);
  cachedMaxCol = maxCol;
  if (!list.length) {
    selected.value = null;
    return;
  }

  const flt = filter.value === "ALL" ? list : list.filter((p) => p.state === filter.value);
  buildMeshes(flt, maxCol);
  buildZonePlates(flt, maxCol);
  buildRackStructure(list, maxCol);
  buildAisleLabels(list, maxCol);

  const keepCode = selected.value?.code ?? "";
  selCode = pickTargets.some((t) => t.p.code === keepCode) ? keepCode : null;
  selected.value = selCode ? pickTargets.find((t) => t.p.code === selCode)!.p : null;
  hoverCode = null;
  repaint();

  displayLen = list.length;
  if (animate && popMeshes.length) {
    popStart = performance.now();
    popAnimating = true;
  }
}

function repaint() {
  for (const t of pickTargets) t.mesh.setColorAt(t.inst, new THREE.Color(t.base));
  for (const t of pickTargets) {
    const hl = t.p.code === hoverCode ? HOVER_COLOR : t.p.code === selCode ? SELECT_COLOR : null;
    if (hl != null) t.mesh.setColorAt(t.inst, new THREE.Color(hl));
  }
  for (const mesh of pickMeshes) if (mesh.instanceColor) mesh.instanceColor.needsUpdate = true;
}

function updatePop() {
  if (!popAnimating) return;
  const t = (performance.now() - popStart) / POP_DURATION;
  const m = new THREE.Matrix4();
  const q = new THREE.Quaternion();
  const sc = new THREE.Vector3(1, 1, 1);
  for (const set of popMeshes) {
    for (const r of set.recs) {
      const pos = set.posFn(r);
      if (t < 1) {
        const delay = (r.index / displayLen) * 0.3;
        const k = Math.min(1, Math.max(0, (t - delay) / (1 - delay)));
        pos.y += (1 - easeOutCubic(k)) * -6;
      }
      m.compose(pos, q, sc);
      set.mesh.setMatrixAt(r.inst, m);
    }
    set.mesh.instanceMatrix.needsUpdate = true;
  }
  if (t >= 1) popAnimating = false;
}

function pickIndex(e: MouseEvent): number {
  if (!renderer || !camera || !pickMeshes.length) return -1;
  const rect = renderer.domElement.getBoundingClientRect();
  pointer.x = ((e.clientX - rect.left) / rect.width) * 2 - 1;
  pointer.y = -((e.clientY - rect.top) / rect.height) * 2 + 1;
  raycaster.setFromCamera(pointer, camera);
  let best: THREE.Intersection | null = null;
  for (const mesh of pickMeshes) {
    const hits = raycaster.intersectObject(mesh, false);
    if (hits.length && (!best || hits[0].distance < best.distance)) best = hits[0];
  }
  if (!best) return -1;
  const inst = best.instanceId ?? -1;
  if (inst < 0) return -1;
  return targetMap.get(`${best.object.id}-${inst}`) ?? -1;
}

function onPointerMove(e: MouseEvent) {
  const idx = pickIndex(e);
  const code = idx >= 0 ? pickTargets[idx].p.code : null;
  if (code !== hoverCode) {
    hoverCode = code;
    repaint();
  }
  if (idx >= 0 && renderer && camera) {
    const p = pickTargets[idx].p;
    const rect = renderer.domElement.getBoundingClientRect();
    const hits = raycastHits(e);
    const v = hits.length ? hits[0].point.clone().project(camera) : new THREE.Vector3(0.5, 0.5, 0);
    tooltip.value = {
      show: true,
      x: (v.x * 0.5 + 0.5) * rect.width,
      y: (-v.y * 0.5 + 0.5) * rect.height,
      text: `${p.code} · ${p.statusText}`,
    };
  } else {
    tooltip.value.show = false;
  }
}
function raycastHits(e: MouseEvent): THREE.Intersection[] {
  if (!renderer || !camera || !pickMeshes.length) return [];
  const rect = renderer.domElement.getBoundingClientRect();
  pointer.x = ((e.clientX - rect.left) / rect.width) * 2 - 1;
  pointer.y = -((e.clientY - rect.top) / rect.height) * 2 + 1;
  raycaster.setFromCamera(pointer, camera);
  for (const mesh of pickMeshes) {
    const hits = raycaster.intersectObject(mesh, false);
    if (hits.length) return hits;
  }
  return [];
}
function onPointerLeave() {
  hoverCode = null;
  tooltip.value.show = false;
  repaint();
}
function onPointerClick(e: MouseEvent) {
  const idx = pickIndex(e);
  if (idx >= 0) {
    const p = pickTargets[idx].p;
    if (selected.value?.code === p.code) {
      selected.value = null;
      selCode = null;
    } else {
      selected.value = p;
      selCode = p.code;
      focusOn(p, cachedMaxCol);
    }
  } else {
    selected.value = null;
    selCode = null;
  }
  repaint();
}

const DEFAULT_CAM = new THREE.Vector3(37, 29, 66);
const DEFAULT_TGT = new THREE.Vector3(5, 4, 13);

// —— 爆炸视图：每层一个 Group，展开时拉开层间距 ——
const UNIT_H = SLOT_H + LAYER_GAP;
const EXPLODE_GAP = 2.8; // 每层展开额外间距(米)
const explodeFactor = ref(0); // 0 收起 / 1 展开
let explodeTween: { from: number; to: number; start: number; dur: number } | null = null;
const layerGroups = new Map<number, THREE.Group>();

function getLayerGroup(lv: number): THREE.Group {
  if (!sceneRoot) return new THREE.Group();
  let g = layerGroups.get(lv);
  if (!g) {
    g = new THREE.Group();
    g.position.y = (lv - 1) * EXPLODE_GAP * explodeFactor.value;
    layerGroups.set(lv, g);
    sceneRoot.add(g);
  }
  return g;
}

function clearLayerGroups() {
  if (!sceneRoot) return;
  for (const g of layerGroups.values()) {
    for (const c of [...g.children]) {
      const mesh = c as THREE.Mesh;
      mesh.geometry?.dispose?.();
      const m = mesh.material;
      if (Array.isArray(m)) m.forEach((x) => x.dispose());
      else m?.dispose?.();
      g.remove(c);
    }
    sceneRoot.remove(g);
  }
  layerGroups.clear();
}

function updateExplode() {
  if (explodeTween) {
    const t = Math.min(1, (performance.now() - explodeTween.start) / explodeTween.dur);
    const k = easeInOutCubic(t);
    explodeFactor.value = explodeTween.from + (explodeTween.to - explodeTween.from) * k;
    if (t >= 1) explodeTween = null;
  }
  for (const [lv, g] of layerGroups) g.position.y = (lv - 1) * EXPLODE_GAP * explodeFactor.value;
}

function toggleExplode() {
  explodeTween = {
    from: explodeFactor.value,
    to: explodeFactor.value > 0.5 ? 0 : 1,
    start: performance.now(),
    dur: 750,
  };
}

function resetView() {
  if (!camera || !controls) return;
  flyTo(DEFAULT_CAM.clone(), DEFAULT_TGT.clone(), 900);
}

function setFilter(key: typeof filter.value) {
  filter.value = key;
  rebuild(false);
}

const copyTip = ref(false);
async function copyCode(code: string) {
  try {
    await navigator.clipboard.writeText(code);
  } catch {
    const ta = document.createElement("textarea");
    ta.value = code;
    document.body.appendChild(ta);
    ta.select();
    document.execCommand("copy");
    document.body.removeChild(ta);
  }
  copyTip.value = true;
  setTimeout(() => (copyTip.value = false), 1200);
}

/** 相机平滑飞向目标点 */
function flyTo(toPos: THREE.Vector3, toTgt: THREE.Vector3, dur = 700) {
  if (!camera || !controls) return;
  camFly = {
    fromPos: camera.position.clone(),
    toPos,
    fromTgt: controls.target.clone(),
    toTgt,
    start: performance.now(),
    dur,
  };
}

function focusOn(p: Position, maxCol: number) {
  if (!camera || !controls) return;
  const pos = cellPos(p, maxCol);
  const lv = p.level ?? 1;
  pos.y += (lv - 1) * EXPLODE_GAP * explodeFactor.value; // 补层Group爆炸偏移得世界坐标
  const dir = camera.position.clone().sub(controls.target).normalize();
  const dist = Math.max(14, Math.min(40, camera.position.distanceTo(controls.target) * 0.6));
  const toPos = pos.clone().add(dir.multiplyScalar(dist));
  toPos.y = Math.max(toPos.y, pos.y + 6);
  flyTo(toPos, pos.clone(), 750);
}

function updateCamFly() {
  if (!camFly || !camera || !controls) return;
  const t = Math.min(1, (performance.now() - camFly.start) / camFly.dur);
  const k = easeInOutCubic(t);
  camera.position.lerpVectors(camFly.fromPos, camFly.toPos, k);
  controls.target.lerpVectors(camFly.fromTgt, camFly.toTgt, k);
  if (t >= 1) camFly = null;
}

function updateGlow() {
  if (!lockedGlowMat) return;
  const pulse = 0.5 + 0.5 * Math.sin(performance.now() * 0.004);
  lockedGlowMat.opacity = 0.3 + 0.6 * pulse;
}

async function loadData() {
  loading.value = true;
  errorText.value = "";
  try {
    positions.value = await getPositions();
    const animate = !firstLoadDone;
    firstLoadDone = true;
    rebuild(animate);
  } catch (e: any) {
    errorText.value = e?.message || "加载失败，请检查服务连接";
  } finally {
    loading.value = false;
  }
}

function onResize() {
  if (!renderer || !camera || !canvasWrap.value) return;
  const w = canvasWrap.value.clientWidth;
  const h = canvasWrap.value.clientHeight;
  if (!w || !h) return;
  camera.aspect = w / h;
  camera.updateProjectionMatrix();
  renderer.setSize(w, h);
}

let resizeObserver: ResizeObserver | null = null;

onMounted(() => {
  initScene();
  loadData();
  window.addEventListener("resize", onResize);
  if (canvasWrap.value && typeof ResizeObserver !== "undefined") {
    resizeObserver = new ResizeObserver(() => onResize());
    resizeObserver.observe(canvasWrap.value);
  }
  autoTimer = setInterval(() => {
    if (autoRefresh.value) loadData();
  }, 5000);
});

onUnmounted(() => {
  if (autoTimer) clearInterval(autoTimer);
  window.removeEventListener("resize", onResize);
  if (resizeObserver) {
    resizeObserver.disconnect();
    resizeObserver = null;
  }
  if (renderer) {
    renderer.setAnimationLoop(null);
    renderer.domElement.removeEventListener("pointermove", onPointerMove);
    renderer.domElement.removeEventListener("pointerleave", onPointerLeave);
    renderer.domElement.removeEventListener("click", onPointerClick);
    renderer.dispose();
    renderer = null;
  }
  controls?.dispose();
  controls = null;
  scene = null;
  camera = null;
  sceneRoot = null;
});
</script>

<style scoped>
.twin-page {
  height: 100%;
  min-height: 520px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

/* ===== 头部 ===== */
.twin-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}
.title-block h2 {
  margin: 0;
  font-size: 18px;
  color: var(--text);
}
.title-block p {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--text-muted);
  letter-spacing: 0.5px;
}

.stat-chips {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--text-2);
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: 8px;
  padding: 5px 10px;
}
.chip b {
  color: var(--text);
  font-size: 13px;
  min-width: 18px;
  text-align: right;
}
.chip.total {
  border-style: dashed;
}
.chip.total b { color: var(--primary); }

/* ===== 工具栏 ===== */
.twin-toolbar {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
}
.flt-group {
  display: flex;
  gap: 8px;
}
.tool-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  background: var(--surface-2);
  color: var(--text);
  border: 1px solid var(--border);
  border-radius: 6px;
  padding: 5px 10px;
  font-size: 12px;
  cursor: pointer;
  transition: all 0.15s;
}
.tool-btn:hover { border-color: var(--primary); color: var(--primary); box-shadow: 0 0 8px rgba(37, 99, 235, 0.2); }
.tool-btn.active {
  background: color-mix(in srgb, var(--primary) 16%, transparent);
  border-color: var(--primary);
  color: var(--primary);
  box-shadow: 0 0 10px rgba(37, 99, 235, 0.25);
}

/* ===== 主体 ===== */
.twin-body {
  flex: 1;
  min-height: 0;
  display: flex;
  gap: 10px;
}
.canvas-wrap {
  position: relative;
  flex: 1;
  min-width: 0;
  border-radius: var(--radius);
  overflow: hidden;
  border: 1px solid var(--border);
  background: #0b1120;
}
.canvas-wrap canvas {
  display: block;
  width: 100%;
  height: 100%;
}

.mono { font-family: var(--font-mono); }

.dot {
  width: 10px;
  height: 10px;
  border-radius: 3px;
  display: inline-block;
  flex-shrink: 0;
}
.st-free { background: #64748b; }
.st-rack { background: #2f6fb0; }
.st-goods { background: #d2a86e; }
.st-locked { background: #ef4444; box-shadow: 0 0 6px rgba(239, 68, 68, 0.7); }

/* 筛选按钮 */
.filter-group { margin-left: auto; flex-wrap: wrap; }
.filter-btn { display: inline-flex; align-items: center; gap: 6px; }
.filter-btn .dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  display: inline-block;
}
.filter-btn .dot.st-free { background: #64748b; }
.filter-btn .dot.st-has_rack { background: #2f6fb0; }
.filter-btn .dot.st-has_rack_goods { background: #d2a86e; }
.filter-btn .dot.st-locked { background: #ef4444; }

/* 详情面板操作按钮 */
.slot-code-row { display: flex; align-items: center; gap: 6px; min-width: 0; }
.slot-code { font-family: var(--font-mono); font-size: 15px; font-weight: 600; color: var(--text); word-break: break-all; }
.icon-btn {
  flex-shrink: 0;
  width: 26px;
  height: 26px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--surface-3);
  color: var(--text-muted);
  cursor: pointer;
  transition: all 0.15s;
}
.icon-btn:hover { color: var(--accent); border-color: var(--accent); background: rgba(56, 189, 248, 0.12); }

/* 复制提示 toast */
.copy-toast {
  position: absolute;
  left: 50%;
  bottom: 48px;
  transform: translateX(-50%);
  z-index: 6;
  font-size: 12px;
  color: #e2e8f0;
  background: rgba(8, 15, 35, 0.92);
  border: 1px solid rgba(56, 189, 248, 0.5);
  border-radius: 6px;
  padding: 6px 14px;
  box-shadow: 0 0 12px rgba(56, 189, 248, 0.25);
}
.fade-enter-active, .fade-leave-active { transition: opacity 0.25s ease; }
.fade-enter-from, .fade-leave-to { opacity: 0; }

.hint {
  position: absolute;
  right: 12px;
  bottom: 10px;
  font-size: 11px;
  color: rgba(148, 163, 184, 0.9);
  background: rgba(2, 6, 23, 0.55);
  padding: 4px 10px;
  border-radius: var(--radius-sm);
  pointer-events: none;
  z-index: 2;
}
.tooltip {
  position: absolute;
  z-index: 4;
  transform: translate(-50%, -130%);
  pointer-events: none;
  white-space: nowrap;
  font-size: 12px;
  color: #e2e8f0;
  background: rgba(8, 15, 35, 0.92);
  border: 1px solid rgba(56, 189, 248, 0.5);
  border-radius: 6px;
  padding: 4px 10px;
  box-shadow: 0 0 12px rgba(56, 189, 248, 0.25);
}
.twin-overlay {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  color: var(--text-muted);
  font-size: 13px;
  background: rgba(11, 17, 32, 0.6);
  z-index: 3;
}

/* ===== 详情面板 ===== */
.info-panel {
  width: 240px;
  flex-shrink: 0;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface-2);
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  overflow: auto;
}
.info-panel.empty {
  align-items: center;
  justify-content: center;
}
.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--border);
}
.slot-code {
  font-family: var(--font-mono);
  font-size: 15px;
  font-weight: 600;
  color: var(--text);
  word-break: break-all;
}
.state-badge {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 999px;
  flex-shrink: 0;
  color: #0f172a;
  font-weight: 600;
}
.state-badge.st-free { background: #64748b; }
.state-badge.st-has_rack { background: #2f6fb0; color: #fff; }
.state-badge.st-has_rack_goods { background: #d2a86e; }
.state-badge.st-locked { background: #ef4444; color: #fff; }
.field-row {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 12px;
  padding: 5px 0;
  border-bottom: 1px dashed var(--border);
}
.field-row:last-of-type { border-bottom: none; }
.field-row span {
  color: var(--text-muted);
  text-transform: uppercase;
  letter-spacing: 0.5px;
  font-size: 11px;
}
.field-row b { color: var(--text); font-weight: 500; text-align: right; word-break: break-all; }
.field-row b.danger { color: var(--danger); }
.panel-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  color: var(--text-muted);
  font-size: 13px;
  text-align: center;
  line-height: 1.6;
}

.spin {
  animation: twin-spin 1s linear infinite;
}
@keyframes twin-spin {
  to { transform: rotate(360deg); }
}
</style>
