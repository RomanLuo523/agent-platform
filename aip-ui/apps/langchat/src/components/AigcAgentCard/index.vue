<script lang="ts" setup>
import type { AigcAgent } from '#/api/aigc/agent';
import type { LabelOption } from '#/views/shared/aigc/options';

import { computed, ref } from 'vue';

import { BrainCircuit, Check, DatabaseZap, Wrench } from '@vben/icons';

import { $t } from '@vben/locales';

import LcIconDisplay from '#/components/LcIcon/display.vue';
import { resolveOptionLabels } from '#/views/shared/aigc/id-list';
import { formatRelativeTime } from '#/views/shared/aigc/time';

interface Props {
  item: AigcAgent;
  knowledgeOptions: LabelOption[];
  modelOptions: LabelOption[];
  skillOptions: LabelOption[];
}

const props = defineProps<Props>();

const emit = defineEmits<{
  click: [item: AigcAgent];
}>();

const published = computed(() => props.item.status === 'PUBLISHED');

const knowledgeCount = computed(() =>
  resolveOptionLabels(props.knowledgeOptions, props.item.knowledgeIds).length,
);
const skillCount = computed(() =>
  resolveOptionLabels(props.skillOptions, props.item.skillIds).length,
);
/** 模型名：平台模型配置在 reasoningModelId（直存模型 ID），非 modelConfigJson。 */
const modelName = computed(() => {
  if (props.item.reasoningModelId) {
    const found = props.modelOptions.find(
      (o) => String(o.value) === String(props.item.reasoningModelId),
    );
    if (found) return found.label;
    return props.item.reasoningModelId;
  }
  return $t('common.status.notConfigured');
});

const tags = computed(() =>
  String(props.item.tags || '')
    .split(/[,，]/)
    .map((tag) => tag.trim())
    .filter(Boolean),
);



const agentIcon = computed(() => {
  if (props.item.icon) {
    return props.item.icon;
  }
  try {
    const parsed = props.item.metaJson ? JSON.parse(props.item.metaJson) : null;
    if (parsed && typeof parsed === 'object' && parsed.icon) {
      return String(parsed.icon);
    }
  } catch {
    // noop
  }
  return props.item.avatar || '';
});

/** 图片路径（http/data/本地 / 开头）。 */
const isImageSrc = computed(
  () =>
    !iconBroken.value &&
    (agentIcon.value.startsWith('http') ||
      agentIcon.value.startsWith('data:') ||
      agentIcon.value.startsWith('/')),
);

/** iconify 图标名（lucide:xxx 等，经 LcIconDisplay 渲染）。 */
const isIconify = computed(
  () => !isImageSrc.value && agentIcon.value.includes(':'),
);

/** 名称首字（无图标时的头像字）。 */
const initialChar = computed(() => {
  const name = props.item.agentName || '?';
  return name.charAt(0).toUpperCase();
});

/** 基于 Agent 名 hash 的柔和渐变底色（无图标时的彩色头像）。 */
const avatarGradient = computed(() => {
  const gradients = [
    'from-purple-300 to-purple-400',
    'from-info-300 to-info-400',
    'from-amber-300 to-amber-400',
    'from-success-300 to-success-400',
    'from-danger-300 to-danger-400',
    'from-cyan-300 to-cyan-400',
  ];
  let hash = 0;
  const name = props.item.agentName || '';
  for (let i = 0; i < name.length; i++) {
    hash = (hash * 31 + name.charCodeAt(i)) % 997;
  }
  return `bg-gradient-to-br ${gradients[hash % gradients.length]}`;
});

const iconBroken = ref(false);
function onIconError() {
  iconBroken.value = true;
}

function emitClick() {
  emit('click', props.item);
}
</script>

<template>
  <!-- 对齐 Coze 项目卡片布局：名称左上+发布徽章，大图标右上，描述/标签/创建人行 -->
  <div
    class="group relative flex h-full cursor-pointer flex-col gap-2.5 rounded-card border border-border bg-card p-4 transition-all duration-200 hover:-translate-y-0.5 hover:border-primary/50 hover:shadow-md"
    :title="`${$t('common.labels.model')}: ${modelName}`"
    @click="emitClick"
  >
    <!-- 头部：名称+发布徽章（左） / 图标（右） -->
    <div class="flex items-start justify-between gap-3">
      <div class="flex min-w-0 flex-col gap-1.5">
        <div class="flex items-center gap-1.5">
          <slot name="title-prefix"></slot>
          <span
            class="truncate text-base font-semibold text-foreground group-hover:text-primary"
          >
            {{ item.agentName || $t('components.aigcAgentCard.unnamedApp') }}
          </span>
          <Check v-if="published" class="size-4 shrink-0 text-success" />
        </div>
        <span
          v-if="item.description"
          class="truncate text-xs text-muted-foreground"
        >
          {{ item.description }}
        </span>
      </div>
      <div
        class="flex size-16 shrink-0 select-none items-center justify-center overflow-hidden rounded-card"
        :class="isImageSrc ? 'overflow-hidden border border-border/40 bg-background' : avatarGradient"
      >
        <img
          v-if="isImageSrc && !iconBroken"
          :src="agentIcon"
          :alt="item.agentName || 'icon'"
          class="size-full object-cover"
          @error="onIconError"
        />
        <LcIconDisplay
          v-else-if="isIconify"
          :fallback-icon="'lucide:bot'"
          :icon="agentIcon"
          :size="36"
        />
        <span
          v-else
          class="text-2xl font-semibold text-white/90"
        >{{ initialChar }}</span>
      </div>
    </div>

    <!-- 描述两行（无描述时隐藏，卡片更紧凑） -->
    <p
      v-if="item.description"
      class="line-clamp-2 min-h-8 text-xs leading-5 text-muted-foreground"
    >
      {{ item.description }}
    </p>

    <!-- 标签行：类型 + 自定义标签 -->
    <div class="flex flex-wrap items-center gap-1.5">
      <span
        class="rounded-control bg-primary/10 px-2 py-0.5 text-caption font-medium text-primary"
      >
        {{ $t('components.aigcAgentCard.typeAgent') }}
      </span>
      <span
        v-for="tag in tags"
        :key="tag"
        class="rounded-control bg-muted/50 px-2 py-0.5 text-caption text-muted-foreground"
      >{{ tag }}</span>
    </div>

    <!-- 统计行：模型 / 知识 / 技能（淡色小字，提升信息密度） -->
    <div class="flex items-center gap-3 text-caption text-muted-foreground">
      <span class="inline-flex max-w-32 items-center gap-1 truncate">
        <BrainCircuit class="size-3 shrink-0" />
        <span class="truncate">{{ modelName }}</span>
      </span>
      <span class="inline-flex items-center gap-1">
        <DatabaseZap class="size-3 shrink-0" />
        {{ knowledgeCount }}
      </span>
      <span class="inline-flex items-center gap-1">
        <Wrench class="size-3 shrink-0" />
        {{ skillCount }}
      </span>
    </div>

    <!-- 底部：创建人 · 最近编辑 + hover 操作 -->
    <div class="mt-auto flex items-center justify-between pt-1">
      <span class="truncate text-caption text-muted-foreground">
        {{ item.creator || '-' }}
        <span class="mx-1">·</span>
        {{ $t('components.aigcAgentCard.lastEdited') }}
        {{ formatRelativeTime(item.updateTime) }}
      </span>
      <div
        class="flex items-center gap-1 md:opacity-0 md:transition-opacity md:group-hover:opacity-100"
        @click.stop
      >
        <slot name="footer"></slot>
      </div>
    </div>
  </div>
</template>
