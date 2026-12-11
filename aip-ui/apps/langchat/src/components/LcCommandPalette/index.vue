<script setup lang="ts">
import type { RouteRecordRaw } from 'vue-router';

import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRouter } from 'vue-router';

import { NModal } from 'naive-ui';

import { $t } from '#/locales';

import { agentApi } from '#/api/aigc/agent';
import { knowledgeApi } from '#/api/aigc/knowledge';
import { modelApi } from '#/api/aigc/model';

/**
 * 全局命令面板（S3 §4.1）：⌘K / Ctrl+K 呼出，可跳转任意页面与 Agent/知识库/模型实体。
 */
interface PaletteItem {
  group: string;
  path: string;
  title: string;
}

const router = useRouter();
const show = ref(false);
const query = ref('');
const activeIndex = ref(0);
const listRef = ref<HTMLElement>();

const entities = ref<PaletteItem[]>([]);
let entitiesLoaded = false;

// 页面项：来自路由表（排除隐藏与详情页）
const pages = computed<PaletteItem[]>(() => {
  const flat: PaletteItem[] = [];
  for (const route of router.getRoutes() as RouteRecordRaw[]) {
    const meta = (route as any).meta ?? {};
    if (meta.hideInMenu) continue;
    const titleKey = meta.title as string | undefined;
    if (!titleKey) continue;
    flat.push({
      group: $t('common.palette.groupPages'),
      path: route.path,
      title: titleKey.includes('.') ? $t(titleKey) : titleKey,
    });
  }
  return flat;
});

const results = computed(() => {
  const keyword = query.value.trim().toLowerCase();
  const all = [...pages.value, ...entities.value];
  if (!keyword) return all;
  return all.filter(
    (item) =>
      item.title.toLowerCase().includes(keyword) ||
      item.path.toLowerCase().includes(keyword),
  );
});

watch(results, () => {
  activeIndex.value = 0;
});

watch(show, async (open) => {
  if (open && !entitiesLoaded) {
    entitiesLoaded = true;
    const [agents, knowledges, models] = await Promise.all([
      agentApi.list().catch(() => []),
      knowledgeApi.list().catch(() => []),
      modelApi.list().catch(() => []),
    ]);
    entities.value = [
      ...(agents as any[]).map((item) => ({
        group: $t('common.palette.groupAgents'),
        path: `/agents/${item.id}/builder`,
        title: item.name ?? item.agentName ?? item.id,
      })),
      ...(knowledges as any[]).map((item) => ({
        group: $t('common.palette.groupKnowledges'),
        path: `/knowledge/docs?knowledgeId=${item.id}`,
        title: item.name ?? item.id,
      })),
      ...(models as any[]).map((item) => ({
        group: $t('common.palette.groupModels'),
        path: '/models',
        title: item.name ?? item.modelName ?? item.id,
      })),
    ];
  }
});

function openItem(item: PaletteItem) {
  show.value = false;
  query.value = '';
  router.push(item.path);
}

function onKeydown(event: KeyboardEvent) {
  if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault();
    show.value = !show.value;
    return;
  }
  if (!show.value) return;
  if (event.key === 'Escape') {
    show.value = false;
  } else if (event.key === 'ArrowDown') {
    event.preventDefault();
    activeIndex.value = Math.min(activeIndex.value + 1, results.value.length - 1);
  } else if (event.key === 'ArrowUp') {
    event.preventDefault();
    activeIndex.value = Math.max(activeIndex.value - 1, 0);
  } else if (event.key === 'Enter') {
    const item = results.value[activeIndex.value];
    if (item) openItem(item);
  }
}

onMounted(() => {
  document.addEventListener('keydown', onKeydown);
});
onBeforeUnmount(() => {
  document.removeEventListener('keydown', onKeydown);
});
</script>

<template>
  <NModal
    v-model:show="show"
    :auto-focus="false"
    class="w-[560px]"
    transform-origin="center"
  >
    <div
      class="overflow-hidden rounded-sheet border border-border bg-popover shadow-3"
    >
      <input
        v-model="query"
        :placeholder="$t('common.palette.placeholder')"
        autofocus
        class="h-12 w-full border-b border-border bg-transparent px-4 text-body outline-none placeholder:text-muted-foreground"
        type="text"
      />
      <div ref="listRef" class="max-h-[360px] overflow-y-auto p-1.5">
        <div
          v-for="item of results"
          :key="`${item.group}-${item.path}-${item.title}`"
          :class="[
            'flex cursor-pointer items-center justify-between gap-2 rounded-control px-3 py-2',
            results[activeIndex] === item ? 'bg-accent' : '',
          ]"
          @click="openItem(item)"
          @mousemove="activeIndex = results.indexOf(item)"
        >
          <span class="truncate text-body text-foreground">{{ item.title }}</span>
          <span class="shrink-0 text-caption text-muted-foreground">
            {{ item.group }}
          </span>
        </div>
        <div
          v-if="results.length === 0"
          class="px-3 py-8 text-center text-body text-muted-foreground"
        >
          {{ $t('common.palette.empty') }}
        </div>
      </div>
      <div
        class="flex items-center gap-3 border-t border-border px-4 py-2 text-caption text-muted-foreground"
      >
        <span>↑↓ {{ $t('common.palette.navigate') }}</span>
        <span>⏎ {{ $t('common.palette.open') }}</span>
        <span>Esc {{ $t('common.palette.close') }}</span>
      </div>
    </div>
  </NModal>
</template>
