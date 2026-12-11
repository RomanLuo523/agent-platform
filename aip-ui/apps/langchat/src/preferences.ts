import {defineOverridesPreferences} from '@vben/preferences';

/**
 * @description 项目配置文件
 * 只需要覆盖项目中的一部分配置，不需要的配置不用覆盖，会自动使用默认配置
 * !!! 更改配置后请清空缓存，否则可能不生效
 */
export const overridesPreferences = defineOverridesPreferences({
  // overrides
  app: {
    name: 'Agent Platform',
    accessMode: 'mixed',
    dynamicTitle: true,
    enableCheckUpdates: true,
    defaultHomePath: '/explore',
    // S1 走查反馈：满屏灰水印让页面显灰显脏，关闭（需要防泄漏时再开）
    watermark: false,
  },
  logo: {
    enable: true,
    source: '/logo.svg',
    sourceDark: '/logo.svg',
  },
  footer: {
    enable: false,
  },
  theme: {
    mode: 'light',
    builtinType: 'default',
    colorPrimary: 'hsl(212 100% 45%)',
    dashedBorder: true,
    // S1 §2.3：圆角随设计系统三档（naive 组件基础圆角 0.5rem），不再全直角
    radius: '0.5'
  },
  transition: {
    name: 'fade',
  },
  widget: {
    globalSearch: false,
    lockScreen: false,
    notification: false,
    refresh: false,
    timezone: false,
  },
  copyright: {
    companyName: 'Agent Platform Team',
    companySiteLink: 'https://agent-platform.cn',
    date: '2026',
    enable: true,
  },
  navigation: {
    flatGroupMode: true,
  },
  sidebar: {
    floatingMode: true,
  },
});
