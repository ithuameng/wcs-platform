<script setup lang="ts">
defineProps<{ title: string }>();
</script>

<template>
  <div class="ph">
    <div class="ph-ico">🚧</div>
    <h2>{{ title }}</h2>
    <p>该页面正在建设中…</p>
  </div>
</template>

<style scoped>
.ph {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: var(--text-muted);
  gap: 6px;
}
.ph-ico {
  font-size: 42px;
}
.ph h2 {
  margin: 4px 0 0;
  color: var(--text-2);
  font-weight: 600;
}
.ph p {
  margin: 0;
  font-size: 13px;
}
</style>
