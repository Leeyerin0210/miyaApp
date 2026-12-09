/** 치지직 연동·회원 권한 화면이 쓰는 순수 함수. 서버 규칙(functions/src/memberSync.ts, subscription.ts)과 맞춘다. */

const DAY_MS = 24 * 60 * 60_000
const KST_OFFSET_MS = 9 * 60 * 60_000
export const MAX_GRANT_MONTHS = 120
export const MAX_NOTE_LENGTH = 200

/** 남은 날 수(올림). 이미 지났으면 0 이하. */
export function daysUntil(ms: number, now: number): number {
  return Math.ceil((ms - now) / DAY_MS)
}

/** 한국 시각 기준 YYYY-MM-DD. */
function formatKstDate(ms: number): string {
  return new Date(ms + KST_OFFSET_MS).toISOString().slice(0, 10)
}

/** 날짜 입력("YYYY-MM-DD")을 그날 한국 시각 끝(23:59:59.999)의 ms로. 형식이 틀리면 null. */
export function endOfDayKstMs(date: string): number | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) return null
  const ms = Date.parse(`${date}T23:59:59.999+09:00`)
  if (Number.isNaN(ms) || formatKstDate(ms) !== date) return null // 2026-02-31 같은 날짜 거르기
  return ms
}

export interface GrantFields {
  grantedSubMonth: number | null
  grantedUntilMs: number | null
  grantNote: string | null
}

/** 예: "3개월 · 2026-12-31까지 · 시험용". 만료가 지났으면 "만료됨 (3개월)". */
export function describeGrant(m: GrantFields, now: number): string {
  if (m.grantedSubMonth == null || m.grantedUntilMs == null) return '없음'
  if (m.grantedUntilMs <= now) return `만료됨 (${m.grantedSubMonth}개월)`
  const parts = [`${m.grantedSubMonth}개월`, `${formatKstDate(m.grantedUntilMs)}까지`]
  if (m.grantNote) parts.push(m.grantNote)
  return parts.join(' · ')
}

/** 실제 구독 개월수와 만료 전 권한 중 큰 쪽. 서버 effectiveSubMonth와 같은 규칙. */
export function effectiveMonths(
  m: { subMonth: number } & Pick<GrantFields, 'grantedSubMonth' | 'grantedUntilMs'>,
  now: number,
): number {
  const active = m.grantedSubMonth != null && m.grantedUntilMs != null && m.grantedUntilMs > now
  return active ? Math.max(m.subMonth, m.grantedSubMonth!) : m.subMonth
}

export interface GrantInput {
  months: number
  untilMs: number | null
  note: string
}

/** 서버 grantSubMonth와 같은 규칙. 문제가 있으면 한국어 메시지, 없으면 null. */
export function validateGrant(input: GrantInput, now: number): string | null {
  const { months, untilMs, note } = input
  if (!Number.isInteger(months) || months < 0 || months > MAX_GRANT_MONTHS) {
    return `개월수는 0~${MAX_GRANT_MONTHS} 사이의 정수여야 해요`
  }
  if (note.length > MAX_NOTE_LENGTH) return `사유는 ${MAX_NOTE_LENGTH}자까지만 쓸 수 있어요`
  if (months > 0 && (untilMs == null || !Number.isFinite(untilMs) || untilMs <= now)) {
    return '만료일은 오늘 이후여야 해요'
  }
  return null
}
