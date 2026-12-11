<script lang="ts" setup>
import type {
  LcChatMessage,
  LcChatSendPayload,
} from '#/components/LcChat/types';

import { computed, ref, watch } from 'vue';
import { useRouter } from 'vue-router';

import {
  ArrowDown,
  ArrowUp,
  ChevronDown,
  ChevronUp,
  FileText,
  Maximize2,
  Minimize2,
} from '@vben/icons';
import { $t } from '@vben/locales';

import { ResizableHandle, ResizablePanel, ResizablePanelGroup } from '@vben-core/shadcn-ui';

import { NButton, NDynamicInput, NInput, NModal, NSelect, NSpin, NSwitch } from 'naive-ui';

import LcStatusTag from '#/components/LcStatusTag/index.vue';

import { message } from '#/adapter/naive';
import { optimizePromptApi, promptApi } from '#/api/aigc/prompt';
import type { AigcPrompt } from '#/api/aigc/prompt';

import LcChat from '#/components/LcChat/index.vue';
import LcIconDisplay from '#/components/LcIcon/display.vue';
import { parseMetaJson } from '#/views/agents/builder-utils';
import AgentConfigPanel from '#/views/agents/components/agent-config-panel.vue';

interface RelationOption {
  description?: string;
  label: string;
  metrics?: string[];
  tags?: string[];
  value: string;
}

interface Props {
  agentMode?: string;
  appIcon?: string;
  chatLoading?: boolean;
  chatflowOptions:
    | { disabled?: boolean; label: string; published?: boolean; value: string }[]
    | undefined;
  datasourceRelationOptions: RelationOption[];
  defaultSuggestions: string[];
  historyLoading?: boolean;
  knowledgeRelationOptions: RelationOption[];
  mcpRelationOptions: RelationOption[];
  modelEntities: any[];
  skillRelationOptions: RelationOption[];
  userIcon?: string;
  welcomeMessage: string;
}

const props = withDefaults(defineProps<Props>(), {
  agentMode: 'autonomous',
  appIcon: '',
  chatLoading: false,
  chatflowOptions: () => [],
  historyLoading: false,
  userIcon: '',
});

const emit = defineEmits<{
  submit: [payload: LcChatSendPayload];
}>();

const formModel = defineModel<any>({ required: true });

/** 首行合并折叠卡片(提示词与欢迎语)的展开状态 */
const promptExpanded = ref(true);

// ── 开场白区增强（S4 §5.2）：预置问题排序 / 单条禁用 / 全部显示，状态存 metaJson.opening ──

/** 读取 metaJson.opening（缺失或解析失败时返回空对象） */
function readOpening(): Record<string, unknown> {
  const opening = parseMetaJson(formModel.value.metaJson).opening;
  return opening && typeof opening === 'object'
    ? (opening as Record<string, unknown>)
    : {};
}

function writeOpening(patch: Record<string, unknown>) {
  const root = parseMetaJson(formModel.value.metaJson);
  root.opening = { ...readOpening(), ...patch };
  formModel.value.metaJson = JSON.stringify(root);
}

/** 被禁用问题的下标（基于当前顺序，越界值忽略） */
const suggestionDisabledIndexes = computed(() => {
  const total = (formModel.value.defaultSuggestionsList ?? []).length;
  const raw = readOpening().suggestionDisabled;
  if (!Array.isArray(raw)) {
    return [];
  }
  return raw
    .map(Number)
    .filter((n) => Number.isInteger(n) && n >= 0 && n < total);
});

/** 开场白是否显示全部问题（默认开） */
const suggestionDisplayAll = computed(
  () => readOpening().suggestionDisplay !== false,
);

function toggleSuggestionDisabled(index: number, enabled: boolean) {
  const next = new Set(suggestionDisabledIndexes.value);
  if (enabled) {
    next.delete(index);
  } else {
    next.add(index);
  }
  writeOpening({ suggestionDisabled: [...next].sort((a, b) => a - b) });
}

/** 上移/下移：交换问题顺序，并同步交换禁用下标 */
function moveSuggestion(index: number, offset: -1 | 1) {
  const list = [...(formModel.value.defaultSuggestionsList ?? [])];
  const target = index + offset;
  if (target < 0 || target >= list.length) {
    return;
  }
  [list[index]!, list[target]!] = [list[target]!, list[index]!];
  formModel.value.defaultSuggestionsList = list;
  const disabled = new Set(suggestionDisabledIndexes.value);
  if (disabled.has(index) !== disabled.has(target)) {
    if (disabled.has(index)) {
      disabled.delete(index);
      disabled.add(target);
    } else {
      disabled.delete(target);
      disabled.add(index);
    }
  }
  writeOpening({ suggestionDisabled: [...disabled].sort((a, b) => a - b) });
}

/** NDynamicInput 自带的删行会让后续禁用下标错位，删除后同步迁移 */
watch(
  () => formModel.value.defaultSuggestionsList,
  (list, old) => {
    if (
      !Array.isArray(list) ||
      !Array.isArray(old) ||
      list.length !== old.length - 1
    ) {
      return;
    }
    const diffAt = list.findIndex((item, i) => item !== old[i]);
    const removedAt = diffAt === -1 ? old.length - 1 : diffAt;
    // 校验确为 old 删除 removedAt 行所得，避免整体替换（如加载其他 Agent）误触发
    const rebuilt = [...old.slice(0, removedAt), ...old.slice(removedAt + 1)];
    if (rebuilt.some((item, i) => item !== list[i])) {
      return;
    }
    const next = suggestionDisabledIndexes.value
      .filter((d) => d !== removedAt)
      .map((d) => (d > removedAt ? d - 1 : d));
    writeOpening({ suggestionDisabled: next });
  },
);

/** 预览问题：剔除禁用行后，未开「全部显示」仅取前 3 条；为空时回退默认建议 */
const previewSuggestions = computed(() => {
  const disabled = new Set(suggestionDisabledIndexes.value);
  const enabled = (formModel.value.defaultSuggestionsList ?? [])
    .map((label: string, index: number) => ({
      index,
      label: String(label ?? '').trim(),
    }))
    .filter((item) => item.label && !disabled.has(item.index))
    .map((item) => ({ label: item.label }));
  if (enabled.length === 0) {
    return props.defaultSuggestions.map((label) => ({ label }));
  }
  return suggestionDisplayAll.value ? enabled : enabled.slice(0, 3);
});

/** 对话流绑定初始化（从 workflowIds 提取首个 ID） */
watch(
  () => formModel.value.workflowIds,
  (ids: string | undefined) => {
    if (!ids) return;
    const match = String(ids || '').match(/"([a-f0-9-]{16,})"/);
    if (match) chatflowWorkflowId.value = String(match[1]);
  },
  { immediate: true },
);

/** 提示词库选择弹层 */
const showPromptPicker = ref(false);
const promptLibrary = ref<AigcPrompt[]>([]);
const promptLoading = ref(false);
/** 优化结果确认弹层 */
const showOptimizeResult = ref(false);
const optimizing = ref(false);
const optimizeResult = ref('');

async function openPromptPicker() {
  showPromptPicker.value = true;
  promptLoading.value = true;
  try {
    promptLibrary.value = await promptApi.list();
  } finally {
    promptLoading.value = false;
  }
}

/** 选中提示词库条目 → 回填系统提示词 */
function applyPickedPrompt(item: AigcPrompt) {
  formModel.value.systemPrompt = String(item.content || '');
  showPromptPicker.value = false;
  message.success($t('prompts.picker.applied', { name: item.name }));
}

/** LLM 优化当前系统提示词 → 结果确认后应用 */
async function handleOptimizePrompt() {
  const source = String(formModel.value.systemPrompt || '').trim();
  if (!source) {
    message.warning($t('prompts.messages.contentRequired'));
    return;
  }
  optimizing.value = true;
  try {
    const result = await optimizePromptApi({
      modelId: String(formModel.value.reasoningModelId || ''),
      prompt: source,
    });
    optimizeResult.value = result.optimized;
    showOptimizeResult.value = true;
  } finally {
    optimizing.value = false;
  }
}

function applyOptimizedPrompt() {
  formModel.value.systemPrompt = optimizeResult.value;
  showOptimizeResult.value = false;
  message.success($t('prompts.picker.optimizedApplied'));
}

type BuilderPanelKey = 'chat' | 'config';

/** 模式判定（模式切换入口在页头下拉，这里只读）。 */
const currentMode = computed(() => props.agentMode || 'autonomous');
/** 对话流模式：回复完全由对话流决定，人设/技能/知识均不适用。 */
const isChatflowMode = computed(() => currentMode.value === 'chatflow');
const router = useRouter();
/** 当前绑定的对话流 option（用于状态徽标与「去发布」提示）。 */
const selectedChatflow = computed(
  () => props.chatflowOptions?.find((item) => item.value === chatflowWorkflowId.value),
);

/** 当前页面内全屏的面板，null 表示两栏常规布局 */
const maximizedPanel = ref<BuilderPanelKey | null>(null);

function toggleMaximize(panel: BuilderPanelKey) {
  maximizedPanel.value = maximizedPanel.value === panel ? null : panel;
}

/** 聊天布局实例,由父级(builder)通过它驱动消息流 */
const layoutRef = ref<InstanceType<typeof LcChat> | null>(null);
/** 对话流模式绑定的对话流工作流 ID */
const chatflowWorkflowId = ref('');
watch(chatflowWorkflowId, (id) => {
  formModel.value.workflowIds = id ? `["${id}"]` : '[]';
});
/** 独立于 LcChat 实例保存消息，避免面板全屏切换重建组件后丢失历史。 */
const chatMessages = ref<LcChatMessage[]>([]);

defineExpose({ layoutRef });

</script>

<template>
  <ResizablePanelGroup
    :key="maximizedPanel ?? 'split'"
    class="overflow-hidden rounded-card"
    direction="horizontal"
  >
    <!-- 配置列:应用配置 + 折叠分组(系统提示词 / 欢迎语与建议) -->
    <ResizablePanel
      v-if="!maximizedPanel || maximizedPanel === 'config'"
      :default-size="maximizedPanel ? 100 : 58"
      :min-size="maximizedPanel ? undefined : 30"
    >
      <div
        class="flex h-full min-h-0 flex-col rounded-card border border-border/70 bg-card p-3"
      >
        <div class="mb-2 flex shrink-0 items-center justify-between gap-2">
          <div class="text-sm font-semibold text-foreground">
            {{ $t('agents.configView.appConfig') }}
          </div>
          <button
            v-tippy="
              maximizedPanel === 'config'
                ? $t('agents.actions.restore')
                : $t('agents.actions.maximize')
            "
            class="flex size-7 cursor-pointer items-center justify-center rounded-control text-muted-foreground transition-colors hover:bg-primary/10 hover:text-primary"
            type="button"
            @click="toggleMaximize('config')"
          >
            <Minimize2 v-if="maximizedPanel === 'config'" class="size-4" />
            <Maximize2 v-else class="size-4" />
          </button>
        </div>

        <!-- 对话流模式：绑定对话流（模式切换入口在页头下拉，此处不重复） -->
        <section
          v-if="isChatflowMode"
          class="mb-3 rounded-card border border-border/70 bg-card p-3"
        >
          <div class="mb-1 flex items-center justify-between gap-2">
            <div class="text-sm font-semibold text-foreground">
              {{ $t('agents.mode.chatflowConfigTitle') }}
            </div>
            <!-- S4 §5.2 绑定状态徽标 -->
            <LcStatusTag
              v-if="selectedChatflow"
              :label="
                selectedChatflow.published
                  ? $t('workflow.list.status.PUBLISHED')
                  : $t('agents.status.draft')
              "
              :type="selectedChatflow.published ? 'success' : 'warning'"
            />
          </div>
          <div class="mb-2 text-xs leading-5 text-muted-foreground">
            {{ $t('agents.mode.chatflowConfigHint') }}
          </div>
          <NSelect
            :value="chatflowWorkflowId"
            :options="chatflowOptions"
            :placeholder="$t('agents.mode.chatflowPlaceholder')"
            @update:value="chatflowWorkflowId = $event"
          />
          <!-- 已绑定但未发布：提示去发布 -->
          <div
            v-if="selectedChatflow && !selectedChatflow.published"
            class="mt-2 flex items-center justify-between gap-2 rounded-control bg-warning-soft px-2.5 py-1.5"
          >
            <span class="text-caption text-foreground/80">
              {{ $t('agents.mode.chatflowUnpublishedHint') }}
            </span>
            <NButton
              quaternary
              size="tiny"
              type="warning"
              @click="router.push('/workflow')"
            >
              {{ $t('agents.mode.chatflowGoPublish') }}
            </NButton>
          </div>
          <!-- 就地试运行提示：预览栏即试运行入口 -->
          <div
            v-if="selectedChatflow?.published"
            class="mt-2 text-caption leading-4 text-muted-foreground"
          >
            {{ $t('agents.mode.chatflowTryHint') }}
          </div>
        </section>

        <!-- 人设与回复逻辑（并入应用配置，两栏布局） -->
        <section
          v-if="!isChatflowMode"
          class="mb-3 rounded-card border border-border/70 bg-card p-2.5"
        >
          <div class="mb-2 flex items-center justify-between gap-2">
            <div class="text-sm font-semibold text-foreground">
              {{ $t('agents.configView.personaTitle') }}
            </div>
            <span class="flex items-center gap-1">
              <NButton quaternary size="tiny" @click="openPromptPicker">
                {{ $t('prompts.picker.pick') }}
              </NButton>
              <NButton
                :loading="optimizing"
                quaternary
                size="tiny"
                type="primary"
                @click="handleOptimizePrompt"
              >
                {{ $t('prompts.picker.optimize') }}
              </NButton>
            </span>
          </div>
          <NInput
            v-model:value="formModel.systemPrompt"
            :placeholder="$t('agents.configView.systemPromptPlaceholder')"
            :autosize="{ minRows: 6, maxRows: 14 }"
            type="textarea"
          />
        </section>

        <AgentConfigPanel
          v-model="formModel"
          :agent-mode="agentMode"
          :datasource-relation-options="datasourceRelationOptions"
          :knowledge-relation-options="knowledgeRelationOptions"
          :mcp-relation-options="mcpRelationOptions"
          :model-entities="modelEntities"
          :skill-relation-options="skillRelationOptions"
        >
          <template #after-model>
            <section class="rounded-card py-1">
              <button
                class="flex w-full items-center justify-between rounded-card px-2.5 py-2 text-left transition-colors hover:bg-muted/60"
                type="button"
                @click="promptExpanded = !promptExpanded"
              >
                <span
                  class="inline-flex items-center gap-2 text-sm font-semibold text-foreground"
                >
                  <FileText class="size-4 text-primary" />
                  {{ $t('agents.configView.promptGroup') }}
                </span>
                <ChevronUp
                  v-if="promptExpanded"
                  class="size-3.5 text-muted-foreground"
                />
                <ChevronDown v-else class="size-3.5 text-muted-foreground" />
              </button>
              <div
                v-if="promptExpanded"
                class="space-y-3 border-t border-border/60 p-2.5"
              >
                <div>
                  <div class="mb-1.5 text-xs font-medium text-foreground/80">
                    {{ $t('agents.configView.welcome') }}
                  </div>
                  <NInput
                    v-model:value="formModel.welcomeMessage"
                    :placeholder="$t('agents.configView.welcomePlaceholder')"
                  />
                </div>
                <div
                  class="rounded-card border border-border/70 bg-background px-2.5 py-2"
                >
                  <div class="flex items-center justify-between gap-3">
                    <div>
                      <div class="text-xs font-semibold text-foreground">
                        {{ $t('agents.configView.autoSuggest') }}
                      </div>
                      <div class="text-xs leading-5 text-muted-foreground">
                        {{ $t('agents.configView.autoSuggestHint') }}
                      </div>
                    </div>
                    <NSwitch v-model:value="formModel.enableAutoSuggestion" />
                  </div>
                </div>
                <div>
                  <div class="mb-1.5 text-xs font-medium text-foreground/80">
                    {{ $t('agents.configView.defaultSuggestions') }}
                  </div>
                  <NDynamicInput
                    v-model:value="formModel.defaultSuggestionsList"
                    :on-create="() => ''"
                  >
                    <template #default="{ index, value }">
                      <div class="flex w-full items-center gap-1.5">
                        <NInput
                          class="min-w-0 flex-1"
                          :placeholder="
                            $t('agents.configView.suggestionPlaceholder', {
                              index: index + 1,
                            })
                          "
                          :value="value"
                          @update:value="
                            formModel.defaultSuggestionsList[index] = $event
                          "
                        />
                        <NSwitch
                          :aria-label="$t('agents.opening.enableToggle')"
                          :value="!suggestionDisabledIndexes.includes(index)"
                          size="small"
                          @update:value="
                            toggleSuggestionDisabled(index, $event as boolean)
                          "
                        />
                        <NButton
                          v-if="index > 0"
                          :aria-label="$t('agents.opening.moveUp')"
                          size="tiny"
                          text
                          @click="moveSuggestion(index, -1)"
                        >
                          <ArrowUp class="size-3.5" />
                        </NButton>
                        <NButton
                          v-if="
                            index <
                            formModel.defaultSuggestionsList.length - 1
                          "
                          :aria-label="$t('agents.opening.moveDown')"
                          size="tiny"
                          text
                          @click="moveSuggestion(index, 1)"
                        >
                          <ArrowDown class="size-3.5" />
                        </NButton>
                      </div>
                    </template>
                  </NDynamicInput>
                  <!-- 全部显示开关：关闭后开场白只展示前 3 条启用的预置问题 -->
                  <div
                    class="mt-3 rounded-card border border-border/70 bg-background px-2.5 py-2"
                  >
                    <div class="flex items-center justify-between gap-3">
                      <div>
                        <div class="text-xs font-semibold text-foreground">
                          {{ $t('agents.opening.showAll') }}
                        </div>
                        <div class="text-xs leading-5 text-muted-foreground">
                          {{ $t('agents.opening.showAllHint') }}
                        </div>
                      </div>
                      <NSwitch
                        :value="suggestionDisplayAll"
                        @update:value="
                          writeOpening({ suggestionDisplay: $event as boolean })
                        "
                      />
                    </div>
                  </div>
                </div>
              </div>
            </section>

          </template>
        </AgentConfigPanel>
      </div>
    </ResizablePanel>

    <ResizablePanel
      v-if="!maximizedPanel || maximizedPanel === 'chat'"
      :default-size="maximizedPanel ? 100 : 42"
      :min-size="maximizedPanel ? undefined : 30"
    >
      <div class="flex h-full min-h-0 flex-col rounded-card border border-border/70 bg-card p-3">
        <div class="mb-3 flex items-center justify-between gap-2">
          <div class="text-sm font-semibold text-foreground">
            {{ $t('agents.configView.chatDebug') }}
          </div>
          <button
            v-tippy="
              maximizedPanel === 'chat'
                ? $t('agents.actions.restore')
                : $t('agents.actions.maximize')
            "
            class="flex size-7 cursor-pointer items-center justify-center rounded-control text-muted-foreground transition-colors hover:bg-primary/10 hover:text-primary"
            type="button"
            @click="toggleMaximize('chat')"
          >
            <Minimize2 v-if="maximizedPanel === 'chat'" class="size-4" />
            <Maximize2 v-else class="size-4" />
          </button>
        </div>
        <div class="min-h-0 flex-1">
          <LcChat
            ref="layoutRef"
            :assistant-icon="appIcon || ''"
            :disabled="chatLoading"
            :empty-title="welcomeMessage"
            :initial-messages="chatMessages"
            :loading="historyLoading"
            :placeholder="$t('agents.configView.debugPlaceholder')"
            :show-attachment="true"
            :show-model="false"
            :suggestions="previewSuggestions"
            :user-avatar="userIcon || ''"
            @messages-change="chatMessages = $event"
            @send="emit('submit', $event)"
          >
            <template #empty-head>
              <div class="flex flex-col items-center gap-3 text-center">
                <LcIconDisplay
                  :icon="appIcon"
                  fallback-icon="lucide:bot"
                  :size="48"
                  class="!rounded-full border border-border/60 bg-muted/40"
                />
                <div class="text-base font-semibold text-foreground">
                  {{ welcomeMessage }}
                </div>
              </div>
            </template>
          </LcChat>
        </div>
      </div>
    </ResizablePanel>

    <ResizableHandle
      v-if="!maximizedPanel"
      class="mx-px transition-colors hover:bg-primary/60"
      with-handle
    />
  
  </ResizablePanelGroup>

  <!-- 提示词库选择 -->
  <NModal
    v-model:show="showPromptPicker"
    preset="card"
    :title="$t('prompts.picker.title')"
    :style="{ width: '560px' }"
  >
    <NSpin :show="promptLoading">
      <div v-if="promptLibrary.length === 0" class="py-8 text-center text-xs text-muted-foreground">
        {{ $t('prompts.picker.empty') }}
      </div>
      <div v-else class="flex max-h-[420px] flex-col gap-2 overflow-y-auto pr-1">
        <div
          v-for="item in promptLibrary"
          :key="item.id"
          class="cursor-pointer rounded-card border border-border/60 bg-background px-3 py-2 transition hover:border-primary/60"
          @click="applyPickedPrompt(item)"
        >
          <div class="flex items-center justify-between gap-2">
            <span class="truncate text-sm font-medium text-foreground">{{ item.name }}</span>
            <span v-if="item.description" class="shrink-0 text-xs text-muted-foreground">
              {{ item.description }}
            </span>
          </div>
          <div class="mt-1 line-clamp-2 text-xs text-muted-foreground">{{ item.content }}</div>
        </div>
      </div>
    </NSpin>
  </NModal>

  <!-- 优化结果确认 -->
  <NModal
    v-model:show="showOptimizeResult"
    preset="card"
    :title="$t('prompts.picker.optimizeResultTitle')"
    :style="{ width: '680px' }"
  >
    <div class="max-h-[420px] overflow-y-auto whitespace-pre-wrap rounded-card bg-muted/40 px-3 py-2.5 text-sm leading-6 text-foreground">
      {{ optimizeResult }}
    </div>
    <template #footer>
      <div class="flex justify-end gap-2">
        <NButton @click="showOptimizeResult = false">{{ $t('common.actions.cancel') }}</NButton>
        <NButton type="primary" @click="applyOptimizedPrompt">
          {{ $t('prompts.picker.apply') }}
        </NButton>
      </div>
    </template>
  </NModal>
</template>
