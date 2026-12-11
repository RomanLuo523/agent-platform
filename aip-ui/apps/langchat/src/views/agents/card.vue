<script lang="ts" setup>
import type { AigcAgent } from '#/api/aigc/agent';
import type { LabelOption } from '#/views/shared/aigc/options';

import { computed } from 'vue';

import { Rocket, SquarePen, Trash2 } from '@vben/icons';

import { NButton, NCheckbox, NSpace } from 'naive-ui';

import AigcAgentCard from '#/components/AigcAgentCard/index.vue';
import { agentStatusOptions, findOptionLabel } from '#/views/shared/aigc/options';

interface Props {
  checked?: boolean;
  item: AigcAgent;
  knowledgeOptions: LabelOption[];
  modelOptions: LabelOption[];
  skillOptions: LabelOption[];
}

const props = withDefaults(defineProps<Props>(), {
  checked: false,
});

const emit = defineEmits<{
  builder: [item: AigcAgent];
  check: [item: AigcAgent];
  delete: [item: AigcAgent];
  edit: [item: AigcAgent];
  publish: [item: AigcAgent];
}>();

/** S4 §5.1 状态色点：PUBLISHED=success / DRAFT=warning / 其余(含 DISABLED)=muted */
const statusDotClass = computed(() => {
  if (props.item.status === 'PUBLISHED') {
    return 'text-success';
  }
  if (props.item.status === 'DISABLED') {
    return 'text-muted-foreground';
  }
  return 'text-warning';
});

const statusLabel = computed(() =>
  findOptionLabel(agentStatusOptions(), props.item.status || 'DRAFT'),
);
</script>

<template>
  <!-- group 相对定位：承载左上角覆盖式选择 checkbox（hover/选中时显示） -->
  <div class="group relative h-full">
    <AigcAgentCard
      :item="item"
      :knowledge-options="knowledgeOptions"
      :model-options="modelOptions"
      :skill-options="skillOptions"
      @click="emit('builder', $event)"
    >
      <template #title-prefix>
        <span
          class="size-1.5 shrink-0 rounded-full bg-current"
          :class="statusDotClass"
          :title="statusLabel"
        ></span>
      </template>
      <template #footer>
        <NSpace :size="4">
          <NButton
            v-tippy="$t('agents.actions.publish')"
            circle
            class="text-muted-foreground hover:text-primary"
            quaternary
            size="small"
            @click.stop="emit('publish', item)"
          >
            <Rocket class="size-3.5" />
          </NButton>
          <NButton
            v-tippy="$t('common.actions.edit')"
            circle
            class="text-muted-foreground hover:text-primary"
            quaternary
            size="small"
            @click.stop="emit('edit', item)"
          >
            <SquarePen class="size-3.5" />
          </NButton>
          <NButton
            v-tippy="$t('common.actions.delete')"
            circle
            class="text-muted-foreground hover:text-destructive"
            quaternary
            size="small"
            type="error"
            @click.stop="emit('delete', item)"
          >
            <Trash2 class="size-3.5" />
          </NButton>
        </NSpace>
      </template>
    </AigcAgentCard>

    <!-- 批量选择 checkbox：左上角覆盖式，hover 或已选中时可见 -->
    <NCheckbox
      :checked="checked"
      class="absolute left-1.5 top-1.5 z-10 rounded bg-card/90 px-0.5 shadow-sm transition-opacity"
      :class="checked ? 'opacity-100' : 'opacity-0 group-hover:opacity-100'"
      size="small"
      @click.stop
      @update:checked="emit('check', item)"
    />
  </div>
</template>
