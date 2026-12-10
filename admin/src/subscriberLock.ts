/**
 * 구독자 전용 잠금(`minSubMonth`)의 순수 로직.
 *
 * 문서(themes·voicePacks)에는 숫자로, Storage 파일에는 커스텀 메타데이터 문자열로
 * 같은 값을 둔다. storage.rules가 메타데이터와 팬의 클레임 `subMonth`를 비교한다.
 */

/** 잠금 개월수의 상한. 입력 실수(예: 1200)를 거르는 용도다. */
export const MAX_MIN_SUB_MONTH = 120

/**
 * 입력칸 문자열을 잠금 개월수로 바꾼다. 빈칸·0은 공개(null).
 *
 * 올바르지 않은 값(음수·소수·121 이상·숫자가 아닌 것)은 null로 흘리지 않고
 * **던진다.** null은 "모두에게 공개"라서, 오타가 조용히 잠금을 푸는 일을 막는다.
 */
export function normalizeMinSubMonth(input: string): number | null {
  const text = input.trim()
  if (text === '') return null
  if (!/^\d+$/.test(text)) throw new RangeError('구독 개월수는 1~120 사이의 정수로 적어 주세요')
  const n = Number(text)
  if (n === 0) return null
  if (n > MAX_MIN_SUB_MONTH) throw new RangeError('구독 개월수는 1~120 사이의 정수로 적어 주세요')
  return n
}

/** `updateMetadata`에 넘길 값. null이면 `minSubMonth` 키를 지운다. */
export function lockMetadata(min: number | null): { customMetadata: Record<string, string | null> } {
  return { customMetadata: { minSubMonth: min === null ? null : String(min) } }
}

/**
 * 본 이미지가 바뀌었거나 저장할 때 미리보기 표지를 (다시) 만들어야 하는가.
 * 잠긴 스킨이고, 표지가 없거나 자동으로 만든 것일 때만 만든다. 직접 올린 표지는 덮지 않는다.
 */
export function shouldRegenerateCover(s: {
  locked: boolean
  coverImage?: string
  coverAuto?: boolean
}): boolean {
  return s.locked && (!s.coverImage || s.coverAuto === true)
}

/** 업로드 때 함께 찍을 메타데이터. 공개면 undefined(찍지 않는다). */
export function uploadLockMetadata(min: number | null | undefined): Record<string, string> | undefined {
  return min ? { minSubMonth: String(min) } : undefined
}

/**
 * 기본 테마에 잠금을 걸 수 없다. 기본 테마는 비구독자의 첫 화면이라 누구나 열 수 있어야 한다.
 * 충돌이면 보여 줄 문구, 아니면 null.
 */
export function defaultLockConflict(isDefault: boolean, min: number | null): string | null {
  return isDefault && min ? '기본 테마에는 잠금을 걸 수 없어요' : null
}
