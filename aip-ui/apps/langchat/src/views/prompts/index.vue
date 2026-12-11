<script lang="ts" setup>
import type { AigcPrompt } from '#/api/aigc/prompt';

import { computed, onMounted, ref } from 'vue';

import { Page } from '@vben/common-ui';
import { MessageSquareText, Plus, Sparkles } from '@vben/icons';
import { $t } from '@vben/locales';

import { NButton, NInput, NModal } from 'naive-ui';

import { dialog, message } from '#/adapter/naive';
import { optimizePromptApi, promptApi } from '#/api/aigc/prompt';
import LcEmptyState from '#/components/LcEmptyState/index.vue';
import LcListSkeleton from '#/components/LcListSkeleton/index.vue';
import LcPageHeading from '#/components/LcPageHeading/index.vue';
import LcSearchInput from '#/components/LcSearchInput/index.vue';

const loading = ref(false);
const items = ref<AigcPrompt[]>([]);
const keyword = ref('');

const showEdit = ref(false);
const editingId = ref<string | null>(null);
const editForm = ref({ content: '', description: '', name: '' });
const optimizing = ref(false);

const filteredItems = computed(() => {
  const query = keyword.value.trim().toLowerCase();
  if (!query) {
    return items.value;
  }
  return items.value.filter((item) =>
    [item.content, item.description, item.name]
      .map((v) => String(v ?? '').toLowerCase())
      .some((v) => v.includes(query)),
  );
});

async function loadList() {
  loading.value = true;
  try {
    items.value = await promptApi.list();
  } finally {
    loading.value = false;
  }
}

function openCreate() {
  editingId.value = null;
  editForm.value = { content: '', description: '', name: '' };
  showEdit.value = true;
}

function openEdit(item: AigcPrompt) {
  editingId.value = item.id ?? null;
  editForm.value = {
    content: String(item.content || ''),
    description: String(item.description || ''),
    name: String(item.name || ''),
  };
  showEdit.value = true;
}

/** LLM 优化当前编辑中的提示词，结果回填（可继续修改后保存）。 */
async function handleOptimize() {
  if (!editForm.value.content.trim()) {
    message.warning($t('prompts.messages.contentRequired'));
    return;
  }
  optimizing.value = true;
  try {
    const result = await optimizePromptApi({ prompt: editForm.value.content });
    editForm.value.content = result.optimized;
    message.success(
      $t('prompts.messages.optimized', { model: result.modelName }),
    );
  } finally {
    optimizing.value = false;
  }
}

async function handleSave() {
  if (!editForm.value.name.trim()) {
    message.warning($t('prompts.messages.nameRequired'));
    return;
  }
  if (!editForm.value.content.trim()) {
    message.warning($t('prompts.messages.contentRequired'));
    return;
  }
  const payload = {
    content: editForm.value.content,
    description: editForm.value.description.trim(),
    name: editForm.value.name.trim(),
  };
  if (editingId.value) {
    await promptApi.update(editingId.value, payload);
  } else {
    await promptApi.create(payload);
  }
  message.success($t('common.actions.save'));
  showEdit.value = false;
  await loadList();
}

function handleDelete(item: AigcPrompt) {
  if (!item.id) return;
  dialog.warning({
    closable: false,
    content: $t('prompts.messages.deleteConfirm', { name: item.name }),
    negativeText: $t('common.actions.cancel'),
    positiveText: $t('common.actions.confirmDelete'),
    title: $t('prompts.messages.deleteTitle'),
    onPositiveClick: async () => {
      await promptApi.remove(item.id as string);
      message.success($t('common.actions.delete'));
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
          :icon="MessageSquareText"
          :subtitle="$t('prompts.list.description')"
          :title="$t('prompts.list.title')"
          tone="primary"
        />
        <div class="flex items-center gap-2">
          <LcSearchInput
            v-model:value="keyword"
            :placeholder="$t('prompts.list.searchPlaceholder')"
            class="w-56"
          />
          <NButton type="primary" @click="openCreate">
            <template #icon><Plus class="size-4" /></template>
            {{ $t('prompts.list.create') }}
          </NButton>
        </div>
      </div>

      <LcListSkeleton v-if="loading" :card="true" :rows="6" />
      <LcEmptyState
        v-else-if="filteredItems.length === 0"
        :title="$t('common.empty.noData')"
        :description="$t('prompts.list.empty')"
      >
        <NButton type="primary" size="small" @click="openCreate">
          {{ $t('prompts.list.create') }}
        </NButton>
      </LcEmptyState>
      <div v-else class="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-3">
        <div
          v-for="item in filteredItems"
          :key="item.id"
          class="flex cursor-pointer flex-col gap-2 rounded-card border border-border bg-card p-4 transition hover:border-primary/50 hover:shadow-md"
          @click="openEdit(item)"
        >
          <div class="flex items-center justify-between gap-2">
            <span class="truncate font-medium text-foreground">{{
              item.name
            }}</span>
            <NButton
              circle
              quaternary
              size="small"
              type="error"
              @click.stop="handleDelete(item)"
            >
              {{ $t('common.actions.delete') }}
            </NButton>
          </div>
          <div v-if="item.description" class="text-xs text-muted-foreground">
            {{ item.description }}
          </div>
          <div
            class="line-clamp-4 min-h-16 rounded-control bg-muted/40 px-2.5 py-2 text-xs leading-5 text-muted-foreground"
          >
            {{ item.content }}
          </div>
        </div>
      </div>

      <!-- 新建/编辑：对齐 Coze 提示词页 —— 大编辑区固定高度，AI 优化置右上 -->
      <NModal
        v-model:show="showEdit"
        preset="card"
        :title="
          editingId
            ? $t('prompts.form.editTitle')
            : $t('prompts.form.createTitle')
        "
        :style="{ width: '860px' }"
      >
        <div class="flex flex-col gap-4">
          <div class="grid grid-cols-2 gap-4">
            <div>
              <div class="mb-1.5 text-xs font-medium text-muted-foreground">
                {{ $t('prompts.form.name') }}
                <span class="ml-1 text-destructive">*</span>
              </div>
              <NInput
                v-model:value="editForm.name"
                :maxlength="128"
                :placeholder="$t('prompts.form.namePlaceholder')"
                show-count
              />
            </div>
            <div>
              <div class="mb-1.5 text-xs font-medium text-muted-foreground">
                {{ $t('prompts.form.description') }}
              </div>
              <NInput
                v-model:value="editForm.description"
                :maxlength="256"
                :placeholder="$t('prompts.form.descriptionPlaceholder')"
              />
            </div>
          </div>
          <div>
            <div class="mb-1.5 flex items-center justify-between">
              <span class="text-xs font-medium text-muted-foreground">
                {{ $t('prompts.form.content') }}
                <span class="ml-1 text-destructive">*</span>
              </span>
              <NButton
                :loading="optimizing"
                quaternary
                size="tiny"
                type="primary"
                @click="handleOptimize"
              >
                <template #icon><Sparkles class="size-3.5" /></template>
                {{ $t('prompts.form.optimize') }}
              </NButton>
            </div>
            <NInput
              v-model:value="editForm.content"
              :placeholder="$t('prompts.form.contentPlaceholder')"
              :style="{ height: '380px' }"
              type="textarea"
            />
            <div class="mt-1 text-right text-xs text-muted-foreground">
              {{
                $t('prompts.form.charCount', { count: editForm.content.length })
              }}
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
    </div>
  </Page>
</template>
