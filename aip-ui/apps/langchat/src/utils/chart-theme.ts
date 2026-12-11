/**
 * 图表主题（S1 设计系统）：构建 ECharts option 时从设计令牌运行时取色，
 * 明暗主题自适应。ECharts 渲染在 canvas 上无法使用 CSS 变量，故取计算值；
 * 主题切换后重新构建 option 即生效。fallback 仅为 SSR/令牌缺失兜底。
 */
function cssColor(token: string, fallback: string): string {
  if (typeof window === 'undefined') return fallback;
  const value = getComputedStyle(document.documentElement)
    .getPropertyValue(token)
    .trim();
  // 令牌为 "H S% L%" 空格分隔，转 ECharts/zrender 兼容的逗号语法
  return value ? `hsl(${value.replaceAll(' ', ', ')})` : fallback;
}

/** 图表语义色 */
export function chartTheme() {
  return {
    /** 轴标签/图例正文 */
    textSecondary: cssColor('--muted-foreground', 'hsl(240, 3.8%, 46.1%)'),
    /** 轴名称等三级文字 */
    textTertiary: cssColor('--input-placeholder', 'hsl(217, 10.6%, 65%)'),
    /** 网格线/轴线/描边 */
    gridLine: cssColor('--border', 'hsl(240, 5.9%, 90%)'),
    /** 气泡/浮层底色 */
    surface: cssColor('--card', 'hsl(0, 0%, 100%)'),
    /** 气泡正文 */
    foreground: cssColor('--foreground', 'hsl(210, 6%, 21%)'),
    /** 品牌蓝（主系列） */
    primary: cssColor('--primary', 'hsl(212, 100%, 45%)'),
    /** 信息蓝（次系列） */
    info: cssColor('--info', 'hsl(199, 89%, 48%)'),
    /** 成功绿（次系列） */
    success: cssColor('--success', 'hsl(152, 66%, 42%)'),
    /** 信息蓝渐变柱（顶亮底深） */
    infoRamp: [
      cssColor('--info-300', 'hsl(199, 92%, 74%)'),
      cssColor('--info-500', 'hsl(199, 89%, 48%)'),
    ],
    /** 成功绿渐变柱（顶亮底深） */
    successRamp: [
      cssColor('--success-300', 'hsl(152, 52%, 72%)'),
      cssColor('--success-500', 'hsl(152, 66%, 42%)'),
    ],
  };
}
