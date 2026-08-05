import { afterEach, describe, expect, test, vi } from 'vitest'
import {
  buildDateRange, buildWeekLabel, buildWeekModel, currentMonday, formatTime, mondayOf, parseIso,
} from './buildWeekModel'

// 이 파일이 검증하는 것 하나가 "UTC가 아니라 로컬 달력으로 읽는가"라서 시간대를 고정한다.
// 돌리는 사람의 시간대에 따라 통과/실패가 갈리면 잡으려는 버그를 못 잡는다. 모듈은
// 불러올 때 날짜를 만들지 않으므로, 테스트가 돌기 전에 여기서 바꿔 두면 된다.
//
// process.env를 직접 건드리지 않는 이유는 타입이다. 앱 tsconfig는 types를
// ["vite/client"]로 좁혀 두어 Node 전역이 없고, 그대로 쓰면 tsc -b가 빌드에서 막는다.
// vi.stubEnv는 vitest가 타입까지 주면서 같은 일을 한다.
vi.stubEnv('TZ', 'Asia/Seoul')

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
  test('해를 넘겨도 12월과 1월을 그대로 적는다', () => {
    // 연도는 적지 않는다. 영수증 날짜칸이 좁아서 넣을 자리가 없고, 스케줄표는
    // 그 주에만 쓰는 물건이라 연도가 없어도 헷갈릴 일이 없다.
    expect(buildDateRange('2025-12-29')).toBe('12/29~1/4')
    expect(buildDateRange('2030-12-30')).toBe('12/30~1/5')
  })
})

describe('buildWeekLabel', () => {
  test('그 달 첫 주는 1주다', () => {
    expect(buildWeekLabel('2026-08-03')).toBe('2026 8월 1주')
  })
  test('주가 넘어가면 주차가 오른다', () => {
    expect(buildWeekLabel('2026-08-10')).toBe('2026 8월 2주')
    expect(buildWeekLabel('2026-08-24')).toBe('2026 8월 4주')
  })
  test('달을 걸친 주는 나흘 이상 걸친 달로 센다', () => {
    // 7/27~8/2는 닷새가 7월이라 7월의 마지막 주고,
    // 6/29~7/5는 닷새가 7월이라 6월 5주가 아니라 7월 1주다.
    expect(buildWeekLabel('2026-07-27')).toBe('2026 7월 5주')
    expect(buildWeekLabel('2026-06-29')).toBe('2026 7월 1주')
  })
  test('해를 걸친 주는 새해 1주다', () => {
    expect(buildWeekLabel('2025-12-29')).toBe('2026 1월 1주')
    expect(buildWeekLabel('2030-12-30')).toBe('2031 1월 1주')
  })
})

describe('mondayOf', () => {
  test('월요일은 그대로 둔다', () => {
    expect(mondayOf('2026-08-03')).toBe('2026-08-03')
  })
  test('주중은 그 주 월요일로 당긴다', () => {
    expect(mondayOf('2026-08-06')).toBe('2026-08-03')
  })
  test('일요일은 엿새 전이 월요일이다', () => {
    expect(mondayOf('2026-08-09')).toBe('2026-08-03')
  })
  test('해를 넘어가도 맞다', () => {
    expect(mondayOf('2026-01-01')).toBe('2025-12-29')
  })
  test('빈 값이면 null이다', () => {
    // 크롬에서 <input type="date">를 비우면 빈 문자열이 온다. 예전에는 이때
    // "NaN-NaN-NaN"을 돌려줬고, 그 값이 카드 일곱 장에 그대로 찍힌 PNG가 나왔다.
    expect(mondayOf('')).toBeNull()
  })
  test('날짜가 아니면 null이다', () => {
    expect(mondayOf('오늘')).toBeNull()
    expect(mondayOf('2026-08')).toBeNull()
  })
})

describe('currentMonday', () => {
  afterEach(() => { vi.useRealTimers() })

  test('KST 월요일 새벽에도 이번 주 월요일이다', () => {
    // UTC로는 아직 일요일(2026-08-02)인 시각. toISOString()으로 오늘을 구하면
    // 지난주 월요일(2026-07-27)이 나온다 — 로컬 달력으로 읽어야 한다.
    vi.useFakeTimers()
    vi.setSystemTime(new Date('2026-08-02T18:00:00Z'))
    expect(new Date().toISOString().slice(0, 10)).toBe('2026-08-02')
    expect(currentMonday()).toBe('2026-08-03')
  })

  test('언제 불러도 월요일을 돌려준다', () => {
    expect(parseIso(currentMonday()).getDay()).toBe(1)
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

  // 화면에서 일정을 고쳐 저장하려면 어느 문서인지와 원래 시각을 알아야 한다.
  // 표시용 "PM 01:00"을 거꾸로 파싱하는 길로 가면 사람이 아무 글자나 넣는 순간 깨진다.
  test('일정이 있는 날은 문서 id와 원래 시각을 함께 들고 온다', () => {
    const model = buildWeekModel('2026-08-03', [
      { id: 'doc1', date: '2026-08-03', startTime: '13:00', title: '일함' },
    ])
    expect(model.cards[0].id).toBe('doc1')
    expect(model.cards[0].startTime).toBe('13:00')
    expect(model.cards[0].time).toBe('PM 01:00')
  })

  test('일정이 없는 날은 id가 null이고 시각이 비어 있다', () => {
    const model = buildWeekModel('2026-08-03', [])
    expect(model.cards[0].id).toBeNull()
    expect(model.cards[0].startTime).toBe('')
  })

  test('시간 미정 일정도 id는 들고 오되 시각은 비운다', () => {
    const model = buildWeekModel('2026-08-03', [
      { id: 'doc2', date: '2026-08-03', startTime: null, title: '미정' },
    ])
    expect(model.cards[0].id).toBe('doc2')
    expect(model.cards[0].startTime).toBe('')
    expect(model.cards[0].time).toBe('')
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
