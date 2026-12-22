import { defineConfig, loadEnv } from 'vite'
import tailwindcss from '@tailwindcss/vite'
import { matchesRuntime } from './src/deployment'

export default defineConfig(({ mode }) => {
  const origin = (loadEnv(mode, '.', 'VITE_').VITE_API_BASE_URL ?? '').replace(/\/+$/, '')
  if (!matchesRuntime(mode, origin, mode)) throw new Error('Use an exact HTTPS API origin or the same-origin proxy.')
  return {
    plugins: [tailwindcss(), {
      name: 'workspace-security-policy',
      apply: 'build',
      transformIndexHtml() {
        return [{ tag: 'meta', injectTo: 'head-prepend', attrs: {
          'http-equiv': 'Content-Security-Policy',
          content: [
            "default-src 'self'", "base-uri 'none'", "form-action 'self'", "object-src 'none'",
            "script-src 'self'", "style-src 'self' 'unsafe-inline'", "img-src 'self' data:",
            "connect-src 'self'" + (origin ? ' ' + origin : ''),
          ].join('; '),
        } }]
      },
    }],
    server: {
      port: 5173,
      proxy: { '/api': { target: 'http://localhost:8080', changeOrigin: false } },
    },
  }
})
