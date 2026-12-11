<script setup lang="ts">
import { computed, ref } from 'vue';

import { ChevronDown, ChevronUp, SlidersHorizontal } from '@vben/icons';
import { $t } from '@vben/locales';

import { NInputNumber, NSelect, NSwitch } from 'naive-ui';

/**
 * 模型高级参数（S4 §5.2）：读写 metaJson.modelAdvanced，
 * 后端 AgentMetaSupport.modelAdvanced 消费（重复惩罚/最大回复长度运行时透传）。
 */
const metaJson = defineModel<string>({ default: '' });

const expanded = ref(false);

interface ModelAdvanced {
  deepThinkingEffort?: string;
  deepThinkingEnabled?: boolean;
  injectCurrentTime?: boolean;
  lowLatency?: boolean;
  maxReasoningTokens?: number;
  maxReplyTokens?: number;
  repetitionPenalty?: number;
  responseFormat?: string;
  spLeakGuard?: boolean;
}

const advanced = computed<ModelAdvanced>(() => {
  try {
    const parsed = JSON.parse(metaJson.value || '{}');
    return (parsed.modelAdvanced ?? {}) as ModelAdvanced;
  } catch {
    return {};
  }
});

function update(patch: Partial<ModelAdvanced>) {
  let root: Record<string, unknown> = {};
  try {
    root = JSON.parse(metaJson.value || '{}') as Record<string, unknown>;
  } catch {
    root = {};
  }
  root.modelAdvanced = { ...(root.modelAdvanced as object ?? {}), ...patch };
  metaJson.value = JSON.stringify(root);
}

const effortOptions = [
  { label: $t('agents.modelAdvanced.effortLow'), value: 'low' },
  { label: $t('agents.modelAdvanced.effortMedium'), value: 'medium' },
  { label: $t('agents.modelAdvanced.effortHigh'), value: 'high' },
];

const rows = [
  {
    field: 'repetitionPenalty' as const,
    hintKey: 'agents.modelAdvanced.repetitionHint',
    labelKey: 'agents.modelAdvanced.repetition',
    max: 2,
    min: 0,
    step: 0.1,
    type: 'number' as const,
  },
  {
    field: 'maxReplyTokens' as const,
    hintKey: 'agents.modelAdvanced.maxReplyHint',
    labelKey: 'agents.modelAdvanced.maxReply',
    min: 64,
    step: 64,
    type: 'number' as const,
  },
  {
    field: 'maxReasoningTokens' as const,
    hintKey: 'agents.modelAdvanced.maxReasoningHint',
    labelKey: 'agents.modelAdvanced.maxReasoning',
    min: 0,
    step: 64,
    type: 'number' as const,
  },
];
</script>

<template>
  <div class="mt-2 rounded-card border border-border/70 bg-background">
    <button
      class="flex w-full cursor-pointer items-center justify-between px-2.5 py-2 text-left transition-colors hover:bg-muted/60"
      type="button"
      @click="expanded = !expanded"
    >
      <span
        class="inline-flex items-center gap-1.5 text-xs font-semibold text-foreground/90"
      >
        <SlidersHorizontal class="size-3.5 text-primary" />
        {{ $t('agents.modelAdvanced.title') }}
      </span>
      <ChevronUp v-if="expanded" class="size-3.5 text-muted-foreground" />
      <ChevronDown v-else class="size-3.5 text-muted-foreground" />
    </button>

    <div v-if="expanded" class="flex flex-col gap-2 border-t border-border/60 p-2.5">
      <div
        v-for="row in rows"
        :key="row.field"
        class="flex items-center justify-between gap-3"
      >
        <div class="min-w-0">
          <div class="text-xs font-semibold text-foreground">
            {{ $t(row.labelKey) }}
          </div>
          <div class="text-caption leading-4 text-muted-foreground">
            {{ $t(row.hintKey) }}
          </div>
        </div>
        <NInputNumber
          :max="'max' in row ? row.max : undefined"
          :min="row.min"
          :step="row.step"
          :value="advanced[row.field]"
          :style="{ width: '110px' }"
          size="small"
          @update:value="update({ [row.field]: $event ?? undefined })"
        />
      </div>

      <div class="flex items-center justify-between gap-3">
        <div class="min-w-0">
          <div class="text-xs font-semibold text-foreground">
            {{ $t('agents.modelAdvanced.deepThinking') }}
          </div>
          <div class="text-caption leading-4 text-muted-foreground">
            {{ $t('agents.modelAdvanced.deepThinkingHint') }}
          </div>
        </div>
        <div class="flex shrink-0 items-center gap-2">
          <NSelect
            :disabled="!advanced.deepThinkingEnabled"
            :options="effortOptions"
            :value="advanced.deepThinkingEffort ?? 'medium'"
            :style="{ width: '90px' }"
            size="small"
            @update:value="update({ deepThinkingEffort: $event })"
          />
          <NSwitch
            :value="advanced.deepThinkingEnabled ?? false"
            size="small"
            @update:value="update({ deepThinkingEnabled: $event })"
          />
        </div>
      </div>

      <div class="flex items-center justify-between gap-3">
        <div class="text-xs font-semibold text-foreground">
          {{ $t('agents.modelAdvanced.lowLatency') }}
        </div>
        <NSwitch
          :value="advanced.lowLatency ?? false"
          size="small"
          @update:value="update({ lowLatency: $event })"
        />
      </div>

      <div class="flex items-center justify-between gap-3">
        <div class="min-w-0">
          <div class="text-xs font-semibold text-foreground">
            {{ $t('agents.modelAdvanced.injectTime') }}
          </div>
          <div class="text-caption leading-4 text-muted-foreground">
            {{ $t('agents.modelAdvanced.injectTimeHint') }}
          </div>
        </div>
        <NSwitch
          :value="advanced.injectCurrentTime ?? true"
          size="small"
          @update:value="update({ injectCurrentTime: $event })"
        />
      </div>

      <div class="flex items-center justify-between gap-3">
        <div class="min-w-0">
          <div class="text-xs font-semibold text-foreground">
            {{ $t('agents.modelAdvanced.spLeakGuard') }}
          </div>
          <div class="text-caption leading-4 text-muted-foreground">
            {{ $t('agents.modelAdvanced.spLeakGuardHint') }}
          </div>
        </div>
        <NSwitch
          :value="advanced.spLeakGuard ?? true"
          size="small"
          @update:value="update({ spLeakGuard: $event })"
        />
      </div>
    </div>
  </div>
</template>
