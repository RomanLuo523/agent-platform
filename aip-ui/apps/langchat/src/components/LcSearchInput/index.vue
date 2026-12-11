<script setup lang="ts">
import type { Ref } from 'vue';

import { onBeforeUnmount, onMounted, ref, watch } from 'vue';

import { NInput } from 'naive-ui';

import { refDebounced } from '@vueuse/core';

/**
 * 列表搜索框（S2 §3.3）：300ms 防抖 + 可清空 + `/` 快捷键聚焦。
 * 对外仍是 v-model:value，父组件读到的是防抖后的值。
 */
const props = withDefaults(
  defineProps<{
    /** 防抖毫秒数 */
    delay?: number;
  }>(),
  { delay: 300 },
);

const value = defineModel<string>({ default: '' });

const inputRef = ref<InstanceType<typeof NInput>>();
// NInput 内部 input 元素（focus() 需落到原生输入框）
const innerInputRef = ref<HTMLInputElement>();

const raw = ref(value.value);
// 外部清空（如重置按钮）同步回本地输入
watch(value, (next) => {
  if (next !== raw.value && next === '') {
    raw.value = '';
  }
});

const debounced = refDebounced(raw, props.delay) as Ref<string>;
watch(debounced, (next) => {
  value.value = next;
});

function isEditableTarget(target: EventTarget | null) {
  const el = target as HTMLElement | null;
  if (!el) return false;
  const tag = el.tagName;
  return (
    tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || el.isContentEditable
  );
}

function onGlobalKeydown(event: KeyboardEvent) {
  const el = innerInputRef.value;
  if (!el) return;
  if (event.key === '/' && !event.metaKey && !event.ctrlKey && !event.altKey) {
    if (isEditableTarget(event.target)) return;
    // 多实例时只让可见的那个响应
    if (!el.offsetParent) return;
    event.preventDefault();
    el.focus();
  } else if (event.key === 'Escape' && isEditableTarget(event.target)) {
    if (raw.value) {
      raw.value = '';
    } else {
      el.blur();
    }
  }
}

onMounted(() => {
  document.addEventListener('keydown', onGlobalKeydown);
  const input = inputRef.value?.$el?.querySelector?.('input');
  if (input) innerInputRef.value = input;
});
onBeforeUnmount(() => {
  document.removeEventListener('keydown', onGlobalKeydown);
});
</script>

<template>
  <NInput ref="inputRef" v-model:value="raw" clearable v-bind="$attrs">
    <!-- 转发全部插槽（如 #prefix 搜索图标）给内部 NInput -->
    <template v-for="[name] in Object.entries($slots)" :key="name" #[name]>
      <slot :name="name" />
    </template>
  </NInput>
</template>
