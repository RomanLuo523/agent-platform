import type { AigcModel } from '#/api/aigc/model';
import type { LabelOption } from '#/views/shared/aigc/options';

import { computed, ref } from 'vue';

import { $t } from '@vben/locales';

import { knowledgeApi } from '#/api/aigc/knowledge';
import { mcpApi } from '#/api/aigc/mcp';
import { modelApi } from '#/api/aigc/model';
import { skillApi } from '#/api/aigc/skill';
import { vectorStoreApi } from '#/api/aigc/vector-store';

/**
 * SWR 请求缓存（S6 §6）：TTL 30s 内直接复用结果，进行中请求自动去重；
 * 失败不缓存。高频读下拉数据（模型/知识库等）跨页面复用，避免重复请求。
 */
const LOOKUP_CACHE_TTL = 30_000;
const lookupCache = new Map<string, { at: number; value: Promise<unknown> }>();

function swr<T>(key: string, fetcher: () => Promise<T>): Promise<T> {
  const hit = lookupCache.get(key);
  if (hit && Date.now() - hit.at < LOOKUP_CACHE_TTL) {
    return hit.value as Promise<T>;
  }
  const value = fetcher();
  lookupCache.set(key, { at: Date.now(), value });
  value.catch(() => lookupCache.delete(key));
  return value;
}

interface LookupOptions {
  knowledges?: boolean;
  mcps?: boolean;
  models?: boolean;
  skills?: boolean;
  vectorStores?: boolean;
}

function toOption(value: number | string, label: string): LabelOption {
  return {
    label,
    value,
  };
}

/**
 * AIGC 关联下拉数据。原始数据与展示 label 分离存储，
 * label 在 computed 中按当前语言生成，语言切换时实时更新。
 */
export function useAigcLookups(options: LookupOptions = {}) {
  const models = ref<AigcModel[]>([]);
  const vectorStores = ref<Awaited<ReturnType<typeof vectorStoreApi.list>>>([]);
  const knowledges = ref<Awaited<ReturnType<typeof knowledgeApi.list>>>([]);
  const mcps = ref<Awaited<ReturnType<typeof mcpApi.list>>>([]);
  const skills = ref<Awaited<ReturnType<typeof skillApi.list>>>([]);

  async function loadLookups() {
    const tasks: Promise<void>[] = [];

    if (options.models) {
      tasks.push(
        swr('aigc:models', () => modelApi.list()).then((items) => {
          models.value = items;
        }),
      );
    }

    if (options.vectorStores) {
      tasks.push(
        swr('aigc:vector-stores', () => vectorStoreApi.list()).then((items) => {
          vectorStores.value = items;
        }),
      );
    }

    if (options.knowledges) {
      tasks.push(
        swr('aigc:knowledges', () => knowledgeApi.list()).then((items) => {
          knowledges.value = items;
        }),
      );
    }

    if (options.mcps) {
      tasks.push(
        swr('aigc:mcps', () => mcpApi.list()).then((items) => {
          mcps.value = items;
        }),
      );
    }

    if (options.skills) {
      tasks.push(
        swr('aigc:skills', () => skillApi.list()).then((items) => {
          skills.value = items;
        }),
      );
    }

    await Promise.all(tasks);
  }

  const modelOptions = computed<LabelOption[]>(() =>
    models.value.map((item) =>
      toOption(
        item.id ?? '',
        `${item.name || item.model || $t('models.card.unnamed')} · ${item.provider || 'UNKNOWN'}`,
      ),
    ),
  );

  const vectorStoreOptions = computed<LabelOption[]>(() =>
    vectorStores.value.map((item) =>
      toOption(
        item.id ?? '',
        `${item.name || $t('vectorStores.card.unnamed')} · ${item.provider || 'UNKNOWN'}`,
      ),
    ),
  );

  const knowledgeOptions = computed<LabelOption[]>(() =>
    knowledges.value.map((item) =>
      toOption(item.id ?? '', item.name || $t('knowledge.card.unnamed')),
    ),
  );

  const mcpOptions = computed<LabelOption[]>(() =>
    mcps.value.map((item) =>
      toOption(item.id ?? '', item.name || $t('mcp.card.unnamed')),
    ),
  );

  const skillOptions = computed<LabelOption[]>(() =>
    skills.value.map((item) =>
      toOption(
        item.id ?? '',
        item.title || item.name || $t('skills.empty.unnamed'),
      ),
    ),
  );

  return {
    lookups: computed(() => ({
      knowledges: knowledgeOptions.value,
      mcps: mcpOptions.value,
      modelEntities: models.value,
      models: modelOptions.value,
      skills: skillOptions.value,
      vectorStoreEntities: vectorStores.value,
      vectorStores: vectorStoreOptions.value,
    })),
    loadLookups,
  };
}
