<script setup lang="ts">
defineProps<{
  title?: string;
  hint?: string;
}>();
</script>

<template>
  <div class="empty-state">
    <p v-if="title" class="empty-title">{{ title }}</p>
    <p v-if="hint" class="empty-hint">{{ hint }}</p>
    <slot />
  </div>
</template>
