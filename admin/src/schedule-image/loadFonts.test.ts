import { describe, expect, test } from 'vitest'
import { SCHEDULE_FONTS, missingFonts } from './loadFonts'

describe('missingFonts', () => {
  test('전부 있으면 빈 배열이다', () => {
    expect(missingFonts(() => true)).toEqual([])
  })

  test('없는 폰트를 이름으로 돌려준다', () => {
    const check = (spec: string) => !spec.includes('SBAggroL')
    expect(missingFonts(check)).toEqual(['SBAggroL'])
  })

  test('전부 없으면 셋 다 돌려준다', () => {
    expect(missingFonts(() => false)).toEqual([...SCHEDULE_FONTS])
  })

  test('16px 규격으로 물어본다', () => {
    const asked: string[] = []
    missingFonts((spec) => { asked.push(spec); return true })
    expect(asked).toEqual(['16px BMJUA', '16px SBAggroL', '16px BlackHanSans'])
  })
})
