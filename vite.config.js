import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // La API (Spring, :8080) cuelga de /api: mismo origen para la cookie de sesión y la de CSRF
    proxy: {
      '/api': { target: 'http://localhost:8080', xfwd: true },
    },
    watch: { ignored: ['**/api/**', '**/android/**'] },
  },
})
