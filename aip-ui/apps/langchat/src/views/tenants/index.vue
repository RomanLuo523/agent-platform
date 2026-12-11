<script lang="ts" setup>
import type { AigcTenant } from '#/api/auth/tenant';

import { computed, onMounted, ref } from 'vue';

import { Page } from '@vben/common-ui';
import { Building2, Plus } from '@vben/icons';
import { $t } from '@vben/locales';

import {
  NButton,
  NCheckbox,
  NInput,
  NModal,
  NPopconfirm,
  NTag,
} from 'naive-ui';

import { dialog, message } from '#/adapter/naive';
import { tenantApi } from '#/api/auth/tenant';
import LcEmptyState from '#/components/LcEmptyState/index.vue';
import LcListSkeleton from '#/components/LcListSkeleton/index.vue';
import LcPageHeading from '#/components/LcPageHeading/index.vue';
import LcSearchInput from '#/components/LcSearchInput/index.vue';

const loading = ref(false);
const items = ref<AigcTenant[]>([]);
const keyword = ref('');
const showEdit = ref(false);
const editing = ref<AigcTenant | null>(null);
const editForm = ref({ id: '', name: '', remark: '' });

// 批量删除的勾选项（卡片网格无表格 selection 列，用卡片内 checkbox 承载）
const selection = ref<string[]>([]);

function toggleSelection(id?: string) {
  if (!id || id === 'default') return;
  selection.value = selection.value.includes(id)
    ? selection.value.filter((value) => value !== id)
    : [...selection.value, id];
}

const filteredItems = computed(() => {
  const query = keyword.value.trim().toLowerCase();
  if (!query) return items.value;
  return items.value.filter((item) =>
    [item.id, item.name].some((v) =>
      String(v ?? '')
        .toLowerCase()
        .includes(query),
    ),
  );
});

async function loadList() {
  loading.value = true;
  try {
    items.value = await tenantApi.list();
  } finally {
    loading.value = false;
  }
}

function openCreate() {
  editing.value = null;
  editForm.value = { id: '', name: '', remark: '' };
  showEdit.value = true;
}

function openEdit(item: AigcTenant) {
  editing.value = item;
  editForm.value = {
    id: item.id ?? '',
    name: item.name ?? '',
    remark: item.remark ?? '',
  };
  showEdit.value = true;
}

async function handleBatchDelete() {
  for (const id of selection.value) {
    if (id !== 'default') {
      await tenantApi.remove(id);
    }
  }
  selection.value = [];
  message.success($t('common.actions.delete'));
  await loadList();
}

async function handleSave() {
  if (!editForm.value.id.trim() || !editForm.value.name.trim()) {
    message.warning($t('tenants.messages.required'));
    return;
  }
  if (editing.value?.id) {
    await tenantApi.update(editing.value.id, {
      name: editForm.value.name.trim(),
      remark: editForm.value.remark,
    });
  } else {
    await tenantApi.create({
      id: editForm.value.id.trim(),
      name: editForm.value.name.trim(),
      remark: editForm.value.remark,
    });
  }
  message.success($t('common.actions.save'));
  showEdit.value = false;
  await loadList();
}

function handleDelete(item: AigcTenant) {
  const tenantId = item.id;
  if (!tenantId || tenantId === 'default') return;
  dialog.warning({
    closable: false,
    content: $t('tenants.messages.deleteConfirm', { id: tenantId }),
    negativeText: $t('common.actions.cancel'),
    positiveText: $t('common.actions.confirmDelete'),
    title: $t('tenants.messages.deleteTitle'),
    onPositiveClick: async () => {
      await tenantApi.remove(tenantId);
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
          :icon="Building2"
          :subtitle="$t('tenants.list.description')"
          :title="$t('tenants.list.title')"
          tone="muted"
        />
        <div class="flex items-center gap-2">
          <template v-if="selection.length > 0">
            <span class="text-xs text-muted-foreground">{{
              $t('common.batch.selected', { count: selection.length })
            }}</span>
            <NPopconfirm @positive-click="handleBatchDelete">
              <template #trigger>
                <NButton size="small" type="error">
                  {{ $t('common.batch.delete') }}
                </NButton>
              </template>
              {{
                $t('common.batch.deleteConfirm', { count: selection.length })
              }}
            </NPopconfirm>
          </template>
          <LcSearchInput
            v-model:value="keyword"
            :placeholder="$t('tenants.list.searchPlaceholder')"
            size="small"
            style="width: 14rem"
          />
          <NButton type="primary" @click="openCreate">
            <template #icon><Plus class="size-4" /></template>
            {{ $t('tenants.list.create') }}
          </NButton>
        </div>
      </div>

      <!-- S2 §3.3：首屏骨架（卡片形状）替代 NSpin；空态改 LcEmptyState + 新建入口 -->
      <LcListSkeleton v-if="loading" card :rows="6" />
      <LcEmptyState
        v-else-if="filteredItems.length === 0"
        :description="$t('tenants.list.empty')"
      >
        <NButton type="primary" @click="openCreate">
          <template #icon><Plus class="size-4" /></template>
          {{ $t('tenants.list.create') }}
        </NButton>
      </LcEmptyState>
      <div v-else class="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-3">
        <div
          v-for="item in filteredItems"
          :key="item.id"
          class="flex cursor-pointer flex-col gap-2 rounded-card border bg-card p-4 transition hover:border-primary/50"
          :class="
            item.id && selection.includes(item.id)
              ? 'border-primary/60'
              : 'border-border'
          "
          @click="openEdit(item)"
        >
          <div class="flex items-center justify-between gap-2">
            <div class="flex min-w-0 items-center gap-2">
              <NCheckbox
                v-if="item.id && item.id !== 'default'"
                :checked="item.id ? selection.includes(item.id) : false"
                size="small"
                @click.stop
                @update:checked="() => toggleSelection(item.id)"
              />
              <span class="truncate font-mono font-medium text-foreground">{{
                item.id
              }}</span>
            </div>
            <NTag
              :bordered="false"
              round
              size="small"
              :type="item.status === 1 ? 'success' : 'default'"
            >
              {{
                item.status === 1
                  ? $t('common.status.enabled')
                  : $t('common.status.disabled')
              }}
            </NTag>
          </div>
          <div class="text-xs text-muted-foreground">{{ item.name }}</div>
          <div class="mt-auto flex justify-end gap-1 pt-1" @click.stop>
            <NButton size="tiny" quaternary @click="openEdit(item)">
              {{ $t('common.actions.edit') }}
            </NButton>
            <NButton
              v-if="item.id !== 'default'"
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

      <NModal
        v-model:show="showEdit"
        preset="card"
        :title="
          editing
            ? $t('tenants.form.editTitle')
            : $t('tenants.form.createTitle')
        "
        :style="{ width: '520px' }"
      >
        <div class="flex flex-col gap-3">
          <div>
            <div class="mb-1 text-xs text-muted-foreground">
              {{ $t('tenants.form.tenantId') }}
            </div>
            <NInput
              v-model:value="editForm.id"
              :disabled="!!editing"
              :maxlength="50"
              :placeholder="$t('tenants.form.idPlaceholder')"
            />
          </div>
          <div>
            <div class="mb-1 text-xs text-muted-foreground">
              {{ $t('tenants.form.name') }}
            </div>
            <NInput v-model:value="editForm.name" :maxlength="128" />
          </div>
          <div>
            <div class="mb-1 text-xs text-muted-foreground">
              {{ $t('tenants.form.remark') }}
            </div>
            <NInput
              v-model:value="editForm.remark"
              type="textarea"
              :autosize="{ minRows: 2, maxRows: 4 }"
            />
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
