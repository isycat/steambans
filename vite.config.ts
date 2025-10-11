import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { resolve } from 'path';

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [react()],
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
