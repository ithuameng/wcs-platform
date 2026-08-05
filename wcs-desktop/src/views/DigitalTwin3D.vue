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
        <button class="tool-btn" :class="{ active: autoOrbit }" @click="autoOrbit = !autoOrbit"><Orbit :size="14" />环绕</button>
        <button class="tool-btn" @click="loadData" :disabled="loading"><RotateCw :size="14" :class="{ spin: loading }" />刷新</button>
        <button class="tool-btn" :class="{ active: autoRefresh }" @click="autoRefresh = !autoRefresh">
          <Play v-if="!autoRefresh" :size="14" /><Pause v-else :size="14" />自动刷新
        </button>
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
            <div class="slot-code">{{ selected.code }}</div>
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
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from "vue";
import * as THREE from "three";
import { OrbitControls } from "three/examples/jsm/controls/OrbitControls.js";
import { RoomEnvironment } from "three/examples/jsm/environments/RoomEnvironment.js";
import { Loader2, Maximize, RotateCw, Pause, Play, MousePointerClick, Orbit } from "lucide-vue-next";
import { getPositions } from "@/api/ops";
import type { Position } from "@/types";

const COLOR_FREE = 0x64748b;
const COLOR_PALLET = 0xc2cbd6;
const COLOR_BOX = 0xd2a86e;
const COLOR_BOX_LID = 0xc2935f;
const COLOR_LOCKED = 0xef4444;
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
const POST_W = 0.16;
const PALLET_W = SLOT_W * 0.85;
const PALLET_D = SLOT_D * 0.85;
const DECK_H = 0.09;
const LEG_H = 0.26;
const LEG_W = 0.16;
const LEG_D = 0.22;
const PALLET_H = LEG_H + DECK_H;
const BOX_W = SLOT_W * 0.72;
const BOX_H = SLOT_H * 0.62;
const BOX_D = SLOT_D * 0.72;
const POP_DURATION = 1200;

const canvasWrap = ref<HTMLElement | null>(null);
const positions = ref<Position[]>([]);
const loading = ref(true);
const errorText = ref("");
const sceneReady = ref(false);
const autoRefresh = ref(true);
const autoOrbit = ref(false);
const selected = ref<Position | null>(null);
const tooltip = ref({ show: false, x: 0, y: 0, text: "" });

const stats = computed(() => {
  const s = { FREE: 0, HAS_RACK: 0, HAS_RACK_GOODS: 0, LOCKED: 0 };
  for (const p of positions.value) s[p.state] = (s[p.state] ?? 0) + 1;
  return s;
});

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

function makeFloorTexture(): THREE.CanvasTexture {
  const c = document.createElement("canvas");
  c.width = 1024;
  c.height = 512;
  const ctx = c.getContext("2d");
  if (ctx) {
    ctx.fillStyle = "#141d30";
    ctx.fillRect(0, 0, 1024, 512);
    for (let i = 0; i < 6000; i++) {
      const v = 14 + Math.random() * 24;
      ctx.fillStyle = `rgba(${v},${v},${v + 8},0.5)`;
      ctx.fillRect(Math.random() * 1024, Math.random() * 512, 2, 2);
    }
    ctx.strokeStyle = "rgba(8,12,24,0.6)";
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
  tex.wrapS = THREE.RepeatWrapping;
  tex.wrapT = THREE.RepeatWrapping;
  tex.repeat.set(6, 4);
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
    new THREE.PlaneGeometry(240, 160),
    new THREE.MeshStandardMaterial({
      map: makeFloorTexture(),
      color: 0xffffff,
      metalness: 0.5,
      roughness: 0.5,
      envMapIntensity: 0.45,
    })
  );
  floor.rotation.x = -Math.PI / 2;
  floor.position.y = -0.03;
  scene.add(floor);

  const grid = new THREE.GridHelper(200, 40, 0x2b4a6f, 0x1a2b47);
  grid.position.y = -0.02;
  scene.add(grid);

  sceneRoot = new THREE.Group();
  scene.add(sceneRoot);

  camera = new THREE.PerspectiveCamera(50, w / h, 0.1, 800);
  camera.position.set(48, 58, 96);

  controls = new OrbitControls(camera, renderer.domElement);
  controls.target.set(0, 4, 13);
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
      controls.update();
    }
    updatePop();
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
  sceneRoot!.add(mesh);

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

  // 空架（HAS_RACK，任意区域）：四脚顶升托盘
  const pallets = [...hasRack, ...goodsNonStorage];
  if (pallets.length) {
    const palletMat = new THREE.MeshStandardMaterial({ color: 0xffffff, metalness: 0.85, roughness: 0.3, envMapIntensity: 1.0 });
    const deckGeo = new THREE.BoxGeometry(PALLET_W, DECK_H, PALLET_D);
    addMeshSet(deckGeo, palletMat, pallets, (it) => {
      const c = cellPos(it.p, maxCol);
      c.y = cellBottomY(it.p) + LEG_H + DECK_H / 2;
      return c;
    }, () => COLOR_PALLET, { pop: true });

    const legItems: CellItem[] = [];
    for (const it of pallets) {
      for (const [sx, sz] of [[-1, -1], [1, -1], [-1, 1], [1, 1]] as const) {
        legItems.push({ p: it.p, index: it.index, sx, sz });
      }
    }
    const legGeo = new THREE.BoxGeometry(LEG_W, LEG_H, LEG_D);
    addMeshSet(legGeo, palletMat, legItems, (it) => {
      const c = cellPos(it.p, maxCol);
      c.x += ((PALLET_W - LEG_W) / 2) * (it.sx ?? 1);
      c.z += ((PALLET_D - LEG_D) / 2) * (it.sz ?? 1);
      c.y = cellBottomY(it.p) + LEG_H / 2;
      return c;
    }, () => COLOR_PALLET, { pop: true });
  }

  // 纸箱：存储区 HAS_RACK_GOODS 只画纸箱；非存储区在托盘上放纸箱
  const boxItems = [...goodsNonStorage, ...goodsStorage];
  if (boxItems.length) {
    const onPallet = (it: CellItem) => it.p.state === "HAS_RACK_GOODS" && !isStorage(it.p);
    const boxMat = new THREE.MeshStandardMaterial({ color: 0xffffff, metalness: 0, roughness: 0.95, envMapIntensity: 0.25 });
    const boxGeo = new THREE.BoxGeometry(BOX_W, BOX_H, BOX_D);
    addMeshSet(boxGeo, boxMat, boxItems, (it) => {
      const c = cellPos(it.p, maxCol);
      c.y = cellBottomY(it.p) + (onPallet(it) ? PALLET_H : 0) + BOX_H / 2;
      return c;
    }, () => COLOR_BOX, { pop: true });

    const lidGeo = new THREE.BoxGeometry(BOX_W * 1.04, 0.05, BOX_D * 1.04);
    addMeshSet(lidGeo, boxMat, boxItems, (it) => {
      const c = cellPos(it.p, maxCol);
      c.y = cellBottomY(it.p) + (onPallet(it) ? PALLET_H : 0) + BOX_H / 2 + BOX_H / 2 + 0.025;
      return c;
    }, () => COLOR_BOX_LID, { pop: true, pick: false });
  }

  // 空闲：空位线框（不填充、不显示架子）
  if (frees.length) {
    const fGeo = new THREE.BoxGeometry(SLOT_W, SLOT_H, SLOT_D);
    addMeshSet(fGeo, wireMat, frees, (it) => cellPos(it.p, maxCol), () => COLOR_FREE, {});
  }

  // 锁定：红色线框 + 红色发光
  if (locks.length) {
    const lGeo = new THREE.BoxGeometry(SLOT_W, SLOT_H, SLOT_D);
    addMeshSet(lGeo, wireMat, locks, (it) => cellPos(it.p, maxCol), () => COLOR_LOCKED, {});
    const lgGeo = new THREE.BoxGeometry(SLOT_W * 0.7, SLOT_H * 0.72, SLOT_D * 0.7);
    const lgMat = new THREE.MeshBasicMaterial({
      color: 0xffffff,
      transparent: true,
      opacity: 0.55,
      blending: THREE.AdditiveBlending,
      depthWrite: false,
      toneMapped: false,
    });
    addMeshSet(lgGeo, lgMat, locks, (it) => cellPos(it.p, maxCol), () => COLOR_LOCKED, { pop: true, pick: false });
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
  const plateMesh = new THREE.InstancedMesh(pGeo, pMat, plates.length);
  const m = new THREE.Matrix4();
  const q = new THREE.Quaternion();
  const sc = new THREE.Vector3(1, 1, 1);
  plates.forEach((p, j) => {
    const pos = cellPos(p, maxCol);
    pos.y = (p.level ?? 1) * (SLOT_H + LAYER_GAP) - LAYER_GAP + 0.05;
    m.compose(pos, q, sc);
    plateMesh.setMatrixAt(j, m);
    plateMesh.setColorAt(j, new THREE.Color(zonePlateColor(p)!));
  });
  plateMesh.instanceMatrix.needsUpdate = true;
  if (plateMesh.instanceColor) plateMesh.instanceColor.needsUpdate = true;
  sceneRoot!.add(plateMesh);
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
    color: 0x66748a,
    metalness: 0.7,
    roughness: 0.32,
    envMapIntensity: 0.85,
  });
  const beamMat = new THREE.MeshStandardMaterial({
    color: 0x4a5a72,
    metalness: 0.65,
    roughness: 0.35,
    envMapIntensity: 0.75,
  });
  const postGeo = new THREE.BoxGeometry(POST_W, 1, POST_W);
  const beamGeo = new THREE.BoxGeometry(SLOT_W, 0.08, 0.08);

  const posts: { x: number; z: number; h: number }[] = [];
  const beams: { x: number; z: number; y: number }[] = [];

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
        let hMax: number;
        if (left === null) {
          bIdx = right! - 0.5;
          hMax = Math.max(...colsMap.get(right!)!);
        } else if (right === null) {
          bIdx = left + 0.5;
          hMax = Math.max(...colsMap.get(left)!);
        } else {
          bIdx = (left + right) / 2;
          hMax = Math.max(...colsMap.get(left)!, ...colsMap.get(right)!);
        }
        const height = hMax * unit - LAYER_GAP;
        const x = xForColIndex(bIdx, maxCol);
        for (const z of zs) posts.push({ x, z, h: height });
      }

      for (const [c, lvSet] of colsMap) {
        const x = xForColIndex(c, maxCol);
        for (const lv of Array.from(lvSet).sort((a, b) => a - b)) {
          const y = (lv - 1) * unit + 0.04;
          for (const z of zs) beams.push({ x, z, y });
        }
      }
    }
  }

  if (posts.length) {
    const postMesh = new THREE.InstancedMesh(postGeo, steel, posts.length);
    const m = new THREE.Matrix4();
    const q = new THREE.Quaternion();
    const sc = new THREE.Vector3(1, 1, 1);
    posts.forEach((it, i) => {
      sc.set(1, it.h, 1);
      m.compose(new THREE.Vector3(it.x, it.h / 2 - 0.03, it.z), q, sc);
      postMesh.setMatrixAt(i, m);
    });
    postMesh.instanceMatrix.needsUpdate = true;
    sceneRoot!.add(postMesh);
  }

  if (beams.length) {
    const beamMesh = new THREE.InstancedMesh(beamGeo, beamMat, beams.length);
    const m = new THREE.Matrix4();
    const q = new THREE.Quaternion();
    const sc = new THREE.Vector3(1, 1, 1);
    beams.forEach((it, i) => {
      m.compose(new THREE.Vector3(it.x, it.y, it.z), q, sc);
      beamMesh.setMatrixAt(i, m);
    });
    beamMesh.instanceMatrix.needsUpdate = true;
    sceneRoot!.add(beamMesh);
  }
}

function rebuild(animate: boolean) {
  if (!sceneRoot) return;
  clearRoot();
  const list = positions.value;
  let maxCol = 1;
  for (const p of positions.value) maxCol = Math.max(maxCol, p.col ?? 1);
  if (!list.length) {
    selected.value = null;
    return;
  }

  buildMeshes(list, maxCol);
  buildZonePlates(list, maxCol);
  buildRackStructure(list, maxCol);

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
    }
  } else {
    selected.value = null;
    selCode = null;
  }
  repaint();
}

function resetView() {
  if (!camera || !controls) return;
  camera.position.set(48, 58, 96);
  controls.target.set(0, 4, 13);
  controls.update();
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

onMounted(() => {
  initScene();
  loadData();
  window.addEventListener("resize", onResize);
  autoTimer = setInterval(() => {
    if (autoRefresh.value) loadData();
  }, 5000);
});

onUnmounted(() => {
  if (autoTimer) clearInterval(autoTimer);
  window.removeEventListener("resize", onResize);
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
.st-rack { background: #c2cbd6; }
.st-goods { background: #d2a86e; }
.st-locked { background: #ef4444; box-shadow: 0 0 6px rgba(239, 68, 68, 0.7); }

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
.state-badge.st-has_rack { background: #f59e0b; }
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
