export type DayKey = 'mon' | 'tue' | 'wed' | 'thu' | 'fri' | 'sat' | 'sun'

const DAY_ORDER: DayKey[] = ['mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun']

/** 화면과 경고 문구에서 쓰는 요일 이름. 두 곳이 갈리지 않게 여기 한 곳에 둔다. */
export const DAY_LABEL: Record<DayKey, string> = {
  mon: '월', tue: '화', wed: '수', thu: '목', fri: '금', sat: '토', sun: '일',
}

export interface ScheduleInput {
  /** Firestore 문서 id. 이 화면에서 일정을 고쳐 저장할 때 어느 문서인지 알아야 한다. */
  id?: string
  date: string          // "2026-08-03"
  startTime?: string | null  // "20:00"
  title: string
  description?: string | null
}

export interface DayCard {
  day: DayKey
  date: string
  on: boolean
  title: string
  subtitle: string
  /** 이미지에 그릴 문구. "PM 08:00" 꼴이다. */
  time: string
  /**
   * 저장할 때 쓰는 원래 시각("20:00"). 화면은 이 값을 `<input type="time">`으로
   * 다루고, 이미지에 그릴 때만 [formatTime]으로 바꾼다. 표시용 문구를 거꾸로
   * 되돌리려 들면 "PM 08:00"을 파싱해야 해서 사람이 아무 글자나 넣는 순간 깨진다.
   */
  startTime: string
  /** 그 날에 걸린 Firestore 문서 id. 일정이 없으면 null이고, 저장하면 새로 만든다. */
  id: string | null
}

export interface WeekModel {
  cards: DayCard[]
  dateRange: string
  /** 일정이 둘 이상이라 첫 번째만 쓴 날. 화면에서 알려 준다. */
  duplicateDates: string[]
}

/** "2026-08-03" → Date (자정, 로컬). 시간대 때문에 하루씩 밀리지 않게 직접 만든다. */
export function parseIso(iso: string): Date {
  const [y, m, d] = iso.split('-').map(Number)
  return new Date(y, m - 1, d)
}

/** Date → "2026-08-03". 로컬 달력 기준이다 — toISOString()은 UTC라 쓰면 안 된다. */
export function toIso(date: Date): string {
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${date.getFullYear()}-${m}-${d}`
}

/** 그 날이 속한 주의 월요일로 옮긴다. 일요일이면 엿새 전이 월요일이다. */
function toMonday(date: Date): Date {
  const monday = new Date(date)
  monday.setDate(monday.getDate() - ((monday.getDay() + 6) % 7))
  return monday
}

/**
 * 주어진 날짜가 속한 주의 월요일. 날짜로 읽히지 않으면 null이다.
 *
 * `<input type="date">`는 크롬에서 비울 수 있고, 그때 값은 빈 문자열이다. 막지 않으면
 * "NaN-NaN-NaN"이 나와 카드 일곱 장과 날짜 범위에 그대로 찍힌 PNG가 만들어진다.
 * 부르는 쪽은 null이면 이전 값을 그대로 두면 된다.
 */
export function mondayOf(iso: string): string | null {
  const date = parseIso(iso)
  if (Number.isNaN(date.getTime())) return null
  return toIso(toMonday(date))
}

/**
 * 오늘이 속한 주의 월요일. 화면의 초기값이다.
 *
 * new Date().toISOString()으로 오늘 날짜를 만들면 안 된다. 그건 UTC 날짜라
 * KST 월요일 오전 0~9시에는 아직 일요일이고, 그러면 초기값이 지난주가 된다.
 * parseIso가 로컬로 읽는 것과 짝이 맞아야 한다.
 */
export function currentMonday(): string {
  return toIso(toMonday(new Date()))
}

export function formatTime(hhmm: string): string {
  const [h, m] = hhmm.split(':').map(Number)
  const meridiem = h < 12 ? 'AM' : 'PM'
  // 0시와 12시는 12로 적는다. 나머지는 12로 나눈 나머지다.
  const hour12 = h % 12 === 0 ? 12 : h % 12
  return `${meridiem} ${String(hour12).padStart(2, '0')}:${String(m).padStart(2, '0')}`
}

export function buildDateRange(mondayIso: string): string {
  const start = parseIso(mondayIso)
  const end = new Date(start)
  end.setDate(end.getDate() + 6)
  // 같은 달이면 일자만 적는 것이 원본 디자인("1~7")이다.
  if (start.getMonth() === end.getMonth()) {
    return `${start.getDate()}~${end.getDate()}`
  }
  return `${start.getMonth() + 1}/${start.getDate()}~${end.getMonth() + 1}/${end.getDate()}`
}

/**
 * 그 주를 부르는 이름. "2026 8월 1주" 꼴이고 내려받는 파일 이름에 쓴다.
 *
 * 달을 걸친 주는 목요일이 있는 달의 주로 센다. 목요일은 월~일의 한가운데라
 * 그 달에 나흘 이상 걸친 쪽이 반드시 이긴다 — 7/27~8/2는 "7월 5주"고,
 * 6/29~7/5는 이레 중 닷새가 7월이라 "7월 1주"다. 월요일이 속한 달로 세면
 * 뒤쪽이 "6월 5주"가 되어 7월 첫 주 스케줄표가 6월 파일로 떨어진다.
 *
 * 주차는 그 달 1일이 낀 주가 1주다. 한 달의 목요일은 1~7일 사이에서 시작해
 * 이레마다 오므로 목요일 날짜를 7로 나눠 올리면 그대로 주차가 된다.
 */
export function buildWeekLabel(mondayIso: string): string {
  const thursday = parseIso(mondayIso)
  thursday.setDate(thursday.getDate() + 3)
  const week = Math.ceil(thursday.getDate() / 7)
  return `${thursday.getFullYear()} ${thursday.getMonth() + 1}월 ${week}주`
}

export function buildWeekModel(mondayIso: string, schedules: ScheduleInput[]): WeekModel {
  const monday = parseIso(mondayIso)
  const duplicateDates: string[] = []

  const cards = DAY_ORDER.map((day, index) => {
    const date = new Date(monday)
    date.setDate(date.getDate() + index)
    const iso = toIso(date)

    const sameDay = schedules.filter((s) => s.date === iso)
    if (sameDay.length === 0) {
      return { day, date: iso, on: false, title: '', subtitle: '', time: '', startTime: '', id: null }
    }
    if (sameDay.length > 1) duplicateDates.push(iso)

    // 카드는 하루 한 장뿐이라 하나를 골라야 한다. 그날의 대표 방송은 대개 첫 방송이다.
    // 시간이 없는 일정은 뒤로 민다.
    const chosen = [...sameDay].sort((a, b) =>
      (a.startTime ?? '99:99').localeCompare(b.startTime ?? '99:99'))[0]

    return {
      day,
      date: iso,
      on: true,
      title: chosen.title,
      subtitle: chosen.description ?? '',
      time: chosen.startTime ? formatTime(chosen.startTime) : '',
      startTime: chosen.startTime ?? '',
      id: chosen.id ?? null,
    }
  })

  return { cards, dateRange: buildDateRange(mondayIso), duplicateDates }
}
