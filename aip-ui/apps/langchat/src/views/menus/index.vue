<script setup lang="ts">
import type { VxeGridPropTypes } from '#/adapter/vxe-table';
import type { AigcMenu, AigcMenuTreeNode } from '#/api/auth/menu';

import { computed, ref, watch } from 'vue';

import { Page } from '@vben/common-ui';
import { ListTree, SquarePen, Trash2 } from '@vben/icons';
import { $t } from '@vben/locales';

import { NButton, NPopconfirm, NSelect, NTag } from 'naive-ui';

import { dialog, message } from '#/adapter/naive';
import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { menuApi } from '#/api/auth/menu';
import LcEmptyState from '#/components/LcEmptyState/index.vue';
import LcPageHeading from '#/components/LcPageHeading/index.vue';
import LcSearchInput from '#/components/LcSearchInput/index.vue';
import { formatRelativeTime } from '#/views/shared/aigc/time';
import ManageCard from '#/views/shared/auth/manage-card.vue';
import { filterMenuTree } from '#/views/shared/auth/menu-tree';
import {
  findAuthOptionLabel,
  menuTypeOptions,
} from '#/views/shared/auth/options';

import MenuEdit from './edit.vue';

const saving = ref(false);
const showEdit = ref(false);
const currentItem = ref<null | Partial<AigcMenu>>(null);
const allMenus = ref<AigcMenuTreeNode[]>([]);

// 批量删除的勾选行（vxe checkbox 同步，见 gridEvents）
const selection = ref<AigcMenuTreeNode[]>([]);

function syncSelection() {
  selection.value = ((gridApi.grid as any)?.getCheckboxRecords?.() ??
    []) as AigcMenuTreeNode[];
}

// 搜索条件：draft 为输入框草稿值，applied 为已生效值（工具栏刷新时沿用生效值）
const draftKeyword = ref('');
const draftType = ref<null | string>(null);
const appliedKeyword = ref('');
const appliedType = ref<null | string>(null);

function handleSearch() {
  appliedKeyword.value = draftKeyword.value.trim();
  appliedType.value = draftType.value;
  gridApi.reload();
}

function handleReset() {
  draftKeyword.value = '';
  draftType.value = null;
  appliedKeyword.value = '';
  appliedType.value = null;
  gridApi.reload();
}

async function queryMenus(_params: {
  page?: { currentPage: number; pageSize: number };
}) {
  const [filtered, tree] = await Promise.all([
    menuApi.listTree({
      keyword: appliedKeyword.value.trim() || undefined,
      type: appliedType.value || undefined,
    }),
    menuApi.listTree(),
  ]);
  allMenus.value = tree;
  return {
    items: filtered,
    total: filtered.length,
  };
}

const gridColumns = computed<VxeGridPropTypes.Columns<AigcMenuTreeNode>>(() => [
  { type: 'checkbox', width: 44 },
  {
    field: 'name',
    treeNode: true,
    title: $t('menus.columns.name'),
    minWidth: 220,
  },
  {
    field: 'type',
    title: $t('menus.columns.type'),
    width: 100,
    formatter: ({ cellValue }: { cellValue: number | string }) =>
      findAuthOptionLabel(menuTypeOptions(), cellValue),
  },
  {
    field: 'path',
    title: $t('menus.columns.path'),
    minWidth: 180,
  },
  {
    field: 'perms',
    title: $t('menus.columns.perms'),
    minWidth: 180,
  },
  {
    field: 'component',
    title: $t('menus.columns.component'),
    minWidth: 180,
  },
  {
    field: 'orderNo',
    title: $t('menus.columns.orderNo'),
    width: 80,
  },
  {
    field: 'isShow',
    title: $t('menus.columns.isShow'),
    width: 80,
    slots: { default: 'showColumn' },
  },
  {
    field: 'isKeepalive',
    title: $t('menus.columns.isKeepalive'),
    width: 80,
    slots: { default: 'keepaliveColumn' },
  },
  {
    field: 'isDisabled',
    title: $t('menus.columns.isDisabled'),
    width: 80,
    slots: { default: 'disabledColumn' },
  },
  {
    field: 'updateTime',
    title: $t('menus.columns.updateTime'),
    minWidth: 180,
    formatter: ({ cellValue }: { cellValue: number }) =>
      cellValue ? formatRelativeTime(cellValue) : '--',
  },
  {
    field: 'actions',
    fixed: 'right',
    slots: { default: 'actionColumn' },
    title: $t('common.labels.actions'),
    width: 110,
  },
]);

const [Grid, gridApi] = useVbenVxeGrid<AigcMenuTreeNode>({
  gridEvents: {
    checkboxAll: syncSelection,
    checkboxChange: syncSelection,
  },
  gridOptions: {
    checkboxConfig: {
      highlight: true,
    },
    columns: gridColumns.value,
    height: 'auto',
    pagerConfig: {
      enabled: false,
    } as any,
    proxyConfig: {
      ajax: {
        query: queryMenus,
      },
    },
    rowConfig: {
      keyField: 'id',
    },
    toolbarConfig: {
      refresh: true,
      zoom: true,
    },
    treeConfig: {
      transform: false,
    },
  },
  tableTitle: $t('menus.list.tableTitle'),
});

watch(
  gridColumns,
  (columns) => {
    gridApi.setGridOptions({ columns });
  },
  { immediate: true },
);

watch(
  () => $t('menus.list.tableTitle'),
  (value) => {
    gridApi.setState({ tableTitle: value });
  },
  { immediate: true },
);

function openCreate() {
  currentItem.value = null;
  showEdit.value = true;
}

function openEdit(item: AigcMenu) {
  currentItem.value = item;
  showEdit.value = true;
}

async function handleDelete(item: AigcMenu) {
  if (!item.id) {
    return;
  }
  const menuId = item.id;
  dialog.warning({
    closable: false,
    content: $t('common.messages.deleteConfirmContent', {
      name: item.name || $t('menus.card.unnamed'),
    }),
    negativeText: $t('common.actions.cancel'),
    positiveText: $t('common.actions.confirmDelete'),
    title: $t('menus.messages.deleteTitle'),
    onPositiveClick: async () => {
      await menuApi.remove(menuId);
      message.success($t('menus.messages.deleted'));
      await gridApi.reload();
    },
  });
}

async function handleBatchDelete() {
  const ids = selection.value
    .map((item) => item.id)
    .filter(Boolean) as string[];
  for (const id of ids) {
    await menuApi.remove(id);
  }
  selection.value = [];
  gridApi.grid?.clearCheckboxRow();
  message.success($t('menus.messages.deleted'));
  await gridApi.reload();
}

async function handleSave(payload: Partial<AigcMenu>) {
  saving.value = true;
  try {
    if (currentItem.value?.id) {
      await menuApi.update(currentItem.value.id, payload);
      message.success($t('menus.messages.updated'));
    } else {
      await menuApi.create(payload);
      message.success($t('menus.messages.created'));
    }
    showEdit.value = false;
    await gridApi.reload();
  } finally {
    saving.value = false;
  }
}
</script>

<template>
  <Page>
    <div class="flex h-full min-h-0 flex-col gap-2">
      <LcPageHeading
        :icon="ListTree"
        :title="$t('menus.list.title')"
        tone="muted"
      />
      <ManageCard class="min-h-0 flex-1">
        <template #search>
          <div class="flex items-center gap-2">
            <span class="shrink-0 text-sm text-muted-foreground">{{
              $t('common.labels.keyword')
            }}</span>
            <!-- S2 §3.3：LcSearchInput 内置防抖+清空；两段式搜索保留，生效值仍由 appliedKeyword 消费 -->
            <LcSearchInput
              v-model:value="draftKeyword"
              :placeholder="$t('menus.list.keywordPlaceholder')"
              style="width: 240px"
              @keyup.enter="handleSearch"
            />
          </div>
          <div class="flex items-center gap-2">
            <span class="shrink-0 text-sm text-muted-foreground">{{
              $t('menus.form.type')
            }}</span>
            <NSelect
              v-model:value="draftType"
              :options="menuTypeOptions()"
              clearable
              :placeholder="$t('menus.list.typePlaceholder')"
              style="width: 180px"
            />
          </div>
          <div class="ml-auto flex items-center gap-2">
            <NButton @click="handleReset">{{
              $t('common.actions.reset')
            }}</NButton>
            <NButton type="primary" @click="handleSearch">
              {{ $t('common.actions.search') }}
            </NButton>
          </div>
        </template>

        <Grid class="min-h-0 flex-1" grid-class="px-4 pb-4 pt-3">
          <template #toolbar-tools>
            <div
              v-if="selection.length > 0"
              class="mr-2 flex items-center gap-2"
            >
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
            </div>
            <NButton type="primary" @click="openCreate">
              {{ $t('menus.actions.create') }}
            </NButton>
          </template>

          <template #empty>
            <LcEmptyState :title="$t('common.empty.noData')">
              <NButton type="primary" @click="openCreate">
                {{ $t('menus.actions.create') }}
              </NButton>
            </LcEmptyState>
          </template>

          <template #showColumn="{ row }">
            <NTag
              :bordered="false"
              :type="row.isShow === false ? 'warning' : 'success'"
              round
              size="small"
            >
              {{
                row.isShow === false
                  ? $t('menus.list.hide')
                  : $t('menus.list.show')
              }}
            </NTag>
          </template>

          <template #keepaliveColumn="{ row }">
            <NTag
              :bordered="false"
              :type="row.isKeepalive ? 'primary' : 'default'"
              round
              size="small"
            >
              {{
                row.isKeepalive
                  ? $t('common.status.yes')
                  : $t('common.status.no')
              }}
            </NTag>
          </template>

          <template #disabledColumn="{ row }">
            <NTag
              :bordered="false"
              :type="row.isDisabled ? 'error' : 'success'"
              round
              size="small"
            >
              {{
                row.isDisabled
                  ? $t('common.status.yes')
                  : $t('common.status.no')
              }}
            </NTag>
          </template>

          <template #actionColumn="{ row }">
            <div class="flex items-center justify-center gap-1">
              <NButton
                v-tippy="$t('menus.list.editMenu')"
                circle
                quaternary
                size="small"
                type="primary"
                @click="openEdit(row)"
              >
                <template #icon>
                  <SquarePen class="size-4" />
                </template>
              </NButton>
              <NButton
                v-tippy="$t('menus.list.deleteMenu')"
                circle
                quaternary
                size="small"
                type="error"
                @click="handleDelete(row)"
              >
                <template #icon>
                  <Trash2 class="size-4" />
                </template>
              </NButton>
            </div>
          </template>
        </Grid>
      </ManageCard>
    </div>

    <MenuEdit
      v-model:show="showEdit"
      :menu-tree="filterMenuTree(allMenus, currentItem?.id)"
      :model-value="currentItem"
      :saving="saving"
      @save="handleSave"
    />
  </Page>
</template>
