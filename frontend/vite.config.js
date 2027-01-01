import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// Klici /api in /calendar gredo na Spring Boot zaledje (profil "web"), zato CORS ni potreben.
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': 'http://127.0.0.1:8080',
      '/calendar': 'http://127.0.0.1:8080',
    },
  },
})
