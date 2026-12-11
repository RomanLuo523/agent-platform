<script setup lang="ts">
import { computed, h, ref } from 'vue';

import {
  ArrowLeft,
  Ban,
  BrainCircuit,
  ChartColumn,
  ChevronDown,
  Bot,
  GitBranch,
  MoreHorizontal,
  Clock3,
  KeyRound,
  Logs,
  Rocket,
  Save,
} from '@vben/icons';
import { $t } from '@vben/locales';

import { NButton, NDropdown, NPopover, NTag } from 'naive-ui';

import LcIconDisplay from '#/components/LcIcon/display.vue';
import LcStatusTag from '#/components/LcStatusTag/index.vue';
import { formatDocsTimestamp } from '#/views/shared/aigc/docs-status';

type BuilderTab = 'config' | 'keys' | 'logs' | 'stats';

interface Props {
  agentMode?: string;
  appIcon?: string;
  draftSavedAt?: number;
  createTime?: number;
  creator?: string;
  modelLabel?: string;
  pageTitle: string;
  saving?: boolean;
  status?: string;
  statusLabel?: string;
  statusType?: 'error' | 'success' | 'warning';
  updateTime?: number;
  updater?: string;
}

const props = withDefaults(defineProps<Props>(), {
  appIcon: '',
  draftSavedAt: 0,
  createTime: 0,
  creator: '--',
  modelLabel: '--',
  saving: false,
  status: 'DRAFT',
  statusLabel: undefined,
  statusType: 'warning',
  updateTime: 0,
  updater: '--',
});

const currentMode = computed(() => props.agentMode || 'autonomous');
const currentModeCard = computed(
  () => MODE_CARDS.find((mode) => mode.value === currentMode.value) ?? MODE_CARDS[0],
);
const showModePopover = ref(false);

function selectMode(value: string) {
  showModePopover.value = false;
  emit('update:agentMode', value);
}

const MODE_CARDS = [
  {
    value: 'autonomous',
    icon: Bot,
    titleKey: 'agents.mode.autonomousTitle',
    descKey: 'agents.mode.autonomousDesc',
  },
  {
    value: 'chatflow',
    icon: GitBranch,
    titleKey: 'agents.mode.chatflowTitle',
    descKey: 'agents.mode.chatflowDesc',
  },
];

const emit = defineEmits<{
  back: [];
  'update:agentMode': [value: string];
  openDetail: [tab: 'keys' | 'logs' | 'stats'];
  publish: [];
  saveDraft: [];
  saveWithStatus: [status: 'DISABLED' | 'PUBLISHED'];
}>();

const actionShow = ref(false);

const updateTimeText = computed(() => formatDocsTimestamp(props.updateTime));

const createTimeText = computed(() => formatDocsTimestamp(props.createTime));

// S4 §5.2：配置/API/日志/统计标签页移除，API、日志、统计收进「⋯ → 详情」
const DETAIL_OPTIONS = [
  { icon: KeyRound, key: 'keys' as const, labelKey: 'agents.builder.tabs.apiKeys' },
  { icon: Logs, key: 'logs' as const, labelKey: 'agents.builder.tabs.logs' },
  { icon: ChartColumn, key: 'stats' as const, labelKey: 'agents.builder.tabs.stats' },
];

const detailOptions = computed(() =>
  DETAIL_OPTIONS.map((item) => ({
    icon: () => h(item.icon, { class: 'size-3.5' }),
    key: item.key,
    label: $t(item.labelKey),
  })),
);

function handleSelectDetail(key: string) {
  emit('openDetail', key as 'keys' | 'logs' | 'stats');
}

const isPublished = computed(() => props.status === 'PUBLISHED');
const publishLabel = computed(() =>
  isPublished.value
    ? $t('agents.actions.unpublish')
    : $t('agents.actions.publish'),
);
const publishStatus = computed<'DISABLED' | 'PUBLISHED'>(() =>
  isPublished.value ? 'DISABLED' : 'PUBLISHED',
);
const publishIcon = computed(() => (isPublished.value ? Ban : Rocket));

function handleSaveDraft() {
  actionShow.value = false;
  emit('saveDraft');
}

function handlePublish() {
  actionShow.value = false;
  // 发布走渠道选择弹窗（批次④），取消发布仍直接生效
  if (isPublished.value) {
    emit('saveWithStatus', 'DISABLED');
  } else {
    emit('publish');
  }
}
</script>

<template>
  <div class="rounded-card border border-border bg-card">
    <!-- 顶部行 -->
    <div class="flex items-center justify-between gap-3 px-4 py-2.5">
      <div class="flex min-w-0 items-center gap-3">
        <NButton
          v-tippy="$t('common.actions.back')"
          :aria-label="$t('common.actions.back')"
          circle
          quaternary
          size="small"
          @click="emit('back')"
        >
          <template #icon>
            <ArrowLeft class="size-4" />
          </template>
        </NButton>

        <LcIconDisplay
          :icon="appIcon"
          fallback-icon="lucide:bot"
          :size="40"
          class="shrink-0 rounded-card border-border/80 bg-background"
        />

        <div class="min-w-0">
          <div class="flex items-center gap-2">
            <!-- 模式选择（对齐 Coze：模式下拉 → 弹层三模式卡片） -->
            <NPopover
              v-model:show="showModePopover"
              :show-arrow="false"
              placement="bottom-start"
              trigger="click"
            >
              <template #trigger>
                <button
                  class="flex cursor-pointer items-center gap-1.5 rounded-card border border-border bg-background px-2.5 py-1.5 text-sm text-foreground transition-colors hover:border-primary/50"
                  type="button"
                >
                  <component :is="currentModeCard!.icon" class="size-4 text-primary" />
                  <span>{{ $t(currentModeCard!.titleKey) }}</span>
                  <ChevronDown class="size-3.5 text-muted-foreground" />
                </button>
              </template>
              <div class="flex w-[320px] flex-col gap-1.5 p-1.5">
                <div class="px-2 py-1 text-xs font-medium text-muted-foreground">
                  {{ $t('agents.mode.title') }}
                </div>
                <button
                  v-for="mode in MODE_CARDS"
                  :key="mode.value"
                  :class="[
                    'flex cursor-pointer flex-col gap-1 rounded-card border p-3 text-left transition-colors',
                    currentMode === mode.value
                      ? 'border-primary bg-primary/5'
                      : 'border-transparent hover:border-border',
                  ]"
                  type="button"
                  @click="selectMode(mode.value)"
                >
                  <span class="flex items-center gap-2 text-sm font-medium text-foreground">
                    <component :is="mode.icon" class="size-4" />
                    {{ $t(mode.titleKey) }}
                  </span>
                  <span class="text-xs leading-4 text-muted-foreground">
                    {{ $t(mode.descKey) }}
                  </span>
                </button>
              </div>
            </NPopover>
            <div class="truncate text-lg font-semibold text-foreground">
              {{ pageTitle }}
            </div>
            <LcStatusTag
              :label="statusLabel ?? $t('agents.status.draft')"
              :type="statusType"
            />
          </div>
          <div
            class="mt-1 flex flex-wrap items-center gap-x-1.5 gap-y-0.5 text-caption leading-4 text-muted-foreground"
          >
            <span class="inline-flex items-center gap-1">
              <Clock3 class="size-3 shrink-0" />
              {{ $t('agents.header.updatedAt', { time: updateTimeText }) }}
            </span>
            <template v-if="draftSavedAt">
              <span class="size-0.5 shrink-0 rounded-full bg-muted-foreground/40"></span>
              <span>{{ $t('agents.header.draftAutoSaved', { time: formatDocsTimestamp(draftSavedAt) }) }}</span>
            </template>
            <span class="size-0.5 shrink-0 rounded-full bg-muted-foreground/40"></span>
            <span class="inline-flex items-center gap-1">
              <BrainCircuit class="size-3 shrink-0" />
              {{ $t('agents.header.modelLabel', { model: modelLabel || '--' }) }}
            </span>
          </div>
        </div>
      </div>

      <div class="flex shrink-0 items-center gap-2">
        <!-- S4 §5.2：API 密钥/调用日志/调用统计 收进 ⋯ 详情菜单 -->
        <NDropdown
          :options="detailOptions"
          placement="bottom-end"
          trigger="click"
          @select="handleSelectDetail"
        >
          <NButton
            :aria-label="$t('agents.builder.details')"
            circle
            quaternary
            size="small"
          >
            <template #icon>
              <MoreHorizontal class="size-4" />
            </template>
          </NButton>
        </NDropdown>

        <NPopover
          v-model:show="actionShow"
          :show-arrow="false"
          placement="bottom-end"
          trigger="click"
        >
          <template #trigger>
            <NButton :loading="saving" type="primary">
              <template #icon>
                <component :is="publishIcon" class="size-3.5" />
              </template>
              {{ publishLabel }}
              <ChevronDown class="size-3.5" />
            </NButton>
          </template>
          <div class="w-60 px-1">
            <div
              class="mb-2 flex flex-col gap-1.5 rounded-control bg-muted/30 px-3 py-2.5"
            >
              <div class="flex items-center justify-between">
                <span class="text-caption text-muted-foreground">
                  {{ $t('agents.header.createdBy') }}
                </span>
                <NTag :bordered="false" round size="small" type="info">
                  {{ creator || '--' }}
                </NTag>
              </div>
              <div class="flex items-center justify-between">
                <span class="text-caption text-muted-foreground">
                  {{ $t('agents.header.createdAt') }}
                </span>
                <NTag :bordered="false" round size="small">
                  {{ createTimeText }}
                </NTag>
              </div>
              <div class="flex items-center justify-between">
                <span class="text-caption text-muted-foreground">
                  {{ $t('agents.header.lastModified') }}
                </span>
                <NTag :bordered="false" round size="small">
                  {{ updateTimeText }}
                </NTag>
              </div>
              <div class="flex items-center justify-between">
                <span class="text-caption text-muted-foreground">
                  {{ $t('agents.header.modifiedBy') }}
                </span>
                <NTag :bordered="false" round size="small" type="info">
                  {{ updater || '--' }}
                </NTag>
              </div>
            </div>
            <div class="flex flex-col gap-2">
              <NButton block secondary @click="handleSaveDraft">
                <template #icon>
                  <Save class="size-3.5" />
                </template>
                {{ $t('agents.actions.saveDraft') }}
              </NButton>
              <NButton
                block
                :type="publishStatus === 'PUBLISHED' ? 'warning' : 'primary'"
                @click="handlePublish"
              >
                <template #icon>
                  <component :is="publishIcon" class="size-3.5" />
                </template>
                {{ publishLabel }}
              </NButton>
            </div>
          </div>
        </NPopover>
      </div>
    </div>
  </div>
</template>
