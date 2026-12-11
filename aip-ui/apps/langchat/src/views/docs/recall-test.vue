<script lang="ts" setup>
import type { KnowledgeRecallHit } from '#/api/aigc/knowledge';

import { ref } from 'vue';

import { $t } from '@vben/locales';

import { NButton, NInput, NInputNumber, NModal } from 'naive-ui';

import { recallTestApi } from '#/api/aigc/knowledge';
import LcEmptyState from '#/components/LcEmptyState/index.vue';

const props = defineProps<{ knowledgeId: string }>();

const show = defineModel<boolean>('show', { default: false });

const query = ref('');
const topK = ref(5);
const loading = ref(false);
const hits = ref<KnowledgeRecallHit[] | null>(null);

async function runTest() {
  if (!props.knowledgeId || !query.value.trim()) {
    return;
  }
  loading.value = true;
  try {
    hits.value = await recallTestApi(props.knowledgeId, {
      query: query.value.trim(),
      topK: topK.value,
    });
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <NModal
    v-model:show="show"
    preset="card"
    :title="$t('docs.recallTest.title')"
    :style="{ width: '640px' }"
  >
    <div class="flex flex-col gap-3">
      <NInput
        v-model:value="query"
        type="textarea"
        :autosize="{ minRows: 3, maxRows: 5 }"
        :placeholder="$t('docs.recallTest.queryPlaceholder')"
      />
      <div class="flex items-center justify-between gap-3">
        <div class="flex items-center gap-2">
          <span class="text-xs text-muted-foreground">
            {{ $t('docs.recallTest.topK') }}
          </span>
          <NInputNumber
            v-model:value="topK"
            :max="20"
            :min="1"
            size="small"
            style="width: 100px"
          />
        </div>
        <NButton
          :disabled="!query.trim()"
          :loading="loading"
          size="small"
          type="primary"
          @click="runTest"
        >
          {{ $t('docs.recallTest.run') }}
        </NButton>
      </div>

      <LcEmptyState
        v-if="hits !== null && hits.length === 0"
        :title="$t('common.empty.noData')"
      />
      <div
        v-else-if="hits"
        class="flex max-h-[360px] flex-col gap-2 overflow-y-auto pr-1"
      >
        <div
          v-for="(hit, index) in hits"
          :key="index"
          class="rounded-card border border-border/60 bg-background px-3 py-2"
        >
          <div class="flex items-center justify-between gap-2">
            <span class="truncate text-xs font-medium text-foreground">
              {{ hit.docsName || hit.knowledgeName || '--' }}
            </span>
            <span
              class="shrink-0 rounded-full bg-muted px-1.5 py-0 text-caption tabular-nums text-muted-foreground"
            >
              {{ (hit.score ?? 0).toFixed(2) }}
            </span>
          </div>
          <div class="mt-1 text-xs leading-5 break-all text-muted-foreground">
            {{ hit.content?.slice(0, 120) || '--' }}
          </div>
        </div>
      </div>
    </div>
  </NModal>
</template>
