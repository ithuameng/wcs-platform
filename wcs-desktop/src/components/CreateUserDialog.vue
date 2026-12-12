<script setup lang="ts">
import { ref, watch } from "vue";
import { Info, Loader2, UserPlus } from "lucide-vue-next";
import Modal from "@/components/Modal.vue";
import { createUser } from "@/api/auth";
import { toast } from "@/composables/useToast";

const props = defineProps<{ open: boolean }>();
const emit = defineEmits<{ (e: "update:open", value: boolean): void }>();

const username = ref("");
const displayName = ref("");
const saving = ref(false);

watch(
  () => props.open,
  (v) => {
    if (!v) return;
    username.value = "";
    displayName.value = "";
    saving.value = false;
  }
);

async function submit() {
  if (saving.value) return;
  const name = username.value.trim();
  if (!name || !/^[a-zA-Z0-9_]{3,32}$/.test(name)) {
    toast("error", "用户名需为 3~32 位字母、数字或下划线");
    return;
  }
  const nick = displayName.value.trim();
  if (nick.length > 32) {
    toast("error", "昵称不能超过 32 位");
    return;
  }

  saving.value = true;
  try {
    const created = await createUser(name, nick);
    toast("success", `账号 ${created.username} 已创建，初始密码 ${created.defaultPassword}`);
    username.value = "";
    displayName.value = "";
    emit("update:open", false);
  } catch (e: any) {
    toast("error", e?.response?.data?.message || e?.message || "创建账号失败，请稍后重试");
  } finally {
    saving.value = false;
  }
}
</script>

<template>
  <Modal :open="open" :width="440" @update:open="emit('update:open', $event)">
    <template #title>
      <UserPlus :size="15" />
      <span>创建账号</span>
    </template>

    <form class="cu-form" @submit.prevent="submit">
      <label class="cu-field">
        <span>用户名</span>
        <input
          v-model="username"
          type="text"
          placeholder="3~32 位字母、数字或下划线"
          autocomplete="off"
          autocapitalize="off"
          spellcheck="false"
          maxlength="32"
        />
      </label>

      <label class="cu-field">
        <span>昵称 <em>（可选）</em></span>
        <input
          v-model="displayName"
          type="text"
          placeholder="不填则默认使用用户名"
          autocomplete="off"
          maxlength="32"
        />
      </label>

      <div class="cu-hint">
        <Info :size="14" />
        <span>新账号初始密码固定为 <code>123123</code>，请创建后告知使用者及时修改。</span>
      </div>

      <div class="cu-actions">
        <button type="button" class="cu-btn ghost" @click="emit('update:open', false)">取消</button>
        <button type="submit" class="cu-btn primary" :disabled="saving">
          <Loader2 v-if="saving" :size="14" class="spin" />
          <span>{{ saving ? "创建中…" : "创建账号" }}</span>
        </button>
      </div>
    </form>
  </Modal>
</template>

<style scoped>
.cu-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.cu-field {
  display: flex;
  flex-direction: column;
  gap: 7px;
}
.cu-field > span {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-2);
}
.cu-field em {
  font-style: normal;
  font-weight: 400;
  color: var(--text-muted);
}
.cu-field input {
  height: 40px;
  padding: 0 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface-2);
  color: var(--text);
  font-size: 13px;
  font-family: inherit;
  outline: none;
  transition: border-color 0.15s, box-shadow 0.15s;
}
.cu-field input:focus {
  border-color: var(--primary);
  box-shadow: 0 0 0 3px var(--primary-soft);
}
.cu-field input::placeholder {
  color: var(--text-muted);
}
.cu-hint {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface-2);
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-2);
}
.cu-hint :deep(svg) {
  flex-shrink: 0;
  margin-top: 1px;
  color: var(--primary);
}
.cu-hint code {
  font-weight: 600;
  color: var(--primary);
  user-select: all;
}
.cu-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}
.cu-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 38px;
  padding: 0 16px;
  border-radius: var(--radius);
  font-size: 13px;
  font-family: inherit;
  cursor: pointer;
  transition: filter 0.15s, background 0.15s;
}
.cu-btn.ghost {
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text-2);
}
.cu-btn.primary {
  border: none;
  background: var(--primary);
  color: #fff;
  font-weight: 600;
}
.cu-btn:hover:not(:disabled) {
  filter: brightness(1.07);
}
.cu-btn:disabled {
  opacity: 0.7;
  cursor: not-allowed;
}
.spin {
  animation: cu-spin 0.9s linear infinite;
}
@keyframes cu-spin {
  to { transform: rotate(360deg); }
}
@media (prefers-reduced-motion: reduce) {
  .spin { animation: none; }
}
</style>
