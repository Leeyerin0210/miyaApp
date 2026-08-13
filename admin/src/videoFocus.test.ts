import { describe, expect, test } from 'vitest'
import {
  guideRect,
  maxTrimStartSec,
  needsTrim,
  toFocus,
  MAX_DURATION_SEC,
  NARROWEST_ASPECT,
} from './videoFocus'

describe('toFocus', () => {
  test('클릭 좌표를 0~1 비율로 옮긴다', () => {
    expect(toFocus(100, 50, 400, 200)).toEqual({ x: 0.25, y: 0.25 })
  })

  test('가운데는 0.5다', () => {
    expect(toFocus(200, 100, 400, 200)).toEqual({ x: 0.5, y: 0.5 })
  })

  test('요소 밖을 클릭해도 범위 안으로 당긴다', () => {
    expect(toFocus(-40, 300, 400, 200)).toEqual({ x: 0, y: 1 })
  })

  test('크기가 0이면 가운데로 떨어진다', () => {
    // 아직 렌더되지 않은 요소. 0으로 나누지 않는다.
    expect(toFocus(10, 10, 0, 0)).toEqual({ x: 0.5, y: 0.5 })
  })
})

describe('guideRect', () => {
  test('가로 영상에서는 세로 전체를 쓰고 좌우가 좁아진다', () => {
    // 1600×800 영상에 9:22 창. 높이 800을 다 쓰면 폭은 800×(9/22) = 327.27.
    const rect = guideRect(1600, 800, { x: 0.5, y: 0.5 })

    expect(rect.height).toBe(800)
    expect(rect.width).toBeCloseTo(327.27, 1)
    // 가운데 초점이면 좌우가 같게 남는다.
    expect(rect.x).toBeCloseTo((1600 - 327.27) / 2, 1)
    expect(rect.y).toBe(0)
  })

  test('초점을 왼쪽 끝에 찍으면 창이 왼쪽에 붙는다', () => {
    const rect = guideRect(1600, 800, { x: 0, y: 0.5 })

    expect(rect.x).toBe(0)
  })

  test('초점을 오른쪽 끝에 찍으면 창이 오른쪽에 붙는다', () => {
    const rect = guideRect(1600, 800, { x: 1, y: 0.5 })

    expect(rect.x).toBeCloseTo(1600 - 327.27, 1)
  })

  test('영상이 창보다 세로로 길면 폭 전체를 쓰고 위아래가 좁아진다', () => {
    // 400×2000 영상은 9:22(=0.409)보다 좁다(0.2). 폭을 다 쓰고 높이가 줄어든다.
    const rect = guideRect(400, 2000, { x: 0.5, y: 0.5 })

    expect(rect.width).toBe(400)
    expect(rect.height).toBeCloseTo(400 / NARROWEST_ASPECT, 1)
    expect(rect.x).toBe(0)
  })

  test('크기가 0이면 빈 사각형이다', () => {
    expect(guideRect(0, 0, { x: 0.5, y: 0.5 })).toEqual({ x: 0, y: 0, width: 0, height: 0 })
  })
})

describe('needsTrim', () => {
  test('상한 이하면 자르지 않는다', () => {
    expect(needsTrim(MAX_DURATION_SEC)).toBe(false)
    expect(needsTrim(1)).toBe(false)
  })

  test('상한을 넘으면 자른다', () => {
    expect(needsTrim(MAX_DURATION_SEC + 1)).toBe(true)
  })
})

describe('maxTrimStartSec', () => {
  test('끝에서 30초를 남길 수 있는 지점까지다', () => {
    expect(maxTrimStartSec(50)).toBe(20)
  })

  test('자를 필요가 없으면 0이다', () => {
    expect(maxTrimStartSec(20)).toBe(0)
    expect(maxTrimStartSec(30)).toBe(0)
  })
})
