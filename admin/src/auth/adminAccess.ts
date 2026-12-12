/**
 * 로그인한 계정을 관리 콘솔에 들일지 정한다.
 *
 * 관리 콘솔은 Google로 로그인한다. Google 로그인은 아무 구글 계정이나 통과시키고, 통과하는
 * 순간 그 사람의 이메일이 Firebase Auth에 남는다. 그래서 `admins/{uid}`에 없는 구글 계정은
 * 들이지 않고 계정째 지운다 — 관리자 아닌 사람의 개인정보를 쌓지 않기 위해서다.
 * 쓰기 권한은 어차피 보안 규칙(isAdmin)이 막는다. 이것은 개인정보와 화면 정리를 위한 것이다.
 */
export type AdminAccess = 'allow' | 'delete' | 'signOut'

export function adminAccess(input: { isAdmin: boolean; providers: string[] }): AdminAccess {
  if (input.isAdmin) return 'allow'
  return input.providers.includes('google.com') ? 'delete' : 'signOut'
}

/** 로그인 실패를 화면 문구로. 사용자가 창을 닫은 것은 알리지 않는다(null). */
export function loginErrorMessage(e: unknown): string | null {
  const code = (e as { code?: string } | null)?.code
  if (code === 'auth/popup-closed-by-user' || code === 'auth/cancelled-popup-request') return null
  if (code === 'auth/popup-blocked') return '브라우저가 팝업을 막았습니다. 팝업을 허용한 뒤 다시 눌러 주세요.'
  return '로그인하지 못했습니다. 잠시 뒤 다시 시도해 주세요.'
}

export const NOT_ADMIN_MESSAGE = '관리자로 등록된 계정이 아닙니다.'
