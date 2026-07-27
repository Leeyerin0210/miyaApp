/**
 * D-Day 제목과 날짜 규칙. 앱의 DDayCalculator와 같은 동작이어야 한다.
 *
 * 두 언어에 같은 로직이 있는 것이 이 기능의 주된 위험이라, 테스트 케이스 이름을
 * 양쪽에서 맞춰 뒀다. 한쪽만 고치면 관리자 미리보기와 실제 표시가 어긋난다.
 */

/** 제목에 쓰는 회차 치환 토큰. */
export const OCCURRENCE_TOKEN = '{n}'

/** 다음에 이 기념일이 오는 날. 오늘이 그 날이면 오늘. */
export function nextOccurrence(
  dateStr: string,
  repeatsYearly: boolean,
  today: Date,
): Date | null {
  const [y, m, d] = dateStr.split('-').map(Number)
  if (!y || !m || !d || m > 12 || d > 31) return null
  if (!repeatsYearly) return new Date(y, m - 1, d)

  const midnight = new Date(today.getFullYear(), today.getMonth(), today.getDate())
  const thisYear = new Date(today.getFullYear(), m - 1, d)
  if (thisYear.getTime() < midnight.getTime()) return new Date(today.getFullYear() + 1, m - 1, d)
  return thisYear
}

/** 몇 번째 기념일인지. 셀 수 없으면 null. 0 이하도 null. */
export function occurrenceNumber(
  next: Date | null,
  baseYear: number | null,
  repeatsYearly: boolean,
): number | null {
  if (!next || !repeatsYearly || baseYear == null) return null
  const n = next.getFullYear() - baseYear
  return n > 0 ? n : null
}

/**
 * 제목의 토큰을 회차로 바꾼다. 회차가 없으면 토큰을 지운다.
 *
 * "미야의 {n}주년"이 "미야의 주년"이 되어 어색할 수 있지만, 토큰을 그대로
 * 노출하는 것보다는 낫다. 미리보기가 저장 전에 이 문장을 그대로 보여준다.
 */
export function applyOccurrenceToken(title: string, n: number | null): string {
  if (!title.includes(OCCURRENCE_TOKEN)) return title
  return title
    .split(OCCURRENCE_TOKEN)
    .join(n === null ? '' : String(n))
    .replace(/\s{2,}/g, ' ')
    .trim()
}
