<script setup lang="ts">
import type { Component } from "vue";

defineProps<{
  icon?: Component;
  title?: string;
  hint?: string;
}>();
</script>

<template>
  <div class="empty-state">
    <span v-if="icon" class="empty-ic"><component :is="icon" :size="38" :stroke-width="1.3" /></span>
    <p v-if="title" class="empty-title">{{ title }}</p>
    <p v-if="hint" class="empty-hint">{{ hint }}</p>
    <slot />
  </div>
</template>
