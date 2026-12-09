import type { LiveState } from "./liveState.js";

// Firestore Timestamp를 직접 import하지 않도록 toMillis()만 본다(테스트에서 firebase-admin 초기화가 필요 없게).
const ms = (t: unknown): number | null =>
  t !== null && typeof t === "object" && typeof (t as { toMillis?: unknown }).toMillis === "function"
    ? (t as { toMillis(): number }).toMillis()
    : null;

/**
 * liveStatus/miya 문서를 [LiveState]로 바꾼다.
 *
 * status가 "OPEN"/"CLOSE"가 아니면(손으로 고치다 오타를 냈거나 필드가 빠진 경우) null을 돌려준다.
 * 이를 CLOSE로 읽으면 방송 중일 때 다음 조회가 CLOSE→OPEN 전이가 되어 전원에게 알림이 간다.
 * null이면 decide()의 첫 조회 규칙대로 상태만 기록하고 알리지 않는다.
 */
export function toLiveState(d: Record<string, unknown> | undefined): LiveState | null {
  if (d === undefined) return null;
  if (d.status !== "OPEN" && d.status !== "CLOSE") return null;
  return {
    status: d.status,
    liveTitle: typeof d.liveTitle === "string" ? d.liveTitle : "",
    openedAt: ms(d.openedAt),
    lastNotifiedAt: ms(d.lastNotifiedAt),
    checkedAt: ms(d.checkedAt) ?? 0,
  };
}
