import { describe, expect, it } from 'vitest'
import { daysUntil, describeGrant, effectiveMonths, endOfDayKstMs, validateGrant } from './format'

const DAY = 24 * 60 * 60_000
const NOW = Date.parse('2026-12-09T03:00:00+09:00')

describe('daysUntil', () => {
  it('남은 날은 올림', () => {
    expect(daysUntil(NOW + 1, NOW)).toBe(1)
    expect(daysUntil(NOW + DAY, NOW)).toBe(1)
    expect(daysUntil(NOW + DAY + 1, NOW)).toBe(2)
  })
  it('딱 지금이면 0', () => {
    expect(daysUntil(NOW, NOW)).toBe(0)
  })
  it('이미 지났으면 0 이하', () => {
    expect(daysUntil(NOW - 1, NOW)).toBeLessThanOrEqual(0)
  })
})

describe('endOfDayKstMs', () => {
  it('그날 한국 시각 23:59:59.999', () => {
    expect(endOfDayKstMs('2026-12-31')).toBe(Date.parse('2026-12-31T23:59:59.999+09:00'))
  })
  it('형식이 틀리면 null', () => {
    expect(endOfDayKstMs('')).toBeNull()
    expect(endOfDayKstMs('2026-13-40')).toBeNull()
  })
  it('없는 날짜(02-31)는 null', () => {
    expect(endOfDayKstMs('2026-02-31')).toBeNull()
  })
})

describe('describeGrant', () => {
  const until = Date.parse('2026-12-31T12:00:00+09:00')
  it('개월 · 만료일 · 사유', () => {
    expect(describeGrant({ grantedSubMonth: 3, grantedUntilMs: until, grantNote: '시험용' }, NOW)).toBe(
      '3개월 · 2026-12-31까지 · 시험용',
    )
  })
  it('사유가 없으면 생략', () => {
    expect(describeGrant({ grantedSubMonth: 3, grantedUntilMs: until, grantNote: null }, NOW)).toBe(
      '3개월 · 2026-12-31까지',
    )
  })
  it('만료가 지난 권한은 만료됨', () => {
    expect(describeGrant({ grantedSubMonth: 3, grantedUntilMs: NOW - 1, grantNote: null }, NOW)).toBe(
      '만료됨 (3개월)',
    )
  })
  it('권한이 없으면 없음', () => {
    expect(describeGrant({ grantedSubMonth: null, grantedUntilMs: null, grantNote: null }, NOW)).toBe('없음')
  })
})

describe('effectiveMonths', () => {
  const g = (m: number | null, until: number | null) => ({ grantedSubMonth: m, grantedUntilMs: until })
  it('만료 전 권한이 더 크면 권한', () => {
    expect(effectiveMonths({ subMonth: 1, ...g(5, NOW + DAY) }, NOW)).toBe(5)
  })
  it('실제가 더 크면 실제', () => {
    expect(effectiveMonths({ subMonth: 7, ...g(5, NOW + DAY) }, NOW)).toBe(7)
  })
  it('만료된 권한은 무시(경계 포함)', () => {
    expect(effectiveMonths({ subMonth: 1, ...g(5, NOW) }, NOW)).toBe(1)
    expect(effectiveMonths({ subMonth: 1, ...g(5, NOW - 1) }, NOW)).toBe(1)
  })
  it('권한 없음', () => {
    expect(effectiveMonths({ subMonth: 2, ...g(null, null) }, NOW)).toBe(2)
  })
})

describe('validateGrant', () => {
  const ok = { months: 3, untilMs: NOW + DAY, note: '메모' }
  it('정상 입력은 통과', () => {
    expect(validateGrant(ok, NOW)).toBeNull()
  })
  it('개월수는 0..120 정수', () => {
    expect(validateGrant({ ...ok, months: -1 }, NOW)).not.toBeNull()
    expect(validateGrant({ ...ok, months: 121 }, NOW)).not.toBeNull()
    expect(validateGrant({ ...ok, months: 1.5 }, NOW)).not.toBeNull()
    expect(validateGrant({ ...ok, months: 120 }, NOW)).toBeNull()
  })
  it('개월수가 있으면 만료일은 미래여야 함', () => {
    expect(validateGrant({ ...ok, untilMs: null }, NOW)).not.toBeNull()
    expect(validateGrant({ ...ok, untilMs: NOW }, NOW)).not.toBeNull()
  })
  it('회수(0)는 만료일 없이 통과', () => {
    expect(validateGrant({ months: 0, untilMs: null, note: '' }, NOW)).toBeNull()
  })
  it('사유는 200자까지', () => {
    expect(validateGrant({ ...ok, note: 'a'.repeat(200) }, NOW)).toBeNull()
    expect(validateGrant({ ...ok, note: 'a'.repeat(201) }, NOW)).not.toBeNull()
  })
})
