<script lang="ts" setup>
import type { AigcModel } from '#/api/aigc/model';

import { computed, ref } from 'vue';

import { SquarePen, Trash2 } from '@vben/icons';
import { $t } from '@vben/locales';

import { NButton, NSpace } from 'naive-ui';

import { message } from '#/adapter/naive';
import { testConnectionApi } from '#/api/aigc/model';
import LcCard from '#/components/LcCard/index.vue';
import LcStatusTag from '#/components/LcStatusTag/index.vue';
import { formatRelativeTime } from '#/views/shared/aigc/time';

import { getModelTypeIcon, getModelTypeLabel, getProviderLabel } from './model-meta';
import { getProviderIconUrl } from './provider-icons';

interface Props {
  item: AigcModel;
}

const props = defineProps<Props>();
const emit = defineEmits<{
  delete: [item: AigcModel];
  edit: [item: AigcModel];
}>();

const testing = ref(false);

async function handleTestConnection() {
  testing.value = true;
  try {
    const result = await testConnectionApi({
      apiKey: props.item.apiKey,
      baseUrl: props.item.baseUrl,
      model: props.item.model,
      provider: props.item.provider,
      type: props.item.type,
    });
    if (result.success) {
      message.success(
        $t('models.actions.testOk', { ms: result.latencyMs ?? 0 }),
      );
    } else {
      message.error(result.message || $t('models.actions.testFailed'));
    }
  } finally {
    testing.value = false;
  }
}

const providerLabel = computed(() => getProviderLabel(props.item.provider));
const typeLabel = computed(() => getModelTypeLabel(props.item.type));
const providerIconUrl = computed(() => getProviderIconUrl(props.item.provider));
const typeIcon = computed(() => getModelTypeIcon(props.item.type));

const metaItems = computed(() => [
  { label: $t('common.labels.type'), value: typeLabel.value },
  { label: $t('common.labels.provider'), value: providerLabel.value },
  { label: $t('models.card.maxToken'), value: props.item.maxToken || '--' },
  {
    label: $t('models.card.baseUrl'),
    value: props.item.baseUrl || $t('common.status.default'),
  },
]);
</script>

<template>
  <LcCard :icon-size="36" :meta-items="metaItems" class="cursor-pointer" hoverable @click="emit('edit', item)">
    <template #icon>
      <span
        :style="{ height: '36px', width: '36px' }"
        class="inline-flex shrink-0 items-center justify-center overflow-hidden rounded-card border border-border bg-background/75"
      >
        <img
          v-if="providerIconUrl"
          :src="providerIconUrl"
          alt=""
          class="h-[58%] w-[58%] object-contain"
        />
        <component :is="typeIcon" v-else class="h-[58%] w-[58%] text-primary" />
      </span>
    </template>
    <template #header>
      <div class="min-w-0">
        <div
          class="flex items-center gap-1.5 truncate text-body font-semibold text-foreground transition-colors group-hover:text-primary"
        >
          {{ item.name || $t('models.card.unnamed') }}
        </div>
      </div>
    </template>

    <template #description>
      <p class="text-caption text-muted-foreground line-clamp-2">
        {{ item.model || $t('models.card.unnamedModelId') }}
      </p>
    </template>

    <template #header-extra>
      <LcStatusTag :label="providerLabel" type="primary" />
    </template>

    <template #footer-extra>
      <div class="truncate whitespace-nowrap text-caption text-muted-foreground">
        {{ formatRelativeTime(item.updateTime) }}
      </div>
    </template>

    <template #footer>
      <NSpace :size="2">
        <NButton
          class="text-muted-foreground hover:text-primary"
          :loading="testing"
          quaternary
          size="tiny"
          @click.stop="handleTestConnection"
        >
          {{ $t('models.actions.testConnection') }}
        </NButton>
        <NButton
          v-tippy="$t('common.actions.edit')"
          circle
          class="text-muted-foreground hover:text-primary"
          quaternary
          size="small"
          @click.stop="emit('edit', item)"
        >
          <SquarePen class="size-3" />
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
          <Trash2 class="size-3" />
        </NButton>
      </NSpace>
    </template>
  </LcCard>
</template>
