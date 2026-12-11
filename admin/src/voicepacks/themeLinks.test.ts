import { describe, expect, it } from 'vitest'
import { isUnlinked, liveThemeIds } from './themeLinks'

const themes = [{ id: 'a' }, { id: 'b' }]

describe('themeLinks', () => {
  it('지금 있는 테마만 남긴다', () => expect(liveThemeIds(['a', 'gone'], themes)).toEqual(['a']))
  it('필드가 없으면 빈 목록', () => expect(liveThemeIds(undefined, themes)).toEqual([]))
  it('있는 테마가 하나도 없으면 연결 없음', () => {
    expect(isUnlinked(['gone'], themes)).toBe(true)
    expect(isUnlinked([], themes)).toBe(true)
    expect(isUnlinked(['b'], themes)).toBe(false)
  })
})
