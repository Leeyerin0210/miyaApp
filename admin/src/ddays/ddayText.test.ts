import { describe, expect, test } from 'vitest'
import { applyOccurrenceToken, nextOccurrence, occurrenceNumber } from './ddayText'

const today = new Date(2026, 6, 27) // 2026-07-27

describe('nextOccurrence', () => {
  test('매년 반복이 아니면 저장된 날짜를 그대로 쓴다', () => {
    expect(nextOccurrence('2026-02-10', false, today)).toEqual(new Date(2026, 1, 10))
  })

  test('올해 아직 안 온 날은 올해가 다음 발생일이다', () => {
    expect(nextOccurrence('2020-09-06', true, today)).toEqual(new Date(2026, 8, 6))
  })

  test('올해 이미 지난 날은 내년이 다음 발생일이다', () => {
    expect(nextOccurrence('2020-02-10', true, today)).toEqual(new Date(2027, 1, 10))
  })

  test('오늘이 기념일이면 다음 발생일은 오늘이다', () => {
    expect(nextOccurrence('2020-07-27', true, today)).toEqual(new Date(2026, 6, 27))
  })

  test('날짜 형식이 어긋나면 null', () => {
    expect(nextOccurrence('', true, today)).toBeNull()
    expect(nextOccurrence('2020-13', true, today)).toBeNull()
  })
})

describe('occurrenceNumber', () => {
  test('회차는 다음 발생 연도에서 기준 연도를 뺀 값이다', () => {
    expect(occurrenceNumber(new Date(2026, 8, 6), 2024, true)).toBe(2)
  })

  test('매년 반복이 아니면 회차가 없다', () => {
    expect(occurrenceNumber(new Date(2026, 8, 6), 2024, false)).toBeNull()
  })

  test('기준 연도가 없으면 회차가 없다', () => {
    expect(occurrenceNumber(new Date(2026, 8, 6), null, true)).toBeNull()
  })

  test('기준 연도가 다음 발생 연도 이상이면 회차가 없다', () => {
    expect(occurrenceNumber(new Date(2026, 8, 6), 2026, true)).toBeNull()
    expect(occurrenceNumber(new Date(2026, 8, 6), 2030, true)).toBeNull()
  })

  test('다음 발생일이 없으면 회차가 없다', () => {
    expect(occurrenceNumber(null, 2024, true)).toBeNull()
  })
})

describe('applyOccurrenceToken', () => {
  test('토큰을 회차로 바꾼다', () => {
    expect(applyOccurrenceToken('미야의 {n}주년 기념일!', 2)).toBe('미야의 2주년 기념일!')
  })

  test('토큰이 없으면 제목을 그대로 둔다', () => {
    expect(applyOccurrenceToken('미야의 생일!', 2)).toBe('미야의 생일!')
    expect(applyOccurrenceToken('미야의 생일!', null)).toBe('미야의 생일!')
  })

  test('토큰이 여러 개면 전부 바꾼다', () => {
    expect(applyOccurrenceToken('{n}주년 - {n}번째', 2)).toBe('2주년 - 2번째')
  })

  test('회차가 없으면 토큰을 지우고 공백을 정리한다', () => {
    expect(applyOccurrenceToken('미야의 {n} 기념일!', null)).toBe('미야의 기념일!')
  })
})
