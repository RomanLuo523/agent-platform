<script lang="ts" setup>
import type {ExploreOverview, ExploreTrendPoint} from '#/api/core/explore';

import {computed, onMounted, ref, watch} from 'vue';
import {useRouter} from 'vue-router';

import {Page} from '@vben/common-ui';
import {
  Box,
  Coins,
  LayoutGrid,
  MessageSquare,
  UserRound,
} from '@vben/icons';
import {$t} from '@vben/locales';
import {EchartsUI, useEcharts} from '@vben/plugins/echarts';
import {preferences, usePreferences} from '@vben/preferences';

import {NSpin, NTag, NButton} from 'naive-ui';

import {getExploreOverviewApi} from '#/api/core/explore';
import {agentApi} from '#/api/aigc/agent';
import {chartTheme} from '#/utils/chart-theme';
import LcCard from '#/components/LcCard/index.vue';

const router = useRouter();
const { isDark } = usePreferences();
const appName = computed(() => preferences.app.name);
const logoSrc = computed(() =>
  isDark.value && preferences.logo.sourceDark
    ? preferences.logo.sourceDark
    : preferences.logo.source,
);
const loading = ref(false);
const overview = ref<ExploreOverview>({});
const coreChartRef = ref();
const governanceChartRef = ref();
const activityChartRef = ref();
const { renderEcharts: renderCoreChart } = useEcharts(coreChartRef);
const { renderEcharts: renderGovernanceChart } = useEcharts(governanceChartRef);
const { renderEcharts: renderActivityChart } = useEcharts(activityChartRef);

const coreMetrics = computed(() => overview.value.coreMetrics ?? []);
const trendSeries = computed(() => overview.value.trendSeries ?? []);
const displayedCoreMetrics = computed(() => coreMetrics.value.slice(0, 4));

// S3 §4.2 工作台：最近编辑的 6 个 Agent（一键继续编排）
interface RecentAgent {
  id: string;
  name: string;
  updateTime?: number;
}
const recentAgents = ref<RecentAgent[]>([]);
/** 分区图标语义色（S1 §2.1：模型蓝 / 知识琥珀 / 技能紫 / 数据绿 / 记忆青）。 */
function resolveMetricTone(label: string): { bg: string; text: string } {
  const key = label.toLowerCase();
  if (key.includes('知识')) return { bg: 'bg-amber-soft', text: 'text-amber' };
  if (key.includes('模型')) return { bg: 'bg-purple-soft', text: 'text-purple' };
  if (key.includes('api') || key.includes('调用')) return { bg: 'bg-cyan-soft', text: 'text-cyan' };
  return { bg: 'bg-primary-soft', text: 'text-primary' };
}

const quickCreates = [
  { labelKey: 'agents.list.title', route: '/agents' },
  { labelKey: 'knowledge.title.create', route: '/knowledges' },
  { labelKey: 'workflow.list.title', route: '/workflow' },
];

async function loadRecentAgents() {
  const list = (await agentApi.list().catch(() => [])) as any[];
  recentAgents.value = [...list]
    .sort(
      (a, b) =>
        (b.updateTime ?? b.createTime ?? 0) - (a.updateTime ?? a.createTime ?? 0),
    )
    .slice(0, 6)
    .map((item) => ({
      id: String(item.id),
      name: item.name ?? item.agentName ?? item.id,
      updateTime: item.updateTime ?? item.createTime,
    }));
}

const messageTrendData = computed(() => getSeriesPoints('message'));
const tokenTrendData = computed(() => getSeriesPoints('token'));
const userTrendData = computed(() => getSeriesPoints('user'));

async function loadOverview() {
  loading.value = true;
  try {
    overview.value = await getExploreOverviewApi();
    await renderCharts();
  } finally {
    loading.value = false;
  }
}

function openRoute(path: string) {
  void router.push(path);
}

/** 指标文案来自后端统计，这里按已知枚举值映射到本地化键，未命中时原样展示。 */
const METRIC_LABEL_KEYS: Record<string, string> = {
  'Token 消耗量': 'explore.metrics.tokens',
  '消息数量': 'explore.metrics.messages',
  '应用数量': 'explore.metrics.apps',
  '用户数量': 'explore.metrics.users',
};

/**
 * 指标 hint 文案来自后端统计（中文），这里识别已知模式并映射为当前语言，未命中时原样展示。
 */
function formatMetricHint(hint?: string): string {
  const text = String(hint ?? '').trim();
  if (!text) {
    return '';
  }
  const deltaPrefix = '较前 7 天';
  if (text.startsWith(deltaPrefix)) {
    const delta = text.slice(deltaPrefix.length).trim();
    const value = delta === '持平' ? $t('explore.hints.flat') : delta;
    return `${$t('explore.hints.prefix')} ${value}`;
  }
  const published = /^已发布 (\d+)$/.exec(text);
  if (published) {
    return $t('explore.hints.published', { count: published[1] });
  }
  return text;
}

function metricLabel(label?: string) {
  const key = METRIC_LABEL_KEYS[String(label ?? '')];
  return key ? $t(key) : String(label ?? '');
}

function resolveMetricRoute(label?: string) {
  const key = METRIC_LABEL_KEYS[String(label ?? '')];
  switch (key) {
    case 'explore.metrics.apps': {
      return '/agents';
    }
    case 'explore.metrics.messages':
    case 'explore.metrics.tokens': {
      return '/chat';
    }
    case 'explore.metrics.users': {
      return '/permissions/users';
    }
    default: {
      return '/explore';
    }
  }
}

function resolveMetricIcon(label?: string) {
  const key = METRIC_LABEL_KEYS[String(label ?? '')];
  switch (key) {
    case 'explore.metrics.apps': {
      return LayoutGrid;
    }
    case 'explore.metrics.messages': {
      return MessageSquare;
    }
    case 'explore.metrics.tokens': {
      return Coins;
    }
    case 'explore.metrics.users': {
      return UserRound;
    }
    default: {
      return Box;
    }
  }
}

function resolveToneType(tone?: string) {
  switch (tone) {
    case 'error': {
      return 'error';
    }
    case 'success': {
      return 'success';
    }
    case 'warning': {
      return 'warning';
    }
    default: {
      return 'primary';
    }
  }
}

function getSeriesPoints(key: string): ExploreTrendPoint[] {
  const found = trendSeries.value.find((item) => item.key === key);
  return found?.points ?? [];
}

function buildLineChartOption(data: ExploreTrendPoint[], color: string) {
  const theme = chartTheme();
  return {
    tooltip: { trigger: 'axis' },
    grid: { top: 18, right: 16, bottom: 24, left: 42 },
    xAxis: {
      type: 'category',
      data: data.map((item) => item.date || '--'),
      axisTick: { show: false },
      axisLabel: { color: theme.textSecondary, fontSize: 11 },
      axisLine: { lineStyle: { color: theme.gridLine } },
    },
    yAxis: {
      type: 'value',
      axisLabel: { color: theme.textSecondary, fontSize: 11 },
      splitLine: { lineStyle: { color: theme.gridLine } },
    },
    series: [
      {
        type: 'line',
        data: data.map((item) => item.value ?? 0),
        smooth: true,
        symbol: 'circle',
        symbolSize: 7,
        lineStyle: { color, width: 2.5 },
        itemStyle: { color },
        areaStyle: { opacity: 0.16 },
      },
    ],
  };
}

function getCoreChartOption() {
  return buildLineChartOption(messageTrendData.value, chartTheme().primary);
}

function getGovernanceChartOption() {
  return buildLineChartOption(tokenTrendData.value, chartTheme().info);
}

function getActivityChartOption() {
  return buildLineChartOption(userTrendData.value, chartTheme().success);
}

async function renderCharts() {
  const coreOption = getCoreChartOption();
  const governanceOption = getGovernanceChartOption();
  const activityOption = getActivityChartOption();
  await Promise.all([
    renderCoreChart(coreOption as never),
    renderGovernanceChart(governanceOption as never),
    renderActivityChart(activityOption as never),
  ]);
}

watch([displayedCoreMetrics, trendSeries], () => {
  void renderCharts();
});

onMounted(async () => {
  await Promise.all([loadOverview(), loadRecentAgents()]);
});
</script>

<template>
  <Page>
    <div class="flex flex-col gap-2">
      <!-- 产品品牌横幅 -->
      <section
        class="relative overflow-hidden rounded-card border border-border bg-card px-4 py-4 sm:px-5"
      >
        <div
          class="pointer-events-none absolute -right-12 -top-24 size-64 rounded-full bg-primary/10 blur-3xl"
        ></div>
        <div
          class="relative flex flex-col gap-5 xl:flex-row xl:items-center xl:justify-between"
        >
          <div class="flex min-w-0 items-start gap-3.5">
            <div
              class="flex size-11 shrink-0 items-center justify-center overflow-hidden rounded-card border border-primary/20 bg-primary/10"
            >
              <img
                v-if="logoSrc"
                :alt="appName"
                :src="logoSrc"
                class="size-8 object-contain"
              />
              <span v-else class="text-sm font-bold text-primary">AP</span>
            </div>
            <div class="min-w-0">
              <div class="flex flex-wrap items-center gap-2">
                <h1 class="text-lg font-semibold tracking-tight text-foreground">
                  {{ appName }}
                </h1>
              </div>
              <p class="mt-1 max-w-2xl text-xs leading-5 text-muted-foreground">
                {{ $t('explore.banner.description') }}
              </p>
            </div>
          </div>
          <!-- S3 §4.2 快捷创建 -->
          <div class="flex shrink-0 items-center gap-2">
            <NButton
              v-for="quick in quickCreates"
              :key="quick.route"
              size="small"
              @click="openRoute(quick.route)"
            >
              + {{ $t(quick.labelKey) }}
            </NButton>
          </div>
        </div>
      </section>

      <NSpin :show="loading">
        <div
          class="grid gap-x-3 gap-y-4 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4"
        >
          <LcCard
            v-for="item in displayedCoreMetrics"
            :key="item.label"
            :hoverable="false"
            class="cursor-pointer"
            @click="openRoute(resolveMetricRoute(item.label))"
          >
            <template #icon>
              <span
                :class="[resolveMetricTone(item.label).bg, resolveMetricTone(item.label).text]"
                class="flex size-10 shrink-0 items-center justify-center rounded-card"
              >
                <component :is="resolveMetricIcon(item.label)" class="size-5" />
              </span>
            </template>
            <template #header>
              <div class="min-w-0">
                <div class="truncate text-body font-semibold text-foreground">
                  {{ metricLabel(item.label) }}
                </div>
                <div class="mt-0.5 text-caption leading-4 text-muted-foreground">
                  {{ formatMetricHint(item.hint) }}
                </div>
              </div>
            </template>

            <div class="flex items-end justify-between gap-3">
              <div class="text-2xl font-semibold text-foreground">
                {{ item.value }}
              </div>
              <NTag
                :bordered="false"
                :type="resolveToneType(item.tone)"
                class="shrink-0"
                round
                size="small"
              >
                {{ $t('explore.metrics.label') }}
              </NTag>
            </div>
          </LcCard>
        </div>

        <div class="mt-2 space-y-4">
          <div class="grid gap-3 xl:grid-cols-2">
            <LcCard
              :hoverable="false"
            >
              <template #icon>
                <span class="flex size-10 shrink-0 items-center justify-center rounded-card bg-info-soft text-info">
                  <MessageSquare class="size-5" />
                </span>
              </template>
              <template #header>
                <div class="text-body font-semibold text-foreground">
                  {{ $t('explore.charts.messageTrend') }}
                </div>
              </template>
              <EchartsUI ref="coreChartRef" height="300px" />
            </LcCard>

            <LcCard :hoverable="false" >
            <template #icon>
              <span class="flex size-10 shrink-0 items-center justify-center rounded-card bg-amber-soft text-amber">
                <Coins class="size-5" />
              </span>
            </template>
            <template #header>
                <div class="text-body font-semibold text-foreground">
                  {{ $t('explore.charts.tokenTrend') }}
                </div>
              </template>
              <EchartsUI ref="governanceChartRef" height="300px" />
            </LcCard>
          </div>

          <LcCard :hoverable="false" >
            <template #icon>
              <span class="flex size-10 shrink-0 items-center justify-center rounded-card bg-success-soft text-success">
                <UserRound class="size-5" />
              </span>
            </template>
            <template #header>
              <div class="text-body font-semibold text-foreground">
                {{ $t('explore.charts.userTrend') }}
              </div>
            </template>
            <EchartsUI ref="activityChartRef" height="300px" />
          </LcCard>
        </div>
      </NSpin>

      <!-- S3 §4.2 最近编辑的 Agent（一键继续编排） -->
      <section v-if="recentAgents.length > 0" class="mt-1">
        <h2 class="mb-2 text-heading font-semibold text-foreground">
          {{ $t('explore.recent.title') }}
        </h2>
        <div
          class="grid gap-3 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-6"
        >
          <button
            v-for="agent in recentAgents"
            :key="agent.id"
            class="flex flex-col items-start gap-1.5 rounded-card border border-border bg-card p-3 text-left transition-all hover:-translate-y-0.5 hover:border-primary/50 hover:shadow-2"
            type="button"
            @click="openRoute(`/agents/${agent.id}/builder`)"
          >
            <span class="w-full truncate text-body font-semibold text-foreground">
              {{ agent.name }}
            </span>
            <span class="text-caption text-muted-foreground">
              {{ $t('explore.recent.continue') }}
            </span>
          </button>
        </div>
      </section>
    </div>
  </Page>
</template>
