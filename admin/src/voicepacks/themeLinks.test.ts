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
  it('작업 중 테마에만 연결되면 연결 없음', () => {
    const withDraft = [{ id: 'a' }, { id: 'd', draft: true }]
    expect(isUnlinked(['d'], withDraft)).toBe(true)
    expect(isUnlinked(['d', 'a'], withDraft)).toBe(false)
  })
  it('작업 중 테마 연결은 저장 때 남긴다', () =>
    expect(liveThemeIds(['d'], [{ id: 'd', draft: true }])).toEqual(['d']))
  it('옛 보이스팩 문서는 테마로 치지 않는다', () => {
    const legacy = [{ id: 'a' }, { id: 'old', kind: 'voicePack' }]
    expect(liveThemeIds(['old', 'a'], legacy)).toEqual(['a'])
    expect(isUnlinked(['old'], legacy)).toBe(true)
  })
})
