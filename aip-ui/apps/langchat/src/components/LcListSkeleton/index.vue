<script setup lang="ts">
import { NSkeleton } from 'naive-ui';

/**
 * 列表首屏骨架（S2 §3.3）：卡片形状或行形状。
 */
withDefaults(
  defineProps<{
    card?: boolean;
    rows?: number;
  }>(),
  { card: false, rows: 3 },
);
</script>

<template>
  <div v-if="card" class="grid grid-cols-[repeat(auto-fill,minmax(280px,1fr))] gap-4">
    <div
      v-for="i in rows"
      :key="i"
      class="flex flex-col gap-3 rounded-card border border-border bg-card p-4"
    >
      <div class="flex items-center gap-3">
        <NSkeleton circle width="40px" />
        <NSkeleton class="flex-1" height="16px" width="55%" />
      </div>
      <NSkeleton height="12px" width="90%" />
      <NSkeleton height="12px" width="70%" />
    </div>
  </div>
  <div v-else class="flex flex-col gap-3 py-2">
    <NSkeleton v-for="i in rows" :key="i" height="44px" :width="`${100 - (i % 3) * 8}%`" />
  </div>
</template>
