import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { resolve } from 'path';

// Plugin to remove crossorigin attribute for Steam browser compatibility
function removeCrossorigin() {
  return {
    name: 'remove-crossorigin',
    transformIndexHtml(html: string) {
      return html.replace(/\s*crossorigin\s*/g, ' ');
    },
  };
}

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [react(), removeCrossorigin()],
  root: 'src/frontend',
  publicDir: resolve(__dirname, 'src/main/resources/static-content'),
  build: {
    outDir: resolve(__dirname, 'src/main/resources/static'),
    emptyOutDir: true,
    sourcemap: true,
    rollupOptions: {
      input: {
        main: resolve(__dirname, 'src/frontend/index.html'),
      },
    },
  },
  server: {
    port: 3000,
    proxy: {
      '/steamapi': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
});
