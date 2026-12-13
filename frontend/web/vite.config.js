import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { fileURLToPath, URL } from 'node:url'
import { defineConfig, loadEnv } from 'vite'

import { normalizeApiBaseUrl } from './src/shared/config/apiConfig.js'

// Dev-server proxy. The single Backend Base URL (VITE_API_URL) is also the proxy target:
// in `vite` dev the browser calls same-origin /api/... and Vite forwards it there, so the
// Base URL can be localhost, a public IP or a domain without code changes or Backend CORS.
// Production builds call VITE_API_URL directly (see src/shared/config/apiConfig.js).
export function createDevProxy(env) {
  const target = normalizeApiBaseUrl(env.VITE_API_URL)
  if (!target) return undefined
  return { '/api': { target, changeOrigin: true, secure: true } }
}

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, fileURLToPath(new URL('.', import.meta.url)), '')
  if (env.TUTORNET_API_PROXY_TARGET) {
    console.warn('[vite] TUTORNET_API_PROXY_TARGET is no longer used; set VITE_API_URL to the Backend Base URL instead.')
  }
  return {
    plugins: [react({ jsxRuntime: 'automatic' }), tailwindcss()],
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url)),
      },
    },
    server: {
      proxy: createDevProxy(env),
      headers: { 'Service-Worker-Allowed': '/' },
    },
    build: {
      rollupOptions: {
        input: {
          index: fileURLToPath(new URL('./index.html', import.meta.url)),
          'firebase-messaging-sw': fileURLToPath(new URL('./src/firebase-messaging-sw.js', import.meta.url)),
        },
        output: {
          entryFileNames: chunk => chunk.name === 'firebase-messaging-sw' ? '[name].js' : 'assets/[name]-[hash].js',
          chunkFileNames: 'assets/[name]-[hash].js',
        },
      },
    },
  }
})
