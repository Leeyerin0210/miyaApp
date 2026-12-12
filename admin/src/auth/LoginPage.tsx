import { useState } from 'react'
import { GoogleAuthProvider, signInWithPopup } from 'firebase/auth'
import { auth } from '../firebase'
import { loginErrorMessage } from './adminAccess'

const provider = new GoogleAuthProvider()
provider.setCustomParameters({ prompt: 'select_account' })

/**
 * Google 로그인. 관리자인지는 로그인 뒤 App이 `admins/{uid}`로 확인하고, 아니면 [notice]를
 * 들고 이 화면으로 돌려보낸다(auth/adminAccess.ts).
 *
 * 예전에는 이메일·비밀번호였지만 콘솔에서 그 공급자가 꺼져 있었고 비밀번호가 있는 계정도
 * 없었다(2026-12-12 확인). 관리자 계정이 Google 계정이라 Google 로그인으로 바꿨다.
 */
export function LoginPage({ notice }: { notice?: string | null }) {
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)

  async function handleGoogle() {
    setError(null)
    setLoading(true)
    try {
      await signInWithPopup(auth, provider)
    } catch (e) {
      setError(loginErrorMessage(e))
    } finally {
      setLoading(false)
    }
  }

  const message = error ?? notice
  return (
    <div className="login-page">
      <div className="login-col">
        <div className="login-mark">MIYA</div>
        <h1>관리 콘솔</h1>
        <p>테마와 목소리, 방송 스케줄, D-Day를 관리합니다.</p>
        <div className="login-form">
          {message && <p className="error-text" style={{ marginTop: 12 }}>{message}</p>}
          <button className="btn btn--primary btn--block" type="button" onClick={handleGoogle} disabled={loading}>
            {loading ? '확인 중' : 'Google 계정으로 로그인'}
          </button>
        </div>
      </div>
    </div>
  )
}
