import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import path from 'node:path'

// 后端网关地址，默认本地 6880（和 pmhub-gateway 保持一致）
const TARGET = process.env.PMHUB_API || 'http://localhost:6880'

export default defineConfig({
  plugins: [react()],
  resolve: {
    alias: { '@': path.resolve(process.cwd(), 'src') },
  },
  server: {
    port: 8081,
    proxy: {
      '/dev-api': {
        target: TARGET,
        changeOrigin: true,
        rewrite: (p) => p.replace(/^\/dev-api/, ''),
        configure: (proxy) => {
          proxy.on('proxyRes', (proxyRes) => {
            const cd = proxyRes.headers['content-disposition']
            if (cd) {
              const m = /filename\*?=(?:UTF-8''|")?([^";]+)/i.exec(cd)
              if (m) proxyRes.headers['download-filename'] = encodeURIComponent(m[1])
            }
          })
        },
      },
    },
  },
  build: {
    outDir: 'dist',
    chunkSizeWarningLimit: 900,
  },
})

