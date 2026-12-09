import { decide, type FetchResult, type LiveState } from "./liveState.js";
import { findScheduleNear, type ScheduleDoc } from "./scheduleMatch.js";

export interface PollDeps {
  fetchStatus(): Promise<FetchResult>;
  /**
   * 상태 문서를 읽고(없으면 null) write로 쓰는 트랜잭션. fn은 재시도될 수 있으니
   * 안에서 전송 같은 부수효과를 만들지 않는다.
   */
  runTransaction<T>(fn: (state: LiveState | null, write: (s: LiveState) => void) => Promise<T>): Promise<T>;
  /** 전송에 성공한 뒤 lastNotifiedAt만 갱신한다(두 번째 작은 쓰기). */
  markNotified(at: number): Promise<void>;
  loadSchedulesAround(nowMs: number): Promise<ScheduleDoc[]>;
  send(payload: Record<string, string>): Promise<void>;
  now(): number;
  /** 로그에는 이유·결과·liveKey만 남긴다. 토큰 등 비밀은 넣지 않는다. */
  log: {
    info(msg: string, data?: object): void;
    warn(msg: string, data?: object): void;
    error(msg: string, data?: object): void;
  };
}

const DEFAULT_TITLE = "미야 방송";

/**
 * 한 번의 폴링.
 *
 * 전송은 트랜잭션 밖에서 한다 — 트랜잭션 재시도로 같은 알림이 두 번 나가지 않게.
 * 알려야 할 때도 트랜잭션은 lastNotifiedAt을 이전 값 그대로 쓰고, 전송이 성공한 뒤에야
 * markNotified로 갱신한다. 전송이 실패하면 OPEN 상태만 남기고 예외를 다시 던진다
 * (Function 로그에 남도록; 다음 분에는 이미 OPEN이라 재전송되지 않는다).
 */
export async function runPoll(deps: PollDeps): Promise<"notified" | "updated" | "skipped"> {
  const fetched = await deps.fetchStatus();
  const now = deps.now();
  if (!fetched.ok) deps.log.warn("chzzk fetch failed", { reason: fetched.reason });

  const outcome = await deps.runTransaction(async (prev, write) => {
    const d = decide(prev, fetched, now);
    if (d.next === null) return null;
    write(d.notify ? { ...d.next, lastNotifiedAt: prev?.lastNotifiedAt ?? null } : d.next);
    return { notify: d.notify, openedAt: d.next.openedAt, liveTitle: d.next.liveTitle };
  });

  if (outcome === null) return "skipped";
  if (!outcome.notify || outcome.openedAt === null) return "updated";

  // 편성표를 못 읽어도 알림은 나가야 한다 — 편성 정보 없이 보낸다.
  const schedules = await deps.loadSchedulesAround(now).catch((e: unknown) => {
    deps.log.warn("schedule load failed", { error: String(e) });
    return [] as ScheduleDoc[];
  });
  const schedule = findScheduleNear(schedules, now);
  const liveKey = String(outcome.openedAt);
  try {
    await deps.send({
      type: "live_start",
      liveKey,
      scheduled: schedule ? "true" : "false",
      title: schedule?.title || outcome.liveTitle || DEFAULT_TITLE,
      openedAt: liveKey,
    });
  } catch (e) {
    deps.log.error("live start send failed", { liveKey, error: String(e) });
    throw e;
  }
  await deps.markNotified(now);
  deps.log.info("live start notified", { liveKey });
  return "notified";
}
