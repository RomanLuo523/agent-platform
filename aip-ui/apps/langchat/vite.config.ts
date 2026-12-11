import { defineConfig } from '@vben/vite-config';

export default defineConfig(async () => {
  return {
    application: {},
    vite: {
      server: {
        proxy: {
          '/api': {
            changeOrigin: true,
            rewrite: (path) => path.replace(/^\/api/, ''),
            // 本地开发统一代理到 Agent Platform 后端服务
            target: 'http://localhost:8080/api',
            ws: true,
          },
          // 工作流编辑器（flow-ui，React 应用）：与线上 nginx 的分发规则一致，
          // /workflow/editor 交给编辑器，它的静态资源在 /flow-static 下。
          // 本地由编辑器的 pnpm preview（5889）提供，同域共享登录态
          '/flow-static': {
            changeOrigin: true,
            target: 'http://localhost:5889',
          },
          '/workflow/editor': {
            changeOrigin: true,
            target: 'http://localhost:5889',
          },
        },
      },
    },
  };
});
