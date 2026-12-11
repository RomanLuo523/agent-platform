<script lang="ts" setup>
import type { AigcAgent } from '#/api/aigc/agent';

import type { DataTableColumns } from 'naive-ui';

import { computed, h, markRaw, onMounted, reactive, ref, watch } from 'vue';
import { useRouter } from 'vue-router';

import { Page } from '@vben/common-ui';
import { Bot, LayoutGrid, List, Plus, RefreshCcw } from '@vben/icons';
import { $t } from '@vben/locales';

import { useVbenModal } from '@vben-core/popup-ui';

import {
  NButton,
  NDataTable,
  NPagination,
  NPopconfirm,
  NSelect,
} from 'naive-ui';

import { useVbenForm, type VbenFormSchema } from '#/adapter/form';
import { dialog, message } from '#/adapter/naive';
import { agentApi } from '#/api/aigc/agent';
import LcIcon from '#/components/LcIcon/index.vue';
import LcListCard from '#/components/LcListCard/index.vue';
import LcPageHeading from '#/components/LcPageHeading/index.vue';
import LcSearchInput from '#/components/LcSearchInput/index.vue';
import LcStatusTag from '#/components/LcStatusTag/index.vue';
import ModelSelector from '#/components/ModelSelector/index.vue';
import { useAigcLookups } from '#/views/shared/aigc/lookups';
import {
  agentStatusOptions,
  aigcCommonTagOptions,
  findOptionLabel,
} from '#/views/shared/aigc/options';
import { parseTagList, stringifyTagList } from '#/views/shared/aigc/tags';
import { formatRelativeTime } from '#/views/shared/aigc/time';

import AgentCard from './card.vue';
import AgentEdit from './edit.vue';
import AgentPublishModal from './components/agent-publish-modal.vue';

const { loadLookups, lookups } = useAigcLookups({
  knowledges: true,
  models: true,
  skills: true,
});

const router = useRouter();

const loading = ref(false);
const saving = ref(false);
const creating = ref(false);
const showEdit = ref(false);
const keyword = ref('');
const selectedTag = ref('ALL');
const currentPage = ref(1);
const pageSize = ref(6);
const items = ref<AigcAgent[]>([]);
const currentItem = ref<null | Partial<AigcAgent>>(null);
const LcIconEditor = markRaw(LcIcon);
const ModelSelectorEditor = markRaw(ModelSelector);
const currentBaseConfigAgent = ref<AigcAgent | null>(null);
/** 发布渠道弹窗目标（批次④） */
const publishTarget = ref<null | Partial<AigcAgent>>(null);
const publishModalShow = ref(false);

/** S4 §5.1：排序 / 卡片表格双视图（记忆到 localStorage）/ 批量选择 */
type SortKey = 'name' | 'status' | 'updatedAt';
type ViewMode = 'card' | 'table';
const VIEW_STORAGE_KEY = 'agents-list-view';
const sortKey = ref<SortKey>('updatedAt');
const viewMode = ref<ViewMode>(restoreViewMode());
const selectedIds = ref<string[]>([]);
const batchLoading = ref(false);

function restoreViewMode(): ViewMode {
  try {
    return localStorage.getItem(VIEW_STORAGE_KEY) === 'table'
      ? 'table'
      : 'card';
  } catch {
    return 'card';
  }
}

watch(viewMode, (value) => {
  try {
    localStorage.setItem(VIEW_STORAGE_KEY, value);
  } catch {
    // noop：隐私模式等写入失败仅丢失记忆，不影响功能
  }
});

function matchKeyword(item: AigcAgent, query: string) {
  return [item.agentName, item.status, item.description, item.tags]
    .map((value) => String(value ?? '').toLowerCase())
    .some((value) => value.includes(query));
}

/** 仅按关键词过滤的条目：作为标签计数基数，切换标签时计数不塌缩 */
const keywordFilteredItems = computed(() => {
  const query = keyword.value.trim().toLowerCase();
  return !query
    ? items.value
    : items.value.filter((item) => matchKeyword(item, query));
});

const tagFilterOptions = computed(() => {
  const countOf = (tag: string) =>
    tag === 'ALL'
      ? keywordFilteredItems.value.length
      : keywordFilteredItems.value.filter((item) =>
          parseTagList(item.tags).includes(tag),
        ).length;
  return [
    { label: `${$t('common.labels.all')} ${countOf('ALL')}`, value: 'ALL' },
    ...aigcCommonTagOptions().map((item) => ({
      label: `${item.label} ${countOf(String(item.value))}`,
      value: String(item.value),
    })),
  ];
});

const sortOptions = computed(() => [
  { label: $t('agents.sort.updatedAt'), value: 'updatedAt' },
  { label: $t('agents.sort.name'), value: 'name' },
  { label: $t('agents.sort.status'), value: 'status' },
]);

const filteredItems = computed(() => {
  const query = keyword.value.trim().toLowerCase();
  return items.value.filter((item) => {
    const hitKeyword = !query || matchKeyword(item, query);
    const tags = parseTagList(item.tags);
    const matchTag =
      selectedTag.value === 'ALL' || tags.includes(selectedTag.value);
    return hitKeyword && matchTag;
  });
});

/** 默认更新时间降序；名称 / 状态按语言比较升序 */
const sortedItems = computed(() => {
  const list = [...filteredItems.value];
  if (sortKey.value === 'name') {
    list.sort((a, b) =>
      String(a.agentName || '').localeCompare(String(b.agentName || '')),
    );
  } else if (sortKey.value === 'status') {
    list.sort((a, b) =>
      String(a.status || '').localeCompare(String(b.status || '')),
    );
  } else {
    list.sort((a, b) => Number(b.updateTime || 0) - Number(a.updateTime || 0));
  }
  return list;
});

const pagedItems = computed(() => {
  const start = (currentPage.value - 1) * pageSize.value;
  return sortedItems.value.slice(start, start + pageSize.value);
});

watch([keyword, selectedTag, sortKey], () => {
  currentPage.value = 1;
});
const [BaseConfigModal, baseConfigModalApi] = useVbenModal({
  onCancel() {
    baseConfigModalApi.close();
  },
});

watch(
  () => $t('agents.list.baseConfigTitle'),
  (value) => {
    baseConfigModalApi.setState({ title: value });
  },
  { immediate: true },
);

const baseConfigSchema = computed<VbenFormSchema[]>(() => [
  {
    component: 'Input',
    fieldName: 'agentName',
    label: $t('agents.form.appName'),
    rules: 'required',
  },
  {
    component: LcIconEditor,
    componentProps: {
      editable: true,
      fallbackIcon: 'lucide:bot',
      showSvgTab: false,
      showUrlTab: false,
      size: 64,
    },
    fieldName: 'icon',
    label: $t('agents.form.appIcon'),
    modelPropName: 'modelValue',
  },
  {
    component: 'Input',
    componentProps: {
      autosize: { minRows: 2, maxRows: 6 },
      placeholder: $t('agents.form.appDescriptionPlaceholder'),
      type: 'textarea',
    },
    fieldName: 'description',
    label: $t('agents.form.appDescription'),
  },
]);
const [BaseConfigForm, baseConfigFormApi] = useVbenForm({
  layout: 'vertical',
  schema: baseConfigSchema.value,
  showDefaultActions: false,
  wrapperClass: 'grid-cols-1',
});

watch(
  () => baseConfigSchema.value,
  (schema) => {
    baseConfigFormApi.setState({ schema });
  },
  { immediate: true },
);

// 新建智能体弹窗：仅包含模型、名称、描述、标签等基础配置，创建后跳转编辑页
const [CreateModal, createModalApi] = useVbenModal({
  onCancel() {
    createModalApi.close();
  },
});

watch(
  () => $t('agents.title.create'),
  (value) => {
    createModalApi.setState({ title: value });
  },
  { immediate: true },
);

const createModelConfig = reactive({
  maxOutputTokens: 2048,
  temperature: 0.7,
  topP: 0.9,
});
const createFormSchema = computed<VbenFormSchema[]>(() => [
  {
    component: LcIconEditor,
    componentProps: {
      editable: true,
      fallbackIcon: 'lucide:bot',
      showSvgTab: false,
      size: 56,
    },
    fieldName: 'icon',
    label: $t('agents.form.appIcon'),
    modelPropName: 'modelValue',
  },
  {
    component: 'Input',
    componentProps: {
      placeholder: $t('agents.form.appNamePlaceholder'),
    },
    fieldName: 'agentName',
    label: $t('agents.form.appName'),
    rules: 'required',
  },
  {
    component: ModelSelectorEditor,
    componentProps: {
      config: createModelConfig,
      'onUpdate:config': (value: Record<string, any>) =>
        Object.assign(createModelConfig, value),
      modelEntities: lookups.value.modelEntities,
    },
    fieldName: 'reasoningModelId',
    label: $t('agents.form.selectModel'),
    modelPropName: 'modelId',
    rules: 'selectRequired',
  },
  {
    component: 'Input',
    componentProps: {
      autosize: { minRows: 2, maxRows: 6 },
      placeholder: $t('agents.form.appDescriptionPlaceholder'),
      type: 'textarea',
    },
    fieldName: 'description',
    label: $t('agents.form.appDescription'),
  },
  {
    component: 'Select',
    componentProps: {
      clearable: true,
      multiple: true,
      options: aigcCommonTagOptions(),
      placeholder: $t('common.placeholder.selectTags'),
    },
    fieldName: 'tags',
    label: $t('common.labels.tags'),
  },
]);
const [CreateForm, createFormApi] = useVbenForm({
  layout: 'vertical',
  schema: createFormSchema.value,
  showDefaultActions: false,
  wrapperClass: 'grid-cols-1',
});

watch(
  () => createFormSchema.value,
  (schema) => {
    createFormApi.setState({ schema });
  },
  { immediate: true },
);

watch(
  () => $t('common.actions.create'),
  (value) => {
    createModalApi.setState({ confirmText: value });
  },
  { immediate: true },
);

async function loadList() {
  loading.value = true;
  try {
    items.value = await agentApi.list();
    // 刷新后 id 集可能已失效，统一清空选择
    selectedIds.value = [];
  } finally {
    loading.value = false;
  }
}

function openDetail(item?: AigcAgent | null) {
  if (item?.id) {
    void router.push(`/agents/${item.id}/builder`);
    return;
  }
  void router.push('/agents/new/builder');
}

function openCreateModal() {
  // 先打开弹窗再重置表单：表单挂在弹窗内，未挂载时调用 resetForm 会一直等待
  createModalApi.open();
  void createFormApi.resetForm();
}

async function handleCreateAgent() {
  const values = await createFormApi.validateAndSubmitForm();
  if (!values) {
    return;
  }
  const payload = values as Record<string, any>;
  const agentName = String(payload.agentName || '').trim();
  creating.value = true;
  try {
    await agentApi.create({
      agentName,
      description: String(payload.description || '').trim(),
      icon: String(payload.icon || '').trim(),
      reasoningModelId: String(payload.reasoningModelId || ''),
      status: 'DRAFT',
      tags: stringifyTagList(payload.tags),
    });
    message.success($t('agents.messages.created'));
    createModalApi.close();
    // create 接口仅返回布尔值，按名称查出新记录后跳转编辑页
    const list = await agentApi.list();
    const created = list.find((item) => item.agentName === agentName);
    await (created?.id
      ? router.push(`/agents/${created.id}/builder`)
      : loadList());
  } finally {
    creating.value = false;
  }
}

function handleEdit(item: AigcAgent) {
  currentItem.value = item;
  showEdit.value = true;
}

function handlePublish(item: AigcAgent) {
  if (!item.id) {
    return;
  }
  publishTarget.value = item;
  publishModalShow.value = true;
}

/** 发布弹窗确认：置为 PUBLISHED 并刷新列表 */
async function handlePublishConfirm() {
  const target = publishTarget.value;
  if (!target?.id) {
    return;
  }
  await agentApi.update(target.id, { status: 'PUBLISHED' });
  message.success($t('agents.status.published'));
  publishModalShow.value = false;
  await loadList();
}

async function handleEditBaseConfig(item: AigcAgent) {
  currentBaseConfigAgent.value = item;
  baseConfigModalApi.open();
  await baseConfigFormApi.resetForm();
  await baseConfigFormApi.setValues(
    {
      agentName: String(item.agentName || ''),
      description: String(item.description || ''),
      icon: String(item.icon || item.avatar || ''),
    },
    false,
  );
}

async function handleSaveBaseConfig() {
  const target = currentBaseConfigAgent.value;
  if (!target?.id) {
    return;
  }
  const values = await baseConfigFormApi.validateAndSubmitForm();
  if (!values) {
    return;
  }
  const payload = values as Record<string, any>;
  const normalizedIcon = String(payload.icon || '').trim();
  await agentApi.update(target.id, {
    agentName: String(payload.agentName || '').trim(),
    avatar: /^https?:\/\//.test(normalizedIcon) ? normalizedIcon : '',
    description: String(payload.description || '').trim(),
    icon: normalizedIcon,
  });
  message.success($t('agents.messages.baseConfigUpdated'));
  baseConfigModalApi.close();
  await loadList();
}

async function handleSave(payload: Partial<AigcAgent>) {
  saving.value = true;
  try {
    if (currentItem.value?.id) {
      await agentApi.update(currentItem.value.id, payload);
      message.success($t('agents.messages.updated'));
    } else {
      await agentApi.create(payload);
      message.success($t('agents.messages.created'));
    }
    showEdit.value = false;
    await loadList();
  } finally {
    saving.value = false;
  }
}

async function handleDelete(item: AigcAgent) {
  if (!item.id) {
    return;
  }
  dialog.warning({
    closable: false,
    content: $t('common.messages.deleteConfirmContent', {
      name: item.agentName || $t('agents.card.unnamed'),
    }),
    negativeText: $t('common.actions.cancel'),
    positiveText: $t('common.actions.confirmDelete'),
    title: $t('agents.messages.deleteTitle'),
    onPositiveClick: async () => {
      await agentApi.remove(item.id!);
      message.success($t('agents.messages.deleted'));
      await loadList();
    },
  });
}

/** S4 §5.1 表格视图 / 批量操作 */

function statusLabelOf(item: AigcAgent) {
  return findOptionLabel(agentStatusOptions(), item.status || 'DRAFT');
}

function statusTypeOf(item: AigcAgent) {
  if (item.status === 'PUBLISHED') {
    return 'success' as const;
  }
  if (item.status === 'DISABLED') {
    return 'error' as const;
  }
  return 'warning' as const;
}

function modelNameOf(item: AigcAgent) {
  return (
    lookups.value.models.find(
      (option) => String(option.value) === String(item.reasoningModelId || ''),
    )?.label || $t('common.status.notConfigured')
  );
}

function stopRowClick(e: MouseEvent) {
  e.stopPropagation();
}

const tableColumns = computed<DataTableColumns<AigcAgent>>(() => [
  { type: 'selection' },
  {
    key: 'agentName',
    minWidth: 220,
    title: $t('agents.table.name'),
    render: (row) =>
      h('div', { class: 'flex min-w-0 items-center gap-2' }, [
        h(
          'span',
          {
            class:
              'flex size-7 shrink-0 select-none items-center justify-center rounded-full bg-primary/10 text-xs font-semibold text-primary',
          },
          String(row.agentName || '?')
            .charAt(0)
            .toUpperCase(),
        ),
        h('div', { class: 'flex min-w-0 flex-col' }, [
          h(
            'div',
            { class: 'truncate font-medium text-foreground' },
            row.agentName || $t('agents.card.unnamed'),
          ),
          h(
            'div',
            { class: 'truncate text-xs text-muted-foreground' },
            row.description || $t('common.empty.noDescription'),
          ),
        ]),
      ]),
  },
  {
    key: 'status',
    render: (row) =>
      h(LcStatusTag, { label: statusLabelOf(row), type: statusTypeOf(row) }),
    title: $t('common.labels.status'),
    width: 100,
  },
  {
    key: 'reasoningModelId',
    ellipsis: { tooltip: true },
    render: (row) => modelNameOf(row),
    title: $t('common.labels.model'),
    width: 150,
  },
  {
    key: 'tags',
    ellipsis: { tooltip: true },
    render: (row) => parseTagList(row.tags).join(' / ') || '-',
    title: $t('common.labels.tags'),
    width: 140,
  },
  {
    key: 'updateTime',
    render: (row) => formatRelativeTime(row.updateTime),
    title: $t('agents.table.updatedAt'),
    width: 170,
  },
  {
    key: 'actions',
    render: (row) =>
      h('div', { class: 'flex items-center gap-1' }, [
        row.status === 'PUBLISHED'
          ? h(
              NButton,
              {
                onClick: (e: MouseEvent) => {
                  stopRowClick(e);
                  handleUnpublish(row);
                },
                size: 'small',
                text: true,
              },
              { default: () => $t('agents.actions.unpublish') },
            )
          : h(
              NButton,
              {
                onClick: (e: MouseEvent) => {
                  stopRowClick(e);
                  handlePublish(row);
                },
                size: 'small',
                text: true,
                type: 'primary',
              },
              { default: () => $t('agents.actions.publish') },
            ),
        h(
          NButton,
          {
            onClick: (e: MouseEvent) => {
              stopRowClick(e);
              handleEdit(row);
            },
            size: 'small',
            text: true,
          },
          { default: () => $t('common.actions.edit') },
        ),
        h(
          NButton,
          {
            onClick: (e: MouseEvent) => {
              stopRowClick(e);
              handleDelete(row);
            },
            size: 'small',
            text: true,
            type: 'error',
          },
          { default: () => $t('common.actions.delete') },
        ),
      ]),
    title: $t('common.labels.actions'),
    width: 180,
  },
]);

const tableRowKey = (row: AigcAgent) => String(row.id || '');

/** 行点击进 builder；勾选框 / 按钮区域不触发 */
const tableRowProps = (row: AigcAgent) => ({
  onClick: (e: MouseEvent) => {
    if ((e.target as HTMLElement).closest('.n-checkbox, .n-button')) {
      return;
    }
    openDetail(row);
  },
  style: 'cursor: pointer',
});

function toggleSelect(item: AigcAgent) {
  const id = String(item.id || '');
  if (!id) {
    return;
  }
  selectedIds.value = selectedIds.value.includes(id)
    ? selectedIds.value.filter((value) => value !== id)
    : [...selectedIds.value, id];
}

/** 行内取消发布：直接置 DISABLED，与发布确认走同一条 update 路径 */
async function handleUnpublish(item: AigcAgent) {
  if (!item.id) {
    return;
  }
  await agentApi.update(item.id, { status: 'DISABLED' });
  message.success($t('agents.status.disabled'));
  await loadList();
}

async function batchUpdateStatus(status: 'DISABLED' | 'PUBLISHED') {
  if (selectedIds.value.length === 0) {
    return;
  }
  batchLoading.value = true;
  try {
    for (const id of selectedIds.value) {
      await agentApi.update(id, { status });
    }
    message.success(
      $t(
        status === 'PUBLISHED'
          ? 'agents.status.published'
          : 'agents.status.disabled',
      ),
    );
    selectedIds.value = [];
    await loadList();
  } finally {
    batchLoading.value = false;
  }
}

async function batchDelete() {
  if (selectedIds.value.length === 0) {
    return;
  }
  batchLoading.value = true;
  try {
    for (const id of selectedIds.value) {
      await agentApi.remove(id);
    }
    message.success($t('agents.messages.deleted'));
    selectedIds.value = [];
    await loadList();
  } finally {
    batchLoading.value = false;
  }
}

async function initializePage() {
  await Promise.all([loadLookups(), loadList()]);
}

onMounted(initializePage);
</script>

<template>
  <Page>
    <div class="flex flex-col gap-3">
      <!-- 顶部：标题（左） / 搜索+刷新+新建（右），对齐 Coze 列表页 -->
      <div class="flex items-center justify-between gap-3">
        <LcPageHeading
          :icon="Bot"
          :title="$t('agents.list.title')"
          tone="primary"
        />
        <div class="flex items-center gap-2">
          <LcSearchInput
            v-model:value="keyword"
            :placeholder="$t('agents.list.searchPlaceholder')"
            size="small"
            style="width: 220px"
          />
          <NSelect
            v-model:value="sortKey"
            :options="sortOptions"
            size="small"
            style="width: 132px"
          />
          <div
            class="flex items-center gap-0.5 rounded-control border border-border p-0.5"
          >
            <NButton
              :aria-label="$t('agents.view.card')"
              :quaternary="viewMode !== 'card'"
              :type="viewMode === 'card' ? 'primary' : 'default'"
              size="small"
              @click="viewMode = 'card'"
            >
              <template #icon><LayoutGrid class="size-4" /></template>
            </NButton>
            <NButton
              :aria-label="$t('agents.view.table')"
              :quaternary="viewMode !== 'table'"
              :type="viewMode === 'table' ? 'primary' : 'default'"
              size="small"
              @click="viewMode = 'table'"
            >
              <template #icon><List class="size-4" /></template>
            </NButton>
          </div>
          <NButton @click="initializePage">
            <template #icon><RefreshCcw class="size-4" /></template>
            {{ $t('agents.actions.refreshList') }}
          </NButton>
          <NButton type="primary" @click="openCreateModal">
            <template #icon><Plus class="size-4" /></template>
            {{ $t('agents.actions.create') }}
          </NButton>
        </div>
      </div>

      <!-- 批量操作栏：选中 > 0 时出现 -->
      <div
        v-if="selectedIds.length > 0"
        class="flex flex-wrap items-center gap-3 rounded-card border border-border bg-card px-3 py-2"
      >
        <span class="text-sm text-muted-foreground">
          {{ $t('agents.batch.selected', { count: selectedIds.length }) }}
        </span>
        <div class="ml-auto flex items-center gap-2">
          <NButton
            :disabled="batchLoading"
            size="small"
            @click="batchUpdateStatus('PUBLISHED')"
          >
            {{ $t('agents.batch.publish') }}
          </NButton>
          <NButton
            :disabled="batchLoading"
            size="small"
            @click="batchUpdateStatus('DISABLED')"
          >
            {{ $t('agents.batch.unpublish') }}
          </NButton>
          <NPopconfirm @positive-click="batchDelete">
            <template #trigger>
              <NButton :disabled="batchLoading" size="small" type="error">
                {{ $t('agents.batch.delete') }}
              </NButton>
            </template>
            {{
              $t('agents.batch.deleteConfirm', { count: selectedIds.length })
            }}
          </NPopconfirm>
        </div>
      </div>

      <LcListCard
        v-if="viewMode === 'card'"
        :active-tag="selectedTag"
        :items="pagedItems"
        :loading="loading"
        :search-placeholder="$t('agents.list.searchPlaceholder')"
        :search-value="keyword"
        :tags="tagFilterOptions"
        @update:active-tag="selectedTag = $event"
        @update:search-value="keyword = $event"
      >
        <template #item="{ item }">
          <AgentCard
            :checked="selectedIds.includes(String(item.id))"
            :item="item"
            :knowledge-options="lookups.knowledges"
            :model-options="lookups.models"
            :skill-options="lookups.skills"
            @base-config="handleEditBaseConfig"
            @builder="openDetail"
            @check="toggleSelect"
            @delete="handleDelete"
            @edit="handleEdit"
            @publish="handlePublish"
          />
        </template>
        <template #empty-extra>
          <NButton type="primary" @click="openCreateModal">
            {{ $t('agents.actions.create') }}
          </NButton>
        </template>
      </LcListCard>

      <div v-else class="rounded-card border border-border bg-card">
        <NDataTable
          v-model:checked-row-keys="selectedIds"
          :columns="tableColumns"
          :data="pagedItems"
          :loading="loading"
          :pagination="false"
          :row-key="tableRowKey"
          :row-props="tableRowProps"
          :scroll-x="960"
          :single-line="false"
          size="small"
        />
      </div>

      <div v-if="filteredItems.length > pageSize" class="flex justify-end">
        <NPagination
          v-model:page="currentPage"
          v-model:page-size="pageSize"
          :item-count="filteredItems.length"
          :page-sizes="[6, 9, 12, 18]"
          show-size-picker
        />
      </div>

      <BaseConfigModal
        class="w-[560px]"
        header-class="border-b"
        :title="$t('agents.list.baseConfigTitle')"
      >
        <BaseConfigForm />

        <template #footer>
          <div class="flex w-full justify-end gap-2">
            <NButton @click="baseConfigModalApi.close()">
              {{ $t('common.actions.cancel') }}
            </NButton>
            <NButton type="primary" @click="handleSaveBaseConfig">
              {{ $t('common.actions.save') }}
            </NButton>
          </div>
        </template>
      </BaseConfigModal>

      <CreateModal
        class="w-[560px]"
        header-class="border-b"
        :title="$t('agents.title.create')"
      >
        <CreateForm />

        <template #footer>
          <div class="flex w-full justify-end gap-2">
            <NButton @click="createModalApi.close()">
              {{ $t('common.actions.cancel') }}
            </NButton>
            <NButton
              :loading="creating"
              type="primary"
              @click="handleCreateAgent"
            >
              {{ $t('common.actions.create') }}
            </NButton>
          </div>
        </template>
      </CreateModal>

      <AgentEdit
        v-model:show="showEdit"
        :model-options="lookups.models"
        :model-value="currentItem"
        :saving="saving"
        @save="handleSave"
      />

      <AgentPublishModal
        v-model:show="publishModalShow"
        :agent-id="String(publishTarget?.id || '')"
        @publish="handlePublishConfirm"
      />
    </div>
  </Page>
</template>
