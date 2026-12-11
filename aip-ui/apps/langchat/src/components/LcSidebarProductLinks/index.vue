<script lang="ts" setup>
import { computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';

import { Info } from '@vben/icons';

defineOptions({ name: 'LcSidebarProductLinks' });

defineProps<{
  collapsed?: boolean;
}>();

const router = useRouter();
const route = useRoute();
const isAboutActive = computed(
  () => route.path === '/about' || route.path.startsWith('/about/'),
);

function openAbout() {
  void router.push({ path: '/about' });
}
</script>

<template>
  <div class="min-w-0">
    <div class="flex flex-col gap-0.5">
      <button
        :aria-current="isAboutActive ? 'page' : undefined"
        class="group flex h-9 w-full cursor-pointer items-center rounded-control text-sm transition-colors"
        :class="[
          collapsed ? 'justify-center px-0' : 'gap-2.5 px-2',
          isAboutActive
            ? 'bg-primary font-semibold text-primary-foreground dark:bg-accent dark:text-foreground'
            : 'text-muted-foreground hover:bg-accent hover:text-accent-foreground',
        ]"
        :title="$t('layout.product.aboutTitle')"
        type="button"
        @click="openAbout"
      >
        <Info class="size-4 shrink-0" />
        <span v-if="!collapsed" class="truncate">{{ $t('layout.product.about') }}</span>
      </button>
    </div>
  </div>
</template>