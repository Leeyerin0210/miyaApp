export type DayKey = 'mon' | 'tue' | 'wed' | 'thu' | 'fri' | 'sat' | 'sun'

const DAY_ORDER: DayKey[] = ['mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun']

/** 화면과 경고 문구에서 쓰는 요일 이름. 두 곳이 갈리지 않게 여기 한 곳에 둔다. */
export const DAY_LABEL: Record<DayKey, string> = {
  mon: '월', tue: '화', wed: '수', thu: '목', fri: '금', sat: '토', sun: '일',
}

export interface ScheduleInput {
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
  time: string
}

export interface WeekModel {
  cards: DayCard[]
  dateRange: string
  /** 일정이 둘 이상이라 첫 번째만 쓴 날. 화면에서 알려 준다. */
  duplicateDates: string[]
}

/** "2026-08-03" → Date (자정, 로컬). 시간대 때문에 하루씩 밀리지 않게 직접 만든다. */
function parseIso(iso: string): Date {
  const [y, m, d] = iso.split('-').map(Number)
  return new Date(y, m - 1, d)
}

function toIso(date: Date): string {
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${date.getFullYear()}-${m}-${d}`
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

export function buildWeekModel(mondayIso: string, schedules: ScheduleInput[]): WeekModel {
  const monday = parseIso(mondayIso)
  const duplicateDates: string[] = []

  const cards = DAY_ORDER.map((day, index) => {
    const date = new Date(monday)
    date.setDate(date.getDate() + index)
    const iso = toIso(date)

    const sameDay = schedules.filter((s) => s.date === iso)
    if (sameDay.length === 0) {
      return { day, date: iso, on: false, title: '', subtitle: '', time: '' }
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
    }
  })

  return { cards, dateRange: buildDateRange(mondayIso), duplicateDates }
}
