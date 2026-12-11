<script lang="ts" setup>
import { computed, ref } from 'vue';

import {
  BrainCircuit,
  ChevronDown,
  ChevronUp,
  Database,
  HardDrive,
  PlugZap,
  Plus,
  Variable,
  Wrench,
  Workflow,
} from '@vben/icons';
import { $t } from '@vben/locales';

import ModelSelector from '#/components/ModelSelector/index.vue';
import RelationCardPicker from '#/components/RelationCardPicker/index.vue';

import AgentModelAdvanced from './agent-model-advanced.vue';
import { workflowApi } from '#/api/aigc/workflow';

import { NDynamicInput, NInput, NInputNumber, NSelect, NSwitch } from 'naive-ui';

interface RelationOption {
  description?: string;
  label: string;
  metrics?: string[];
  tags?: string[];
  value: string;
}

interface Props {
  /** Agent 模式：autonomous / chatflow。对话流模式下技能类配置运行时不生效，不展示。 */
  agentMode?: string;
  datasourceRelationOptions: RelationOption[];
  knowledgeRelationOptions: RelationOption[];
  mcpRelationOptions: RelationOption[];
  modelEntities: any[];
  skillRelationOptions: RelationOption[];
}

const props = withDefaults(defineProps<Props>(), {
  agentMode: 'autonomous',
});

/**
 * 是否展示「技能类」分区（模型/知识库/技能/MCP）。
 * 对齐 Coze：对话流模式下智能体「不支持添加技能、知识」，回复完全由对话流决定，
 * 这些配置运行时不参与；展示出来会让用户以为配了就生效。
 */
const showSkillSections = computed(() => props.agentMode !== 'chatflow');

const formModel = defineModel<any>({ required: true });
// S4 §5.2 渐进披露：默认仅「模型」展开，其余折叠但可达
const expandedGroups = ref<string[]>(['model']);

const knowledgePickerRef = ref<InstanceType<typeof RelationCardPicker> | null>(
  null,
);
const skillPickerRef = ref<InstanceType<typeof RelationCardPicker> | null>(null);
const mcpPickerRef = ref<InstanceType<typeof RelationCardPicker> | null>(null);
const datasourcePickerRef =
  ref<InstanceType<typeof RelationCardPicker> | null>(null);

function isExpanded(name: string) {
  return expandedGroups.value.includes(name);
}

// S4 走查反馈：自主模式下可挂载工作流（workflowIds JSON 数组）
const workflowOptions = ref<{ label: string; value: string }[]>([]);
const workflowSelection = computed<string[]>(() => {
  try {
    const parsed = JSON.parse(formModel.value.workflowIds || '[]');
    return Array.isArray(parsed) ? parsed.map(String) : [];
  } catch {
    return [];
  }
});
function updateWorkflows(ids: (number | string)[]) {
  formModel.value.workflowIds = JSON.stringify(ids.map(String));
}
void workflowApi
  .list()
  .then((items) => {
    // 工作流挂载只列工作流；对话流绑定走 chatflow 专属分区
    workflowOptions.value = items
      .filter((item) => item.flowMode !== 1)
      .map((item) => ({
        label: item.name || String(item.id),
        value: String(item.id),
      }));
  })
  .catch(() => {});

function toggleGroup(name: string) {
  if (isExpanded(name)) {
    expandedGroups.value = expandedGroups.value.filter((item) => item !== name);
    return;
  }
  expandedGroups.value = [...expandedGroups.value, name];
}
</script>

<template>
  <div class="min-h-0 flex-1 space-y-1.5 overflow-y-auto pr-1">
    <section v-if="showSkillSections" class="rounded-card py-1">
      <button
        class="flex w-full items-center justify-between rounded-card px-2.5 py-2 text-left transition-colors hover:bg-muted/60"
        type="button"
        @click="toggleGroup('model')"
      >
        <span
          class="inline-flex items-center gap-2 text-sm font-semibold text-foreground"
        >
          <BrainCircuit class="size-4 text-primary" />
          {{ $t('agents.configPanel.modelInfo') }}
        </span>
        <ChevronUp
          v-if="isExpanded('model')"
          class="size-3.5 text-muted-foreground"
        />
        <ChevronDown v-else class="size-3.5 text-muted-foreground" />
      </button>
      <div v-if="isExpanded('model')" class="border-t border-border/60 p-2.5">
        <ModelSelector
          :allowed-types="['REASONING', 'CHAT']"
          :config="formModel.modelConfig"
          :model-entities="modelEntities"
          :model-id="formModel.reasoningModelId"
          @update:config="formModel.modelConfig = $event"
          @update:model-id="formModel.reasoningModelId = $event"
        />
        <div class="mt-2 flex items-center justify-between gap-3 rounded-card border border-border/70 bg-background px-2.5 py-2">
          <div>
            <div class="text-xs font-semibold text-foreground">
              {{ $t('agents.configPanel.historyRound') }}
            </div>
            <div class="text-xs leading-5 text-muted-foreground">
              {{ $t('agents.configPanel.historyRoundHint') }}
            </div>
          </div>
          <NInputNumber
            v-model:value="formModel.chatHistoryRound"
            :max="100"
            :min="1"
            :style="{ width: '90px' }"
            size="small"
          />
        </div>

        <!-- S4 §5.2 模型高级参数（metaJson.modelAdvanced） -->
        <AgentModelAdvanced v-model:meta-json="formModel.metaJson" />
      </div>
    </section>

    <!-- 预留插槽:允许使用方在模型分组之后插入同规格的折叠分组 -->
    <slot name="after-model"></slot>

    <section v-if="showSkillSections" class="rounded-card py-1">
      <div
        class="flex items-center justify-between gap-2 rounded-card px-2.5 py-2 transition-colors hover:bg-muted/60"
      >
        <button
          class="flex min-w-0 flex-1 cursor-pointer items-center gap-2 text-left"
          type="button"
          @click="toggleGroup('knowledge-relation')"
        >
          <Database class="size-4 shrink-0 text-primary" />
          <span class="truncate text-sm font-semibold text-foreground">
            {{ $t('agents.configPanel.knowledge.title') }}
          </span>
          <span
            class="shrink-0 rounded bg-muted px-1.5 text-caption leading-[18px] text-muted-foreground"
          >
            {{ formModel.knowledgeIdsList.length }}
          </span>
        </button>
        <div class="flex shrink-0 items-center gap-0.5">
          <button
            v-tippy="$t('agents.configPanel.knowledge.add')"
            class="flex cursor-pointer items-center rounded-control p-1 text-muted-foreground transition-colors hover:bg-primary/10 hover:text-primary" type="button" @click="knowledgePickerRef?.open()"><Plus class="size-3.5" /></button>
          <button
            class="cursor-pointer rounded p-1 text-muted-foreground transition-colors hover:text-foreground"
            type="button"
            @click="toggleGroup('knowledge-relation')"
          >
            <ChevronUp
              v-if="isExpanded('knowledge-relation')"
              class="size-3.5"
            />
            <ChevronDown v-else class="size-3.5" />
          </button>
        </div>
      </div>
      <div
        v-if="isExpanded('knowledge-relation')"
        class="border-t border-border/60 p-2.5"
      >
        <RelationCardPicker
          ref="knowledgePickerRef"
          v-model="formModel.knowledgeIdsList"
          compact
          :icon="Database"
          :modal-title="$t('agents.configPanel.knowledge.selectTitle')"
          :options="knowledgeRelationOptions"
          :placeholder="$t('agents.configPanel.knowledge.placeholder')"
          :title="$t('agents.configPanel.knowledge.title')"
        />
        <div
          class="mt-2 flex items-center justify-between gap-3 rounded-card border border-border/70 bg-background px-2.5 py-2"
        >
          <div>
            <div class="text-xs font-semibold text-foreground">
              {{ $t('agents.configPanel.knowledge.recall') }}
            </div>
            <div class="text-xs leading-5 text-muted-foreground">
              {{ $t('agents.configPanel.knowledge.recallHint') }}
            </div>
          </div>
          <NSwitch v-model:value="formModel.enableRecall" />
        </div>
      </div>
    </section>

    <section v-if="showSkillSections" class="rounded-card py-1">
      <div
        class="flex items-center justify-between gap-2 rounded-card px-2.5 py-2 transition-colors hover:bg-muted/60"
      >
        <button
          class="flex min-w-0 flex-1 cursor-pointer items-center gap-2 text-left"
          type="button"
          @click="toggleGroup('skill-relation')"
        >
          <Wrench class="size-4 shrink-0 text-primary" />
          <span class="truncate text-sm font-semibold text-foreground">
            {{ $t('agents.configPanel.skills.title') }}
          </span>
          <span
            class="shrink-0 rounded bg-muted px-1.5 text-caption leading-[18px] text-muted-foreground"
          >
            {{ formModel.skillIdsList.length }}
          </span>
        </button>
        <div class="flex shrink-0 items-center gap-0.5">
          <button
            v-tippy="$t('agents.configPanel.skills.add')"
            class="flex cursor-pointer items-center rounded-control p-1 text-muted-foreground transition-colors hover:bg-primary/10 hover:text-primary" type="button" @click="skillPickerRef?.open()"><Plus class="size-3.5" /></button>
          <button
            class="cursor-pointer rounded p-1 text-muted-foreground transition-colors hover:text-foreground"
            type="button"
            @click="toggleGroup('skill-relation')"
          >
            <ChevronUp v-if="isExpanded('skill-relation')" class="size-3.5" />
            <ChevronDown v-else class="size-3.5" />
          </button>
        </div>
      </div>
      <div
        v-if="isExpanded('skill-relation')"
        class="border-t border-border/60 p-2.5"
      >
        <RelationCardPicker
          ref="skillPickerRef"
          v-model="formModel.skillIdsList"
          compact
          :icon="Wrench"
          :modal-title="$t('agents.configPanel.skills.selectTitle')"
          :options="skillRelationOptions"
          :placeholder="$t('agents.configPanel.skills.placeholder')"
          :title="$t('agents.configPanel.skills.title')"
        />
      </div>
    </section>

    <section v-if="showSkillSections" class="rounded-card py-1">
      <div
        class="flex items-center justify-between gap-2 rounded-card px-2.5 py-2 transition-colors hover:bg-muted/60"
      >
        <button
          class="flex min-w-0 flex-1 cursor-pointer items-center gap-2 text-left"
          type="button"
          @click="toggleGroup('mcp-relation')"
        >
          <PlugZap class="size-4 shrink-0 text-primary" />
          <span class="truncate text-sm font-semibold text-foreground">
            {{ $t('agents.configPanel.mcp.title') }}
          </span>
          <span
            class="shrink-0 rounded bg-muted px-1.5 text-caption leading-[18px] text-muted-foreground"
          >
            {{ formModel.mcpIdsList.length }}
          </span>
        </button>
        <div class="flex shrink-0 items-center gap-0.5">
          <button
            v-tippy="$t('agents.configPanel.mcp.add')"
            class="flex cursor-pointer items-center rounded-control p-1 text-muted-foreground transition-colors hover:bg-primary/10 hover:text-primary" type="button" @click="mcpPickerRef?.open()"><Plus class="size-3.5" /></button>
          <button
            class="cursor-pointer rounded p-1 text-muted-foreground transition-colors hover:text-foreground"
            type="button"
            @click="toggleGroup('mcp-relation')"
          >
            <ChevronUp v-if="isExpanded('mcp-relation')" class="size-3.5" />
            <ChevronDown v-else class="size-3.5" />
          </button>
        </div>
      </div>
      <div
        v-if="isExpanded('mcp-relation')"
        class="border-t border-border/60 p-2.5"
      >
        <RelationCardPicker
          ref="mcpPickerRef"
          v-model="formModel.mcpIdsList"
          compact
          :icon="PlugZap"
          :modal-title="$t('agents.configPanel.mcp.selectTitle')"
          :options="mcpRelationOptions"
          :placeholder="$t('agents.configPanel.mcp.placeholder')"
          :title="$t('agents.configPanel.mcp.title')"
        />
      </div>
    </section>

    <!-- 工作流挂载：自主模式下 Agent 可调用已绑定的工作流 -->
    <section v-if="showSkillSections" class="rounded-card py-1">
      <button
        class="flex w-full items-center justify-between rounded-card px-2.5 py-2 text-left transition-colors hover:bg-muted/60"
        type="button"
        @click="toggleGroup('workflow')"
      >
        <span
          class="inline-flex items-center gap-2 text-sm font-semibold text-foreground"
        >
          <Workflow class="size-4 text-primary" />
          {{ $t('agents.configPanel.workflow.title') }}
        </span>
        <ChevronUp
          v-if="isExpanded('workflow')"
          class="size-3.5 text-muted-foreground"
        />
        <ChevronDown v-else class="size-3.5 text-muted-foreground" />
      </button>
      <div
        v-if="isExpanded('workflow')"
        class="border-t border-border/60 p-2.5"
      >
        <p class="mb-2 text-xs leading-5 text-muted-foreground">
          {{ $t('agents.configPanel.workflow.hint') }}
        </p>
        <NSelect
          :options="workflowOptions"
          :value="workflowSelection"
          clearable
          multiple
          size="small"
          @update:value="updateWorkflows"
        />
      </div>
    </section>

    <!-- 上下文变量：会话级变量定义，运行时注入提示词 -->
    <section class="rounded-card py-1">
      <button
        class="flex w-full items-center justify-between rounded-card px-2.5 py-2 text-left transition-colors hover:bg-muted/60"
        type="button"
        @click="toggleGroup('variables')"
      >
        <span
          class="inline-flex items-center gap-2 text-sm font-semibold text-foreground"
        >
          <Variable class="size-4 text-primary" />
          {{ $t('agents.configPanel.variables.title') }}
        </span>
        <ChevronUp
          v-if="isExpanded('variables')"
          class="size-3.5 text-muted-foreground"
        />
        <ChevronDown v-else class="size-3.5 text-muted-foreground" />
      </button>
      <div
        v-if="isExpanded('variables')"
        class="space-y-2 border-t border-border/60 p-2.5"
      >
        <div class="text-xs leading-5 text-muted-foreground">
          {{ $t('agents.configPanel.variables.hint') }}
        </div>
        <NDynamicInput
          v-model:value="formModel.contextVariables"
          :on-create="() => ({ defaultValue: '', description: '', name: '' })"
        >
          <template #default="{ index }">
            <div class="w-full space-y-1.5">
              <NInput
                :placeholder="$t('agents.configPanel.variables.namePlaceholder')"
                :value="formModel.contextVariables[index]?.name"
                @update:value="
                  formModel.contextVariables[index].name = $event
                "
              />
              <NInput
                :placeholder="
                  $t('agents.configPanel.variables.descriptionPlaceholder')
                "
                :value="formModel.contextVariables[index]?.description"
                @update:value="
                  formModel.contextVariables[index].description = $event
                "
              />
              <NInput
                :placeholder="
                  $t('agents.configPanel.variables.defaultPlaceholder')
                "
                :value="formModel.contextVariables[index]?.defaultValue"
                @update:value="
                  formModel.contextVariables[index].defaultValue = $event
                "
              />
            </div>
          </template>
        </NDynamicInput>
      </div>
    </section>

    <!-- 数据库挂载 -->
    <section class="rounded-card py-1">
      <div
        class="flex items-center justify-between gap-2 rounded-card px-2.5 py-2 transition-colors hover:bg-muted/60"
      >
        <button
          class="flex min-w-0 flex-1 cursor-pointer items-center gap-2 text-left"
          type="button"
          @click="toggleGroup('datasource')"
        >
          <HardDrive class="size-4 shrink-0 text-primary" />
          <span class="truncate text-sm font-semibold text-foreground">
            {{ $t('agents.configPanel.datasource.title') }}
          </span>
          <span
            class="shrink-0 rounded bg-muted px-1.5 text-caption leading-[18px] text-muted-foreground"
          >
            {{ formModel.datasourceIdsList.length }}
          </span>
        </button>
        <div class="flex shrink-0 items-center gap-0.5">
          <button
            v-tippy="$t('agents.configPanel.datasource.add')"
            class="flex cursor-pointer items-center rounded-control p-1 text-muted-foreground transition-colors hover:bg-primary/10 hover:text-primary" type="button" @click="datasourcePickerRef?.open()"><Plus class="size-3.5" /></button>
          <button
            class="cursor-pointer rounded p-1 text-muted-foreground transition-colors hover:text-foreground"
            type="button"
            @click="toggleGroup('datasource')"
          >
            <ChevronUp v-if="isExpanded('datasource')" class="size-3.5" />
            <ChevronDown v-else class="size-3.5" />
          </button>
        </div>
      </div>
      <div
        v-if="isExpanded('datasource')"
        class="border-t border-border/60 p-2.5"
      >
        <RelationCardPicker
          ref="datasourcePickerRef"
          v-model="formModel.datasourceIdsList"
          compact
          :icon="HardDrive"
          :modal-title="$t('agents.configPanel.datasource.selectTitle')"
          :options="datasourceRelationOptions"
          :placeholder="$t('agents.configPanel.datasource.placeholder')"
          :title="$t('agents.configPanel.datasource.title')"
        />
      </div>
    </section>
  </div>
</template>
