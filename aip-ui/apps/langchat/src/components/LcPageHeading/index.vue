<script setup lang="ts">
import type { Component } from 'vue';

import { computed } from 'vue';

/**
 * 页面标题（S4 走查反馈）：语义色图标块 + 标题，稳重企业风。
 * 语义映射对齐 §2.1：模型/智能体=primary 蓝、知识=amber、技能工具=purple、
 * 数据=success、编排/监控=info、系统管理=muted 中性灰。
 */
const props = withDefaults(
  defineProps<{
    icon: Component;
    subtitle?: string;
    title: string;
    tone?: 'amber' | 'cyan' | 'info' | 'muted' | 'primary' | 'purple' | 'success';
  }>(),
  { tone: 'primary' },
);

const TONES: Record<string, string> = {
  amber: 'bg-amber-soft text-amber',
  cyan: 'bg-cyan-soft text-cyan',
  info: 'bg-info-soft text-info',
  muted: 'bg-muted text-muted-foreground',
  primary: 'bg-primary-soft text-primary',
  purple: 'bg-purple-soft text-purple',
  success: 'bg-success-soft text-success',
};

const toneClass = computed(() => TONES[props.tone] ?? TONES.primary);
</script>

<template>
  <div class="flex min-w-0 items-center gap-2.5">
    <span
      :class="toneClass"
      class="flex size-9 shrink-0 items-center justify-center rounded-card"
    >
      <component :is="icon" class="size-5" />
    </span>
    <div class="min-w-0">
      <h1 class="truncate text-title font-semibold text-foreground">
        {{ title }}
      </h1>
      <p v-if="subtitle" class="mt-0.5 truncate text-caption text-muted-foreground">
        {{ subtitle }}
      </p>
    </div>
  </div>
</template>
