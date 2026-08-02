import { describe, expect, test } from 'vitest'
import { fitFontSize } from './renderScheduleImage'

/** 글자 하나당 폭이 글자 크기의 절반이라고 보는 가짜 컨텍스트. */
function fakeCtx(): CanvasRenderingContext2D {
  let size = 0
  return {
    set font(value: string) { size = Number.parseFloat(value) },
    get font() { return `${size}px x` },
    measureText: (text: string) => ({ width: text.length * size * 0.5 }),
  } as unknown as CanvasRenderingContext2D
}

describe('fitFontSize', () => {
  test('넉넉하면 원래 크기를 쓴다', () => {
    expect(fitFontSize(fakeCtx(), '짧음', 'BMJUA', 33, 200)).toBe(33)
  })

  test('넘치면 줄인다', () => {
    // maxWidth를 100으로 두면 절반 하한(16.5)에 걸려서 목표 너비(100)에 못 미친 채
    // 멈춘다 — 그건 "하한 밑으로는 안 줄인다" 테스트가 검증할 몫이라 아래로 따로 있다.
    // 여기서는 하한에 닿기 전에 목표 너비에 맞는 값(150)으로 확인한다.
    const size = fitFontSize(fakeCtx(), '아주아주아주아주긴제목입니다', 'BMJUA', 33, 150)
    expect(size).toBeLessThan(33)
    expect(size * 14 * 0.5).toBeLessThanOrEqual(150)
  })

  test('빈 문자열은 원래 크기다', () => {
    expect(fitFontSize(fakeCtx(), '', 'BMJUA', 33, 100)).toBe(33)
  })

  test('아무리 길어도 원래 크기의 절반 밑으로는 안 줄인다', () => {
    const size = fitFontSize(fakeCtx(), '가'.repeat(200), 'BMJUA', 33, 50)
    expect(size).toBeGreaterThanOrEqual(16.5)
  })
})
