<script lang="ts" setup>
import type { AigcPlugin } from '#/api/aigc/plugin';

import { computed, markRaw, onMounted, ref } from 'vue';

import { Page } from '@vben/common-ui';
import { Import, Pencil, PlugZap, Plus } from '@vben/icons';
import { $t } from '@vben/locales';

import { NButton, NInput, NModal, NSelect, NSpin, NTag } from 'naive-ui';

import { dialog, message } from '#/adapter/naive';
import { pluginApi, pluginUsageApi } from '#/api/aigc/plugin';
import LcEmptyState from '#/components/LcEmptyState/index.vue';
import LcIcon from '#/components/LcIcon/index.vue';
import LcListSkeleton from '#/components/LcListSkeleton/index.vue';
import LcPageHeading from '#/components/LcPageHeading/index.vue';
import LcSearchInput from '#/components/LcSearchInput/index.vue';

/** API 工具结构化草稿（与 toolsJson 工具结构一一对应）。 */
interface ToolParamDraft {
  description?: string;
  in?: string;
  name?: string;
  required?: boolean;
  type?: string;
}

interface ToolHeaderDraft {
  key?: string;
  value?: string;
}

interface ToolDraft {
  desc?: string;
  headers: ToolHeaderDraft[];
  method: string;
  params: ToolParamDraft[];
  toolName: string;
  url: string;
}

const METHOD_OPTIONS = ['GET', 'POST', 'PUT', 'DELETE', 'PATCH'].map((m) => ({
  label: m,
  value: m,
}));
const PARAM_TYPE_OPTIONS = ['string', 'number', 'boolean'].map((t) => ({
  label: t,
  value: t,
}));

const loading = ref(false);
const items = ref<AigcPlugin[]>([]);
const keyword = ref('');

const LcIconEditor = markRaw(LcIcon);

/** 新建/编辑弹窗 */
const showEdit = ref(false);
const editingId = ref<string | null>(null);
const editForm = ref<{
  description: string;
  iconUrl: string;
  name: string;
  tools: ToolDraft[];
}>({ description: '', iconUrl: '', name: '', tools: [] });

/** 详情弹窗（对齐 Coze 插件详情：信息 + API/工具列表） */
const showDetail = ref(false);
const detailPlugin = ref<null | Partial<AigcPlugin>>(null);

/** OpenAPI 导入弹窗 */
const showImport = ref(false);
const importName = ref('');
const importSpec = ref('');

/** 被引用处弹窗（agents 当前恒空，仅展示 workflows） */
const showUsage = ref(false);
const usageLoading = ref(false);
const usageWorkflows = ref<{ id: string; name: string }[]>([]);

interface PluginTool {
  apiName?: string;
  desc?: string;
  headers?: Record<string, string>;
  method?: string;
  params?: ToolParamDraft[];
  toolName?: string;
  url?: string;
}

const detailTools = computed<PluginTool[]>(() => {
  try {
    const tools = JSON.parse(String(detailPlugin.value?.toolsJson || '[]'));
    return Array.isArray(tools) ? (tools as PluginTool[]) : [];
  } catch {
    return [];
  }
});

function toolCount(item: AigcPlugin) {
  try {
    const tools = JSON.parse(String(item.toolsJson || '[]'));
    return Array.isArray(tools) ? tools.length : 0;
  } catch {
    return 0;
  }
}

const filteredItems = computed(() => {
  const query = keyword.value.trim().toLowerCase();
  if (!query) {
    return items.value;
  }
  return items.value.filter((item) =>
    [item.description, item.name]
      .map((v) => String(v ?? '').toLowerCase())
      .some((v) => v.includes(query)),
  );
});

async function loadList() {
  loading.value = true;
  try {
    items.value = await pluginApi.list();
  } finally {
    loading.value = false;
  }
}

function openDetail(item: AigcPlugin) {
  detailPlugin.value = item;
  showDetail.value = true;
}

async function openUsage(item: AigcPlugin) {
  if (!item.id) return;
  usageWorkflows.value = [];
  showUsage.value = true;
  usageLoading.value = true;
  try {
    const usage = await pluginUsageApi(item.id);
    usageWorkflows.value = usage.workflows ?? [];
  } finally {
    usageLoading.value = false;
  }
}

function emptyTool(): ToolDraft {
  return {
    desc: '',
    headers: [],
    method: 'GET',
    params: [],
    toolName: '',
    url: '',
  };
}

function parseTools(toolsJson?: string): ToolDraft[] {
  let tools: PluginTool[] = [];
  try {
    const parsed = JSON.parse(String(toolsJson || '[]'));
    tools = Array.isArray(parsed) ? (parsed as PluginTool[]) : [];
  } catch {
    tools = [];
  }
  return tools.map((tool) => ({
    desc: String(tool.desc ?? ''),
    headers: Object.entries(tool.headers ?? {}).map(([key, value]) => ({
      key,
      value: String(value ?? ''),
    })),
    method: String(tool.method ?? 'GET').toUpperCase(),
    params: (tool.params ?? []).map((param) => ({
      description: String(param.description ?? ''),
      in: String(param.in ?? 'query'),
      name: String(param.name ?? ''),
      required: Boolean(param.required),
      type: String(param.type ?? 'string'),
    })),
    toolName: String(tool.toolName ?? tool.apiName ?? ''),
    url: String(tool.url ?? ''),
  }));
}

function openCreate() {
  editingId.value = null;
  editForm.value = {
    description: '',
    iconUrl: '',
    name: '',
    tools: [emptyTool()],
  };
  showEdit.value = true;
}

async function openEdit(item: AigcPlugin) {
  const detail = item.id ? await pluginApi.detail(item.id) : item;
  editingId.value = item.id ?? null;
  editForm.value = {
    description: String(detail.description || ''),
    iconUrl: String(detail.iconUrl || ''),
    name: String(detail.name || ''),
    tools: parseTools(detail.toolsJson),
  };
  showDetail.value = false;
  showEdit.value = true;
}

function serializeTools(tools: ToolDraft[]): string {
  const normalized = tools
    .filter((tool) => tool.toolName.trim() && tool.url.trim())
    .map((tool) => ({
      apiName: tool.toolName.trim(),
      desc: (tool.desc ?? '').trim(),
      headers: Object.fromEntries(
        tool.headers
          .filter((header) => (header.key ?? '').trim())
          .map((header) => [(header.key ?? '').trim(), header.value ?? '']),
      ),
      method: tool.method,
      params: tool.params
        .filter((param) => param.name?.trim())
        .map((param) => ({
          description: param.description ?? '',
          in: param.in ?? 'query',
          name: param.name?.trim(),
          required: Boolean(param.required),
          type: param.type ?? 'string',
        })),
      toolName: tool.toolName.trim(),
      url: tool.url.trim(),
    }));
  return JSON.stringify(normalized);
}

async function handleSave() {
  if (!editForm.value.name.trim()) {
    message.warning($t('plugins.messages.nameRequired'));
    return;
  }
  const invalidTool = editForm.value.tools.find(
    (tool) => !tool.toolName.trim() || !tool.url.trim(),
  );
  if (invalidTool) {
    message.warning($t('plugins.messages.toolIncomplete'));
    return;
  }
  const payload = {
    description: editForm.value.description.trim(),
    iconUrl: editForm.value.iconUrl.trim(),
    name: editForm.value.name.trim(),
    toolsJson: serializeTools(editForm.value.tools),
  };
  if (editingId.value) {
    await pluginApi.update(editingId.value, payload);
  } else {
    await pluginApi.create(payload);
  }
  message.success($t('common.actions.save'));
  showEdit.value = false;
  await loadList();
}

async function handleImport() {
  if (!importName.value.trim()) {
    message.warning($t('plugins.messages.nameRequired'));
    return;
  }
  let spec: unknown;
  try {
    spec = JSON.parse(importSpec.value);
  } catch {
    message.warning($t('plugins.messages.openApiInvalid'));
    return;
  }
  await pluginApi.importOpenApi({
    name: importName.value.trim(),
    openApiJson: spec,
  });
  message.success($t('plugins.messages.imported'));
  showImport.value = false;
  importName.value = '';
  importSpec.value = '';
  await loadList();
}

function handleDelete(item: AigcPlugin) {
  if (!item.id) return;
  dialog.warning({
    closable: false,
    content: $t('plugins.messages.deleteConfirm', { name: item.name }),
    negativeText: $t('common.actions.cancel'),
    positiveText: $t('common.actions.confirmDelete'),
    title: $t('plugins.messages.deleteTitle'),
    onPositiveClick: async () => {
      await pluginApi.remove(item.id as string);
      message.success($t('common.actions.delete'));
      showDetail.value = false;
      await loadList();
    },
  });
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
          :icon="PlugZap"
          :subtitle="$t('plugins.list.description')"
          :title="$t('plugins.list.title')"
          tone="purple"
        />
        <div class="flex items-center gap-2">
          <LcSearchInput
            v-model:value="keyword"
            :placeholder="$t('plugins.list.searchPlaceholder')"
            class="w-56"
          />
          <NButton @click="showImport = true">
            <template #icon><Import class="size-4" /></template>
            {{ $t('plugins.list.import') }}
          </NButton>
          <NButton type="primary" @click="openCreate">
            <template #icon><Plus class="size-4" /></template>
            {{ $t('plugins.list.create') }}
          </NButton>
        </div>
      </div>

      <LcListSkeleton v-if="loading" :card="true" :rows="6" />
      <LcEmptyState
        v-else-if="filteredItems.length === 0"
        :title="$t('common.empty.noData')"
        :description="$t('plugins.list.empty')"
      >
        <NButton type="primary" size="small" @click="openCreate">
          {{ $t('plugins.list.create') }}
        </NButton>
      </LcEmptyState>
      <!-- 对齐 Coze 插件卡片：方形图标 + 名称 + 描述 + 工具数 -->
      <div v-else class="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-3">
        <div
          v-for="item in filteredItems"
          :key="item.id"
          class="flex cursor-pointer gap-3 rounded-card border border-border bg-card p-4 transition hover:border-primary/50 hover:shadow-md"
          @click="openDetail(item)"
        >
          <LcIcon
            :fallback-icon="'lucide:plug-zap'"
            :icon="item.iconUrl || ''"
            :size="48"
            class="shrink-0"
          />
          <div class="min-w-0 flex flex-1 flex-col gap-1">
            <div class="flex items-center justify-between gap-2">
              <span class="truncate font-medium text-foreground">{{
                item.name
              }}</span>
              <NTag :bordered="false" round size="small" type="info">
                {{ $t('plugins.list.toolCount', { count: toolCount(item) }) }}
              </NTag>
            </div>
            <div
              class="line-clamp-2 min-h-8 text-xs leading-5 text-muted-foreground"
            >
              {{ item.description || '-' }}
            </div>
            <div class="mt-auto flex justify-end gap-1 pt-1" @click.stop>
              <NButton size="tiny" quaternary @click="openUsage(item)">
                {{ $t('plugins.actions.usage') }}
              </NButton>
              <NButton size="tiny" quaternary @click="openEdit(item)">
                <template #icon><Pencil class="size-3.5" /></template>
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

      <!-- 详情：信息 + API 工具列表（对齐 Coze 插件详情） -->
      <NModal
        v-model:show="showDetail"
        preset="card"
        :title="$t('plugins.detail.title')"
        :style="{ width: '720px' }"
      >
        <div v-if="detailPlugin" class="flex flex-col gap-4">
          <div class="flex items-center gap-3">
            <LcIcon
              :fallback-icon="'lucide:plug-zap'"
              :icon="detailPlugin.iconUrl || ''"
              :size="56"
              class="shrink-0"
            />
            <div class="min-w-0">
              <div class="text-base font-semibold text-foreground">
                {{ detailPlugin.name }}
              </div>
              <div class="mt-1 line-clamp-2 text-xs text-muted-foreground">
                {{ detailPlugin.description || '-' }}
              </div>
            </div>
          </div>
          <div>
            <div class="mb-2 text-sm font-medium text-foreground">
              {{ $t('plugins.detail.tools', { count: detailTools.length }) }}
            </div>
            <div
              v-if="detailTools.length === 0"
              class="text-xs text-muted-foreground"
            >
              {{ $t('plugins.detail.noTools') }}
            </div>
            <div
              v-else
              class="flex max-h-[360px] flex-col gap-2 overflow-y-auto pr-1"
            >
              <div
                v-for="tool in detailTools"
                :key="tool.toolName"
                class="rounded-card border border-border/60 bg-background px-3 py-2"
              >
                <div class="flex items-center gap-2">
                  <NTag
                    :bordered="false"
                    size="small"
                    :type="
                      tool.method === 'GET'
                        ? 'info'
                        : tool.method === 'DELETE'
                          ? 'error'
                          : 'success'
                    "
                  >
                    {{ tool.method || 'GET' }}
                  </NTag>
                  <span class="font-mono text-xs font-medium text-foreground">{{
                    tool.toolName
                  }}</span>
                  <span
                    class="truncate font-mono text-xs text-muted-foreground"
                    :title="tool.url"
                  >
                    {{ tool.url }}
                  </span>
                </div>
                <div
                  v-if="tool.desc"
                  class="mt-1 text-xs text-muted-foreground"
                >
                  {{ tool.desc }}
                </div>
                <div
                  v-if="tool.params && tool.params.length > 0"
                  class="mt-1.5 flex flex-wrap gap-1"
                >
                  <NTag
                    v-for="param in tool.params"
                    :key="param.name"
                    :bordered="false"
                    size="small"
                  >
                    {{ param.name }}: {{ param.type || 'string' }}
                    {{ param.required ? '*' : '' }}
                  </NTag>
                </div>
              </div>
            </div>
          </div>
        </div>
        <template #footer>
          <div class="flex justify-end gap-2">
            <NButton
              type="primary"
              @click="detailPlugin && openEdit(detailPlugin as AigcPlugin)"
            >
              {{ $t('common.actions.edit') }}
            </NButton>
          </div>
        </template>
      </NModal>

      <!-- 被引用处：引用此插件的工作流列表 -->
      <NModal
        v-model:show="showUsage"
        preset="card"
        :title="$t('plugins.actions.usage')"
        :style="{ width: '480px' }"
      >
        <div class="flex flex-col gap-2">
          <div class="text-sm font-medium text-foreground">
            {{ $t('plugins.usage.workflows') }}
          </div>
          <NSpin :show="usageLoading">
            <div
              v-if="usageWorkflows.length > 0"
              class="flex max-h-[320px] flex-col gap-1.5 overflow-y-auto pr-1"
            >
              <div
                v-for="workflow in usageWorkflows"
                :key="workflow.id"
                class="rounded-card border border-border/60 bg-background px-3 py-2 text-xs text-foreground"
              >
                {{ workflow.name }}
              </div>
            </div>
            <div
              v-else-if="!usageLoading"
              class="py-6 text-center text-xs text-muted-foreground"
            >
              {{ $t('plugins.usage.none') }}
            </div>
          </NSpin>
        </div>
      </NModal>

      <!-- 新建/编辑：结构化 API 配置（名称/图标/描述 + 工具卡片列表） -->
      <NModal
        v-model:show="showEdit"
        preset="card"
        :title="
          editingId
            ? $t('plugins.form.editTitle')
            : $t('plugins.form.createTitle')
        "
        :style="{ width: '880px' }"
      >
        <div class="flex flex-col gap-4">
          <div class="flex gap-4">
            <div>
              <div class="mb-1 text-xs text-muted-foreground">
                {{ $t('plugins.form.icon') }}
              </div>
              <LcIconEditor
                :fallback-icon="'lucide:plug-zap'"
                :model-value="editForm.iconUrl"
                :show-svg-tab="false"
                :show-url-tab="true"
                :size="56"
                editable
                @update:model-value="editForm.iconUrl = $event"
              />
            </div>
            <div class="flex min-w-0 flex-1 flex-col gap-2">
              <div>
                <div class="mb-1 text-xs text-muted-foreground">
                  {{ $t('plugins.form.name') }}
                </div>
                <NInput v-model:value="editForm.name" :maxlength="128" />
              </div>
              <div>
                <div class="mb-1 text-xs text-muted-foreground">
                  {{ $t('plugins.form.description') }}
                </div>
                <NInput
                  v-model:value="editForm.description"
                  :autosize="{ minRows: 1, maxRows: 3 }"
                  type="textarea"
                />
              </div>
            </div>
          </div>

          <div>
            <div class="mb-2 flex items-center justify-between">
              <div class="text-sm font-medium text-foreground">
                {{ $t('plugins.form.tools', { count: editForm.tools.length }) }}
              </div>
              <NButton size="tiny" @click="editForm.tools.push(emptyTool())">
                <template #icon><Plus class="size-3.5" /></template>
                {{ $t('plugins.form.addTool') }}
              </NButton>
            </div>
            <div class="flex max-h-[420px] flex-col gap-3 overflow-y-auto pr-1">
              <div
                v-for="(tool, toolIndex) in editForm.tools"
                :key="toolIndex"
                class="flex flex-col gap-3 rounded-card border border-border/60 bg-background/50 p-4"
              >
                <!-- 基本信息 -->
                <div class="flex items-center gap-2">
                  <NSelect
                    v-model:value="tool.method"
                    :options="METHOD_OPTIONS"
                    :style="{ width: '110px' }"
                    size="small"
                  />
                  <NInput
                    v-model:value="tool.url"
                    :placeholder="$t('plugins.form.urlPlaceholder')"
                    size="small"
                  />
                  <NButton
                    quaternary
                    size="small"
                    type="error"
                    @click="editForm.tools.splice(toolIndex, 1)"
                  >
                    {{ $t('common.actions.delete') }}
                  </NButton>
                </div>
                <div class="grid grid-cols-2 gap-3">
                  <NInput
                    v-model:value="tool.toolName"
                    :placeholder="$t('plugins.form.toolName')"
                    size="small"
                  />
                  <NInput
                    v-model:value="tool.desc"
                    :placeholder="$t('plugins.form.toolDesc')"
                    size="small"
                  />
                </div>

                <!-- 请求头 -->
                <div class="border-t border-border/50 pt-3">
                  <div class="mb-2 flex items-center justify-between">
                    <span class="text-xs font-semibold text-foreground/80">
                      {{ $t('plugins.form.headers') }}
                    </span>
                    <NButton
                      quaternary
                      size="tiny"
                      type="primary"
                      @click="tool.headers.push({ key: '', value: '' })"
                    >
                      <template #icon><Plus class="size-3" /></template>
                      {{ $t('plugins.form.addRow') }}
                    </NButton>
                  </div>
                  <div
                    v-for="(header, headerIndex) in tool.headers"
                    :key="headerIndex"
                    class="mb-1.5 flex items-center gap-2"
                  >
                    <NInput
                      v-model:value="header.key"
                      :placeholder="$t('plugins.form.headerKey')"
                      size="small"
                      style="width: 220px"
                    />
                    <NInput
                      v-model:value="header.value"
                      :placeholder="$t('plugins.form.headerValue')"
                      size="small"
                    />
                    <NButton
                      quaternary
                      size="tiny"
                      type="error"
                      @click="tool.headers.splice(headerIndex, 1)"
                    >
                      {{ $t('common.actions.delete') }}
                    </NButton>
                  </div>
                </div>

                <!-- 输入参数 -->
                <div class="border-t border-border/50 pt-3">
                  <div class="mb-2 flex items-center justify-between">
                    <span class="text-xs font-semibold text-foreground/80">
                      {{ $t('plugins.form.params') }}
                    </span>
                    <NButton
                      quaternary
                      size="tiny"
                      type="primary"
                      @click="
                        tool.params.push({
                          description: '',
                          in: 'query',
                          name: '',
                          required: false,
                          type: 'string',
                        })
                      "
                    >
                      <template #icon><Plus class="size-3" /></template>
                      {{ $t('plugins.form.addRow') }}
                    </NButton>
                  </div>
                  <div
                    v-if="tool.params.length > 0"
                    class="mb-1.5 flex items-center gap-2 text-xs text-muted-foreground/70"
                  >
                    <span style="width: 200px">{{
                      $t('plugins.form.paramName')
                    }}</span>
                    <span style="width: 150px">{{
                      $t('plugins.form.paramIn')
                    }}</span>
                    <span style="width: 150px">{{
                      $t('plugins.form.paramType')
                    }}</span>
                    <span style="width: 44px">{{
                      $t('plugins.form.paramRequired')
                    }}</span>
                    <span>{{ $t('plugins.form.paramDesc') }}</span>
                    <span style="width: 56px"></span>
                  </div>
                  <div
                    v-for="(param, paramIndex) in tool.params"
                    :key="paramIndex"
                    class="mb-1.5 flex items-center gap-2"
                  >
                    <NInput
                      v-model:value="param.name"
                      :placeholder="$t('plugins.form.paramName')"
                      size="small"
                      style="width: 200px"
                    />
                    <NSelect
                      v-model:value="param.in"
                      :options="[
                        { label: 'query', value: 'query' },
                        { label: 'body', value: 'body' },
                      ]"
                      size="small"
                      :style="{ width: '150px' }"
                    />
                    <NSelect
                      v-model:value="param.type"
                      :options="PARAM_TYPE_OPTIONS"
                      size="small"
                      :style="{ width: '150px' }"
                    />
                    <NButton
                      size="tiny"
                      :quaternary="!param.required"
                      :type="param.required ? 'primary' : 'default'"
                      style="width: 44px"
                      @click="param.required = !param.required"
                    >
                      {{ param.required ? '√' : '×' }}
                    </NButton>
                    <NInput
                      v-model:value="param.description"
                      :placeholder="$t('plugins.form.paramDesc')"
                      size="small"
                    />
                    <NButton
                      quaternary
                      size="tiny"
                      type="error"
                      style="width: 56px"
                      @click="tool.params.splice(paramIndex, 1)"
                    >
                      {{ $t('common.actions.delete') }}
                    </NButton>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
        <template #footer>
          <div class="flex justify-end gap-2">
            <NButton @click="showEdit = false">{{
              $t('common.actions.cancel')
            }}</NButton>
            <NButton type="primary" @click="handleSave">{{
              $t('common.actions.save')
            }}</NButton>
          </div>
        </template>
      </NModal>

      <!-- OpenAPI 导入 -->
      <NModal
        v-model:show="showImport"
        preset="card"
        :title="$t('plugins.list.import')"
        :style="{ width: '560px' }"
      >
        <div class="flex flex-col gap-3">
          <div>
            <div class="mb-1 text-xs text-muted-foreground">
              {{ $t('plugins.form.name') }}
            </div>
            <NInput v-model:value="importName" :maxlength="128" />
          </div>
          <div>
            <div class="mb-1 text-xs text-muted-foreground">
              {{ $t('plugins.form.openApiJson') }}
            </div>
            <NInput
              v-model:value="importSpec"
              :autosize="{ minRows: 8, maxRows: 18 }"
              class="font-mono"
              placeholder='{"openapi":"3.0.0","paths":{...}}'
              type="textarea"
            />
          </div>
        </div>
        <template #footer>
          <div class="flex justify-end gap-2">
            <NButton @click="showImport = false">{{
              $t('common.actions.cancel')
            }}</NButton>
            <NButton type="primary" @click="handleImport">{{
              $t('plugins.list.import')
            }}</NButton>
          </div>
        </template>
      </NModal>
    </div>
  </Page>
</template>
