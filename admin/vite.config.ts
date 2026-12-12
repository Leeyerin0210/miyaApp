import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { defineConfig, loadEnv, type Plugin } from 'vite'
import react from '@vitejs/plugin-react'
import { LEGAL_PAGES, legalHtml } from './src/legal/legalHtml.ts'

/**
 * docs/legal의 처리방침·이용약관을 웹 페이지로 함께 낸다(privacy_policy.html 등).
 * 원본은 앱과 같은 파일 하나다. Hosting은 있는 파일을 rewrites보다 먼저 내주므로
 * SPA 규칙(** → /index.html)에 가려지지 않는다. 로그인 없이 열린다.
 */
function legalPages(): Plugin {
  const docsDir = fileURLToPath(new URL('../docs/legal/', import.meta.url))
  const render = (md: string) => legalHtml(readFileSync(docsDir + md, 'utf-8'))
  return {
    name: 'legal-pages',
    generateBundle() {
      for (const [md, html] of Object.entries(LEGAL_PAGES)) {
        this.emitFile({ type: 'asset', fileName: html, source: render(md) })
      }
    },
    configureServer(server) {
      server.middlewares.use((req, res, next) => {
        const md = Object.keys(LEGAL_PAGES).find((k) => req.url === '/' + LEGAL_PAGES[k])
        if (!md) return next()
        res.setHeader('Content-Type', 'text/html; charset=utf-8')
        res.end(render(md))
      })
    },
  }
}

/** firebase.ts가 읽는 값들. 하나라도 비면 앱이 뜨자마자 죽는다. */
const REQUIRED_ENV = [
  'VITE_FIREBASE_API_KEY',
  'VITE_FIREBASE_AUTH_DOMAIN',
  'VITE_FIREBASE_PROJECT_ID',
  'VITE_FIREBASE_STORAGE_BUCKET',
  'VITE_FIREBASE_MESSAGING_SENDER_ID',
  'VITE_FIREBASE_APP_ID',
]

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  // .env가 없으면 Firebase 키가 undefined인 채로 번들이 만들어지고,
  // 배포된 뒤에야 auth/invalid-api-key로 흰 화면이 뜬다. 화면에서 알아채는 대신
  // 빌드에서 막는다.
  const env = loadEnv(mode, process.cwd(), 'VITE_')
  const missing = REQUIRED_ENV.filter((key) => !env[key])
  if (missing.length > 0) {
    throw new Error(
      [
        `Firebase 설정이 비어 있습니다: ${missing.join(', ')}`,
        '',
        'admin/.env 파일이 필요합니다. admin/.env.example을 복사한 뒤',
        '아래 명령으로 실제 값을 확인해 채우세요:',
        '',
        '  firebase apps:sdkconfig WEB',
        '',
        '이대로 빌드하면 관리자 웹이 흰 화면만 뜹니다.',
      ].join('\n'),
    )
  }

  return { plugins: [react(), legalPages()] }
})
