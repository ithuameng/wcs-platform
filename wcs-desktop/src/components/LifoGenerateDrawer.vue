<script setup lang="ts">
import { reactive, ref, watch } from "vue";
import Drawer from "@/components/Drawer.vue";
import {
  batchGenerateLifoLocations,
  previewGenerateLifoLocations,
  repairLifoGridCoords,
} from "@/api/ops";
import { toast } from "@/composables/useToast";
import type { LifoGenerateForm } from "@/types";

interface ZoneOption { code: string; label: string }

const props = defineProps<{
  open: boolean;
  zoneOptions: ZoneOption[];
}>();
const emit = defineEmits<{
  (e: "update:open", value: boolean): void;
  (e: "generated", result: { message?: string; generated?: number }): void;
}>();

const form = reactive<LifoGenerateForm>(blankForm());
const preview = ref("");
const count = ref(0);
const busy = ref(false);

function blankForm(): LifoGenerateForm {
  return {
    zoneType: "STORAGE",
    state: "FREE",
    globalPrefix: "ST",
    separator: "-",
    globalSuffix: "",
    lane: { prefix: "L", pad: 2, min: 1, max: 10 },
    stackMode: "SAME_AS_LANE",
    stack: { fixedCode: "A", prefix: "S", pad: 2, min: 1, max: 2 },
    depth: { prefix: "D", pad: 2, min: 1, max: 10 },
    grid: { layerPrefix: "F", pad: 2, min: 1, max: 1 },
    display: { aisleMode: "NONE", aisleCode: "", directionMode: "SAME", columnOffset: 0, columnGapEvery: 0 },
  };
}

watch(() => props.open, (open) => {
  if (!open) return;
  Object.assign(form, blankForm());
  preview.value = "";
  count.value = 0;
  void refreshPreview();
});

async function refreshPreview() {
  try {
    const res = await previewGenerateLifoLocations({ ...form });
    if (res.success) {
      preview.value = res.preview || "";
      count.value = res.count || 0;
    } else {
      preview.value = "";
      count.value = 0;
      toast("error", res.message || "预览失败");
    }
  } catch (e: any) {
    toast("error", e?.message || "预览失败");
  }
}

async function repair() {
  if (busy.value) return;
  busy.value = true;
  try {
    const res = await repairLifoGridCoords(form.grid.min || 1);
    if (res.success) {
      toast("success", res.message || `修复完成 ${res.repaired ?? 0} 条`);
      emit("generated", { message: res.message, generated: res.repaired });
    } else {
      toast("error", res.message || "修复失败");
    }
  } catch (e: any) {
    toast("error", e?.message || "修复失败");
  } finally {
    busy.value = false;
  }
}

async function submit() {
  if (busy.value) return;
  busy.value = true;
  try {
    const res = await batchGenerateLifoLocations({ ...form });
    if (res.success) {
      emit("generated", res);
      emit("update:open", false);
    } else {
      toast("error", res.message || "生成失败");
    }
  } catch (e: any) {
    toast("error", e?.message || "生成失败");
  } finally {
    busy.value = false;
  }
}
</script>

<template>
  <Drawer
    :open="open"
    title="LIFO 批量生成库位"
    :width="760"
    @update:open="emit('update:open', $event)"
  >
    <div class="lifo-form">
      <div class="row3">
        <label class="fld">
          <span>区域</span>
          <select v-model="form.zoneType" class="select" @change="refreshPreview">
            <option v-for="z in zoneOptions" :key="z.code" :value="z.code">{{ z.label }}</option>
          </select>
        </label>
        <label class="fld">
          <span>初始状态</span>
          <select v-model="form.state" class="select" @change="refreshPreview">
            <option value="FREE">FREE 空闲</option>
            <option value="HAS_RACK">HAS_RACK 有空架</option>
            <option value="HAS_RACK_GOODS">HAS_RACK_GOODS 有货架</option>
          </select>
        </label>
        <div class="hint">按通道 × 栈 × 深度 × 层生成；排=深度，列=栈序号，层=真实 layer_no（栈编码自动追加层，如 L01-S01-F01）</div>
      </div>

      <div class="section">
        <div class="section-title">编码模板</div>
        <div class="row3">
          <label class="fld"><span>全局前缀</span><input v-model="form.globalPrefix" class="inp" @blur="refreshPreview" /></label>
          <label class="fld"><span>分隔符</span><input v-model="form.separator" class="inp" @blur="refreshPreview" /></label>
          <label class="fld"><span>全局后缀</span><input v-model="form.globalSuffix" class="inp" @blur="refreshPreview" /></label>
        </div>
      </div>

      <div class="section">
        <div class="section-title">通道 lane</div>
        <div class="row4">
          <label class="fld"><span>前缀</span><input v-model="form.lane.prefix" class="inp" @blur="refreshPreview" /></label>
          <label class="fld"><span>补零</span><input v-model.number="form.lane.pad" class="inp" type="number" min="0" max="6" @change="refreshPreview" /></label>
          <label class="fld"><span>起始</span><input v-model.number="form.lane.min" class="inp" type="number" min="1" @change="refreshPreview" /></label>
          <label class="fld"><span>结束</span><input v-model.number="form.lane.max" class="inp" type="number" min="1" @change="refreshPreview" /></label>
        </div>
      </div>

      <div class="section">
        <div class="section-title">LIFO 栈 stack</div>
        <label class="fld">
          <span>栈模式</span>
          <select v-model="form.stackMode" class="select" @change="refreshPreview">
            <option value="SAME_AS_LANE">栈编码 = 通道编码（每通道一个栈）</option>
            <option value="FIXED_SUFFIX">通道 + 固定后缀（每通道一个命名栈）</option>
            <option value="RANGE">通道 + 序号（每通道多个栈）</option>
          </select>
        </label>
        <div v-if="form.stackMode === 'FIXED_SUFFIX'" class="row4">
          <label class="fld"><span>固定后缀</span><input v-model="form.stack.fixedCode" class="inp" @blur="refreshPreview" /></label>
        </div>
        <div v-else-if="form.stackMode === 'RANGE'" class="row4">
          <label class="fld"><span>前缀</span><input v-model="form.stack.prefix" class="inp" @blur="refreshPreview" /></label>
          <label class="fld"><span>补零</span><input v-model.number="form.stack.pad" class="inp" type="number" min="0" max="6" @change="refreshPreview" /></label>
          <label class="fld"><span>起始</span><input v-model.number="form.stack.min" class="inp" type="number" min="1" @change="refreshPreview" /></label>
          <label class="fld"><span>结束</span><input v-model.number="form.stack.max" class="inp" type="number" min="1" @change="refreshPreview" /></label>
        </div>
        <div v-else class="hint">生成示例：lane=L01，stack=L01-F01，depth=D01（层追加在栈编码末尾）</div>
      </div>

      <div class="section">
        <div class="section-title">深度 depth</div>
        <div class="row4">
          <label class="fld"><span>前缀</span><input v-model="form.depth.prefix" class="inp" @blur="refreshPreview" /></label>
          <label class="fld"><span>补零</span><input v-model.number="form.depth.pad" class="inp" type="number" min="0" max="6" @change="refreshPreview" /></label>
          <label class="fld"><span>起始</span><input v-model.number="form.depth.min" class="inp" type="number" min="1" @change="refreshPreview" /></label>
          <label class="fld"><span>结束</span><input v-model.number="form.depth.max" class="inp" type="number" min="1" @change="refreshPreview" /></label>
        </div>
      </div>

      <div class="section">
        <div class="section-title">网格布局</div>
        <div class="row3">
          <label class="fld">
            <span>分组</span>
            <select v-model="form.display.aisleMode" class="select" @change="refreshPreview">
              <option value="NONE">无巷道（同一块）</option>
              <option value="LANE">按通道分组（上下块）</option>
              <option value="FIXED">固定巷道</option>
            </select>
          </label>
          <label v-if="form.display.aisleMode === 'FIXED'" class="fld">
            <span>巷道编码</span>
            <input v-model="form.display.aisleCode" class="inp" @blur="refreshPreview" />
          </label>
          <label class="fld">
            <span>深度方向</span>
            <select v-model="form.display.directionMode" class="select" @change="refreshPreview">
              <option value="SAME">全部同向</option>
              <option value="ALTERNATE">通道交替反向</option>
              <option value="REVERSE_ALL">全部反向</option>
            </select>
          </label>
        </div>
        <div class="row3">
          <label class="fld">
            <span>列偏移</span>
            <input v-model.number="form.display.columnOffset" class="inp" type="number" min="0" max="100" @change="refreshPreview" />
          </label>
          <label class="fld">
            <span>列间隔</span>
            <input v-model.number="form.display.columnGapEvery" class="inp" type="number" min="0" max="100" @change="refreshPreview" />
          </label>
        </div>
        <div class="hint">
          列偏移=整体右移列数；列间隔=每 N 列空 1 列，0 表示不启用。例如列间隔 5 时，第 5/10/15 列为空。
        </div>
      </div>

      <div class="section">
        <div class="section-title">层 layer</div>
        <div class="row4">
          <label class="fld"><span>编码前缀</span><input v-model="form.grid.layerPrefix" class="inp" @blur="refreshPreview" /></label>
          <label class="fld"><span>补零</span><input v-model.number="form.grid.pad" class="inp" type="number" min="0" max="6" @change="refreshPreview" /></label>
          <label class="fld"><span>起始</span><input v-model.number="form.grid.min" class="inp" type="number" min="1" @change="refreshPreview" /></label>
          <label class="fld"><span>结束</span><input v-model.number="form.grid.max" class="inp" type="number" min="1" @change="refreshPreview" /></label>
        </div>
        <div class="hint">生成时写入真实 layer_no，并追加到栈编码末尾（不同层不会共用同一栈）；网格显示：排=深度，列=栈序号，层=layer_no</div>
      </div>

      <div class="preview-box">
        <div class="preview-label">首条编码预览</div>
        <code class="preview-code">{{ preview || "点击刷新预览" }}</code>
        <div class="preview-meta">预计生成 {{ count }} 条 · 同一 stack + depth + layer 自动去重</div>
      </div>
    </div>

    <template #footer>
      <button class="btn-mini ghost" @click="emit('update:open', false)">取消</button>
      <button class="btn-mini ghost" :disabled="busy" @click="repair">修复已有坐标</button>
      <button class="btn-mini ghost" @click="refreshPreview">刷新预览</button>
      <button class="btn-mini primary" :disabled="busy" @click="submit">{{ busy ? "生成中…" : "生成" }}</button>
    </template>
  </Drawer>
</template>

<style scoped>
.lifo-form { display: flex; flex-direction: column; gap: 14px; }
.row3 { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; align-items: end; }
.row4 { display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; align-items: end; }
.fld { display: flex; flex-direction: column; gap: 4px; font-size: 12px; color: var(--text-muted); }
.inp, .select {
  height: 30px;
  background: var(--surface-2);
  border: 1px solid var(--border-strong);
  color: var(--text);
  border-radius: var(--radius);
  padding: 0 10px;
  font-size: 12.5px;
  outline: none;
}
.section { padding: 12px; border: 1px solid var(--border); border-radius: var(--radius); }
.section-title { margin-bottom: 10px; font-size: 12px; font-weight: 700; color: var(--text); }
.hint { font-size: 11px; color: var(--text-muted); padding-bottom: 6px; }
.preview-box { padding: 12px; border: 1px solid var(--border); border-radius: var(--radius); background: var(--surface-2); }
.preview-label { font-size: 11px; color: var(--text-muted); margin-bottom: 5px; }
.preview-code { display: block; color: var(--accent); font-size: 13px; }
.preview-meta { margin-top: 6px; font-size: 11px; color: var(--text-muted); }
.btn-mini {
  height: 30px; padding: 0 14px; border: 1px solid var(--border-strong);
  border-radius: var(--radius); background: var(--surface-2); color: var(--text); cursor: pointer; font-size: 12px;
}
.btn-mini.primary { background: var(--primary); border-color: var(--primary); color: #fff; }
.btn-mini.ghost { background: transparent; }
.btn-mini:disabled { opacity: 0.5; cursor: not-allowed; }
</style>
