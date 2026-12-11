<script setup lang="ts">
import { onErrorCaptured, ref } from 'vue';
import { useRouter } from 'vue-router';

import { NButton } from 'naive-ui';

import { $t } from '#/locales';

/**
 * 页面级错误边界（S6 §6）：子树渲染崩溃时不白屏，给出错误摘要 + 重试/返回。
 */
const error = ref<Error | null>(null);
const renderKey = ref(0);

onErrorCaptured((err) => {
  error.value = err instanceof Error ? err : new Error(String(err));
  // 阻止错误继续冒泡到全局，避免整页白屏
  return false;
});

function retry() {
  error.value = null;
  renderKey.value += 1;
}

const router = useRouter();
</script>

<template>
  <template v-if="error">
    <div
      class="flex min-h-[320px] flex-col items-center justify-center gap-3 rounded-card border border-danger/30 bg-danger-soft p-8 text-center"
    >
      <div class="text-heading font-semibold text-foreground">
        {{ $t('common.errorBoundary.title') }}
      </div>
      <p class="max-w-md text-caption leading-5 text-muted-foreground">
        {{ error.message }}
      </p>
      <div class="flex items-center gap-2">
        <NButton size="small" type="primary" @click="retry">
          {{ $t('common.errorBoundary.retry') }}
        </NButton>
        <NButton quaternary size="small" @click="router.go(-1)">
          {{ $t('common.errorBoundary.back') }}
        </NButton>
      </div>
    </div>
  </template>
  <template v-else>
    <slot :key="renderKey"></slot>
  </template>
</template>
