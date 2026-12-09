import { describe, expect, test } from 'vitest'
import { lockMetadata, normalizeMinSubMonth, uploadLockMetadata } from './subscriberLock'
import { previewSize } from './imageResize'

describe('normalizeMinSubMonth', () => {
  test('빈칸과 0은 공개(null)', () => {
    expect(normalizeMinSubMonth('')).toBeNull()
    expect(normalizeMinSubMonth('  ')).toBeNull()
    expect(normalizeMinSubMonth('0')).toBeNull()
  })

  test('1~120 정수는 숫자로 돌려준다', () => {
    expect(normalizeMinSubMonth('1')).toBe(1)
    expect(normalizeMinSubMonth(' 12 ')).toBe(12)
    expect(normalizeMinSubMonth('120')).toBe(120)
  })

  test('음수·소수·121 이상·숫자 아닌 값은 거절한다', () => {
    for (const bad of ['-1', '1.5', '121', 'abc', '1e2', '3개월']) {
      expect(() => normalizeMinSubMonth(bad)).toThrow(RangeError)
    }
  })
})

describe('lockMetadata', () => {
  test('개월수는 문자열로 찍는다', () => {
    expect(lockMetadata(3)).toEqual({ customMetadata: { minSubMonth: '3' } })
  })

  test('null이면 minSubMonth 메타데이터를 지운다', () => {
    expect(lockMetadata(null)).toEqual({ customMetadata: { minSubMonth: null } })
  })
})

describe('uploadLockMetadata', () => {
  test('공개면 찍지 않고 잠금이면 문자열로 찍는다', () => {
    expect(uploadLockMetadata(null)).toBeUndefined()
    expect(uploadLockMetadata(undefined)).toBeUndefined()
    expect(uploadLockMetadata(6)).toEqual({ minSubMonth: '6' })
  })
})

describe('previewSize', () => {
  test('미리보기 표지의 긴 변은 480px', () => {
    expect(previewSize(1600, 900)).toEqual({ w: 480, h: 270 })
    expect(previewSize(900, 1600)).toEqual({ w: 270, h: 480 })
  })

  test('작은 이미지는 키우지 않는다', () => {
    expect(previewSize(300, 200)).toEqual({ w: 300, h: 200 })
  })
})
