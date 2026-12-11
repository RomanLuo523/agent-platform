export default {
  extends: ['@vben/stylelint-config'],
  root: true,
  overrides: [
    {
      // S1 设计系统门禁：业务层禁用硬编码十六进制色，一律走设计令牌
      files: ['apps/*/src/**/*.{vue,css,scss}'],
      rules: {
        'color-no-hex': true,
      },
    },
  ],
};
