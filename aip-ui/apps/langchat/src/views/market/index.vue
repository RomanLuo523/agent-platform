<script lang="ts" setup>
import type { AigcAgent } from '#/api/aigc/agent';

import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';

import { Page } from '@vben/common-ui';
import { ArrowRight, Bot, Search, Store } from '@vben/icons';
import { $t } from '@vben/locales';

import { message } from '#/adapter/naive';
import { agentApi } from '#/api/aigc/agent';
import LcListSkeleton from '#/components/LcListSkeleton/index.vue';
import LcPageHeading from '#/components/LcPageHeading/index.vue';
import LcSearchInput from '#/components/LcSearchInput/index.vue';
import { useAigcLookups } from '#/views/shared/aigc/lookups';

import MarketCard from './card.vue';

const { loadLookups, lookups } = useAigcLookups({
  knowledges: true,
  models: true,
  skills: true,
});

const router = useRouter();
const loading = ref(false);
const keyword = ref('');
const items = ref<AigcAgent[]>([]);

const publishedAgents = computed(() =>
  items.value.filter(
    (item) => String(item.status || '').toUpperCase() === 'PUBLISHED',
  ),
);

const filteredPublishedAgents = computed(() => {
  const query = keyword.value.trim().toLowerCase();
  if (!query) {
    return publishedAgents.value;
  }
  return publishedAgents.value.filter((item) =>
    [item.agentName, item.description, item.tags]
      .map((value) => String(value ?? '').toLowerCase())
      .some((value) => value.includes(query)),
  );
});

async function loadList() {
  loading.value = true;
  try {
    items.value = await agentApi.list();
  } finally {
    loading.value = false;
  }
}

function openRoute(path: string) {
  void router.push(path);
}

function enterMarketAgent(item: AigcAgent) {
  const id = String(item.id || '');
  if (!id) {
    message.error($t('market.missingId'));
    return;
  }
  void router.push(`/market/${id}/chat`);
}

async function initializePage() {
  await Promise.all([loadLookups(), loadList()]);
}

onMounted(() => {
  void initializePage();
});
</script>

<template>
  <Page>
    <div class="market-page flex flex-col gap-4">
      <section
        class="market-hero relative overflow-hidden rounded-card border border-border bg-card"
      >
        <div class="market-grid pointer-events-none absolute inset-0"></div>
        <div
          class="market-glow pointer-events-none absolute -right-20 -top-28 size-80 rounded-full"
        ></div>

        <div
          class="relative flex flex-col gap-5 px-5 py-5 sm:px-6 lg:flex-row lg:items-center lg:justify-between"
        >
          <div class="min-w-0">
            <LcPageHeading
              :icon="Store"
              :title="$t('market.title')"
              tone="amber"
            />
            <p class="mt-1.5 max-w-3xl text-sm leading-6 text-muted-foreground">
              {{ $t('market.description') }}
            </p>
            <div
              class="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1 text-caption text-muted-foreground"
            >
              <span>{{
                $t('market.publishedCount', {
                  count: publishedAgents.length,
                })
              }}</span>
            </div>
          </div>

          <div class="flex shrink-0 flex-wrap items-center gap-2">
            <button
              class="inline-flex h-9 cursor-pointer items-center gap-1.5 rounded-card bg-primary px-3 text-xs font-medium text-primary-foreground transition-opacity hover:opacity-90"
              type="button"
              @click="openRoute('/about')"
            >
              {{ $t('market.aboutProject') }}
              <ArrowRight class="size-3.5" />
            </button>
          </div>
        </div>
      </section>

      <section
        class="rounded-card border border-border bg-card px-4 py-4 sm:px-5"
      >
        <div
          class="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between"
        >
          <div>
            <div class="flex items-center gap-2">
              <h2 class="text-base font-semibold text-foreground">
                {{ $t('market.plazaTitle') }}
              </h2>
              <span
                class="rounded-control bg-muted px-2 py-0.5 text-caption font-medium text-muted-foreground"
              >
                {{ $t('market.plazaCount', { count: publishedAgents.length }) }}
              </span>
            </div>
            <p class="mt-1 text-xs text-muted-foreground">
              {{ $t('market.plazaDescription') }}
            </p>
          </div>

          <LcSearchInput
            v-model:value="keyword"
            class="market-search w-full lg:w-[420px]"
            :placeholder="$t('market.searchPlaceholder')"
          >
            <template #prefix>
              <Search class="size-4 text-muted-foreground" />
            </template>
          </LcSearchInput>
        </div>
      </section>

      <LcListSkeleton v-if="loading" :card="true" :rows="6" />
      <template v-else>
        <div
          v-if="filteredPublishedAgents.length > 0"
          class="grid w-full gap-3 md:grid-cols-1 lg:grid-cols-2 xl:grid-cols-3 2xl:grid-cols-4"
        >
          <MarketCard
            v-for="item in filteredPublishedAgents"
            :key="item.id || item.agentName"
            :item="item"
            :knowledge-options="lookups.knowledges"
            :model-options="lookups.models"
            :skill-options="lookups.skills"
            @enter="enterMarketAgent"
          />
        </div>

        <section
          v-else-if="keyword.trim()"
          class="flex min-h-[280px] flex-col items-center justify-center rounded-card border border-dashed border-border bg-card px-6 py-12 text-center"
        >
          <div
            class="flex size-12 items-center justify-center rounded-card border border-border bg-muted/20 text-muted-foreground"
          >
            <Search class="size-5" />
          </div>
          <h3 class="mt-4 text-sm font-semibold text-foreground">
            {{ $t('market.noResults', { keyword: keyword.trim() }) }}
          </h3>
          <p class="mt-1 max-w-md text-xs leading-5 text-muted-foreground">
            {{ $t('market.noResultsHint') }}
          </p>
          <button
            class="mt-4 cursor-pointer text-xs font-medium text-primary hover:underline"
            type="button"
            @click="keyword = ''"
          >
            {{ $t('market.clearSearch') }}
          </button>
        </section>

        <section
          v-else
          class="market-empty relative flex min-h-[360px] items-center justify-center overflow-hidden rounded-card border border-dashed border-border bg-card"
        >
          <div
            class="market-empty-grid pointer-events-none absolute inset-0"
          ></div>
          <div
            class="relative flex max-w-2xl flex-col items-center px-6 py-12 text-center"
          >
            <div
              class="flex size-12 items-center justify-center rounded-card border border-primary/20 bg-primary/10 text-primary"
            >
              <Bot class="size-5" />
            </div>
            <h3 class="mt-4 text-base font-semibold text-foreground">
              {{ $t('market.emptyTitle') }}
            </h3>
            <p class="mt-1.5 text-sm leading-6 text-muted-foreground">
              {{ $t('market.emptyHint') }}
            </p>
            <button
              class="mt-5 inline-flex h-9 cursor-pointer items-center gap-1.5 rounded-card bg-primary px-3.5 text-xs font-medium text-primary-foreground transition-opacity hover:opacity-90"
              type="button"
              @click="openRoute('/agents')"
            >
              {{ $t('market.goToAgentAdmin') }}
              <ArrowRight class="size-3.5" />
            </button>
          </div>
        </section>
      </template>
    </div>
  </Page>
</template>

<style scoped>
.market-hero {
  isolation: isolate;
}

.market-grid,
.market-empty-grid {
  background-image:
    linear-gradient(hsl(var(--border) / 35%) 1px, transparent 1px),
    linear-gradient(90deg, hsl(var(--border) / 35%) 1px, transparent 1px);
  background-size: 32px 32px;
  opacity: 0.45;
  mask-image: linear-gradient(to bottom right, black, transparent 75%);
}

.market-glow {
  background:
    radial-gradient(
      circle at 35% 35%,
      hsl(var(--primary) / 22%),
      transparent 48%
    ),
    radial-gradient(
      circle at 70% 70%,
      hsl(199deg 89% 48% / 16%),
      transparent 54%
    );
  filter: blur(4px);
}

.market-search {
  height: 2.5rem;
  border-radius: var(--radius-card);
}

.market-empty-grid {
  opacity: 0.5;
  mask-image: radial-gradient(circle at 82% 45%, black, transparent 68%);
}
</style>
