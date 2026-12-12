import { describe, expect, it } from 'vitest'
import { adminAccess, loginErrorMessage } from './adminAccess.ts'

describe('adminAccess', () => {
  it('admins에 있으면 들인다', () => {
    expect(adminAccess({ isAdmin: true, providers: ['google.com'] })).toBe('allow')
  })

  it('관리자가 아닌 구글 계정은 지운다 — 남기면 모르는 사람의 이메일이 쌓인다', () => {
    expect(adminAccess({ isAdmin: false, providers: ['google.com'] })).toBe('delete')
  })

  it('구글이 아닌 세션은 지우지 않고 로그아웃만 한다', () => {
    expect(adminAccess({ isAdmin: false, providers: [] })).toBe('signOut')
    expect(adminAccess({ isAdmin: false, providers: ['password'] })).toBe('signOut')
  })
})

describe('loginErrorMessage', () => {
  it('창을 닫은 것은 오류로 보이지 않는다', () => {
    expect(loginErrorMessage({ code: 'auth/popup-closed-by-user' })).toBeNull()
    expect(loginErrorMessage({ code: 'auth/cancelled-popup-request' })).toBeNull()
  })

  it('팝업 차단과 그 밖의 실패를 구분해 알린다', () => {
    expect(loginErrorMessage({ code: 'auth/popup-blocked' })).toContain('팝업')
    expect(loginErrorMessage(new Error('x'))).toBe('로그인하지 못했습니다. 잠시 뒤 다시 시도해 주세요.')
  })
})
