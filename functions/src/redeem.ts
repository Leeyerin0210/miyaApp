/**
 * 코드 개방의 순수 판정 로직.
 *
 * Firestore·네트워크에 닿지 않는 부분만 모아 둔 이유는 단위 테스트를 위해서다.
 * 실제 읽기·쓰기는 index.ts가 담당한다.
 */

/** 1분 안에 이만큼 실패하면 막는다. */
export const MAX_FAILURES_PER_MINUTE = 5;
/** 1시간 안에 이만큼 실패하면 막는다. */
export const MAX_FAILURES_PER_HOUR = 20;

const MINUTE_MS = 60_000;
const HOUR_MS = 60 * MINUTE_MS;

/**
 * 입력 코드를 문서 ID로 쓸 수 있는 형태로 다듬는다.
 *
 * 코드는 항상 대문자로 저장한다(관리자 웹도 대문자로 발급·저장한다). 유저가
 * 소문자로 입력해도 통과시키기 위해서다. 형식이 어긋나면 null.
 */
export function normalizeCode(raw: unknown): string | null {
  if (typeof raw !== "string") return null;
  const trimmed = raw.trim().toUpperCase();
  return /^[A-Z0-9]{4,32}$/.test(trimmed) ? trimmed : null;
}

/** 한 시간이 지난 실패 기록은 버린다. 문서가 무한정 커지지 않게 한다. */
export function pruneFailures(failures: number[], now: number): number[] {
  return failures.filter((at) => now - at < HOUR_MS);
}

/** 분당·시간당 한도 중 하나라도 넘었으면 true. */
export function isRateLimited(failures: number[], now: number): boolean {
  const inLastMinute = failures.filter((at) => now - at < MINUTE_MS).length;
  const inLastHour = failures.filter((at) => now - at < HOUR_MS).length;
  return inLastMinute >= MAX_FAILURES_PER_MINUTE || inLastHour >= MAX_FAILURES_PER_HOUR;
}

export interface CodeDoc {
  themeId?: unknown;
  active?: unknown;
}

/**
 * 코드 문서가 개방에 쓸 수 있는 상태인지 본다.
 *
 * 없는 코드·비활성 코드·themeId가 빠진 코드를 구분하지 않고 모두 null을 준다.
 * 호출부가 어떤 경우든 같은 에러를 내보내야 어떤 코드가 존재하는지 유추할 수 없다.
 */
export function themeIdForCode(doc: CodeDoc | undefined): string | null {
  if (!doc) return null;
  if (doc.active !== true) return null;
  const themeId = doc.themeId;
  if (typeof themeId !== "string" || themeId.trim() === "") return null;
  return themeId;
}
