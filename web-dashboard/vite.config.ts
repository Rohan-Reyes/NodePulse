import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

export default defineConfig({
  base: '/v2/',
  plugins: [react(), tailwindcss()],
  server: {
    port: 5173,
    proxy: {
      '/hub-api': 'http://192.168.100.22',
      '/speedtest': 'http://192.168.100.22',
    },
  },
  build: {
    outDir: 'dist',
    sourcemap: false,
  },
});
