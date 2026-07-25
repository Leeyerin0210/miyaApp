import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'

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

  return { plugins: [react()] }
})
