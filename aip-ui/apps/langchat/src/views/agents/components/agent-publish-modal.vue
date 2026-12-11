<script lang="ts" setup>
import type { AigcAgentChannel, AgentChannelType } from '#/api/aigc/agent-channel';

import { computed, ref, watch } from 'vue';

import {
  Building2,
  Code2,
  Headphones,
  Megaphone,
  MessageSquare,
  Smartphone,
} from '@vben/icons';
import { $t } from '@vben/locales';

import { NButton, NInput, NSwitch, NTag } from 'naive-ui';

import { message } from '#/adapter/naive';
import {
  listAgentChannelsApi,
  saveAgentChannelApi,
  verifyAgentChannelApi,
} from '#/api/aigc/agent-channel';
import { OPENAI_COMPATIBLE_PATH } from '#/api/aigc/agent-api-key';

interface Props {
  agentId: string;
  publishing?: boolean;
  show: boolean;
}

const props = withDefaults(defineProps<Props>(), {
  publishing: false,
});

const emit = defineEmits<{
  publish: [];
  'update:show': [value: boolean];
}>();

interface ChannelMeta {
  configFields: [field: string, labelKey: string][];
  descKey: string;
  icon: any;
  nameKey: string;
  type: AgentChannelType | 'API';
}

/** 渠道卡片元数据（API 渠道无配置，展示既有端点信息）。 */
const CHANNEL_METAS: ChannelMeta[] = [
  {
    configFields: [],
    descKey: 'agents.publish.channels.API.desc',
    icon: Code2,
    nameKey: 'agents.publish.channels.API.name',
    type: 'API',
  },
  {
    configFields: [
      ['appId', 'agents.publish.fields.appId'],
      ['appSecret', 'agents.publish.fields.appSecret'],
    ],
    descKey: 'agents.publish.channels.FEISHU.desc',
    icon: MessageSquare,
    nameKey: 'agents.publish.channels.FEISHU.name',
    type: 'FEISHU',
  },
  {
    configFields: [
      ['corpId', 'agents.publish.fields.corpId'],
      ['agentId', 'agents.publish.fields.agentId'],
      ['corpSecret', 'agents.publish.fields.corpSecret'],
    ],
    descKey: 'agents.publish.channels.WECOM.desc',
    icon: Building2,
    nameKey: 'agents.publish.channels.WECOM.name',
    type: 'WECOM',
  },
  {
    configFields: [
      ['appId', 'agents.publish.fields.appId'],
      ['appSecret', 'agents.publish.fields.appSecret'],
    ],
    descKey: 'agents.publish.channels.WECHAT_MP.desc',
    icon: Megaphone,
    nameKey: 'agents.publish.channels.WECHAT_MP.name',
    type: 'WECHAT_MP',
  },
  {
    configFields: [
      ['appId', 'agents.publish.fields.appId'],
      ['appSecret', 'agents.publish.fields.appSecret'],
    ],
    descKey: 'agents.publish.channels.WECHAT_MINI.desc',
    icon: Smartphone,
    nameKey: 'agents.publish.channels.WECHAT_MINI.name',
    type: 'WECHAT_MINI',
  },
  {
    configFields: [
      ['corpId', 'agents.publish.fields.corpId'],
      ['corpSecret', 'agents.publish.fields.corpSecret'],
    ],
    descKey: 'agents.publish.channels.WECHAT_KF.desc',
    icon: Headphones,
    nameKey: 'agents.publish.channels.WECHAT_KF.name',
    type: 'WECHAT_KF',
  },
];

const loading = ref(false);
const channels = ref<AigcAgentChannel[]>([]);
const editingType = ref<string | null>(null);
const draftConfig = ref<Record<string, string>>({});
const savingType = ref<string | null>(null);
const verifyingType = ref<string | null>(null);

const cards = computed(() =>
  CHANNEL_METAS.map((meta) => ({
    meta,
    row: channels.value.find((item) => item.channelType === meta.type),
  })),
);

function close() {
  emit('update:show', false);
}

async function loadChannels() {
  if (!props.agentId) {
    return;
  }
  loading.value = true;
  try {
    channels.value = await listAgentChannelsApi(props.agentId);
  } finally {
    loading.value = false;
  }
}

watch(
  () => props.show,
  (show) => {
    if (show) {
      editingType.value = null;
      void loadChannels();
    }
  },
);

function statusTagType(status?: string) {
  if (status === 'BOUND') {
    return 'success' as const;
  }
  if (status === 'ERROR') {
    return 'error' as const;
  }
  return 'default' as const;
}

function statusLabel(status?: string) {
  if (status === 'BOUND') {
    return $t('agents.publish.status.BOUND');
  }
  if (status === 'ERROR') {
    return $t('agents.publish.status.ERROR');
  }
  return $t('agents.publish.status.PENDING');
}

async function handleToggle(meta: ChannelMeta, enabled: boolean, row?: AigcAgentChannel) {
  if (!props.agentId) {
    return;
  }
  savingType.value = meta.type;
  try {
    await saveAgentChannelApi({
      agentId: props.agentId,
      channelType: meta.type === 'API' ? undefined : meta.type,
      configJson: row?.configJson,
      enabled: enabled ? 1 : 0,
      id: row?.id,
    });
    await loadChannels();
  } finally {
    savingType.value = null;
  }
}

function openConfig(meta: ChannelMeta, row?: AigcAgentChannel) {
  editingType.value = meta.type;
  let config: Record<string, unknown> = {};
  try {
    config = row?.configJson
      ? (JSON.parse(row.configJson) as Record<string, unknown>)
      : {};
  } catch {
    config = {};
  }
  draftConfig.value = Object.fromEntries(
    meta.configFields.map(([field]) => [field, String(config[field] ?? '')]),
  );
}

async function saveConfig(meta: ChannelMeta, row?: AigcAgentChannel) {
  if (!props.agentId) {
    return;
  }
  savingType.value = meta.type;
  try {
    await saveAgentChannelApi({
      agentId: props.agentId,
      channelType: meta.type,
      configJson: JSON.stringify(draftConfig.value),
      enabled: row?.enabled ?? 0,
      id: row?.id,
    });
    message.success($t('agents.publish.saveConfig'));
    await loadChannels();
  } finally {
    savingType.value = null;
  }
}

async function verifyChannel(row: AigcAgentChannel) {
  if (!row.id) {
    return;
  }
  verifyingType.value = row.channelType ?? null;
  try {
    const updated = await verifyAgentChannelApi(row.id);
    const index = channels.value.findIndex((item) => item.id === row.id);
    if (index >= 0) {
      channels.value[index] = updated;
    }
    if (updated.bindStatus === 'BOUND') {
      message.success($t('agents.publish.verifyOk'));
    } else {
      message.error(updated.bindError || $t('agents.publish.status.ERROR'));
    }
  } finally {
    verifyingType.value = null;
  }
}

function handlePublish() {
  emit('publish');
}
</script>

<template>
  <div
    v-if="show"
    class="fixed inset-0 z-[1000] flex items-center justify-center bg-black/50 px-4"
    @click.self="close"
  >
    <div
      class="flex max-h-[86vh] w-full max-w-[880px] flex-col overflow-hidden rounded-card border border-border bg-card shadow-2xl"
    >
      <div class="border-b border-border px-5 py-3">
        <div class="text-base font-semibold text-foreground">
          {{ $t('agents.publish.title') }}
        </div>
        <div class="mt-0.5 text-xs text-muted-foreground">
          {{ $t('agents.publish.hint') }}
        </div>
      </div>

      <div class="grid grid-cols-1 gap-2 overflow-y-auto p-4 sm:grid-cols-2">
        <div
          v-for="{ meta, row } in cards"
          :key="meta.type"
          class="rounded-card border border-border/70 bg-background p-3"
        >
          <div class="flex items-start justify-between gap-2">
            <div class="flex min-w-0 items-center gap-2.5">
              <component
                :is="meta.icon"
                class="size-8 shrink-0 rounded-control bg-primary/10 p-1.5 text-primary"
              />
              <div class="min-w-0">
                <div class="flex items-center gap-1.5">
                  <span class="truncate text-sm font-semibold text-foreground">
                    {{ $t(meta.nameKey) }}
                  </span>
                  <NTag v-if="meta.type !== 'API'" :bordered="false" round size="small" :type="statusTagType(row?.bindStatus)">
                    {{ statusLabel(row?.bindStatus) }}
                  </NTag>
                </div>
                <div class="truncate text-xs text-muted-foreground">
                  {{ $t(meta.descKey) }}
                </div>
              </div>
            </div>
            <NSwitch
              v-if="meta.type !== 'API'"
              :disabled="savingType === meta.type"
              :value="(row?.enabled ?? 0) === 1"
              @update:value="handleToggle(meta, $event, row)"
            />
          </div>

          <!-- API 渠道：展示既有 OpenAI 兼容端点 -->
          <div
            v-if="meta.type === 'API'"
            class="mt-2 rounded-control bg-muted/40 px-2.5 py-2 font-mono text-xs text-muted-foreground"
          >
            {{ $t('agents.publish.endpoint') }}: {{ OPENAI_COMPATIBLE_PATH }}
          </div>

          <!-- 渠道凭证配置 -->
          <template v-else>
            <div
              v-if="row?.bindError"
              class="mt-2 truncate text-xs text-destructive"
              :title="row.bindError"
            >
              {{ row.bindError }}
            </div>
            <div class="mt-2 flex items-center gap-2">
              <NButton
                quaternary
                size="tiny"
                type="primary"
                @click="openConfig(meta, row)"
              >
                {{ $t('agents.publish.editConfig') }}
              </NButton>
              <NButton
                v-if="row?.id"
                :loading="verifyingType === row.channelType"
                quaternary
                size="tiny"
                @click="verifyChannel(row)"
              >
                {{ $t('agents.publish.verify') }}
              </NButton>
            </div>
            <div
              v-if="editingType === meta.type"
              class="mt-2 space-y-1.5 rounded-control border border-border/60 p-2.5"
            >
              <div class="text-xs font-medium text-foreground">
                {{ $t('agents.publish.config') }}
              </div>
              <NInput
                v-for="[field, labelKey] in meta.configFields"
                :key="field"
                v-model:value="draftConfig[field]"
                :placeholder="$t(labelKey)"
              />
              <div class="flex justify-end gap-2 pt-1">
                <NButton quaternary size="tiny" @click="editingType = null">
                  {{ $t('common.actions.cancel') }}
                </NButton>
                <NButton
                  :loading="savingType === meta.type"
                  size="tiny"
                  type="primary"
                  @click="saveConfig(meta, row)"
                >
                  {{ $t('agents.publish.saveConfig') }}
                </NButton>
              </div>
            </div>
          </template>
        </div>
      </div>

      <div class="flex justify-end gap-2 border-t border-border px-5 py-3">
        <NButton @click="close">{{ $t('common.actions.cancel') }}</NButton>
        <NButton :loading="publishing" type="primary" @click="handlePublish">
          {{ $t('agents.publish.publishNow') }}
        </NButton>
      </div>
    </div>
  </div>
</template>
