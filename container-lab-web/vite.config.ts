/// <reference types="vitest/config" />
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// Em desenvolvimento o front e o servidor parecem uma origem só: /api e /ws vão para o
// container-lab-server (127.0.0.1:8081). Abra http://localhost:5174.
const server = 'http://127.0.0.1:8081'

export default defineConfig({
  plugins: [react()],
  server: {
    host: '127.0.0.1',
    port: 5174,
    strictPort: true,
    proxy: {
      '/api': server,
      '/ws': { target: 'ws://127.0.0.1:8081', ws: true },
    },
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/setupTests.ts'],
  },
})
