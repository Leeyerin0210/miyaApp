export type LiveStatus = "OPEN" | "CLOSE";

export interface LiveState {
  status: LiveStatus;
  liveTitle: string;
  openedAt: number | null;
  lastNotifiedAt: number | null;
  checkedAt: number;
}

export type FetchResult =
  | { ok: true; status: LiveStatus; liveTitle: string }
  | { ok: false; reason: string };

export interface Decision {
  /** null이면 상태를 쓰지 않는다. */
  next: LiveState | null;
  notify: boolean;
}

// 방송이 잠깐 끊겼다 다시 켜질 때마다 알림이 반복되지 않도록 막는 창.
export const RENOTIFY_WINDOW_MS = 30 * 60_000;

export function decide(prev: LiveState | null, fetched: FetchResult, nowMs: number): Decision {
  // 치지직 응답 오류를 CLOSE로 오인하면 다음 정상 조회가 가짜 OPEN 전이가 되어 오알림이 나간다.
  if (!fetched.ok) return { next: null, notify: false };

  if (fetched.status === "CLOSE") {
    return {
      next: {
        status: "CLOSE",
        liveTitle: "",
        openedAt: null,
        lastNotifiedAt: prev?.lastNotifiedAt ?? null,
        checkedAt: nowMs,
      },
      notify: false,
    };
  }

  // 배포 직후 이미 방송 중인 경우(prev 없음)는 전원에게 울리지 않도록 상태만 기록한다.
  if (prev === null) {
    return {
      next: { status: "OPEN", liveTitle: fetched.liveTitle, openedAt: nowMs, lastNotifiedAt: null, checkedAt: nowMs },
      notify: false,
    };
  }

  if (prev.status === "OPEN") {
    return {
      next: { ...prev, liveTitle: fetched.liveTitle, checkedAt: nowMs },
      notify: false,
    };
  }

  // CLOSE -> OPEN: 최근에 이미 알렸다면 재알림하지 않는다(lastNotifiedAt은 그대로 둔다).
  const recentlyNotified = prev.lastNotifiedAt !== null && nowMs - prev.lastNotifiedAt < RENOTIFY_WINDOW_MS;
  const notify = !recentlyNotified;
  return {
    next: {
      status: "OPEN",
      liveTitle: fetched.liveTitle,
      openedAt: nowMs,
      lastNotifiedAt: notify ? nowMs : prev.lastNotifiedAt,
      checkedAt: nowMs,
    },
    notify,
  };
}
