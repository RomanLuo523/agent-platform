import { h } from 'vue';

import { message } from '#/adapter/naive';
import { $t } from '#/locales';

/**
 * 错误码映射（S2 §3.1）：code → 友好文案 + 可操作跳转。
 * toast 只报"发生了什么"，可操作的指引放行内（带链接）。
 */
interface ErrorAction {
  route: string;
  textKey: string;
}

interface ErrorMapping {
  action?: ErrorAction;
  key: string;
  /** 前缀匹配（如 CHANNEL_*） */
  prefix: string;
}

const MAPPINGS: ErrorMapping[] = [
  {
    action: { route: '/models', textKey: 'errors.action.goModels' },
    key: 'errors.tenantQuotaExceeded',
    prefix: 'TENANT_QUOTA',
  },
  {
    action: { route: '/models', textKey: 'errors.action.goModels' },
    key: 'errors.modelCallFailed',
    prefix: 'MODEL_CALL_FAILED',
  },
  {
    action: { route: '/mcp', textKey: 'errors.action.goChannels' },
    key: 'errors.channelFailed',
    prefix: 'CHANNEL_',
  },
  {
    key: 'errors.authFailed',
    prefix: 'AUTH_',
  },
  {
    key: 'errors.serverError',
    prefix: 'COMMON_500',
  },
];

function resolveMapping(code: null | string | undefined) {
  if (!code) return undefined;
  return MAPPINGS.find((item) => code.startsWith(item.prefix));
}

/**
 * 按业务码弹出错误：文案本地化，带跳转时在行内附加可点击链接。
 */
export function showBusinessError(code: null | string | undefined, fallback: string) {
  const mapping = resolveMapping(code);
  const text = mapping ? $t(mapping.key) : fallback;
  if (!mapping?.action) {
    message.error(text);
    return;
  }
  const { route, textKey } = mapping.action;
  message.error(
    h('span', { class: 'flex items-center gap-1' }, [
      h('span', text),
      h(
        'a',
        {
          class: 'cursor-pointer font-medium text-primary underline underline-offset-2',
          onClick: () => {
            import('#/router').then((m) => m.default.push(route));
          },
        },
        $t(textKey),
      ),
    ]),
  );
}
