import { describe, expect, test } from 'vitest'
import { buildDateRange, buildWeekModel, formatTime } from './buildWeekModel'

describe('formatTime', () => {
  test('오후를 PM으로 적는다', () => {
    expect(formatTime('20:00')).toBe('PM 08:00')
  })
  test('오후 1시는 PM 01:00이다', () => {
    expect(formatTime('13:00')).toBe('PM 01:00')
  })
  test('정오는 PM 12:00이다', () => {
    expect(formatTime('12:00')).toBe('PM 12:00')
  })
  test('자정은 AM 12:00이다', () => {
    expect(formatTime('00:00')).toBe('AM 12:00')
  })
  test('오전은 AM으로 적는다', () => {
    expect(formatTime('09:30')).toBe('AM 09:30')
  })
})

describe('buildDateRange', () => {
  test('같은 달이면 일자만 적는다', () => {
    expect(buildDateRange('2026-08-03')).toBe('3~9')
  })
  test('달을 넘기면 월을 함께 적는다', () => {
    expect(buildDateRange('2026-07-27')).toBe('7/27~8/2')
  })
})

describe('buildWeekModel', () => {
  const schedules = [
    { date: '2026-08-03', startTime: '13:00', title: '미야미야 진짜일함', description: '진짜로오늘은일할꺼니까' },
    { date: '2026-08-06', startTime: '20:00', title: '너목장 해보기', description: null },
  ]

  test('일곱 장을 월요일부터 만든다', () => {
    const model = buildWeekModel('2026-08-03', schedules)
    expect(model.cards.map((c) => c.day)).toEqual(['mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun'])
  })

  test('일정이 있는 날은 ON, 없는 날은 OFF다', () => {
    const model = buildWeekModel('2026-08-03', schedules)
    expect(model.cards.find((c) => c.day === 'mon')?.on).toBe(true)
    expect(model.cards.find((c) => c.day === 'thu')?.on).toBe(true)
    expect(model.cards.find((c) => c.day === 'tue')?.on).toBe(false)
  })

  test('제목과 부제와 시간을 채운다', () => {
    const mon = buildWeekModel('2026-08-03', schedules).cards[0]
    expect(mon.title).toBe('미야미야 진짜일함')
    expect(mon.subtitle).toBe('진짜로오늘은일할꺼니까')
    expect(mon.time).toBe('PM 01:00')
  })

  test('부제가 없으면 빈 문자열이다', () => {
    const thu = buildWeekModel('2026-08-03', schedules).cards[3]
    expect(thu.subtitle).toBe('')
  })

  test('시간 미정이면 시간 자리를 비운다', () => {
    const model = buildWeekModel('2026-08-03', [
      { date: '2026-08-03', startTime: null, title: '미정 방송' },
    ])
    expect(model.cards[0].time).toBe('')
  })

  test('한 날에 일정이 둘이면 이른 시각을 쓰고 그 날짜를 알린다', () => {
    const model = buildWeekModel('2026-08-03', [
      { date: '2026-08-03', startTime: '20:00', title: '늦은 것' },
      { date: '2026-08-03', startTime: '13:00', title: '이른 것' },
    ])
    expect(model.cards[0].title).toBe('이른 것')
    expect(model.duplicateDates).toEqual(['2026-08-03'])
  })

  test('그 주 밖의 일정은 무시한다', () => {
    const model = buildWeekModel('2026-08-03', [
      { date: '2026-08-10', startTime: '20:00', title: '다음 주' },
    ])
    expect(model.cards.every((c) => !c.on)).toBe(true)
  })
})
