import { initializeApp } from 'firebase/app'
import { getAuth } from 'firebase/auth'
import { getFirestore } from 'firebase/firestore'
import { getFunctions } from 'firebase/functions'
import { getStorage } from 'firebase/storage'

const firebaseConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY,
  authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN,
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID,
  storageBucket: import.meta.env.VITE_FIREBASE_STORAGE_BUCKET,
  messagingSenderId: import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID,
  appId: import.meta.env.VITE_FIREBASE_APP_ID,
}

const app = initializeApp(firebaseConfig)

export const auth = getAuth(app)
export const db = getFirestore(app)
export const storage = getStorage(app)
// 서버 콜러블(치지직 연동, 권한 부여)이 배포된 리전.
export const functions = getFunctions(app, 'asia-northeast3')

/**
 * Storage에 올리는 모든 파일에 붙이는 캐시 정책.
 *
 * 지정하지 않으면 Storage가 `private, max-age=0`으로 응답한다. 그러면 앱이 파일을
 * 받아 놓고도 화면에 띄울 때마다 서버에 재검증을 걸어, 이미지가 늘 한 박자 늦게 뜬다.
 *
 * 1년 immutable이 안전한 이유: 저장하는 URL에 업로드 시각(`?v=`)이 박혀 있어서,
 * 같은 경로에 다시 올리면 URL이 달라진다. 캐시가 낡은 파일을 붙들고 있을 수가 없다.
 * (예전에는 다운로드 토큰이 그 역할을 했지만, 토큰은 보안 규칙을 우회해서 더는
 * 발급하지 않는다 — storageUrl.ts 참고.)
 */
export const STORAGE_CACHE_CONTROL = 'public, max-age=31536000, immutable'
