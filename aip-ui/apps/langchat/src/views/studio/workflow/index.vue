<script lang="ts" setup>
import type { AigcWorkflow } from '#/api/aigc/workflow';

import { computed, onMounted, ref } from 'vue';

import { Page } from '@vben/common-ui';
import { Copy, GitBranch, Play, Plus, Workflow } from '@vben/icons';
import { $t } from '@vben/locales';

import {
  NButton,
  NInput,
  NModal,
  NRadioButton,
  NRadioGroup,
  NSelect,
  NTag,
  NUpload,
} from 'naive-ui';

import { dialog, message } from '#/adapter/naive';
import { workflowApi } from '#/api/aigc/workflow';
import LcEmptyState from '#/components/LcEmptyState/index.vue';
import LcListSkeleton from '#/components/LcListSkeleton/index.vue';
import LcPageHeading from '#/components/LcPageHeading/index.vue';
import LcSearchInput from '#/components/LcSearchInput/index.vue';
import LcStatusTag from '#/components/LcStatusTag/index.vue';

const loading = ref(false);
const items = ref<AigcWorkflow[]>([]);
const keyword = ref('');
const showCreate = ref(false);
const newName = ref('');
const newDescription = ref('');
const statusFilter = ref<string | null>(null);
const modeFilter = ref<null | number>(null);
const newFlowMode = ref<0 | 1>(0);

const modeOptions = [
  { label: $t('workflow.list.mode.all'), value: null },
  { label: $t('workflow.list.mode.workflow'), value: 0 },
  { label: $t('workflow.list.mode.chatflow'), value: 1 },
] as const;

const statusOptions = computed(() => [
  { label: $t('common.labels.all'), value: 'ALL' },
  { label: $t('workflow.list.status.DRAFT'), value: 'DRAFT' },
  { label: $t('workflow.list.status.PUBLISHED'), value: 'PUBLISHED' },
  { label: $t('workflow.list.status.DISABLED'), value: 'DISABLED' },
]);

const filteredItems = computed(() => {
  const query = keyword.value.trim().toLowerCase();
  return items.value.filter((item) => {
    const matchKeyword =
      !query ||
      [item.description, item.name]
        .map((v) => String(v ?? '').toLowerCase())
        .some((v) => v.includes(query));
    const matchStatus =
      !statusFilter.value ||
      statusFilter.value === 'ALL' ||
      item.status === statusFilter.value;
    const matchMode =
      modeFilter.value === null ||
      Number(item.flowMode ?? 0) === modeFilter.value;
    return matchKeyword && matchStatus && matchMode;
  });
});

async function loadList() {
  loading.value = true;
  try {
    items.value = await workflowApi.list();
  } finally {
    loading.value = false;
  }
}

/**
 * 打开工作流编辑器（flow-ui，独立的 React 应用，不是本 SPA 的路由）。
 * 编辑器按 query 读取工作流：workflow_id 定位画布，space_id 固定为平台默认空间。
 */
function openEditor(id: string) {
  window.location.assign(`/workflow/editor?workflow_id=${id}&space_id=999999`);
}

async function handleCreate() {
  if (!newName.value.trim()) {
    message.warning($t('workflow.messages.nameRequired'));
    return;
  }
  const created = await workflowApi.create({
    description: newDescription.value,
    flowMode: String(newFlowMode.value),
    name: newName.value.trim(),
  });
  showCreate.value = false;
  newName.value = '';
  newDescription.value = '';
  newFlowMode.value = 0;
  message.success($t('workflow.messages.created'));
  if (created?.id) {
    openEditor(created.id);
  }
}

function handleEdit(item: AigcWorkflow) {
  if (item.id) {
    openEditor(item.id);
  }
}

async function handleCopy(item: AigcWorkflow) {
  if (!item.id) return;
  const source = await workflowApi.detail(item.id);
  const created = await workflowApi.create({
    description: source.description,
    flowMode: String(source.flowMode ?? 0),
    name: `${source.name}-${$t('workflow.list.copy')}`,
  });
  if (source.definitionJson && created.id) {
    await workflowApi.update(created.id, {
      definitionJson: source.definitionJson,
    });
  }
  message.success($t('workflow.messages.copied'));
  await loadList();
}

function handleDelete(item: AigcWorkflow) {
  if (!item.id) return;
  dialog.warning({
    closable: false,
    content: $t('workflow.messages.deleteConfirm', { name: item.name }),
    negativeText: $t('common.actions.cancel'),
    positiveText: $t('common.actions.confirmDelete'),
    title: $t('workflow.messages.deleteTitle'),
    onPositiveClick: async () => {
      await workflowApi.remove(item.id);
      message.success($t('workflow.messages.deleted'));
      await loadList();
    },
  });
}

function statusType(status?: string) {
  if (status === 'PUBLISHED') return 'success';
  if (status === 'DISABLED') return 'error';
  return 'warning';
}

onMounted(loadList);
</script>

<template>
  <Page>
    <div class="flex min-h-full flex-col gap-3">
      <div
        class="flex items-center justify-between gap-3 rounded-card border border-border bg-card p-4"
      >
        <LcPageHeading
          :icon="Workflow"
          :subtitle="$t('workflow.binding.description')"
          :title="$t('workflow.list.title')"
          tone="info"
        />
        <div class="flex items-center gap-2">
          <NRadioGroup v-model:value="modeFilter" size="small">
            <NRadioButton
              v-for="opt in modeOptions"
              :key="String(opt.value)"
              :value="opt.value"
            >
              {{ opt.label }}
            </NRadioButton>
          </NRadioGroup>
          <LcSearchInput
            v-model="keyword"
            class="w-56"
            size="small"
            :placeholder="$t('workflow.list.searchPlaceholder')"
          />
          <NButton type="primary" @click="showCreate = true">
            <template #icon><Plus class="size-4" /></template>
            {{ $t('workflow.list.create') }}
          </NButton>
        </div>
      </div>

      <LcListSkeleton v-if="loading" :card="true" :rows="6" />
      <LcEmptyState
        v-else-if="filteredItems.length === 0"
        :title="$t('common.empty.noData')"
        :description="$t('workflow.list.empty')"
      />
      <div v-else class="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-3">
        <div
          v-for="item in filteredItems"
          :key="item.id"
          class="flex cursor-pointer flex-col gap-2 rounded-card border border-border bg-card p-4 transition hover:border-primary/50"
          @click="handleEdit(item)"
        >
          <div class="flex items-start justify-between gap-2">
            <div class="flex min-w-0 items-center gap-2">
              <GitBranch class="size-5 shrink-0 text-primary" />
              <span class="truncate font-medium text-foreground">{{
                item.name
              }}</span>
              <NTag
                v-if="Number(item.flowMode ?? 0) === 1"
                :bordered="false"
                round
                size="small"
                type="info"
              >
                {{ $t('workflow.list.mode.chatflow') }}
              </NTag>
            </div>
            <LcStatusTag
              :label="$t(`workflow.list.status.${item.status}`)"
              :type="statusType(item.status)"
            />
          </div>
          <div class="line-clamp-2 min-h-8 text-xs text-muted-foreground">
            {{ item.description || '-' }}
          </div>
          <div class="flex items-center justify-between">
            <span class="text-xs text-muted-foreground">
              {{ $t('workflow.list.version') }} v{{ item.version }}
            </span>
            <div class="flex items-center gap-1" @click.stop>
              <NButton size="tiny" quaternary @click="handleCopy(item)">
                <template #icon><Copy class="size-3.5" /></template>
              </NButton>
              <NButton size="tiny" quaternary @click="handleEdit(item)">
                <template #icon><Play class="size-3.5" /></template>
              </NButton>
              <NButton
                size="tiny"
                quaternary
                type="error"
                @click="handleDelete(item)"
              >
                {{ $t('common.actions.delete') }}
              </NButton>
            </div>
          </div>
        </div>
      </div>

      <!-- 创建弹窗（对齐 Coze：左图标圆块 + 名称/描述 + 右下确认） -->
      <NModal
        v-model:show="showCreate"
        preset="card"
        :title="$t('workflow.list.create')"
        :style="{ width: '400px' }"
      >
        <div class="flex gap-4">
          <div
            class="flex size-14 shrink-0 select-none items-center justify-center rounded-card bg-gradient-to-br from-purple-400 to-purple-500 text-xl font-semibold text-white"
          >
            {{ (newName || 'W').slice(0, 1).toUpperCase() }}
          </div>
          <div class="flex min-w-0 flex-1 flex-col gap-3">
            <div>
              <div class="mb-1 text-xs text-muted-foreground">
                {{ $t('workflow.list.mode.title') }}
              </div>
              <NRadioGroup v-model:value="newFlowMode">
                <NRadioButton :value="0">{{
                  $t('workflow.list.mode.workflow')
                }}</NRadioButton>
                <NRadioButton :value="1">{{
                  $t('workflow.list.mode.chatflow')
                }}</NRadioButton>
              </NRadioGroup>
            </div>
            <div>
              <div class="mb-1 text-xs text-muted-foreground">
                {{ $t('workflow.messages.nameRequired') }}
              </div>
              <NInput
                v-model:value="newName"
                placeholder="workflow_250306_01"
                :maxlength="64"
                show-count
              />
            </div>
            <div>
              <div class="mb-1 text-xs text-muted-foreground">描述</div>
              <NInput
                v-model:value="newDescription"
                type="textarea"
                placeholder="添加描述..."
                :autosize="{ minRows: 2, maxRows: 4 }"
              />
            </div>
          </div>
        </div>
        <template #footer>
          <div class="flex justify-end gap-2">
            <NButton @click="showCreate = false">{{
              $t('common.actions.cancel')
            }}</NButton>
            <NButton type="primary" @click="handleCreate">{{
              $t('common.actions.confirm')
            }}</NButton>
          </div>
        </template>
      </NModal>
    </div>
  </Page>
</template>
