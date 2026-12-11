import { onScopeDispose, ref } from 'vue';

/**
 * 操作反馈状态（S2 §3.1）：300ms–3s 的动作完成后按钮变绿打勾 1.2s。
 * const { pending, succeeded, run } = useActionFeedback();
 * await run(() => saveApi(...));
 */
export function useActionFeedback() {
  const pending = ref(false);
  const succeeded = ref(false);
  let timer: undefined | ReturnType<typeof setTimeout>;

  async function run(fn: () => Promise<unknown> | unknown) {
    pending.value = true;
    try {
      await fn();
      succeeded.value = true;
      timer = setTimeout(() => {
        succeeded.value = false;
      }, 1200);
    } finally {
      pending.value = false;
    }
  }

  onScopeDispose(() => {
    if (timer) clearTimeout(timer);
  });

  return { pending, run, succeeded };
}
