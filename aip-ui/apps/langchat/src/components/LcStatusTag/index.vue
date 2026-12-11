<script setup lang="ts">
import { computed } from 'vue';

interface Props {
  /** 状态文本 */
  label: string;
  /** 状态语义类型 */
  type?: 'default' | 'error' | 'info' | 'primary' | 'success' | 'warning';
}

const props = withDefaults(defineProps<Props>(), {
  type: 'default',
});

const typeClass = computed(() => {
  const styles = {
    default: 'border-border bg-muted/55 text-muted-foreground',
    error:
      'border-danger/30 bg-danger-soft text-danger dark:border-danger/40 dark:text-danger-300',
    info: 'border-info/30 bg-info-soft text-info dark:border-info/40 dark:text-info-300',
    primary: 'border-primary/25 bg-primary/8 text-primary',
    success:
      'border-success/30 bg-success-soft text-success dark:border-success/40 dark:text-success-300',
    warning:
      'border-warning/30 bg-warning-soft text-warning dark:border-warning/40 dark:text-warning-300',
  } as const;

  return styles[props.type];
});
</script>

<template>
  <span
    :class="typeClass"
    class="inline-flex h-[18px] shrink-0 items-center whitespace-nowrap rounded-control border px-1.5 text-caption font-medium leading-none tracking-[0.02em]"
  >
    {{ label }}
  </span>
</template>
